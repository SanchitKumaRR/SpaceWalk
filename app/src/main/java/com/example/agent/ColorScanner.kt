package com.example.agent

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

data class ColorRegionMatch(
    val id: String,
    val colorName: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val centerX: Int,
    val centerY: Int,
    val pixelScore: Int,
) {
    fun formatLine(): String =
        "$id $colorName region center=($centerX,$centerY) bounds=($left,$top,$right,$bottom) size=${right - left}x${bottom - top}px"
}

data class ScanBounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * Fast, dependency-free HSV color & region scanner for Omni's visual perception.
 * Lets the model ask "find all blue elements" or "inspect bottom half" and receive
 * exact pixel coordinates and clickable @cN handles.
 */
object ColorScanner {

    fun parseRegion(region: String, width: Int, height: Int): ScanBounds {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val r = region.trim().lowercase()
        return when (r) {
            "top", "upper", "header" -> ScanBounds(0, 0, w, (h * 0.42f).toInt())
            "bottom", "lower", "footer" -> ScanBounds(0, (h * 0.58f).toInt(), w, h)
            "middle", "center" -> ScanBounds(0, (h * 0.25f).toInt(), w, (h * 0.75f).toInt())
            "left" -> ScanBounds(0, 0, (w * 0.52f).toInt(), h)
            "right" -> ScanBounds((w * 0.48f).toInt(), 0, w, h)
            "top_left" -> ScanBounds(0, 0, w / 2, h / 2)
            "top_right" -> ScanBounds(w / 2, 0, w, h / 2)
            "bottom_left" -> ScanBounds(0, h / 2, w / 2, h)
            "bottom_right" -> ScanBounds(w / 2, h / 2, w, h)
            else -> ScanBounds(0, 0, w, h)
        }
    }

