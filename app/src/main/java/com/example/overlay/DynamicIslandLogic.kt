package com.example.overlay

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure JVM-testable geometry and state logic for Omni's Apple-style, aurora-colored Dynamic Island.
 *
 * Triggers:
 *  1. Kept idle for [idleThresholdSec] seconds (default 30s) while enabled.
 *  2. Dragged near the top notch / display cutout (or top-center fallback on notchless displays).
 *
 * Pull-down undock smoothly morphs the Dynamic Island back into the floating Omni blob.
 */
object DynamicIslandLogic {

    const val DEFAULT_IDLE_SECONDS = 30
    const val UNDOCK_PULL_DP = 54f

    data class CutoutAnchor(
        val centerX: Float,
        val centerY: Float,
        val widthPx: Float,
        val heightPx: Float,
    )

    data class PillSizeDp(
        val widthDp: Float,
        val heightDp: Float,
    )

    /** Returns true when Omni has remained idle long enough to morph into the Dynamic Island. */
    fun shouldAutoMorphForIdle(
        enabled: Boolean,
        isRunningTask: Boolean,
        isVoiceActive: Boolean,
        isDragging: Boolean,
        alreadyInIsland: Boolean,
        lastInteractionMs: Long,
        nowMs: Long,
        idleThresholdSeconds: Int = DEFAULT_IDLE_SECONDS,
    ): Boolean {
        if (!enabled || alreadyInIsland || isRunningTask || isVoiceActive || isDragging) return false
        val thresholdMs = idleThresholdSeconds.coerceIn(10, 180) * 1000L
        return (nowMs - lastInteractionMs) >= thresholdMs
    }

    /** Returns true when the blob is dragged within magnetic capture range of the top notch/cutout. */
    fun isNearNotchCaptureZone(
        blobCenterX: Float,
        blobCenterY: Float,
        screenWidthPx: Float,
        cutoutAnchor: CutoutAnchor?,
        captureRadiusX: Float = screenWidthPx * 0.28f,
        captureMaxY: Float = 185f,
    ): Boolean {
        val targetX = cutoutAnchor?.centerX ?: (screenWidthPx * 0.5f)
        val targetY = cutoutAnchor?.centerY ?: 52f
        val dx = abs(blobCenterX - targetX)
        val dy = abs(blobCenterY - targetY)
        return dx <= captureRadiusX && blobCenterY <= captureMaxY && dy <= captureMaxY
    }

    /** Computes exact distance to notch anchor (used for magnetic visual glow strength). */
    fun notchProximityFactor(
        blobCenterX: Float,
        blobCenterY: Float,
        screenWidthPx: Float,
        cutoutAnchor: CutoutAnchor?,
        maxDistPx: Float = 360f,
    ): Float {
        val targetX = cutoutAnchor?.centerX ?: (screenWidthPx * 0.5f)
        val targetY = cutoutAnchor?.centerY ?: 52f
        val dist = hypot(blobCenterX - targetX, blobCenterY - targetY)
        return (1f - (dist / maxDistPx)).coerceIn(0f, 1f)
    }

    /** Returns true when a downward pull on the Dynamic Island crosses the undock threshold. */
    fun shouldUndockOnPull(dragDeltaYDp: Float, thresholdDp: Float = UNDOCK_PULL_DP): Boolean =
        dragDeltaYDp >= thresholdDp

    /** Returns the target Dynamic Island pill dimensions based on live activity state. */
    fun pillDimensionsDp(
        expandedCard: Boolean,
        hasLiveActivity: Boolean,
        gameMode: Boolean,
    ): PillSizeDp = when {
        expandedCard -> PillSizeDp(widthDp = 304f, heightDp = 144f)
        hasLiveActivity && gameMode -> PillSizeDp(widthDp = 204f, heightDp = 38f)
        hasLiveActivity -> PillSizeDp(widthDp = 232f, heightDp = 42f)
        else -> PillSizeDp(widthDp = 152f, heightDp = 38f)
    }

    /** Builds a centered cutout anchor with clean notchless top-center fallback. */
    fun resolveAnchor(
        screenWidthPx: Float,
        cutoutLeft: Int?,
        cutoutTop: Int?,
        cutoutRight: Int?,
        cutoutBottom: Int?,
        density: Float,
    ): CutoutAnchor {
        val hasRealCutout = cutoutLeft != null && cutoutRight != null && cutoutBottom != null && cutoutRight > cutoutLeft
        return if (hasRealCutout) {
            val l = cutoutLeft!!.toFloat()
            val r = cutoutRight!!.toFloat()
            val t = (cutoutTop ?: 0).toFloat()
            val b = cutoutBottom!!.toFloat()
            CutoutAnchor(
                centerX = (l + r) * 0.5f,
                centerY = (t + b) * 0.5f,
                widthPx = (r - l).coerceAtLeast(88f * density),
                heightPx = (b - t).coerceAtLeast(32f * density),
            )
        } else {
            CutoutAnchor(
                centerX = screenWidthPx * 0.5f,
                centerY = 26f * density,
                widthPx = 128f * density,
                heightPx = 34f * density,
            )
        }
    }
}
