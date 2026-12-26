package com.example.motion

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * GPU-accelerated AGSL RuntimeShader (Android 13+ / API 33+).
 * Renders volumetric liquid aurora ink suspended inside frosted dark glass
 * with smooth Fresnel specular rim lighting and zero harsh color banding.
 */
object AuroraAgslShader {

    const val SOURCE: String = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uAudio;
        uniform float uMorph;
        uniform float uIntensity;
        uniform float uRimAngle;
        uniform float uShapeMode;
        layout(color) uniform half4 uColorA;
        layout(color) uniform half4 uColorB;
        layout(color) uniform half4 uColorC;

        float hash21(float2 p) {
            p = fract(p * float2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float noise(float2 p) {
            float2 i = floor(p);
            float2 f = fract(p);
            float2 u = f * f * (3.0 - 2.0 * f);
            float a = hash21(i);
            float b = hash21(i + float2(1.0, 0.0));
            float c = hash21(i + float2(0.0, 1.0));
            float d = hash21(i + float2(1.0, 1.0));
            return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
        }

        float fbm(float2 p) {
            float v = 0.0;
            float amp = 0.52;
            float2x2 rot = float2x2(0.80, 0.60, -0.60, 0.80);
            for (int i = 0; i < 4; i++) {
                v += amp * noise(p);
                p = rot * p * 2.02 + float2(1.7, 9.2);
                amp *= 0.5;
            }
            return v;
        }

        float sdRoundBox(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        half4 main(float2 fragCoord) {
            float2 uv = (fragCoord - 0.5 * uResolution) / max(min(uResolution.x, uResolution.y), 1.0);
            float aspect = uResolution.x / max(uResolution.y, 1.0);

            float breathe = sin(uTime * 1.45) * 0.024 * uIntensity + uAudio * 0.045;
            float angle = atan(uv.y, uv.x);
            float liquidRipple = (sin(angle * 3.0 + uTime * 2.1) * 0.012 + cos(angle * 2.0 - uTime * 1.6) * 0.008) * (0.45 + uMorph * 0.75 + uAudio * 0.8);
            float2 boxHalf = float2(mix(0.36, aspect * 0.42, uMorph), 0.36) + float2(breathe);
            float corner = mix(boxHalf.y, boxHalf.y * 0.68, uMorph);

            float dist = sdRoundBox(uv, boxHalf, corner) + liquidRipple;
            float mask = 1.0 - smoothstep(-0.022, 0.032, dist);

            // Soft outer halo strictly reaching 0 before bounds (no square clipping!)
            float halo = exp(-max(dist, 0.0) * 18.0) * (0.30 + uAudio * 0.22);
            float edgeFade = 1.0 - smoothstep(0.43, 0.495, max(abs(uv.x / max(aspect, 0.001)), abs(uv.y)));
            halo *= edgeFade;

            // Domain-warped liquid ink flow (smooth organic gradients, zero banding)
            float t = uTime * (0.38 + 0.12 * uIntensity);
            float2 q = float2(
                fbm(uv * 2.4 + float2(0.0, t)),
                fbm(uv * 2.4 + float2(5.2, 1.3 - t * 0.8))
            );
            float2 r = float2(
                fbm(uv * 2.2 + 1.9 * q + float2(1.7 - t * 0.5, 9.2)),
                fbm(uv * 2.2 + 1.9 * q + float2(8.3, 2.8 + t * 0.6))
            );
            float f = fbm(uv * 2.1 + 1.8 * r);

            // Radial volumetric depth inside translucent soap-bubble sphere
            float inner = 1.0 - smoothstep(-0.32, 0.02, dist);
            float3 col = mix(uColorA.rgb, uColorB.rgb, smoothstep(0.18, 0.72, f));
            col = mix(col, uColorC.rgb, smoothstep(0.55, 0.96, r.x + sin(uTime * 0.9 + uv.x * 2.5) * 0.18));

            // Solid opaque deep-obsidian aurora core (zero background bleed!)
            float3 coreTint = float3(0.03, 0.06, 0.14);
            float inkStrength = (0.58 + 0.36 * smoothstep(0.20, 0.82, f + uAudio * 0.20));
            float3 surface = mix(coreTint, col, inkStrength);

            // Specular caustic highlight shifting with uRimAngle
            float2 lightDir = float2(cos(uRimAngle), sin(uRimAngle));
            float2 normalApprox = normalize(uv + float2(0.0001));
            float fresnel = pow(clamp(1.0 - inner, 0.0, 1.0), 2.1);
            float spec = pow(clamp(dot(normalApprox, lightDir) * 0.5 + 0.5, 0.0, 1.0), 3.6);
            float rimHighlight = fresnel * (0.40 + 0.95 * spec);

            // Top-left liquid glass glint
            float2 glintPos = lightDir * 0.18 + float2(-0.07, -0.09);
            float glint = exp(-dot(uv - glintPos, uv - glintPos) * 32.0) * 0.48;

            float3 finalRgb = surface + col * (fresnel * 0.55 + halo * 0.70) + float3(0.90, 0.97, 1.0) * (rimHighlight * 0.62 + glint);

            // Micro dither to eliminate 8-bit gradient banding
            float dither = (hash21(fragCoord + fract(uTime)) - 0.5) * 0.006;
            finalRgb = clamp(finalRgb + dither, 0.0, 1.0);

            // Fully opaque body (1.0), soft halo fading cleanly to 0.0 outside the blob!
            float outAlpha = clamp((mask * 1.0 + halo * (1.0 - mask)) * edgeFade, 0.0, 1.0);
            return half4(finalRgb * outAlpha, outAlpha);
        }
    """

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createOrNull(): RuntimeShader? = runCatching { RuntimeShader(SOURCE) }.getOrNull()
}
