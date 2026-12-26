package com.example.automation

import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Runtime environment bridge passed into the safe declarative Custom Tool & Automation Script interpreter.
 * Keeps the DSL engine 100% pure Kotlin & JVM-testable with ZERO dynamic `.dex`/`.jar` code loading.
 */
interface ScriptHost {
    suspend fun readPixelArgb(x: Int, y: Int): Int?
    fun getScreenText(): String
    fun getActiveAppPackage(): String
    fun getBatteryPercent(): Int
    fun isCharging(): Boolean
    fun isVideoEndedHint(): Boolean
    suspend fun performAction(action: String, args: JSONObject): String
}

data class ScriptExecutionReport(
    val completed: Boolean,
    val matchedCondition: Boolean,
    val ticksExecuted: Int,
    val actionsRun: Int,
    val logs: List<String>,
    val variables: Map<String, String>,
)

/**
 * Safe, Google-Play-compliant declarative DSL interpreter for Custom Tools & Automation Scripts.
 *
 * Supports real examples requested by the user:
 * - "If pixel (37, 28) is green -> tap (540, 1200) and notify"
 * - "Auto-scroll to the next video after each YouTube video ends"
 *
 * Supported conditions:
 * - `pixel_color_is` (`x`, `y`, `color` name or `#RRGGBB`, optional `tolerance`)
 * - `pixel_rgb_range` (`x`, `y`, `rMin/rMax`, `gMin/gMax`, `bMin/bMax`)
 * - `screen_contains_text` (`text`, `ignoreCase`)
 * - `active_app_is` (`package`)
 * - `battery_below` (`percent`)
 * - `charging_is` (`value`)
 * - `video_progress_ended`
 * - `and`, `or`, `not`
 *
 * Supported statements:
 * - `if` (`condition`, `then`, optional `else`)
 * - `repeat` (`count` capped, `body`)
 * - `while` (`condition`, `maxIterations` capped, `body`)
 * - `delay` (`ms` capped at 10s per call)
 * - `set_var` / `increment_var`
 * - `stop`
 * - Any action: `tap_screen`, `tap_element`, `double_tap`, `swipe`, `scroll`, `type_text`,
 *   `press_enter`, `press_key`, `draw_shape`, `open_app`, `open_url`, `notify`, `speak`,
 *   `save_pocket`, `execute_toolkit_tool`.
 */
object CustomToolDslEngine {

    private const val MAX_REPEAT_COUNT = 250
    private const val MAX_ACTIONS_PER_RUN = 120

    data class ColorSpec(val r: Int, val g: Int, val b: Int)

    fun parseColorName(spec: String): ColorSpec? {
        val clean = spec.trim().lowercase()
        if (clean.startsWith("#") && (clean.length == 7 || clean.length == 9)) {
            return runCatching {
                val parsed = Color.parseColor(clean)
                ColorSpec(Color.red(parsed), Color.green(parsed), Color.blue(parsed))
            }.getOrNull()
        }
        return when (clean) {
            "red" -> ColorSpec(220, 45, 45)
            "green" -> ColorSpec(40, 200, 75)
            "blue" -> ColorSpec(45, 115, 235)
            "cyan", "aqua" -> ColorSpec(0, 212, 255)
            "yellow" -> ColorSpec(245, 215, 45)
            "orange" -> ColorSpec(255, 145, 30)
            "purple", "violet" -> ColorSpec(150, 75, 235)
            "pink", "magenta" -> ColorSpec(240, 75, 175)
            "white" -> ColorSpec(245, 245, 245)
            "black" -> ColorSpec(18, 18, 22)
            "gray", "grey" -> ColorSpec(128, 128, 128)
            else -> null
        }
    }