    /** Pure RGB -> simplified color family name, testable on JVM without Android framework. */
    fun classifyRgb(r: Int, g: Int, b: Int): String {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val delta = maxC - minC

        val v = maxC
        val s = if (maxC <= 0.001f) 0f else delta / maxC

        if (v < 0.17f) return "black"
        if (s < 0.14f) {
            return when {
                v > 0.84f -> "white"
                else -> "gray"
            }
        }
        val hue = when {
            delta <= 0.001f -> 0f
            maxC == rf -> 60f * (((gf - bf) / delta) % 6f)
            maxC == gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        return when {
            hue < 18f || hue >= 338f -> "red"
            hue < 42f -> "orange"
            hue < 68f -> "yellow"
            hue < 164f -> "green"
            hue < 200f -> "cyan"
            hue < 252f -> "blue"
            hue < 296f -> "purple"
            else -> "pink"
        }
    }

    fun normalizeTargetColor(raw: String): String {
        val c = raw.trim().lowercase()
        return when {
            c.contains("azure") || c.contains("navy") || c.contains("indigo") -> "blue"
            c.contains("teal") || c.contains("aqua") || c.contains("turquoise") -> "cyan"
            c.contains("emerald") || c.contains("lime") || c.contains("mint") -> "green"
            c.contains("violet") || c.contains("lavender") || c.contains("magenta") -> "purple"
            c.contains("amber") || c.contains("gold") -> "yellow"
            c.contains("rose") || c.contains("coral") -> "pink"
            c.contains("grey") || c.contains("silver") -> "gray"
            else -> c.ifBlank { "blue" }
        }
    }

    /**
     * Scans a pixel grid downsampled into coarse cells, groups matching neighboring cells
     * via BFS connected components, and returns pixel-accurate bounding boxes in screen coordinates.
     */
    fun scanPixelsForColor(
        pixels: IntArray,
        width: Int,
        height: Int,
        targetColorRaw: String,
        region: String = "all",
        maxMatches: Int = 18,
    ): List<ColorRegionMatch> {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return emptyList()
        val target = normalizeTargetColor(targetColorRaw)
        val bounds = parseRegion(region, width, height)

        val cols = 36
        val rows = 64
        val cellW = (width.toFloat() / cols).coerceAtLeast(1f)
        val cellH = (height.toFloat() / rows).coerceAtLeast(1f)

        val grid = BooleanArray(cols * rows)
        val cellCounts = IntArray(cols * rows)

        for (gy in 0 until rows) {
            val py0 = (gy * cellH).toInt()
            val py1 = ((gy + 1) * cellH).toInt().coerceAtMost(height)
            val cy = (py0 + py1) / 2
            if (cy < bounds.top || cy > bounds.bottom) continue

            for (gx in 0 until cols) {
                val px0 = (gx * cellW).toInt()
                val px1 = ((gx + 1) * cellW).toInt().coerceAtMost(width)
                val cx = (px0 + px1) / 2
                if (cx < bounds.left || cx > bounds.right) continue

                var matches = 0
                var sampled = 0
                val stepX = ((px1 - px0) / 3).coerceAtLeast(1)
                val stepY = ((py1 - py0) / 3).coerceAtLeast(1)
                var y = py0
                while (y < py1) {
                    var x = px0
                    val rowOff = y * width
                    while (x < px1) {
                        val argb = pixels[rowOff + x]
                        val r = (argb shr 16) and 0xFF
                        val g = (argb shr 8) and 0xFF
                        val b = argb and 0xFF
                        if (classifyRgb(r, g, b) == target) matches++
                        sampled++
                        x += stepX
                    }
                    y += stepY
                }
                if (sampled > 0 && matches.toFloat() / sampled >= 0.42f) {
                    val idx = gy * cols + gx
                    grid[idx] = true
                    cellCounts[idx] = matches
                }
            }
        }

        val visited = BooleanArray(cols * rows)
        val found = mutableListOf<ColorRegionMatch>()
        val queue = ArrayDeque<Int>()

        for (gy in 0 until rows) {
            for (gx in 0 until cols) {
                val start = gy * cols + gx
                if (!grid[start] || visited[start]) continue
                visited[start] = true
                queue.add(start)

                var minX = gx
                var maxX = gx
                var minY = gy
                var maxY = gy
                var score = 0
                var cells = 0

                while (queue.isNotEmpty()) {
                    val cur = queue.removeFirst()
                    val cx = cur % cols
                    val cy = cur / cols
                    minX = min(minX, cx)
                    maxX = max(maxX, cx)
                    minY = min(minY, cy)
                    maxY = max(maxY, cy)
                    score += cellCounts[cur]
                    cells++

                    for (dy in -1..1) {
                        for (dx in -1..1) {
                            if (dx == 0 && dy == 0) continue
                            val nx = cx + dx
                            val ny = cy + dy
                            if (nx !in 0 until cols || ny !in 0 until rows) continue
                            val nIdx = ny * cols + nx
                            if (grid[nIdx] && !visited[nIdx]) {
                                visited[nIdx] = true
                                queue.add(nIdx)
                            }
                        }
                    }
                }

                val leftPx = (minX * cellW).toInt()
                val topPx = (minY * cellH).toInt()
                val rightPx = ((maxX + 1) * cellW).toInt().coerceAtMost(width)
                val bottomPx = ((maxY + 1) * cellH).toInt().coerceAtMost(height)
                // Ignore giant background washes covering >70% of screen width & height
                val isBackground = (rightPx - leftPx) > width * 0.85 && (bottomPx - topPx) > height * 0.60
                if (cells >= 1 && !isBackground) {
                    found += ColorRegionMatch(
                        id = "",
                        colorName = target,
                        left = leftPx,
                        top = topPx,
                        right = rightPx,
                        bottom = bottomPx,
                        centerX = (leftPx + rightPx) / 2,
                        centerY = (topPx + bottomPx) / 2,
                        pixelScore = score,
                    )
                }
            }
        }

        return found
            .sortedWith(compareBy<ColorRegionMatch> { it.top }.thenBy { it.left })
            .take(maxMatches)
            .mapIndexed { idx, m -> m.copy(id = "@c${idx + 1}") }
    }

    fun scanBitmapForColor(
        bitmap: Bitmap,
        targetColorRaw: String,
        region: String = "all",
        maxMatches: Int = 18,
    ): List<ColorRegionMatch> {
        val w = bitmap.width
        val h = bitmap.height
        val targetW = w.coerceAtMost(360)
        val scale = targetW.toFloat() / w.coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        val scaled = if (targetW < w) Bitmap.createScaledBitmap(bitmap, targetW, targetH, true) else bitmap
        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        val rawMatches = scanPixelsForColor(pixels, scaled.width, scaled.height, targetColorRaw, region, maxMatches)
        if (scaled !== bitmap) scaled.recycle()
        if (targetW >= w) return rawMatches
        val inv = 1f / scale
        return rawMatches.map { m ->
            m.copy(
                left = (m.left * inv).toInt().coerceIn(0, w),
                top = (m.top * inv).toInt().coerceIn(0, h),
                right = (m.right * inv).toInt().coerceIn(0, w),
                bottom = (m.bottom * inv).toInt().coerceIn(0, h),
                centerX = (m.centerX * inv).toInt().coerceIn(0, w),
                centerY = (m.centerY * inv).toInt().coerceIn(0, h),
            )
        }
    }
}
