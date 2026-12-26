package com.example.navigation

import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import com.example.service.AgentAccessibilityService
import com.example.service.ElementPrecision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class SmartNavOp {
    OPEN_APP,
    OPEN_URL,
    WAIT,
    WAIT_FOR,
    SCROLL,
    SCROLL_UNTIL,
    TAP_ELEMENT,
    TAP_UID,
    TAP_TEXTBOX,
    TAP_COORDS,
    DOUBLE_TAP,
    LONG_PRESS,
    TYPE_TEXT,
    SMART_SEARCH,
    DISMISS_POPUP,
    CLEAR_TEXT,
    PRESS_ENTER,
    PRESS_KEY,
    SWIPE,
    VERIFY_TEXT,
}

data class SmartNavStep(
    val op: SmartNavOp,
    val target: String = "",
    val text: String = "",
    val direction: String = "DOWN",
    val amount: Float = 0.65f,
    val submit: Boolean = false,
    val clearFirst: Boolean = false,
    val maxScrolls: Int = 6,
    val timeoutMs: Long = 3500L,
    val x: Float = 0f,
    val y: Float = 0f,
    val x2: Float = 0f,
    val y2: Float = 0f,
    val durationMs: Long = 320L,
    val optional: Boolean = false,
    val bidirectional: Boolean = true,
)

data class SmartNavPlan(
    val goal: String,
    val steps: List<SmartNavStep>,
    val returnFullState: Boolean = true,
)

data class SmartNavStepOutcome(
    val index: Int,
    val op: SmartNavOp,
    val success: Boolean,
    val detail: String,
    val elapsedMs: Long,
)

/**
 * Ultra-Optimized Single-Tool Navigation Engine (`smart_navigate`).
 *
 * Lets the model accomplish an **entire multi-step phone task in ONE tool call**:
 * 1. Explicit `steps: [...]` pipeline (up to 30 ordered actions)
 * 2. Shorthand args (`app`, `url`, `search`, `scrollUntil`, `target`, `textBox`, `typeText`, `submit`, `verifyText`)
 * 3. **Natural-Language Goal Auto-Compiler** (`parseNaturalGoal`) when only `goal` is provided!
 *    e.g. `"open YouTube, search lo-fi beats, and send"` -> OPEN_APP + SMART_SEARCH + VERIFY
 * 4. **Bidirectional Safe Scroll Search** strictly inside `[0.24h..0.78h]` with end-of-list detection
 * 5. **Smart Search** (finds search bar OR search icon -> taps -> focuses -> types -> submits in 1 step!)
 * 6. **Popup Buster** (`dismiss_popup`) clears "Allow", "Not now", "Skip", "Got it", "Maybe later", "Close"
 * 7. **Retry-with-Backoff** + adaptive UI settling + compact state digest with `#uXXXXXXXX` UIDs & `@tN` text boxes.
 */
object SmartNavigator {

    const val MAX_PIPELINE_STEPS = 30

    private val popupDismissLabels = listOf(
        "not now", "maybe later", "skip", "got it", "no thanks",
        "dismiss", "close", "later", "cancel", "allow while using",
        "allow", "accept", "continue", "ok",
    )

    private val openAppRegex = Regex("""\b(?:open|launch|go to|start)\s+([A-Za-z0-9][A-Za-z0-9 .+-]{1,28}?)(?=\s*(?:,|and then|then|\band\b|to\s+search|to\s+type|$))""", RegexOption.IGNORE_CASE)
    private val searchRegex = Regex("""\b(?:search(?:\s+for)?|look\s+up|find)\s+["']?([^,"']{1,48}?)["']?(?=\s*(?:,|and then|then|\band\s+(?:tap|click|open|press|hit|send)|$))""", RegexOption.IGNORE_CASE)
    private val typeRegex = Regex("""\b(?:type|enter|write|input)\s+["']([^"']{1,120})["']|\b(?:type|enter|write|input)\s+([^,]{1,64}?)(?=\s*(?:,|and then|then|\band\s+(?:send|submit|press|hit|tap)|$))""", RegexOption.IGNORE_CASE)
    private val scrollToRegex = Regex("""\bscroll\s+(?:down\s+|up\s+)?(?:to|until|for)\s+["']?([^,"']{1,40}?)["']?(?=\s*(?:,|and then|then|\band\b|$))""", RegexOption.IGNORE_CASE)
    private val tapRegex = Regex("""\b(?:tap|click|press|hit|select)\s+(?:on\s+)?(?:the\s+)?["']?([^,"']{1,40}?)["']?(?=\s*(?:,|and then|then|\band\b|$))""", RegexOption.IGNORE_CASE)