    /** Checks if an ARGB pixel matches a color name or hex string generously (handles UI gradients). */
    fun matchesColor(argb: Int, colorSpec: String, tolerance: Int = 72): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val lower = colorSpec.trim().lowercase()
        // Fast semantic dominance checks for natural names like "green", "red", "blue"
        when (lower) {
            "green" -> if (g >= 100 && g > r + 25 && g > b + 20) return true
            "red" -> if (r >= 115 && r > g + 35 && r > b + 35) return true
            "blue" -> if (b >= 110 && b > r + 30 && b > g + 15) return true
            "yellow" -> if (r >= 165 && g >= 155 && b < 110) return true
            "white" -> if (r >= 210 && g >= 210 && b >= 210) return true
            "black" -> if (r <= 40 && g <= 40 && b <= 40) return true
        }
        val target = parseColorName(colorSpec) ?: return false
        return abs(r - target.r) <= tolerance &&
            abs(g - target.g) <= tolerance &&
            abs(b - target.b) <= tolerance
    }

    suspend fun evaluateCondition(cond: JSONObject, host: ScriptHost): Boolean {
        val type = cond.optString("type", "").trim().lowercase()
        return when (type) {
            "pixel_color_is" -> {
                val x = cond.optInt("x", 0)
                val y = cond.optInt("y", 0)
                val color = cond.optString("color", "green")
                val tol = cond.optInt("tolerance", 72)
                val px = host.readPixelArgb(x, y) ?: return false
                matchesColor(px, color, tol)
            }
            "pixel_rgb_range" -> {
                val px = host.readPixelArgb(cond.optInt("x", 0), cond.optInt("y", 0)) ?: return false
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                r in cond.optInt("rMin", 0)..cond.optInt("rMax", 255) &&
                    g in cond.optInt("gMin", 0)..cond.optInt("gMax", 255) &&
                    b in cond.optInt("bMin", 0)..cond.optInt("bMax", 255)
            }
            "screen_contains_text" -> {
                val needle = cond.optString("text", "")
                val ignoreCase = cond.optBoolean("ignoreCase", true)
                if (needle.isEmpty()) false else host.getScreenText().contains(needle, ignoreCase = ignoreCase)
            }
            "active_app_is" -> {
                val target = cond.optString("package", "").ifBlank { cond.optString("app", "") }.lowercase()
                target.isNotEmpty() && host.getActiveAppPackage().lowercase().contains(target)
            }
            "battery_below" -> host.getBatteryPercent() in 0..cond.optInt("percent", 20)
            "charging_is" -> host.isCharging() == cond.optBoolean("value", true)
            "video_progress_ended" -> host.isVideoEndedHint()
            "and" -> {
                val arr = cond.optJSONArray("conditions") ?: return false
                (0 until arr.length()).all { i -> arr.optJSONObject(i)?.let { evaluateCondition(it, host) } ?: false }
            }
            "or" -> {
                val arr = cond.optJSONArray("conditions") ?: return false
                (0 until arr.length()).any { i -> arr.optJSONObject(i)?.let { evaluateCondition(it, host) } ?: false }
            }
            "not" -> {
                val inner = cond.optJSONObject("condition") ?: return false
                !evaluateCondition(inner, host)
            }
            "always", "true" -> true
            else -> false
        }
    }

    /** Executes one declarative script JSON object against [host]. */
    suspend fun executeScript(
        scriptJson: String,
        host: ScriptHost,
        initialVars: Map<String, String> = emptyMap(),
        shouldAbort: () -> Boolean = { false },
    ): ScriptExecutionReport {
        val root = runCatching { JSONObject(scriptJson) }.getOrElse {
            return ScriptExecutionReport(false, false, 0, 0, listOf("Invalid script JSON: ${it.message}"), initialVars)
        }
        val vars = initialVars.toMutableMap()
        val logs = mutableListOf<String>()
        var matchedAny = false
        var actionsRun = 0
        var ticks = 1
        var stopped = false

        suspend fun runSteps(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                if (stopped || shouldAbort() || actionsRun >= MAX_ACTIONS_PER_RUN) return
                val step = arr.optJSONObject(i) ?: continue
                val kind = step.optString("type", step.optString("action", "")).trim().lowercase()
                when (kind) {
                    "if" -> {
                        val condObj = step.optJSONObject("condition")
                        val hit = if (condObj != null) evaluateCondition(condObj, host) else false
                        if (hit) {
                            matchedAny = true
                            logs += "Condition matched"
                            runSteps(step.optJSONArray("then"))
                        } else {
                            logs += "Condition false"
                            runSteps(step.optJSONArray("else"))
                        }
                    }
                    "repeat" -> {
                        val count = step.optInt("count", 1).coerceIn(1, MAX_REPEAT_COUNT)
                        val body = step.optJSONArray("body")
                        for (r in 0 until count) {
                            if (stopped || shouldAbort() || actionsRun >= MAX_ACTIONS_PER_RUN) break
                            ticks++
                            runSteps(body)
                        }
                    }
                    "while" -> {
                        val condObj = step.optJSONObject("condition")
                        val maxIt = step.optInt("maxIterations", 10).coerceIn(1, MAX_REPEAT_COUNT)
                        val body = step.optJSONArray("body")
                        var itCount = 0
                        while (itCount < maxIt && !stopped && !shouldAbort() && actionsRun < MAX_ACTIONS_PER_RUN) {
                            if (condObj == null || !evaluateCondition(condObj, host)) break
                            matchedAny = true
                            itCount++
                            ticks++
                            runSteps(body)
                        }
                    }
                    "delay", "wait" -> {
                        val ms = step.optLong("ms", 300L).coerceIn(10L, 10_000L)
                        kotlinx.coroutines.delay(ms)
                        logs += "Waited ${ms}ms"
                    }
                    "set_var" -> {
                        val key = step.optString("name", "v")
                        vars[key] = step.optString("value", "")
                    }
                    "increment_var" -> {
                        val key = step.optString("name", "count")
                        val by = step.optInt("by", 1)
                        val cur = vars[key]?.toIntOrNull() ?: 0
                        vars[key] = (cur + by).toString()
                    }
                    "stop" -> {
                        stopped = true
                        logs += "Stopped by script"
                        return
                    }
                    else -> {
                        if (kind.isNotEmpty()) {
                            actionsRun++
                            val out = host.performAction(kind, step)
                            logs += "$kind -> ${out.take(90)}"
                        }
                    }
                }
            }
        }

        val steps = root.optJSONArray("steps")
        if (steps != null) {
            runSteps(steps)
        } else if (root.has("condition") && root.has("then")) {
            val single = JSONArray().put(JSONObject(root.toString()).put("type", "if"))
            runSteps(single)
        }
        return ScriptExecutionReport(
            completed = true,
            matchedCondition = matchedAny,
            ticksExecuted = ticks,
            actionsRun = actionsRun,
            logs = logs,
            variables = vars,
        )
    }

    /** Ready-to-use template: If pixel (37, 28) is green -> tap (540, 1200) and notify. */
    fun buildPixelColorTriggerTemplate(
        x: Int = 37,
        y: Int = 28,
        color: String = "green",
        tapX: Int = 540,
        tapY: Int = 1200,
    ): String = JSONObject()
        .put(
            "steps",
            JSONArray().put(
                JSONObject()
                    .put("type", "if")
                    .put(
                        "condition",
                        JSONObject()
                            .put("type", "pixel_color_is")
                            .put("x", x)
                            .put("y", y)
                            .put("color", color),
                    )
                    .put(
                        "then",
                        JSONArray()
                            .put(JSONObject().put("action", "tap_screen").put("x", tapX).put("y", tapY))
                            .put(JSONObject().put("action", "notify").put("text", "Pixel ($x,$y) turned $color!")),
                    ),
            ),
        ).toString(2)

    /** Ready-to-use template: Auto-scroll to next YouTube video / Short when current video ends. */
    fun buildYouTubeAutoScrollTemplate(): String = JSONObject()
        .put(
            "steps",
            JSONArray().put(
                JSONObject()
                    .put("type", "if")
                    .put(
                        "condition",
                        JSONObject()
                            .put("type", "and")
                            .put(
                                "conditions",
                                JSONArray()
                                    .put(JSONObject().put("type", "active_app_is").put("package", "youtube"))
                                    .put(JSONObject().put("type", "video_progress_ended")),
                            ),
                    )
                    .put(
                        "then",
                        JSONArray()
                            .put(JSONObject().put("action", "scroll").put("direction", "DOWN").put("amount", 0.78))
                            .put(JSONObject().put("type", "increment_var").put("name", "scrolled")),
                    ),
            ),
        ).toString(2)

    /** Ready-to-use template: Gaming HP low pixel alert (bottom-left HP bar watches red/low). */
    fun buildGameHpWatchTemplate(x: Int = 180, y: Int = 120): String = JSONObject()
        .put(
            "steps",
            JSONArray().put(
                JSONObject()
                    .put("type", "if")
                    .put(
                        "condition",
                        JSONObject().put("type", "pixel_color_is").put("x", x).put("y", y).put("color", "red"),
                    )
                    .put(
                        "then",
                        JSONArray()
                            .put(JSONObject().put("action", "notify").put("text", "Low HP detected! Healing / dodging."))
                            .put(JSONObject().put("action", "tap_screen").put("x", 860).put("y", 1620)),
                    ),
            ),
        ).toString(2)
}
