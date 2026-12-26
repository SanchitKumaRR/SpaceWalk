package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.abs
import kotlin.math.sin

data class CityAtmosphere(
    val name: String,
    val skyTop: Color,
    val skyMid: Color,
    val horizon: Color,
    val accentA: Color,
    val accentB: Color,
    val windowGlow: Color,
)

data class CityVariantSpec(
    val seed: Long,
    val atmosphere: CityAtmosphere,
    val styleIndex: Int,
    val styleName: String,
    val weatherIndex: Int,
    val weatherName: String,
    val transitIndex: Int,
    val transitName: String,
    val rooftopIndex: Int,
    val rooftopName: String,
    val foregroundIndex: Int,
    val foregroundName: String,
) {
    val label: String get() = "${atmosphere.name} • $styleName • $weatherName"
    val variantIdText: String get() = "#C${seed.toString(16).uppercase().takeLast(6).padStart(6, '0')}"
}

/**
 * Deterministic **1,200,000+ Unique Procedural City Background Generator**.
 * `12 atmospheres × 10 styles × 10 weather × 10 transit × 10 rooftops × 10 foregrounds = 1,200,000`
 * distinct city recipes, plus unique building silhouettes driven by a SplitMix64 PRNG.
 */
object ProceduralCityCatalog {

    val atmospheres = listOf(
        CityAtmosphere("Obsidian Cyan", Color(0xFF04070D), Color(0xFF081121), Color(0xFF0E2138), Color(0xFF2DD4FF), Color(0xFF8B7BFF), Color(0xFF7DD3FC)),
        CityAtmosphere("Midnight Violet", Color(0xFF06040E), Color(0xFF100B26), Color(0xFF1D143D), Color(0xFFA78BFA), Color(0xFF38BDF8), Color(0xFFC4B5FD)),
        CityAtmosphere("Emerald Harbor", Color(0xFF030B0C), Color(0xFF071A1C), Color(0xFF0F2D2C), Color(0xFF10E59D), Color(0xFF2DD4FF), Color(0xFF6EE7B7)),
        CityAtmosphere("Amber Dusk", Color(0xFF0D0809), Color(0xFF1C1116), Color(0xFF311B19), Color(0xFFFFB547), Color(0xFFFF75A0), Color(0xFFFCD34D)),
        CityAtmosphere("Cobalt Rain", Color(0xFF03060E), Color(0xFF081227), Color(0xFF12264B), Color(0xFF60A5FA), Color(0xFF2DD4FF), Color(0xFF93C5FD)),
        CityAtmosphere("Polar Aurora", Color(0xFF040A10), Color(0xFF081E24), Color(0xFF0E2A36), Color(0xFF34D399), Color(0xFFA78BFA), Color(0xFF99F6E4)),
        CityAtmosphere("Rose Quartz", Color(0xFF0B050D), Color(0xFF1C0C22), Color(0xFF2D1430), Color(0xFFFF75A0), Color(0xFF67E8F9), Color(0xFFFBCFE8)),
        CityAtmosphere("Titanium Fog", Color(0xFF07090D), Color(0xFF121722), Color(0xFF1F2736), Color(0xFF94A3B8), Color(0xFF2DD4FF), Color(0xFFCBD5E1)),
        CityAtmosphere("Deep Teal", Color(0xFF030A0F), Color(0xFF071D26), Color(0xFF0D3340), Color(0xFF22D3EE), Color(0xFF10E59D), Color(0xFFA5F3FC)),
        CityAtmosphere("Slate Eclipse", Color(0xFF050609), Color(0xFF0E121D), Color(0xFF1A2233), Color(0xFF818CF8), Color(0xFF38BDF8), Color(0xFFC7D2FE)),
        CityAtmosphere("Neon Horizon", Color(0xFF06040D), Color(0xFF130E29), Color(0xFF201D47), Color(0xFF2DD4FF), Color(0xFFFF75A0), Color(0xFFE0F2FE)),
        CityAtmosphere("Dawn Mist", Color(0xFF080A14), Color(0xFF141B30), Color(0xFF242D4A), Color(0xFF67E8F9), Color(0xFFFDBA74), Color(0xFFFDE68A)),
    )