    /** Pure JVM-testable compiler turning `steps`, shorthand args, or plain-English `goal` into a [SmartNavPlan]. */
    fun compilePlan(args: JSONObject): SmartNavPlan {
        val goal = args.optString("goal", "").trim().ifBlank { "Smart Navigate Task" }
        val returnState = args.optBoolean("returnState", true)
        val stepsArr: JSONArray? = args.optJSONArray("steps")
        val stepsStr = args.optString("steps", "").trim()
        if (stepsArr == null && stepsStr.isNotEmpty() && !stepsStr.startsWith("[")) {
            val fromStr = parseNaturalGoal(stepsStr)
            if (fromStr.isNotEmpty()) {
                return SmartNavPlan(goal = goal, steps = fromStr, returnFullState = returnState)
            }
        }
        if (stepsArr != null && stepsArr.length() > 0) {
            val compiled = mutableListOf<SmartNavStep>()
            val cap = stepsArr.length().coerceAtMost(MAX_PIPELINE_STEPS)
            for (i in 0 until cap) {
                val obj = stepsArr.optJSONObject(i) ?: continue
                parseStep(obj)?.let { compiled += it }
            }
            if (compiled.isNotEmpty()) {
                return SmartNavPlan(goal = goal, steps = compiled, returnFullState = returnState)
            }
        }

        // Shorthand single-tool auto-compiler (zero steps array required!)
        val auto = mutableListOf<SmartNavStep>()
        val app = args.optString("app", "").ifBlank { args.optString("appName", "").ifBlank { args.optString("packageName", "") } }.trim()
        val url = args.optString("url", "").trim()
        val dismissPopups = args.optBoolean("dismissPopups", false)
        val waitFor = args.optString("waitFor", "").trim()
        val searchQuery = args.optString("search", "").ifBlank { args.optString("searchQuery", "") }.trim()
        val scrollUntil = args.optString("scrollUntil", "").trim()
        val scrollDir = args.optString("scrollDirection", args.optString("direction", "DOWN")).uppercase()
        val maxScrolls = args.optInt("maxScrolls", 6).coerceIn(1, 16)
        val bidirectional = args.optBoolean("bidirectional", true)
        val tapTarget = args.optString("target", "").ifBlank { args.optString("findAndTap", "").ifBlank { args.optString("tap", "") } }.trim()
        val tapUid = args.optString("uid", "").trim()
        val textBoxTarget = args.optString("textBox", "").ifBlank { args.optString("tapTextBox", "") }.trim()
        val typeText = args.optString("typeText", "").ifBlank { args.optString("text", "") }
        val clearFirst = args.optBoolean("clearFirst", false)
        val submit = args.optBoolean("submit", false)
        val verifyText = args.optString("verifyText", "").trim()
        val pressKey = args.optString("key", "").trim()

        if (app.isNotEmpty()) auto += SmartNavStep(op = SmartNavOp.OPEN_APP, target = app)
        if (url.isNotEmpty()) auto += SmartNavStep(op = SmartNavOp.OPEN_URL, target = url)
        if (dismissPopups) auto += SmartNavStep(op = SmartNavOp.DISMISS_POPUP, optional = true)
        if (waitFor.isNotEmpty()) auto += SmartNavStep(op = SmartNavOp.WAIT_FOR, target = waitFor, timeoutMs = args.optLong("timeoutMs", 4000L))
        if (searchQuery.isNotEmpty()) auto += SmartNavStep(op = SmartNavOp.SMART_SEARCH, text = searchQuery, submit = true, clearFirst = true)
        if (scrollUntil.isNotEmpty()) {
            auto += SmartNavStep(
                op = SmartNavOp.SCROLL_UNTIL,
                target = scrollUntil,
                direction = scrollDir,
                maxScrolls = maxScrolls,
                bidirectional = bidirectional,
            )
        }
        if (tapUid.isNotEmpty()) auto += SmartNavStep(op = SmartNavOp.TAP_UID, target = tapUid)
        if (textBoxTarget.isNotEmpty() && typeText.isEmpty()) auto += SmartNavStep(op = SmartNavOp.TAP_TEXTBOX, target = textBoxTarget)
        if (tapTarget.isNotEmpty() && typeText.isEmpty()) auto += SmartNavStep(op = SmartNavOp.TAP_ELEMENT, target = tapTarget)
        if (typeText.isNotEmpty()) {
            auto += SmartNavStep(
                op = SmartNavOp.TYPE_TEXT,
                target = textBoxTarget.ifBlank { tapTarget },
                text = typeText,
                clearFirst = clearFirst,
                submit = submit,
            )
        } else if (submit && searchQuery.isEmpty()) {
            auto += SmartNavStep(op = SmartNavOp.PRESS_ENTER)
        }
        if (pressKey.isNotEmpty()) auto += SmartNavStep(op = SmartNavOp.PRESS_KEY, target = pressKey.uppercase())
        if (verifyText.isNotEmpty()) auto += SmartNavStep(op = SmartNavOp.VERIFY_TEXT, target = verifyText, timeoutMs = args.optLong("timeoutMs", 2500L))

        // Natural-language fallback when ONLY a plain-English `goal` is provided
        if (auto.isEmpty() && goal != "Smart Navigate Task") {
            auto += parseNaturalGoal(goal)
        }

        return SmartNavPlan(goal = goal, steps = auto, returnFullState = returnState)
    }

