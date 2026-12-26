package com.example.overlay

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure JVM-testable alive mouse pointer choreography math.
 * Ensures Omni's cursor is NEVER frozen or lifeless:
 * - Organic figure-eight idle micro-drift + subtle breathing scale (0.96x - 1.04x)
 * - Quadratic Bézier curved travel arcs with heading-aligned banking tilt
 * - Anticipatory tap squash curve & double/triple bounce ripple scaling
 * - Twin phantom cursor orbit for pinch/rotate/dual-stick gaming
 * - Scanning sweep path for reading/inspecting & orbiting ring for pixel triggers
 */
object PointerChoreography {

    data class CursorPose(
        val x: Float,
        val y: Float,
        val scaleX: Float,
        val scaleY: Float,
        val rotationDeg: Float,
        val shadowOffsetY: Float,
    )

    /** Smooth Lissajous figure-eight idle micro-drift so pointer always feels alive. */
    fun idleDriftOffset(timeSec: Float, amplitudeX: Float = 9f, amplitudeY: Float = 6f): Pair<Float, Float> {
        val dx = sin(timeSec * 1.45f) * amplitudeX
        val dy = sin(timeSec * 2.90f) * amplitudeY * 0.65f + cos(timeSec * 0.85f) * amplitudeY * 0.35f
        return dx to dy
    }

    /** Organic breathing scale between ~0.96x and ~1.04x. */
    fun breathingScale(timeSec: Float): Float =
        1.0f + sin(timeSec * 2.8f) * 0.04f

    /** Evaluates a gently curved quadratic Bézier travel arc between start and end points. */
    fun bezierArcPoint(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        tRaw: Float,
        arcStrength: Float = 0.22f,
    ): Pair<Float, Float> {
        val t = tRaw.coerceIn(0f, 1f)
        val dx = endX - startX
        val dy = endY - startY
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val nx = -dy / dist
        val ny = dx / dist
        val offset = (dist * arcStrength).coerceAtMost(140f)
        val ctrlX = (startX + endX) * 0.5f + nx * offset
        val ctrlY = (startY + endY) * 0.5f + ny * offset
        val inv = 1f - t
        val x = inv * inv * startX + 2f * inv * t * ctrlX + t * t * endX
        val y = inv * inv * startY + 2f * inv * t * ctrlY + t * t * endY
        return x to y
    }

    /** Heading-aligned banking tilt clamped softly so dart cursor leans naturally into motion. */
    fun bankingTiltDeg(vx: Float, vy: Float, maxDeg: Float = 16f): Float {
        val speed = hypot(vx, vy)
        if (speed < 0.8f) return 0f
        val angleRad = atan2(vy, vx)
        val lean = cos(angleRad) * (speed / 28f).coerceIn(0f, 1f) * maxDeg
        return lean.coerceIn(-maxDeg, maxDeg)
    }

    /** Anticipatory tap squash-and-stretch factor over pulse progress [0f..1f]. */
    fun tapSquash(pulseProgress: Float): Pair<Float, Float> {
        val p = pulseProgress.coerceIn(0f, 1f)
        return when {
            p < 0.22f -> {
                val k = p / 0.22f
                (1f + 0.16f * k) to (1f - 0.18f * k)
            }
            p < 0.58f -> {
                val k = (p - 0.22f) / 0.36f
                val springBack = sin(k * PI.toFloat())
                (1.16f - 0.24f * springBack) to (0.82f + 0.28f * springBack)
            }
            else -> {
                val k = 1f - ((p - 0.58f) / 0.42f)
                (1f + 0.04f * k) to (1f - 0.03f * k)
            }
        }
    }

    /** Full composed cursor pose combining idle drift, breathing, velocity tilt & tap squash. */
    fun composePose(
        baseX: Float,
        baseY: Float,
        vx: Float,
        vy: Float,
        timeSec: Float,
        tapPulseProgress: Float,
        isIdle: Boolean,
        density: Float = 1f,
    ): CursorPose {
        val (driftX, driftY) = if (isIdle) {
            idleDriftOffset(timeSec, amplitudeX = 8f * density, amplitudeY = 5f * density)
        } else {
            idleDriftOffset(timeSec, amplitudeX = 1.6f * density, amplitudeY = 1.2f * density)
        }
        val breath = breathingScale(timeSec)
        val (sqX, sqY) = if (tapPulseProgress < 0.99f) tapSquash(tapPulseProgress) else (1f to 1f)
        val tilt = bankingTiltDeg(vx, vy) + if (isIdle) sin(timeSec * 1.9f) * 3.5f else 0f
        val shadowBob = (2f + abs(sin(timeSec * 2.8f)) * 3.5f) * density
        return CursorPose(
            x = baseX + driftX,
            y = baseY + driftY,
            scaleX = breath * sqX,
            scaleY = breath * sqY,
            rotationDeg = tilt,
            shadowOffsetY = shadowBob,
        )
    }

    /** Orbiting scanner point around a watched pixel coordinate (x, y). */
    fun pixelWatchOrbit(cx: Float, cy: Float, timeSec: Float, radiusPx: Float = 32f): Pair<Float, Float> {
        val a = timeSec * 2.8f
        return (cx + cos(a) * radiusPx) to (cy + sin(a) * radiusPx)
    }

    /** Scanning side-to-side sweep offset while reading/inspecting screen content. */
    fun scanSweepOffset(timeSec: Float, widthPx: Float = 72f): Float =
        sin(timeSec * 3.2f) * widthPx

    /** Computes gently breathing secondary cursor coordinate for dual-touch visuals. */
    fun dualCursorPulseOffset(timeSec: Float, radiusPx: Float = 4f): Pair<Float, Float> =
        (cos(timeSec * 4.5f) * radiusPx) to (sin(timeSec * 4.5f) * radiusPx)
}
