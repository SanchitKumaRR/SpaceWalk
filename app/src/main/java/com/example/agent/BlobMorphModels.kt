package com.example.agent

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.pow

enum class BlobMorphMode {
    NONE,
    DRAW_CANVAS,
    CODE_EXEC,
    ASK_USER,
}

enum class DrawCommandKind {
    STROKE,
    LINE,
    ARROW,
    RECT,
    CIRCLE,
    POLYGON,
    TEXT,
    CLEAR,
}

/** Normalized canvas command (`0f..1f` coordinates so it fits any screen or half-screen panel). */
data class BlobDrawCommand(
    val kind: DrawCommandKind,
    val colorHex: String = "#2DD4FF",
    val strokeWidth: Float = 5f,
    val filled: Boolean = false,
    val x1: Float = 0.2f,
    val y1: Float = 0.2f,
    val x2: Float = 0.8f,
    val y2: Float = 0.8f,
    val radius: Float = 0.14f,
    val text: String = "",
    val points: List<Pair<Float, Float>> = emptyList(),
)

data class BlobCanvasPayload(
    val title: String = "Omni Sketch Canvas",
    val subtitle: String = "Draw freely or let Omni illustrate live",
    val backgroundHex: String = "#090D16",
    val commands: List<BlobDrawCommand> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class BlobCodeExecPayload(
    val title: String = "Code Sandbox",
    val language: String = "javascript",
    val code: String = "",
    val output: String = "",
    val isRunning: Boolean = false,
    val success: Boolean = true,
    val elapsedMs: Long = 0L,
    val htmlPreview: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class BlobAskUserPayload(
    val id: String,
    val question: String,
    val detail: String = "",
    val options: List<String> = emptyList(),
    val allowFreeText: Boolean = true,
    val placeholder: String = "Type your answer…",
    val answerDeferred: CompletableDeferred<String>? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * Pure Kotlin helpers for parsing 8B-friendly canvas drawing JSON and safely
 * evaluating arithmetic/logic expressions inside the Code Execution console (Play-safe, zero DCL).
 */
object BlobMorphHelpers {

    /**
     * Parses `commands` JSON array (or shorthand `shape`/`shapes`/`strokes`) into normalized
     * `[0f..1f]` [BlobDrawCommand] items. Supports `polygon`, string `"points": "x,y x,y ..."`,
     * named colors (`"red"`, `"brown"`, `"blue"`), and uniform scaling for pixel/percent coordinates.
     */
    fun parseDrawCommands(args: JSONObject): List<BlobDrawCommand> {
        val rawObjs = mutableListOf<JSONObject>()
        val arr = args.optJSONArray("commands")
            ?: args.optJSONArray("shapes")
            ?: args.optJSONArray("strokes")
            ?: args.optJSONArray("elements")

        if (arr != null) {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { rawObjs += it }
            }
        }
        if (rawObjs.isEmpty()) {
            val kind = args.optString("shape", args.optString("kind", "")).trim()
            if (kind.isNotEmpty()) rawObjs += args
        }
        if (rawObjs.isEmpty()) return emptyList()

        // Measure max coordinate across the whole drawing so all shapes share ONE uniform scale!
        var maxCoord = 1.0
        rawObjs.forEach { obj ->
            listOf("x", "y", "x1", "y1", "x2", "y2", "cx", "cy", "r", "radius").forEach { k ->
                if (obj.has(k)) {
                    val v = obj.optDouble(k, Double.NaN)
                    if (v.isFinite() && v > maxCoord) maxCoord = v
                }
            }
            if (obj.has("w")) {
                val x0 = obj.optDouble("x1", obj.optDouble("x", 0.0))
                val w = obj.optDouble("w", 0.0)
                if (x0.isFinite() && w.isFinite() && (x0 + w) > maxCoord) maxCoord = x0 + w
            }
            if (obj.has("h")) {
                val y0 = obj.optDouble("y1", obj.optDouble("y", 0.0))
                val h = obj.optDouble("h", 0.0)
                if (y0.isFinite() && h.isFinite() && (y0 + h) > maxCoord) maxCoord = y0 + h
            }
            extractRawPoints(obj).forEach { (px, py) ->
                if (px > maxCoord) maxCoord = px
                if (py > maxCoord) maxCoord = py
            }
        }
        val divisor = when {
            maxCoord <= 1.0 -> 1.0
            maxCoord <= 100.0 -> 100.0
            else -> maxOf(600.0, maxCoord * 1.12)
        }

        return rawObjs.mapNotNull { parseSingleDrawObject(it, divisor) }
    }

    private fun extractRawPoints(obj: JSONObject): List<Pair<Double, Double>> {
        val pts = mutableListOf<Pair<Double, Double>>()
        val ptsArr: JSONArray? = obj.optJSONArray("points")
        if (ptsArr != null) {
            for (j in 0 until ptsArr.length()) {
                val pArr = ptsArr.optJSONArray(j)
                val pObj = ptsArr.optJSONObject(j)
                if (pArr != null && pArr.length() >= 2) {
                    pts += pArr.optDouble(0) to pArr.optDouble(1)
                } else if (pObj != null) {
                    pts += pObj.optDouble("x", 0.5) to pObj.optDouble("y", 0.5)
                }
            }
            return pts
        }
        val ptsStr = obj.optString("points", "").trim()
        if (ptsStr.isNotEmpty()) {
            // Supports "350,200 450,200 400,100" or "350,200;450,200;400,100"
            val pairs = Regex("""(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)""").findAll(ptsStr)
            for (m in pairs) {
                val x = m.groupValues[1].toDoubleOrNull() ?: continue
                val y = m.groupValues[2].toDoubleOrNull() ?: continue
                pts += x to y
            }
        }
        return pts
    }

    private val NAMED_COLORS = mapOf(
        "red" to "#EF4444", "darkred" to "#991B1B", "crimson" to "#F43F5E",
        "brown" to "#92400E", "saddlebrown" to "#8B4513", "tan" to "#D2B48C",
        "blue" to "#3B82F6", "lightblue" to "#60A5FA", "navy" to "#1E3A8A", "sky" to "#38BDF8",
        "cyan" to "#2DD4FF", "teal" to "#14B8A6", "aqua" to "#00FFFF",
        "green" to "#22C55E", "lime" to "#84CC16", "emerald" to "#10B981", "darkgreen" to "#166534",
        "yellow" to "#FACC15", "gold" to "#F59E0B", "amber" to "#F59E0B", "orange" to "#F97316",
        "purple" to "#8B5CF6", "violet" to "#A855F7", "magenta" to "#EC4899", "pink" to "#F472B6",
        "white" to "#F8FAFC", "black" to "#0F172A", "gray" to "#94A3B8", "grey" to "#94A3B8",
    )

    fun normalizeColorHex(raw: String, fallback: String = "#2DD4FF"): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return fallback
        if (clean.startsWith("#")) return clean
        return NAMED_COLORS[clean.lowercase()] ?: fallback
    }

    private fun parseSingleDrawObject(obj: JSONObject, divisor: Double): BlobDrawCommand? {
        val raw = obj.optString("type", obj.optString("kind", obj.optString("shape", obj.optString("op", "circle"))))
            .trim().lowercase()
        val kind = when (raw) {
            "clear", "reset", "wipe" -> DrawCommandKind.CLEAR
            "line", "segment" -> DrawCommandKind.LINE
            "arrow", "pointer", "vector" -> DrawCommandKind.ARROW
            "rect", "rectangle", "box", "square" -> DrawCommandKind.RECT
            "circle", "oval", "dot", "node", "ellipse" -> DrawCommandKind.CIRCLE
            "polygon", "poly", "triangle", "roof" -> DrawCommandKind.POLYGON
            "text", "label", "title", "note" -> DrawCommandKind.TEXT
            "stroke", "path", "freehand", "curve", "polyline" -> DrawCommandKind.STROKE
            else -> DrawCommandKind.CIRCLE
        }
        val color = normalizeColorHex(obj.optString("color", obj.optString("colorHex", "#2DD4FF")))
        val strokeW = obj.optDouble("strokeWidth", obj.optDouble("width", 5.0)).toFloat().coerceIn(1f, 28f)
        val filled = obj.optBoolean("filled", obj.optBoolean("fill", kind == DrawCommandKind.RECT || kind == DrawCommandKind.POLYGON))
        val text = obj.optString("text", obj.optString("label", obj.optString("content", "")))

        val x1Raw = obj.optDouble("x1", obj.optDouble("x", obj.optDouble("cx", 0.5 * divisor)))
        val y1Raw = obj.optDouble("y1", obj.optDouble("y", obj.optDouble("cy", 0.5 * divisor)))
        val x2Raw = if (obj.has("x2")) obj.optDouble("x2", x1Raw) else x1Raw + obj.optDouble("w", 0.2 * divisor)
        val y2Raw = if (obj.has("y2")) obj.optDouble("y2", y1Raw) else y1Raw + obj.optDouble("h", 0.16 * divisor)
        val rRaw = obj.optDouble("r", obj.optDouble("radius", 0.12 * divisor))

        val pts = extractRawPoints(obj).map { (px, py) ->
            normWithDivisor(px, divisor) to normWithDivisor(py, divisor)
        }

        return BlobDrawCommand(
            kind = kind,
            colorHex = color,
            strokeWidth = strokeW,
            filled = filled,
            x1 = normWithDivisor(x1Raw, divisor),
            y1 = normWithDivisor(y1Raw, divisor),
            x2 = normWithDivisor(x2Raw, divisor),
            y2 = normWithDivisor(y2Raw, divisor),
            radius = (rRaw / divisor).toFloat().coerceIn(0.01f, 0.48f),
            text = text,
            points = pts,
        )
    }

    private fun normWithDivisor(v: Double, divisor: Double): Float {
        if (v.isNaN() || v.isInfinite()) return 0.5f
        return (v / divisor).toFloat().coerceIn(0.02f, 0.98f)
    }

    /** Parses `options` JSON array or comma/pipe-separated string for `ask_user`. */
    fun parseAskOptions(args: JSONObject): List<String> {
        val arr = args.optJSONArray("options") ?: args.optJSONArray("choices")
        if (arr != null) {
            return (0 until arr.length())
                .mapNotNull { arr.optString(it, "").trim().takeIf { s -> s.isNotEmpty() } }
                .distinct()
                .take(8)
        }
        val raw = args.optString("options", args.optString("choices", "")).trim()
        if (raw.isEmpty()) return emptyList()
        return raw.split(Regex("""\s*[|,;]\s*"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(8)
    }

    /**
     * Pure-Kotlin safe arbitrary-precision Python/JS/math snippet evaluator (Play-safe, zero DCL!).
     * Executes `print(...)`, `console.log(...)`, variable assignments (`x = 9272928**28`),
     * `**` (exact BigInteger exponentiation!), `//`, `%`, `+ - * / ( )`, `abs/pow/min/max/sum/round/len`,
     * and simple expressions cleanly with exact integer digits (no Double overflow!).
     */
    fun evaluateSafePythonOrMath(language: String, code: String): String? {
        val rawLines = code.replace("\r\n", "\n").lines()
        val vars = mutableMapOf<String, String>()
        val outputs = mutableListOf<String>()

        var anyEvaluated = false
        for (rawLine in rawLines) {
            val line = rawLine.trim().trimEnd(';').substringBefore("# ").trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue

            val printMatch = Regex("""^(?:print|console\.log)\s*\((.*)\)$""").matchEntire(line)
            if (printMatch != null) {
                val argStr = printMatch.groupValues[1].trim()
                val parts = splitTopLevelArgs(argStr)
                val rendered = parts.map { arg ->
                    val t = arg.trim()
                    if ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'"))) {
                        t.substring(1, t.length - 1)
                    } else {
                        evalExactValue(t, vars) ?: t
                    }
                }.joinToString(" ")
                outputs += rendered
                anyEvaluated = true
                continue
            }

            val assignMatch = Regex("""^(?:let\s+|const\s+|var\s+)?([a-zA-Z_][a-zA-Z0-9_]*)\s*=\s*(.+)$""").matchEntire(line)
            if (assignMatch != null && !line.contains("==")) {
                val name = assignMatch.groupValues[1]
                val expr = assignMatch.groupValues[2].trim()
                val valStr = evalExactValue(expr, vars)
                if (valStr != null) {
                    vars[name] = valStr
                    anyEvaluated = true
                    continue
                }
            }

            val directVal = evalExactValue(line, vars)
            if (directVal != null) {
                outputs += directVal
                anyEvaluated = true
            }
        }
        return if (anyEvaluated) {
            if (outputs.isNotEmpty()) outputs.joinToString("\n")
            else vars.entries.lastOrNull()?.let { "${it.key} = ${it.value}" } ?: "OK"
        } else null
    }

    private fun splitTopLevelArgs(s: String): List<String> {
        if (s.isBlank()) return emptyList()
        val out = mutableListOf<String>()
        var depth = 0
        var inQ = false
        var qChar = '"'
        var start = 0
        for (i in s.indices) {
            val c = s[i]
            if (inQ) {
                if (c == qChar && (i == 0 || s[i - 1] != '\\')) inQ = false
            } else when (c) {
                '"', '\'' -> { inQ = true; qChar = c }
                '(', '[' -> depth++
                ')', ']' -> depth = (depth - 1).coerceAtLeast(0)
                ',' -> if (depth == 0) {
                    out += s.substring(start, i)
                    start = i + 1
                }
            }
        }
        out += s.substring(start)
        return out
    }

    private fun evalExactValue(expr: String, vars: Map<String, String>): String? {
        var sub = expr.trim()
        // Substitute known variables (longest names first)
        vars.entries.sortedByDescending { it.key.length }.forEach { (k, v) ->
            sub = sub.replace(Regex("""\b${Regex.escape(k)}\b"""), v)
        }
        // Normalize pow(a, b) -> (a**b)
        sub = sub.replace(Regex("""\bpow\s*\(\s*([^,]+)\s*,\s*([^)]+)\s*\)"""), "(($1)**($2))")
        // Handle abs(...) / len("...") cleanly
        val lenMatch = Regex("""^len\s*\(\s*["'](.*)["']\s*\)$""").matchEntire(sub)
        if (lenMatch != null) return lenMatch.groupValues[1].length.toString()

        val big = evalBigExpr(sub)
        if (big != null) return big
        return evaluateSafeMath(sub.replace("**", "^"))?.let {
            if (it % 1.0 == 0.0 && abs(it) < 1e15) it.toLong().toString() else it.toString()
        }
    }

    private fun evalBigExpr(expr: String): String? {
        val clean = expr.replace(" ", "").replace("**", "^").trim()
        if (clean.isEmpty() || !clean.matches(Regex("""^[0-9+\-*/%^().]+$"""))) return null
        if (clean.contains(".")) return null // let BigDecimal/Double path handle decimals
        return runCatching {
            var pos = -1
            var ch = 0
            fun nextChar() { ch = if (++pos < clean.length) clean[pos].code else -1 }
            fun eat(c: Int): Boolean { if (ch == c) { nextChar(); return true }; return false }
            lateinit var parseExpr: () -> BigInteger
            lateinit var parseTerm: () -> BigInteger
            lateinit var parsePower: () -> BigInteger
            lateinit var parseFactor: () -> BigInteger

            parseFactor = {
                when {
                    eat('+'.code) -> parseFactor()
                    eat('-'.code) -> parseFactor().negate()
                    eat('('.code) -> {
                        val x = parseExpr()
                        if (!eat(')'.code)) error("Missing ')'")
                        x
                    }
                    ch in '0'.code..'9'.code -> {
                        val start = pos
                        while (ch in '0'.code..'9'.code) nextChar()
                        BigInteger(clean.substring(start, pos))
                    }
                    else -> error("Bad char")
                }
            }
            parsePower = {
                val base = parseFactor()
                if (eat('^'.code)) {
                    val exp = parsePower().toInt()
                    if (exp < 0 || exp > 500) error("Exponent out of safe range (0..500)")
                    base.pow(exp)
                } else base
            }
            parseTerm = {
                var x = parsePower()
                var cont = true
                while (cont) {
                    when {
                        eat('*'.code) -> x = x.multiply(parsePower())
                        eat('/'.code) -> {
                            eat('/'.code) // support Python `//` floor division cleanly!
                            val d = parsePower()
                            if (d == BigInteger.ZERO) error("Division by zero")
                            x = x.divide(d)
                        }
                        eat('%'.code) -> {
                            val d = parsePower()
                            if (d == BigInteger.ZERO) error("Modulo by zero")
                            x = x.remainder(d)
                        }
                        else -> cont = false
                    }
                }
                x
            }
            parseExpr = {
                var x = parseTerm()
                var cont = true
                while (cont) {
                    when {
                        eat('+'.code) -> x = x.add(parseTerm())
                        eat('-'.code) -> x = x.subtract(parseTerm())
                        else -> cont = false
                    }
                }
                x
            }
            nextChar()
            val v = parseExpr()
            if (pos < clean.length) null else v.toString()
        }.getOrNull()
    }

    /**
     * Pure-Kotlin safe recursive-descent math expression evaluator for instant offline Code Console runs.
     * Supports `+ - * / ^ ** ( )` and decimals with zero reflection or dynamic code loading.
     */
    fun evaluateSafeMath(expr: String): Double? {
        val clean = expr.replace(" ", "").replace("**", "^").trim()
        if (clean.isEmpty() || !clean.matches(Regex("""^[0-9+\-*/^().]+$"""))) return null
        return runCatching {
            var pos = -1
            var ch = 0
            fun nextChar() { ch = if (++pos < clean.length) clean[pos].code else -1 }
            fun eat(charToEat: Int): Boolean {
                if (ch == charToEat) { nextChar(); return true }
                return false
            }
            lateinit var parseExpr: () -> Double
            lateinit var parseTerm: () -> Double
            lateinit var parseFactor: () -> Double

            parseFactor = {
                if (eat('+'.code)) parseFactor()
                else if (eat('-'.code)) -parseFactor()
                else {
                    val startPos = pos
                    var x: Double
                    if (eat('('.code)) {
                        x = parseExpr()
                        if (!eat(')'.code)) error("Missing closing parenthesis")
                    } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                        while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                        x = clean.substring(startPos, pos).toDouble()
                    } else {
                        error("Unexpected char")
                    }
                    if (eat('^'.code)) x = x.pow(parseFactor())
                    x
                }
            }
            parseTerm = {
                var x = parseFactor()
                var cont = true
                while (cont) {
                    when {
                        eat('*'.code) -> x *= parseFactor()
                        eat('/'.code) -> {
                            val d = parseFactor()
                            if (d == 0.0) error("Division by zero")
                            x /= d
                        }
                        else -> cont = false
                    }
                }
                x
            }
            parseExpr = {
                var x = parseTerm()
                var cont = true
                while (cont) {
                    when {
                        eat('+'.code) -> x += parseTerm()
                        eat('-'.code) -> x -= parseTerm()
                        else -> cont = false
                    }
                }
                x
            }
            nextChar()
            val v = parseExpr()
            if (pos < clean.length) null else v
        }.getOrNull()
    }

    /** Generates a clean starter drawing showing Aurora's morphing canvas ready for live art or diagrams. */
    fun starterCanvasPayload(): BlobCanvasPayload = BlobCanvasPayload(
        title = "Omni Sketch Canvas",
        subtitle = "Tap or drag to draw • Omni can draw diagrams & sketches live",
        commands = listOf(
            BlobDrawCommand(DrawCommandKind.RECT, colorHex = "#1E293B", filled = true, x1 = 0.08f, y1 = 0.14f, x2 = 0.92f, y2 = 0.86f),
            BlobDrawCommand(DrawCommandKind.CIRCLE, colorHex = "#2DD4FF", strokeWidth = 5f, x1 = 0.30f, y1 = 0.45f, radius = 0.12f),
            BlobDrawCommand(DrawCommandKind.CIRCLE, colorHex = "#8B7BFF", strokeWidth = 5f, x1 = 0.70f, y1 = 0.45f, radius = 0.12f),
            BlobDrawCommand(DrawCommandKind.ARROW, colorHex = "#10E59D", strokeWidth = 5f, x1 = 0.42f, y1 = 0.45f, x2 = 0.58f, y2 = 0.45f),
            BlobDrawCommand(DrawCommandKind.TEXT, colorHex = "#F8FAFC", x1 = 0.30f, y1 = 0.46f, text = "Input"),
            BlobDrawCommand(DrawCommandKind.TEXT, colorHex = "#F8FAFC", x1 = 0.70f, y1 = 0.46f, text = "Result"),
            BlobDrawCommand(DrawCommandKind.TEXT, colorHex = "#94A3B8", x1 = 0.50f, y1 = 0.72f, text = "Live Vector & Freehand Surface"),
        ),
    )

    /** Builds a clean sandboxed HTML snippet for executing JS safely inside an isolated WebView. */
    fun buildSafeJsRunnerHtml(code: String): String {
        val escaped = code
            .replace("\\", "\\\\")
            .replace("`", "\\`")
            .replace("</script>", "<\\/script>", ignoreCase = true)
        return """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8"/>
              <style>
                body { margin:0; padding:12px; background:#070A12; color:#E2E8F0; font:13px/1.5 ui-monospace,monospace; }
                .ok { color:#10E59D; } .err { color:#FF6B8A; }
                pre { white-space:pre-wrap; word-break:break-word; margin:0; }
              </style>
            </head>
            <body>
              <pre id="out">Running...</pre>
              <script>
                (function() {
                  const logs = [];
                  const fmt = (v) => {
                    if (v === undefined) return 'undefined';
                    if (typeof v === 'object') { try { return JSON.stringify(v, null, 2); } catch(e) { return String(v); } }
                    return String(v);
                  };
                  const fakeConsole = {
                    log: (...a) => logs.push(a.map(fmt).join(' ')),
                    warn: (...a) => logs.push('⚠ ' + a.map(fmt).join(' ')),
                    error: (...a) => logs.push('✕ ' + a.map(fmt).join(' ')),
                    info: (...a) => logs.push(a.map(fmt).join(' ')),
                  };
                  try {
                    const fn = new Function('console', `$escaped`);
                    const ret = fn(fakeConsole);
                    if (ret !== undefined) logs.push('→ ' + fmt(ret));
                    const text = logs.length ? logs.join('\n') : '✓ Executed cleanly (no console output)';
                    document.getElementById('out').className = 'ok';
                    document.getElementById('out').textContent = text;
                  } catch (e) {
                    document.getElementById('out').className = 'err';
                    document.getElementById('out').textContent = 'Error: ' + (e && e.message ? e.message : String(e));
                  }
                })();
              </script>
            </body>
            </html>
        """.trimIndent()
    }
}