    /**
     * Pure Kotlin natural-language goal parser converting phrases like:
     * `"open Settings, scroll to Battery, and tap Battery Saver"` or
     * `"open YouTube, search Aurora music, and press enter"` into an ordered [SmartNavStep] list.
     */
    fun parseNaturalGoal(goal: String): List<SmartNavStep> {
        val clean = goal.trim()
        if (clean.isEmpty()) return emptyList()
        val steps = mutableListOf<SmartNavStep>()
        val clauses = clean
            .split(Regex("""\s*(?:,|;|->|→|\bthen\b|\band\s+then\b|\band\b)\s*""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        for (clause in clauses) {
            val low = clause.lowercase()
            when {
                low == "back" || low == "go back" -> steps += SmartNavStep(SmartNavOp.PRESS_KEY, target = "BACK")
                low == "home" || low == "go home" -> steps += SmartNavStep(SmartNavOp.PRESS_KEY, target = "HOME")
                low == "recents" -> steps += SmartNavStep(SmartNavOp.PRESS_KEY, target = "RECENTS")
                low in setOf("send", "submit", "enter", "press enter", "hit enter") -> steps += SmartNavStep(SmartNavOp.PRESS_ENTER)
                low.contains("dismiss popup") || low.contains("close popup") -> steps += SmartNavStep(SmartNavOp.DISMISS_POPUP, optional = true)
                low.startsWith("http://") || low.startsWith("https://") -> steps += SmartNavStep(SmartNavOp.OPEN_URL, target = clause)
                low == "scroll down" || low == "swipe up" -> steps += SmartNavStep(SmartNavOp.SCROLL, direction = "DOWN")
                low == "scroll up" || low == "swipe down" -> steps += SmartNavStep(SmartNavOp.SCROLL, direction = "UP")
                low == "swipe left" || low == "scroll right" -> steps += SmartNavStep(SmartNavOp.SCROLL, direction = "RIGHT")
                low == "swipe right" || low == "scroll left" -> steps += SmartNavStep(SmartNavOp.SCROLL, direction = "LEFT")
                else -> {
                    val urlHit = Regex("""https?://\S+""").find(clause)?.value
                    val openHit = openAppRegex.find(clause)?.groupValues?.getOrNull(1)?.trim()
                    val searchHit = searchRegex.find(clause)?.groupValues?.getOrNull(1)?.trim()
                    val scrollHit = scrollToRegex.find(clause)?.groupValues?.getOrNull(1)?.trim()
                    val typeMatch = typeRegex.find(clause)
                    val typeHit = (typeMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                        ?: typeMatch?.groupValues?.getOrNull(2))?.trim()
                    val tapHit = tapRegex.find(clause)?.groupValues?.getOrNull(1)?.trim()

                    when {
                        urlHit != null -> steps += SmartNavStep(SmartNavOp.OPEN_URL, target = urlHit)
                        scrollHit != null -> steps += SmartNavStep(SmartNavOp.SCROLL_UNTIL, target = scrollHit, direction = if (low.contains("scroll up")) "UP" else "DOWN", bidirectional = true)
                        searchHit != null -> steps += SmartNavStep(SmartNavOp.SMART_SEARCH, text = searchHit, submit = true, clearFirst = true)
                        openHit != null && !openHit.equals("the", true) -> steps += SmartNavStep(SmartNavOp.OPEN_APP, target = openHit)
                        typeHit != null -> steps += SmartNavStep(SmartNavOp.TYPE_TEXT, text = typeHit, submit = low.contains("send") || low.contains("submit"))
                        tapHit != null -> {
                            when {
                                tapHit.startsWith("#u", ignoreCase = true) -> steps += SmartNavStep(SmartNavOp.TAP_UID, target = tapHit)
                                tapHit.startsWith("@t", ignoreCase = true) -> steps += SmartNavStep(SmartNavOp.TAP_TEXTBOX, target = tapHit)
                                else -> steps += SmartNavStep(SmartNavOp.TAP_ELEMENT, target = tapHit)
                            }
                        }
                    }
                }
            }
        }
        return steps.take(MAX_PIPELINE_STEPS)
    }

    private fun parseStep(obj: JSONObject): SmartNavStep? {
        val rawOp = obj.optString(
            "op",
            obj.optString("action", obj.optString("tool", obj.optString("cmd", obj.optString("step", "")))),
        ).trim().lowercase()
        val op = when (rawOp) {
            "open_app", "open", "launch", "start" -> SmartNavOp.OPEN_APP
            "open_url", "url", "browse", "goto", "link" -> SmartNavOp.OPEN_URL
            "wait", "sleep", "pause" -> SmartNavOp.WAIT
            "wait_for", "wait_element", "expect" -> SmartNavOp.WAIT_FOR
            "scroll", "scroll_down", "scroll_up" -> SmartNavOp.SCROLL
            "scroll_until", "find_scroll", "scroll_to" -> SmartNavOp.SCROLL_UNTIL
            "tap", "click", "tap_element", "find_and_tap", "press_button" -> SmartNavOp.TAP_ELEMENT
            "tap_uid", "click_uid", "click_by_uid" -> SmartNavOp.TAP_UID
            "tap_textbox", "focus_textbox", "textbox", "focus" -> SmartNavOp.TAP_TEXTBOX
            "tap_xy", "tap_coords", "tap_screen" -> SmartNavOp.TAP_COORDS
            "double_tap" -> SmartNavOp.DOUBLE_TAP
            "long_press", "hold" -> SmartNavOp.LONG_PRESS
            "type", "type_text", "input", "write", "enter_text" -> SmartNavOp.TYPE_TEXT
            "smart_search", "search", "find" -> SmartNavOp.SMART_SEARCH
            "dismiss_popup", "close_popup", "dismiss", "skip_popup" -> SmartNavOp.DISMISS_POPUP
            "clear", "clear_text" -> SmartNavOp.CLEAR_TEXT
            "enter", "submit", "press_enter", "send" -> SmartNavOp.PRESS_ENTER
            "key", "press_key", "back", "home", "recents" -> SmartNavOp.PRESS_KEY
            "swipe", "swipe_screen" -> SmartNavOp.SWIPE
            "verify", "verify_text", "assert", "check" -> SmartNavOp.VERIFY_TEXT
            else -> return null
        }
        val keyFallback = if (rawOp in setOf("back", "home", "recents")) rawOp.uppercase() else ""
        val dirFallback = when (rawOp) {
            "scroll_up" -> "UP"
            else -> "DOWN"
        }
        val fuzzyTarget = obj.optString(
            "target",
            obj.optString(
                "query",
                obj.optString(
                    "uid",
                    obj.optString(
                        "label",
                        obj.optString(
                            "element",
                            obj.optString(
                                "btn",
                                obj.optString(
                                    "button",
                                    obj.optString("name", obj.optString("app", obj.optString("url", obj.optString("key", keyFallback)))),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        ).trim()
        val fuzzyText = obj.optString(
            "text",
            obj.optString(
                "value",
                obj.optString("message", obj.optString("msg", obj.optString("input", obj.optString("query", "")))),
            ),
        )
        return SmartNavStep(
            op = op,
            target = fuzzyTarget,
            text = fuzzyText,
            direction = obj.optString("direction", dirFallback).uppercase(),
            amount = obj.optDouble("amount", 0.65).toFloat().coerceIn(0.2f, 0.85f),
            submit = obj.optBoolean("submit", op == SmartNavOp.SMART_SEARCH),
            clearFirst = obj.optBoolean("clearFirst", op == SmartNavOp.SMART_SEARCH),
            maxScrolls = obj.optInt("maxScrolls", 6).coerceIn(1, 16),
            timeoutMs = obj.optLong("timeoutMs", 3500L).coerceIn(200L, 15_000L),
            x = obj.optDouble("x", obj.optDouble("x1", 0.0)).toFloat(),
            y = obj.optDouble("y", obj.optDouble("y1", 0.0)).toFloat(),
            x2 = obj.optDouble("x2", 0.0).toFloat(),
            y2 = obj.optDouble("y2", 0.0).toFloat(),
            durationMs = obj.optLong("durationMs", 320L).coerceIn(60L, 3000L),
            optional = obj.optBoolean("optional", op == SmartNavOp.DISMISS_POPUP),
            bidirectional = obj.optBoolean("bidirectional", true),
        )
    }

    /** Executes an entire [SmartNavPlan] in one tool call with retry, adaptive settling & compact state return. */
    suspend fun execute(
        context: Context,
        acc: AgentAccessibilityService?,
        args: JSONObject,
    ): String = execute(context, acc, compilePlan(args))

    /** Executes an already-compiled [SmartNavPlan] directly. */
    suspend fun execute(
        context: Context,
        acc: AgentAccessibilityService?,
        plan: SmartNavPlan,
    ): String {
        if (plan.steps.isEmpty()) {
            val fresh = acc?.getScreenStateSummary(maxNodes = 70, region = "all")
                ?: "Accessibility service not enabled."
            return "No navigation steps parsed. Current screen:\n$fresh"
        }

        val startTotal = System.currentTimeMillis()
        val outcomes = mutableListOf<SmartNavStepOutcome>()
        var aborted = false

        for ((idx, step) in plan.steps.withIndex()) {
            val t0 = System.currentTimeMillis()
            var res = executeSingleStep(context, acc, step)
            // Automatic 1-time smart retry for transient animations / late-rendering Compose nodes
            if (!res.first && step.op in setOf(SmartNavOp.TAP_ELEMENT, SmartNavOp.TAP_TEXTBOX, SmartNavOp.TYPE_TEXT, SmartNavOp.SMART_SEARCH)) {
                delay(240L)
                res = executeSingleStep(context, acc, step)
            }
            val elapsed = System.currentTimeMillis() - t0
            outcomes += SmartNavStepOutcome(idx + 1, step.op, res.first, res.second, elapsed)
            if (!res.first && !step.optional) {
                aborted = true
                break
            }
        }

        val totalMs = System.currentTimeMillis() - startTotal
        val okCount = outcomes.count { it.success }
        return buildString {
            appendLine(
                "SMART NAVIGATE [${if (aborted) "PARTIAL" else "COMPLETE"}] • $okCount/${plan.steps.size} step(s) in ${totalMs}ms — ${plan.goal}",
            )
            outcomes.forEach { o ->
                val badge = if (o.success) "OK" else "FAIL"
                appendLine("  ${o.index}. [$badge] ${o.op.name} (${o.elapsedMs}ms): ${o.detail}")
            }
            if (plan.returnFullState && acc != null) {
                appendLine()
                appendLine("Post-Task Screen State:")
                append(acc.getScreenStateSummary(maxNodes = 55, region = "all"))
            }
        }.trim()
    }

    private suspend fun executeSingleStep(
        context: Context,
        acc: AgentAccessibilityService?,
        step: SmartNavStep,
    ): Pair<Boolean, String> = when (step.op) {
        SmartNavOp.OPEN_APP -> {
            val ok = acc?.openApp(step.target) ?: openAppFallback(context, step.target)
            if (!ok) false to "Could not launch '${step.target}'."
            else {
                awaitUiSettle(acc, initialWaitMs = 520L, maxWaitMs = 1500L)
                true to "Opened '${step.target}'."
            }
        }
        SmartNavOp.OPEN_URL -> {
            val raw = step.target
            val clean = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
            val ok = runCatching {
                val i = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
                true
            }.getOrDefault(false)
            if (!ok) false to "Failed opening URL '$clean'."
            else {
                awaitUiSettle(acc, initialWaitMs = 600L, maxWaitMs = 1600L)
                true to "Opened URL '$clean'."
            }
        }
        SmartNavOp.WAIT -> {
            val ms = step.durationMs.coerceIn(100L, 10_000L)
            delay(ms)
            true to "Waited ${ms}ms."
        }
        SmartNavOp.WAIT_FOR -> {
            if (acc == null) return false to "Accessibility unavailable."
            val deadline = System.currentTimeMillis() + step.timeoutMs
            while (System.currentTimeMillis() < deadline) {
                if (acc.findNodes(step.target, 2).isNotEmpty()) {
                    return true to "Found '${step.target}'."
                }
                delay(160L)
            }
            false to "Timed out waiting for '${step.target}'."
        }
        SmartNavOp.SCROLL -> {
            if (acc == null) return false to "Accessibility unavailable."
            val beforeHash = acc.getScreenStateSummary(maxNodes = 20).hashCode()
            val ok = acc.scrollDirectionAwait(step.direction, step.amount)
            if (ok) awaitUiChange(acc, beforeHash, maxWaitMs = 520L)
            ok to if (ok) "Scrolled ${step.direction}." else "Scroll failed (gesture cancelled)."
        }
        SmartNavOp.SCROLL_UNTIL -> {
            if (acc == null) return false to "Accessibility unavailable."
            val primaryDir = step.direction.uppercase()
            val firstPass = scrollSearchPass(acc, step.target, primaryDir, step.amount, step.maxScrolls)
            if (firstPass.first || !step.bidirectional || primaryDir !in setOf("DOWN", "UP")) {
                firstPass
            } else {
                val reverseDir = if (primaryDir == "DOWN") "UP" else "DOWN"
                val revPass = scrollSearchPass(acc, step.target, reverseDir, step.amount, (step.maxScrolls / 2).coerceAtLeast(2))
                if (revPass.first) true to "${revPass.second} (reverse sweep)" else firstPass
            }
        }
        SmartNavOp.SMART_SEARCH -> {
            if (acc == null) return false to "Accessibility unavailable."
            // 1. Try typing directly into a visible search text box first
            val directSearch = withContext(Dispatchers.Main) {
                acc.typeText(step.text, clearFirst = step.clearFirst, targetQuery = "search", submit = step.submit)
            }
            if (directSearch.first) {
                if (step.submit) delay(520L)
                return true to "Smart-searched '${step.text}' directly."
            }
            // 2. Otherwise tap the Search icon/button, wait for input field to open, then type + submit!
            val tappedIcon = withContext(Dispatchers.Main) { acc.tapElement("search", 0) }
            if (!tappedIcon.first) return false to "Could not find search bar or icon for '${step.text}'."
            delay(360L)
            val typed = withContext(Dispatchers.Main) {
                acc.typeText(step.text, clearFirst = step.clearFirst, targetQuery = "", submit = step.submit)
            }
            if (typed.first && step.submit) delay(520L)
            typed.first to if (typed.first) "Opened search & submitted '${step.text}'." else "Opened search bar, but typing failed: ${typed.second}"
        }
        SmartNavOp.DISMISS_POPUP -> {
            if (acc == null) return false to "Accessibility unavailable."
            for (label in popupDismissLabels) {
                if (acc.findNodes(label, 1).isNotEmpty()) {
                    val res = withContext(Dispatchers.Main) { acc.tapElement(label, 0) }
                    if (res.first) {
                        delay(260L)
                        return true to "Dismissed popup via '$label'."
                    }
                }
            }
            true to "No blocking popup detected."
        }
        SmartNavOp.TAP_UID -> {
            if (acc == null) return false to "Accessibility unavailable."
            val beforeHash = acc.getScreenStateSummary(maxNodes = 20).hashCode()
            val res = withContext(Dispatchers.Main) { acc.clickByUid(step.target, "tap") }
            if (res.first) awaitUiChange(acc, beforeHash, maxWaitMs = 550L)
            res
        }
        SmartNavOp.TAP_TEXTBOX -> {
            if (acc == null) return false to "Accessibility unavailable."
            val res = withContext(Dispatchers.Main) { acc.tapTextBox(step.target) }
            if (res.first) delay(150L)
            res
        }
        SmartNavOp.TAP_ELEMENT -> {
            if (acc == null) return false to "Accessibility unavailable."
            val t = step.target.trim()
            val beforeHash = acc.getScreenStateSummary(maxNodes = 20).hashCode()
            val res = withContext(Dispatchers.Main) {
                when {
                    t.startsWith("#u", ignoreCase = true) -> acc.clickByUid(t, "tap")
                    t.startsWith("@t", ignoreCase = true) -> acc.tapTextBox(t)
                    else -> acc.tapElement(t, 0)
                }
            }
            if (res.first) awaitUiChange(acc, beforeHash, maxWaitMs = 580L)
            res
        }
        SmartNavOp.TAP_COORDS -> {
            if (acc == null) return false to "Accessibility unavailable."
            val beforeHash = acc.getScreenStateSummary(maxNodes = 20).hashCode()
            val ok = withContext(Dispatchers.Main) { acc.tapScreen(step.x, step.y, holdMs = 60L) }
            if (ok) awaitUiChange(acc, beforeHash, maxWaitMs = 500L)
            ok to if (ok) "Tapped (${step.x.toInt()},${step.y.toInt()})." else "Tap failed."
        }
        SmartNavOp.DOUBLE_TAP -> {
            if (acc == null) return false to "Accessibility unavailable."
            val ok = withContext(Dispatchers.Main) {
                if (step.target.isNotBlank()) {
                    val node = acc.findNodes(step.target, 1).firstOrNull()
                    if (node != null) {
                        val b = Rect().also { node.getBoundsInScreen(it) }
                        acc.doubleTapScreen(b.centerX().toFloat(), b.centerY().toFloat())
                    } else false
                } else {
                    acc.doubleTapScreen(step.x, step.y)
                }
            }
            delay(200L)
            ok to if (ok) "Double-tapped." else "Double-tap failed."
        }
        SmartNavOp.LONG_PRESS -> {
            if (acc == null) return false to "Accessibility unavailable."
            val ok = withContext(Dispatchers.Main) {
                if (step.target.isNotBlank()) {
                    val node = acc.findNodes(step.target, 1).firstOrNull()
                    if (node != null) {
                        val b = Rect().also { node.getBoundsInScreen(it) }
                        acc.longPressScreen(b.centerX().toFloat(), b.centerY().toFloat(), step.durationMs.coerceAtLeast(500L))
                    } else false
                } else {
                    acc.longPressScreen(step.x, step.y, step.durationMs.coerceAtLeast(500L))
                }
            }
            delay(220L)
            ok to if (ok) "Long-pressed." else "Long-press failed."
        }
        SmartNavOp.TYPE_TEXT -> {
            if (acc == null) return false to "Accessibility unavailable."
            val beforeHash = if (step.submit) acc.getScreenStateSummary(maxNodes = 20).hashCode() else 0
            val res = withContext(Dispatchers.Main) {
                acc.typeText(step.text, clearFirst = step.clearFirst, targetQuery = step.target, submit = step.submit)
            }
            if (res.first && step.submit) {
                awaitUiChange(acc, beforeHash, maxWaitMs = 950L)
            } else {
                delay(140L)
            }
            res
        }
        SmartNavOp.CLEAR_TEXT -> {
            if (acc == null) return false to "Accessibility unavailable."
            val ok = withContext(Dispatchers.Main) { acc.clearText(step.target) }
            ok to if (ok) "Cleared field." else "No editable field found."
        }
        SmartNavOp.PRESS_ENTER -> {
            if (acc == null) return false to "Accessibility unavailable."
            val beforeHash = acc.getScreenStateSummary(maxNodes = 20).hashCode()
            val res = withContext(Dispatchers.Main) { acc.pressEnter() }
            if (res.first) awaitUiChange(acc, beforeHash, maxWaitMs = 750L)
            res
        }
        SmartNavOp.PRESS_KEY -> {
            if (acc == null) return false to "Accessibility unavailable."
            val beforeHash = acc.getScreenStateSummary(maxNodes = 20).hashCode()
            val key = step.target.ifBlank { "BACK" }.uppercase()
            val ok = withContext(Dispatchers.Main) { acc.pressKey(key) }
            if (ok) awaitUiChange(acc, beforeHash, maxWaitMs = 580L)
            ok to if (ok) "Pressed $key." else "Key '$key' failed."
        }
        SmartNavOp.SWIPE -> {
            if (acc == null) return false to "Accessibility unavailable."
            val beforeHash = acc.getScreenStateSummary(maxNodes = 20).hashCode()
            val hasCoords = step.x != 0f || step.y != 0f || step.x2 != 0f || step.y2 != 0f
            val ok = if (hasCoords) {
                acc.swipeScreenAwait(step.x, step.y, step.x2, step.y2, step.durationMs)
            } else {
                val mapped = when (step.direction.uppercase()) {
                    "UP" -> "DOWN"
                    "DOWN" -> "UP"
                    "LEFT" -> "RIGHT"
                    "RIGHT" -> "LEFT"
                    else -> "DOWN"
                }
                acc.scrollDirectionAwait(mapped, step.amount)
            }
            if (ok) awaitUiChange(acc, beforeHash, maxWaitMs = 520L)
            ok to if (ok) "Swiped." else "Swipe failed (gesture cancelled)."
        }
        SmartNavOp.VERIFY_TEXT -> {
            if (acc == null) return false to "Accessibility unavailable."
            val deadline = System.currentTimeMillis() + step.timeoutMs
            val qLow = step.target.lowercase()
            while (System.currentTimeMillis() < deadline) {
                val snap = acc.getScreenStateSummary(maxNodes = 70)
                if (snap.lowercase().contains(qLow)) {
                    return true to "Verified '${step.target}' is visible."
                }
                delay(160L)
            }
            false to "Could not verify '${step.target}' on screen."
        }
    }

    private suspend fun scrollSearchPass(
        acc: AgentAccessibilityService,
        target: String,
        direction: String,
        amount: Float,
        maxScrolls: Int,
    ): Pair<Boolean, String> {
        var stagnant = 0
        for (attempt in 0..maxScrolls) {
            if (acc.findNodes(target, limit = 3).isNotEmpty()) {
                return true to "Located '$target' after $attempt $direction scroll(s)."
            }
            if (attempt == maxScrolls) break
            val beforeHash = acc.getScreenStateSummary(maxNodes = 24).hashCode()
            withContext(Dispatchers.Main) { acc.scrollDirection(direction, amount) }
            val changed = awaitUiChange(acc, beforeHash, maxWaitMs = 600L)
            if (!changed) {
                stagnant++
                if (stagnant >= 2) {
                    return false to "Reached $direction boundary without finding '$target'."
                }
            } else {
                stagnant = 0
            }
        }
        return false to "Did not find '$target' in $maxScrolls $direction scroll(s)."
    }

    private suspend fun awaitUiSettle(acc: AgentAccessibilityService?, initialWaitMs: Long, maxWaitMs: Long) {
        delay(initialWaitMs)
        if (acc == null) return
        val deadline = System.currentTimeMillis() + (maxWaitMs - initialWaitMs).coerceAtLeast(200L)
        var lastHash = acc.getScreenStateSummary(maxNodes = 16).hashCode()
        while (System.currentTimeMillis() < deadline) {
            delay(160L)
            val curHash = acc.getScreenStateSummary(maxNodes = 16).hashCode()
            if (curHash == lastHash) return
            lastHash = curHash
        }
    }

    private suspend fun awaitUiChange(acc: AgentAccessibilityService, beforeHash: Int, maxWaitMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + maxWaitMs
        while (System.currentTimeMillis() < deadline) {
            delay(110L)
            val curHash = acc.getScreenStateSummary(maxNodes = 20).hashCode()
            if (curHash != beforeHash) return true
        }
        return false
    }

    private fun openAppFallback(context: Context, packageOrName: String): Boolean = runCatching {
        val pm = context.packageManager
        val q = packageOrName.trim().lowercase()
        val direct = pm.getLaunchIntentForPackage(packageOrName.trim())
        val intent = direct ?: run {
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(main, 0)
            val match = apps.firstOrNull { it.loadLabel(pm).toString().equals(packageOrName, true) }
                ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
                ?: apps.firstOrNull { it.activityInfo.packageName.lowercase().contains(q) }
            match?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
        } ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun clampSafeTapPreview(left: Int, top: Int, right: Int, bottom: Int, screenW: Int, screenH: Int): Pair<Int, Int>? {
        val pt = ElementPrecision.clampSafeCenter(left, top, right, bottom, screenW, screenH) ?: return null
        return pt.x.toInt() to pt.y.toInt()
    }
}
