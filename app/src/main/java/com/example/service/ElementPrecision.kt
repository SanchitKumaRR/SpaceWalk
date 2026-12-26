package com.example.service

/**
 * Lightweight, pure JVM-testable representation of an Accessibility node candidate
 * used for high-precision ranking and safe tap-center calculation.
 */
data class ElementCandidate(
    val text: String,
    val contentDescription: String,
    val viewIdLeaf: String,
    val hint: String,
    val clickable: Boolean,
    val editable: Boolean,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val area: Long get() = width.toLong() * height.toLong()
}

data class SafeTapPoint(val x: Float, val y: Float)

/**
 * Pure JVM-testable precision scoring & coordinate clamping helpers for Omni's UI actions.
 */
object ElementPrecision {

    private val WORD_SPLIT = Regex("""[\s,.;:!?()\[\]{}/\\|_-]+""")

    /**
     * Scores how precisely [candidate] matches [rawQuery]. Returns 0 if no match.
     * Higher scores always win; ties prefer interactive nodes and smaller bounding boxes
     * so Omni taps the actual button instead of a giant parent container.
     */
    fun scoreMatch(rawQuery: String, candidate: ElementCandidate): Int {
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) return 0
        if (candidate.width <= 4 || candidate.height <= 4) return 0

        val text = candidate.text.trim().lowercase()
        val desc = candidate.contentDescription.trim().lowercase()
        val vid = candidate.viewIdLeaf.trim().lowercase()
        val hint = candidate.hint.trim().lowercase()

        val base = when {
            text == q -> 1000
            desc == q -> 960
            vid == q -> 920
            hint == q -> 860
            text.isNotEmpty() && containsWholeWord(text, q) -> 760
            desc.isNotEmpty() && containsWholeWord(desc, q) -> 740
            text.startsWith(q) -> 680
            desc.startsWith(q) -> 660
            vid.startsWith(q) -> 620
            text.contains(q) -> 520
            desc.contains(q) -> 500
            vid.contains(q) -> 460
            hint.contains(q) -> 420
            else -> return 0
        }

        // Strongly prefer directly interactive controls over passive labels
        val interactiveBonus = when {
            candidate.clickable && candidate.editable -> 55
            candidate.clickable -> 45
            candidate.editable -> 40
            else -> 0
        }

        // Prefer compact leaf buttons over giant screen-spanning wrappers (up to +30)
        val areaPenalty = when {
            candidate.area <= 18_000L -> 30
            candidate.area <= 65_000L -> 20
            candidate.area <= 160_000L -> 10
            candidate.area >= 900_000L -> -35
            else -> 0
        }

        return base + interactiveBonus + areaPenalty
    }

    private fun containsWholeWord(haystack: String, needle: String): Boolean {
        if (needle.contains(' ')) {
            val idx = haystack.indexOf(needle)
            if (idx < 0) return false
            val beforeOk = idx == 0 || !haystack[idx - 1].isLetterOrDigit()
            val afterIdx = idx + needle.length
            val afterOk = afterIdx >= haystack.length || !haystack[afterIdx].isLetterOrDigit()
            return beforeOk && afterOk
        }
        return haystack.split(WORD_SPLIT).any { it == needle }
    }

    /**
     * Clips [left, top, right, bottom] to screen bounds and returns the exact center point
     * inset safely from screen edges so gestures never collide with system edge-back zones.
     */
    fun clampSafeCenter(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        screenW: Int,
        screenH: Int,
        edgeMarginPx: Int = 6,
    ): SafeTapPoint? {
        if (screenW <= 0 || screenH <= 0) return null
        val clippedL = left.coerceIn(0, screenW)
        val clippedT = top.coerceIn(0, screenH)
        val clippedR = right.coerceIn(0, screenW)
        val clippedB = bottom.coerceIn(0, screenH)
        if (clippedR - clippedL < 4 || clippedB - clippedT < 4) return null

        val marginX = edgeMarginPx.coerceAtMost((screenW / 4).coerceAtLeast(1))
        val marginY = edgeMarginPx.coerceAtMost((screenH / 4).coerceAtLeast(1))
        val cx = ((clippedL + clippedR) * 0.5f).coerceIn(marginX.toFloat(), (screenW - marginX).toFloat())
        val cy = ((clippedT + clippedB) * 0.5f).coerceIn(marginY.toFloat(), (screenH - marginY).toFloat())
        return SafeTapPoint(cx, cy)
    }

    /**
     * Picks the highest-scoring candidate index, breaking exact score ties by smallest area.
     */
    fun pickBestIndex(query: String, candidates: List<ElementCandidate>): Int {
        var bestIdx = -1
        var bestScore = 0
        var bestArea = Long.MAX_VALUE
        candidates.forEachIndexed { idx, c ->
            val score = scoreMatch(query, c)
            if (score > bestScore || (score == bestScore && score > 0 && c.area < bestArea)) {
                bestScore = score
                bestArea = c.area
                bestIdx = idx
            }
        }
        return bestIdx
    }
}
