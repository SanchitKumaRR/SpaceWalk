package com.example.overlay

import kotlin.math.abs

enum class DockEdge {
    NONE,
    LEFT,
    RIGHT,
}

/**
 * Pure JVM-testable state helper for docking the Omni blob into a translucent edge tab
 * when swiped into the left/right screen edge, and popping it back when swiped inward.
 */
object EdgeDockLogic {

    fun resolveDockOnRelease(
        currentX: Int,
        screenW: Int,
        orbSizePx: Int,
        dockThresholdPx: Int,
        lastDragDx: Float,
    ): DockEdge {
        val maxX = (screenW - orbSizePx).coerceAtLeast(0)
        // Dock left if pushed near/into left edge or flung firmly left near left third
        if (currentX <= dockThresholdPx || (lastDragDx < -18f && currentX < screenW * 0.28f)) {
            return DockEdge.LEFT
        }
        // Dock right if pushed near/into right edge or flung firmly right near right third
        if (currentX >= maxX - dockThresholdPx || (lastDragDx > 18f && currentX > screenW * 0.56f)) {
            return DockEdge.RIGHT
        }
        return DockEdge.NONE
    }

    fun shouldUndockOnDrag(
        dockEdge: DockEdge,
        cumulativeDx: Float,
        undockThresholdPx: Float,
    ): Boolean = when (dockEdge) {
        DockEdge.LEFT -> cumulativeDx >= undockThresholdPx
        DockEdge.RIGHT -> cumulativeDx <= -undockThresholdPx
        DockEdge.NONE -> false
    }

    fun snapTargetX(
        currentX: Int,
        screenW: Int,
        orbSizePx: Int,
        edgeMarginPx: Int,
        dockEdge: DockEdge,
        tabWidthPx: Int,
    ): Int = when (dockEdge) {
        DockEdge.LEFT -> 0
        DockEdge.RIGHT -> (screenW - tabWidthPx).coerceAtLeast(0)
        DockEdge.NONE -> {
            val mid = currentX + orbSizePx / 2
            if (mid < screenW / 2) {
                edgeMarginPx.coerceAtLeast(0)
            } else {
                (screenW - orbSizePx - edgeMarginPx).coerceAtLeast(0)
            }
        }
    }

    fun isStrongEdgeFling(lastDragDx: Float, threshold: Float = 20f): Boolean = abs(lastDragDx) >= threshold
}