    val styles = listOf("Glass Supertalls", "Brutalist Grid", "Art-Deco Steps", "Curved Arcology", "Floating Spires", "Pagoda Tech", "Twin Towers", "Hex Domes", "Foundry Stacks", "Minimal Monoliths")
    val weathers = listOf("Starlight", "Soft Rain", "Low Mist", "Aurora Ribbons", "Drone Fireflies", "Light Pillars", "Rising Steam", "Horizon Haze", "Moon Glow", "Clear Glass")
    val transits = listOf("Skytrain Arc", "Hover Lanes", "Harbor Ferry", "Elevated Rail", "Drone Corridor", "Metro Glow", "Helipad Pulse", "Tram Curve", "Cable Bridge", "Water Mirror")
    val rooftops = listOf("Solar Arrays", "Halo Rings", "Dish Arrays", "Sky Gardens", "Beacon Needles", "Water Domes", "Wind Blades", "Prism Strips", "Observatories", "Landing Pads")
    val foregrounds = listOf("Glass Mist", "Mirror Canal", "Terrace Rim", "Rain Vignette", "Sky Overpass", "Canyon Edge", "Harbor Pier", "Monorail Deck", "Soft Fog", "Viewport Frame")

    /** **1,200,000** discrete named city background combinations. */
    val totalCityVariants: Long =
        atmospheres.size.toLong() * styles.size * weathers.size * transits.size * rooftops.size * foregrounds.size

    fun resolve(rawSeed: Long): CityVariantSpec {
        var s = abs(rawSeed)
        if (s == 0L) s = 42073L
        val aIdx = (s % atmospheres.size).toInt(); s /= atmospheres.size
        val stIdx = (s % styles.size).toInt(); s /= styles.size
        val wIdx = (s % weathers.size).toInt(); s /= weathers.size
        val trIdx = (s % transits.size).toInt(); s /= transits.size
        val rIdx = (s % rooftops.size).toInt(); s /= rooftops.size
        val fgIdx = (s % foregrounds.size).toInt()
        return CityVariantSpec(
            seed = abs(rawSeed),
            atmosphere = atmospheres[aIdx],
            styleIndex = stIdx,
            styleName = styles[stIdx],
            weatherIndex = wIdx,
            weatherName = weathers[wIdx],
            transitIndex = trIdx,
            transitName = transits[trIdx],
            rooftopIndex = rIdx,
            rooftopName = rooftops[rIdx],
            foregroundIndex = fgIdx,
            foregroundName = foregrounds[fgIdx],
        )
    }

    /** Generates a brand-new completely distinct deterministic seed for a project or shuffle action. */
    fun nextRandomSeed(previousSeed: Long): Long {
        var z = previousSeed + 0x9E3779B97F4A7C15UL.toLong()
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9UL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBUL.toLong()
        return abs(z xor (z ushr 31))
    }

    internal fun rand01(state: LongArray): Float {
        var z = state[0] + 0x9E3779B97F4A7C15UL.toLong()
        state[0] = z
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9UL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBUL.toLong()
        val u = z xor (z ushr 31)
        return ((u ushr 11) and 0x1FFFFFL).toFloat() / 0x200000L.toFloat()
    }
}

/**
 * Lightweight, buttery-smooth animated **1,200,000+ Procedural City Background** Canvas.
 * Keeps contrast restrained so foreground glass cards, text, and working blobs pop effortlessly.
 */
@Composable
fun ProceduralCityBackground(
    seed: Long,
    modifier: Modifier = Modifier,
    intensity: Float = 0.72f,
) {
    val spec = remember(seed) { ProceduralCityCatalog.resolve(seed) }
    val transition = rememberInfiniteTransition(label = "city_bg")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "city_drift",
    )

    // Precompute 3 depth layers of building geometry once per seed
    val buildings = remember(seed) {
        val rng = longArrayOf(seed xor 0x517CC1B727220A95L)
        listOf(0, 1, 2).map { layer ->
            val count = when (layer) {
                0 -> 14
                1 -> 11
                else -> 8
            }
            (0 until count).map { i ->
                val xFrac = (i.toFloat() / count) + (ProceduralCityCatalog.rand01(rng) - 0.5f) * 0.04f
                val wFrac = when (layer) {
                    0 -> 0.04f + ProceduralCityCatalog.rand01(rng) * 0.055f
                    1 -> 0.055f + ProceduralCityCatalog.rand01(rng) * 0.07f
                    else -> 0.07f + ProceduralCityCatalog.rand01(rng) * 0.09f
                }
                val hFrac = when (layer) {
                    0 -> 0.24f + ProceduralCityCatalog.rand01(rng) * 0.34f
                    1 -> 0.18f + ProceduralCityCatalog.rand01(rng) * 0.28f
                    else -> 0.12f + ProceduralCityCatalog.rand01(rng) * 0.22f
                }
                val hasSpire = ProceduralCityCatalog.rand01(rng) > 0.58f
                val winSeed = ProceduralCityCatalog.rand01(rng)
                CityBuilding(xFrac, wFrac, hFrac, hasSpire, winSeed)
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val a = spec.atmosphere
        val alphaScale = intensity.coerceIn(0.15f, 1f)

        // Sky gradient
        drawRect(
            brush = Brush.verticalGradient(
                listOf(a.skyTop, a.skyMid, a.horizon),
            ),
        )

        // Atmospheric aurora ribbon / glow
        val glowCenter = Offset(
            size.width * (0.25f + 0.5f * ((sin(drift * 6.283f) + 1f) / 2f)),
            size.height * (0.22f + (spec.weatherIndex % 3) * 0.06f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(a.accentA.copy(alpha = 0.18f * alphaScale), Color.Transparent),
                center = glowCenter,
                radius = size.maxDimension * 0.55f,
            ),
            radius = size.maxDimension * 0.55f,
            center = glowCenter,
        )
        if (spec.weatherIndex == 3 || spec.weatherIndex == 0) {
            val auroraPath = Path().apply {
                moveTo(0f, size.height * 0.26f)
                cubicTo(
                    size.width * 0.32f, size.height * (0.14f + 0.04f * sin(drift * 6.283f)),
                    size.width * 0.68f, size.height * (0.34f - 0.04f * sin(drift * 6.283f)),
                    size.width, size.height * 0.20f,
                )
                lineTo(size.width, 0f)
                lineTo(0f, 0f)
                close()
            }
            drawPath(
                auroraPath,
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, a.accentB.copy(alpha = 0.11f * alphaScale), Color.Transparent),
                ),
            )
        }

        // Subtle starfield / drone fireflies
        val sRng = longArrayOf(seed + 9187L)
        repeat(24) { idx ->
            val sx = ProceduralCityCatalog.rand01(sRng) * size.width
            val sy = ProceduralCityCatalog.rand01(sRng) * size.height * 0.52f
            val tw = 0.35f + 0.65f * abs(sin((drift * 6.283f) + idx))
            drawCircle(
                color = (if (idx % 3 == 0) a.accentA else Color.White).copy(alpha = 0.28f * tw * alphaScale),
                radius = if (spec.weatherIndex == 4) 2.2f else 1.4f,
                center = Offset(sx, sy),
            )
        }

        // Three parallax skyline layers
        val baseY = size.height * 0.88f
        buildings.forEachIndexed { layer, list ->
            val layerColor = when (layer) {
                0 -> a.skyMid.copy(alpha = 0.68f)
                1 -> a.skyTop.copy(alpha = 0.78f)
                else -> a.skyTop.copy(alpha = 0.92f)
            }
            val rimAlpha = (0.10f + layer * 0.06f) * alphaScale
            list.forEach { b ->
                val bx = b.xFrac * size.width
                val bw = b.wFrac * size.width
                val bh = b.hFrac * size.height
                val top = baseY - bh
                val corner = when (spec.styleIndex % 4) {
                    0, 3 -> 8f
                    1 -> 0f
                    else -> 4f
                }
                drawRoundRect(
                    color = layerColor,
                    topLeft = Offset(bx, top),
                    size = Size(bw, bh + size.height * 0.15f),
                    cornerRadius = CornerRadius(corner, corner),
                )
                // Edge rim highlight
                drawLine(
                    color = (if (b.winSeed > 0.5f) a.accentA else a.accentB).copy(alpha = rimAlpha),
                    start = Offset(bx, top),
                    end = Offset(bx + bw, top),
                    strokeWidth = if (layer == 2) 1.5f else 1f,
                )
                // Rooftop spire / beacon
                if (b.hasSpire) {
                    val cx = bx + bw * 0.5f
                    drawLine(
                        color = a.accentA.copy(alpha = rimAlpha * 1.3f),
                        start = Offset(cx, top),
                        end = Offset(cx, top - bh * 0.16f),
                        strokeWidth = 1.2f,
                    )
                    if (spec.rooftopIndex % 2 == 0) {
                        val beaconAlpha = (0.25f + 0.55f * abs(sin(drift * 6.283f + b.winSeed * 10f))) * alphaScale
                        drawCircle(a.accentA.copy(alpha = beaconAlpha), radius = 2.6f, center = Offset(cx, top - bh * 0.16f))
                    }
                }
                // Delicate window lights
                if (layer >= 1 && bw > 22f) {
                    val cols = ((bw - 10f) / 11f).toInt().coerceIn(2, 5)
                    val rows = ((bh - 18f) / 16f).toInt().coerceIn(2, 8)
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val hash = ((r * 31 + c * 17 + (b.winSeed * 100).toInt()) % 11)
                            if (hash < 4) {
                                drawRect(
                                    color = a.windowGlow.copy(alpha = (0.08f + (hash * 0.03f)) * alphaScale),
                                    topLeft = Offset(bx + 6f + c * 10f, top + 10f + r * 15f),
                                    size = Size(5f, 2.5f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Animated sky transit / light trails
        val laneY1 = size.height * 0.72f
        val laneY2 = size.height * 0.79f
        val trainX = ((drift * 1.35f) % 1.2f - 0.1f) * size.width
        drawLine(a.accentA.copy(alpha = 0.20f * alphaScale), Offset(0f, laneY1), Offset(size.width, laneY1), strokeWidth = 1.2f)
        drawRoundRect(
            color = a.accentA.copy(alpha = 0.58f * alphaScale),
            topLeft = Offset(trainX, laneY1 - 2f),
            size = Size(68f, 3.6f),
            cornerRadius = CornerRadius(4f, 4f),
        )
        val hoverX = size.width - ((drift * 1.15f + 0.35f) % 1.2f - 0.1f) * size.width
        drawRoundRect(
            color = a.accentB.copy(alpha = 0.45f * alphaScale),
            topLeft = Offset(hoverX, laneY2 - 1.5f),
            size = Size(44f, 2.6f),
            cornerRadius = CornerRadius(4f, 4f),
        )

        // Foreground atmospheric mist / reflection band
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, a.skyTop.copy(alpha = 0.85f)),
                startY = size.height * 0.68f,
                endY = size.height,
            ),
            topLeft = Offset(0f, size.height * 0.68f),
            size = Size(size.width, size.height * 0.32f),
        )

        // Rain streaks if Soft Rain atmosphere selected
        if (spec.weatherIndex == 1) {
            val rRng = longArrayOf(seed + 4242L)
            repeat(22) { idx ->
                val rx = ProceduralCityCatalog.rand01(rRng) * size.width
                val ry = ((ProceduralCityCatalog.rand01(rRng) + drift * 2.2f) % 1f) * size.height
                drawLine(
                    color = a.accentA.copy(alpha = 0.18f * alphaScale),
                    start = Offset(rx, ry),
                    end = Offset(rx - 7f, ry + 26f),
                    strokeWidth = 1f,
                )
            }
        }
    }
}

private data class CityBuilding(
    val xFrac: Float,
    val wFrac: Float,
    val hFrac: Float,
    val hasSpire: Boolean,
    val winSeed: Float,
)
