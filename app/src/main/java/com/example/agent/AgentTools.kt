package com.example.agent

import com.example.navigation.MegaNavToolRegistry
import org.json.JSONArray
import org.json.JSONObject

data class ParsedToolCall(
    val tool: String,
    val args: JSONObject,
)

/**
 * Resilient v2.0.0 tool catalog, lean meta-tool system prompt, and balanced-brace JSON parser.
 *
 * Fixes the v1.0.0 nested JSON bug where non-greedy regex stopped at the first `}`,
 * dropping calls like:
 *   {"tool": "list_installed_apps", "arguments": {"filter": "calculator"}}
 *
 * Supports:
 * - Balanced-brace extraction inside or outside ```tool / ```json fences
 * - Nested `arguments`, `args`, `params`, or `parameters` object flattening (also JSON-stringified!)
 * - OpenAI `name` fallback for tool name
 * - `<think>...</think>` stripping before parsing
 * - Trailing comma repair
 * - Multi-call JSON arrays via `parseAllToolCalls(text)`
 */
object AgentTools {
    // Screen inspection & perception
    const val TOOL_GET_SCREEN = "get_screen_state"
    const val TOOL_INSPECT_PART = "inspect_screen_part"
    const val TOOL_FIND_ELEMENT = "find_element"
    const val TOOL_FIND_BY_COLOR = "find_by_color"
    const val TOOL_READ_PIXEL = "read_pixel_color"
    const val TOOL_WAIT_FOR_ELEMENT = "wait_for_element"
    const val TOOL_WAIT = "wait"
    const val TOOL_CAPTURE_REGION = "capture_screen_region"

    // Precision clicking, multi-touch & vector drawing
    const val TOOL_TAP = "tap_screen"
    const val TOOL_TAP_ELEMENT = "tap_element"
    const val TOOL_DOUBLE_TAP = "double_tap"
    const val TOOL_TRIPLE_TAP = "triple_tap"
    const val TOOL_LONG_PRESS = "long_press"
    const val TOOL_SWIPE = "swipe_screen"
    const val TOOL_SCROLL = "scroll"
    const val TOOL_DRAG_AND_DROP = "drag_and_drop"
    const val TOOL_PINCH_ZOOM = "pinch_zoom"
    const val TOOL_ROTATE_GESTURE = "rotate_gesture"
    const val TOOL_MULTI_TOUCH = "multi_touch_gesture"
    const val TOOL_DRAW_VECTOR = "draw_vector"
    const val TOOL_BATCH_ACTIONS = "batch_actions"

    // Text, Enter/submit, clipboard & system keys
    const val TOOL_SMART_NAVIGATE = "smart_navigate"
    const val TOOL_SCREEN_MAP = "screen_map"
    const val TOOL_WHATSAPP_ACTION = "whatsapp_action"
    const val TOOL_LIST_NAV_TOOLKITS = "list_nav_toolkits"
    const val TOOL_RUN_NAV_TOOLKIT = "run_nav_toolkit"
    const val TOOL_DRAW_CANVAS = "draw_canvas"
    const val TOOL_ASK_USER = "ask_user"
    const val TOOL_LIST_TEXT_BOXES = "list_text_boxes"
    const val TOOL_TAP_TEXT_BOX = "tap_text_box"
    const val TOOL_GET_ELEMENTS_BY_KIND = "get_elements_by_kind"
    const val TOOL_CLICK_BY_UID = "click_by_uid"
    const val TOOL_SEARCH_NAV_TOOLS = "search_nav_tools"
    const val TOOL_EXEC_NAV_TOOL = "exec_nav_tool"
    const val TOOL_TYPE = "type_text"
    const val TOOL_CLEAR_TEXT = "clear_text"
    const val TOOL_PRESS_ENTER = "press_enter"
    const val TOOL_SET_CLIPBOARD = "set_clipboard"
    const val TOOL_GET_CLIPBOARD = "get_clipboard"
    const val TOOL_KEY = "press_key"

    // Apps, web, volume, memory, shell, schedule & pocket
    const val TOOL_OPEN_APP = "open_app"
    const val TOOL_LIST_APPS = "list_installed_apps"
    const val TOOL_OPEN_URL = "open_url"
    const val TOOL_SET_VOLUME = "set_volume"
    const val TOOL_SAVE_MEMORY = "save_memory"
    const val TOOL_SAVE_POCKET = "save_pocket"
    const val TOOL_SHELL = "run_shell"
    const val TOOL_FETCH_URL = "fetch_url_content"
    const val TOOL_SCHEDULE = "schedule_checkin"

    // 282-Toolkit (141,000+ variants) discovery & execution meta-tools
    const val TOOL_LIST_TOOLKITS = "list_toolkits"
    const val TOOL_SEARCH_TOOLS = "search_tools"
    const val TOOL_DESCRIBE_TOOL = "describe_tool"
    const val TOOL_EXEC_TOOLKIT = "execute_toolkit_tool"

    // Safe declarative Custom Tool & Automation Script Builder meta-tools
    const val TOOL_CREATE_CUSTOM_TOOLKIT = "create_custom_toolkit"
    const val TOOL_CREATE_CUSTOM_TOOL = "create_custom_tool"
    const val TOOL_RUN_CUSTOM_TOOL = "run_custom_tool"
    const val TOOL_TOGGLE_SCRIPT_LOOP = "toggle_script_loop"
    const val TOOL_STOP_SCRIPT_LOOP = "stop_script_loop"
    const val TOOL_LIST_CUSTOM_TOOLS = "list_custom_tools"
    const val TOOL_DELETE_CUSTOM_TOOL = "delete_custom_tool"

    // v2.1.0 Workspace File Making, Safe Code Execution, Full Game Maker & Alerts
    const val TOOL_CREATE_FILE = "create_file"
    const val TOOL_READ_FILE = "read_file"
    const val TOOL_APPEND_FILE = "append_file"
    const val TOOL_LIST_FILES = "list_files"
    const val TOOL_DELETE_FILE = "delete_file"
    const val TOOL_RUN_CODE = "run_code"
    const val TOOL_CREATE_GAME = "create_game"
    const val TOOL_NOTIFY_USER = "notify_user"
    const val TOOL_RESET_CONTEXT = "reset_context_ledger"

    // v2.1.0 Chess Engine & Board Vision Assist
    const val TOOL_CHESS_BEST_MOVE = "chess_best_move"
    const val TOOL_CHESS_TAP_MOVE = "chess_tap_move"
    const val TOOL_CHESS_ANALYZE_SCREEN = "chess_analyze_screen"

    // v2.1.0 Multi-Model Orchestration & GPT Skydive
    const val TOOL_ORCHESTRATE_PROMPT = "orchestrate_prompt"
    const val TOOL_SKYDIVE_ANALYZE = "skydive_analyze"

    private val thinkBlockRegex = Regex("""<think>[\s\S]*?</think>""", RegexOption.IGNORE_CASE)
    // Accepts ```tool, ```tool_name, ```tooldraw_canvas, ```json, or bare ``` fences
    private val fencedBlockRegex = Regex("""```([a-zA-Z0-9_.-]*)[ \t]*([\s\S]*?)```""", RegexOption.IGNORE_CASE)
    private val trailingCommaRegex = Regex(""",\s*([}\]])""")
    private val namedCallPrefixRegex = Regex("""^([a-zA-Z][a-zA-Z0-9_.-]{1,80})\s*([\[{][\s\S]*)$""")
    private val inlineNamedCallRegex = Regex("""\b([a-zA-Z][a-zA-Z0-9_.-]{1,80})\s*\{""")

    private val NESTED_ARG_KEYS = listOf("arguments", "args", "params", "parameters")

    /** Keep safety gate on risky shell execution; normal UI navigation flows autonomously. */
    fun isSensitiveTool(tool: String): Boolean = tool == TOOL_SHELL

    fun isDeviceControlTool(tool: String): Boolean = tool in setOf(
        TOOL_SMART_NAVIGATE, TOOL_TAP, TOOL_TAP_ELEMENT, TOOL_DOUBLE_TAP, TOOL_TRIPLE_TAP, TOOL_LONG_PRESS,
        TOOL_SWIPE, TOOL_SCROLL, TOOL_DRAG_AND_DROP, TOOL_PINCH_ZOOM, TOOL_ROTATE_GESTURE,
        TOOL_MULTI_TOUCH, TOOL_DRAW_VECTOR, TOOL_TAP_TEXT_BOX, TOOL_CLICK_BY_UID, TOOL_EXEC_NAV_TOOL, TOOL_TYPE, TOOL_CLEAR_TEXT, TOOL_PRESS_ENTER,
        TOOL_KEY, TOOL_OPEN_APP, TOOL_OPEN_URL, TOOL_FIND_BY_COLOR, TOOL_READ_PIXEL,
        TOOL_INSPECT_PART, TOOL_BATCH_ACTIONS, TOOL_CHESS_TAP_MOVE,
    )

    fun buildSystemPrompt(
        activePackage: String,
        activeUrl: String?,
        deviceControlAvailable: Boolean,
        memories: List<String> = emptyList(),
        quizMode: Boolean = false,
        personalityMode: String = "Balanced",
        humorLevel: Int = 35,
        concisenessLevel: Int = 55,
        dailyContextSection: String = "",
        grokBotEnabled: Boolean = false,
        skydiveEnabled: Boolean = false,
        orchestrationSummary: String = "",
    ): String = buildString {
        appendLine("You are Omni inside **Aurora — SpaceWalk v0.5.3** (by Sanchit Kumar — github.com/SanchitKumaRR/SpaceWalk).")
        appendLine("Personality: $personalityMode | Humor: $humorLevel/100 | Conciseness: $concisenessLevel/100.")
        if (activePackage.isNotBlank()) appendLine("Foreground app: $activePackage")
        if (!activeUrl.isNullOrBlank()) appendLine("Browser URL: $activeUrl")
        appendLine("Accessibility control: $deviceControlAvailable")
        if (orchestrationSummary.isNotBlank()) {
            appendLine("Orchestration: $orchestrationSummary")
        }
        if (memories.isNotEmpty()) {
            appendLine("Long-term Memories:")
            memories.take(12).forEach { appendLine("- $it") }
        }
        if (dailyContextSection.isNotBlank()) {
            appendLine()
            appendLine(dailyContextSection)
            appendLine()
        }
        if (quizMode) {
            appendLine("QUIZ MODE: Read question + options, reason silently, tap exact @eN, submit, track score.")
        }
        if (grokBotEnabled) {
            appendLine("GROK BOT MODE: Be razor-sharp, candid, witty, anti-fluff. Fact-check bold claims, highlight contradictions, deliver rapid briefs with clear verdicts.")
        }
        if (skydiveEnabled) {
            appendLine("GPT SKYDIVE MODE: Perform a 4-layer deep screen/topic dive before acting -> (1) Overview, (2) Key Elements & Intent, (3) Risks/Gotchas, (4) Exact Step-by-Step Action Plan.")
        }
        appendLine()
        appendLine("RULES:")
        appendLine("1. Emit a ```tool JSON block when invoking a tool. Never print raw tool JSON as a final answer.")
        appendLine("2. FASTEST SINGLE-TOOL NAVIGATION: Prefer `smart_navigate` to finish an ENTIRE multi-step task in ONE call! Pass `goal` in plain English OR shorthand `{app, search, scrollUntil, textBox, typeText, submit, verifyText}` OR an explicit `steps:[{op, target, text, ...}]` array.")
        appendLine("3. For fast, accurate input: call `list_text_boxes {}` to get ALL editable fields as `@t1`, `@t2`, ... then use `tap_text_box {target:\"@t1\"}` or `type_text {targetQuery:\"@t1\", text:\"...\", submit:true}`!")
        appendLine("4. Use the DAILY CONTEXT LEDGER above so you remember everything that already happened today without forgetting.")
        appendLine("5. You have **282 toolkits (141,000+ searchable executable tools including Gaming, Paint/Canva, YouTube, Math, Units, DevOps, Safety, Automation)**. Keep context lean: call `search_tools` -> `describe_tool` -> `execute_toolkit_tool`!")
        appendLine("6. You can invent **custom tools & automation scripts** via `create_custom_toolkit`, `create_custom_tool`, `run_custom_tool`, `toggle_script_loop`, and `stop_script_loop`.")
        appendLine("7. You can **make files**, **run safe code**, and **build full playable HTML5 `<canvas>` games** inside the sandboxed workspace (`create_file`, `read_file`, `append_file`, `list_files`, `delete_file`, `run_code`, `create_game`). When a big build/game finishes, call `notify_user` so the user gets alerted with their custom sound!")
        appendLine("8. For **Chess**, ALWAYS use `chess_best_move {fen, depth}` (real Alpha-Beta engine) instead of guessing illegal moves, and `chess_tap_move` to tap calibrated board squares.")
        appendLine("9. Scroll gestures are automatically clamped to the safe inner screen band so you won't accidentally pull down the notification shade.")
        appendLine("10. When done, reply clearly in plain Markdown matching the user's language (no tool block).")
        appendLine()
        appendLine("Core Tools:")
        appendLine("- smart_navigate {goal?, app?, url?, search?, dismissPopups?, scrollUntil?, textBox?, target?, typeText?, submit?, verifyText?, steps?:[{op,target,text,direction,submit,optional}]}  <-- ONE-TOOL COMPLETE TASK NAVIGATOR!")
        appendLine("- get_screen_state {}, inspect_screen_part {region}, find_element {query}, find_by_color {color,region}, read_pixel_color {x,y}")
        appendLine("- wait_for_element {query,timeoutMs}, wait {durationMs}, capture_screen_region {}")
        appendLine("- tap_element {query}, tap_screen {x,y,holdMs}, double_tap {query|x,y}, triple_tap {x,y}, long_press {query|x,y,durationMs}")
        appendLine("- scroll {direction,amount}, swipe_screen {x1,y1,x2,y2,durationMs}, drag_and_drop {x1,y1,x2,y2,holdMs,durationMs}")
        appendLine("- pinch_zoom {scale,cx,cy}, rotate_gesture {angleDeg,cx,cy}, multi_touch_gesture {strokes:[...]}, draw_vector {shape,x,y,size,color}")
        appendLine("- list_text_boxes {}, tap_text_box {target}, type_text {text,targetQuery,clearFirst,submit}, clear_text {targetQuery}, press_enter {}")
        appendLine("UID Navigation & Clicking Hub (1,320 searchable navigation tools — every element has a #uXXXXXXXX UID!):")
        appendLine("- get_elements_by_kind {kind:images|textboxes|texts|buttons|links|switches|checkboxes|scrollables|all, zone?}")
        appendLine("- click_by_uid {uid, action?:tap|double_tap|long_press|focus}")
        appendLine("- search_nav_tools {query, category?, limit?}, exec_nav_tool {id, uid?, query?}")
        appendLine("- press_key {key}, set_clipboard {text}, get_clipboard {}, open_app {appName|packageName}, list_installed_apps {filter}")
        appendLine("- open_url {url}, fetch_url_content {url}, set_volume {stream,levelPercent}, save_memory {content,category}, save_pocket {title,content}")
        appendLine("- schedule_checkin {prompt,delayMinutes}, run_shell {command} (approval)")
        appendLine("Workspace Files, Code Execution & Game Maker:")
        appendLine("- create_file {path,content}, read_file {path}, append_file {path,content}, list_files {subDir?}, delete_file {path}")
        appendLine("- run_code {language,code,title?,openPlayer?}, create_game {title,genre?,html?,path?}, notify_user {title,message}, reset_context_ledger {}")
        appendLine("Chess Engine & Board Control:")
        appendLine("- chess_best_move {fen,depth?}, chess_tap_move {move,boardLeft,boardTop,boardRight,boardBottom,whiteAtBottom?}, chess_analyze_screen {}")
        appendLine("Multi-Model Orchestration & Skydive:")
        appendLine("- orchestrate_prompt {role,prompt}, skydive_analyze {}")
        appendLine("Toolkit Hub (282 toolkits • 141,000+ variants):")
        appendLine("- list_toolkits {family?}, search_tools {query,family?,limit?}, describe_tool {id}, execute_toolkit_tool {id,params?}")
        appendLine("- find_by_color {color,region} -> returns color handles as @cN (e.g. @c1), tap_element accepts @eN or @cN")
        appendLine("- screen_map {} -> concise numbered map of visible controls for fast 8B precision")
        appendLine("- whatsapp_action {action,contact?,phone?,message?} -> dedicated WhatsApp toolkit")
        appendLine("- list_nav_toolkits {category?}, run_nav_toolkit {toolkitId,recipeId,text?} -> 125+ navigation toolkits")
        appendLine("- draw_canvas {title?,commands:[{type,x,y,x2?,y2?,r?,text?,color?}]} -> morph blob into half-screen drawing canvas")
        appendLine("- ask_user {question,options?:[...]} -> morph blob into interactive question card and await reply")
        appendLine("Custom Tool & Script Builder:")
        appendLine("- create_custom_toolkit {name,description,icon?}, create_custom_tool {toolkitId|toolkitName,name,description,scriptJson,loopEnabled?,appPackage?,maxTicks?}")
        appendLine("- run_custom_tool {toolId|name}, toggle_script_loop {toolId|name,enabled}, stop_script_loop {toolId?}, list_custom_tools {}, delete_custom_tool {toolId}")
        appendLine()
        appendLine(MegaNavToolRegistry.buildSystemPrompt1000Catalog())
    }

    /** Strips `<think>...</think>` blocks so hidden reasoning never pollutes tool parsing. */
    fun stripThinkingBlocks(raw: String): String =
        raw.replace(thinkBlockRegex, "").trim()

    /** Repairs simple LLM JSON glitches: smart quotes, unquoted object keys, single-quoted strings, and trailing commas. */
    fun repairJson(raw: String): String {
        val normalizedQuotes = raw.trim()
            .replace("\u201C", "\"")
            .replace("\u201D", "\"")
            .replace("\u2018", "'")
            .replace("\u2019", "'")
        return quoteBareKeysAndSingleStrings(normalizedQuotes)
            .replace(trailingCommaRegex, "$1")
    }

    /**
     * State-machine sanitizer turning relaxed JS-object literals like
     * `{ title: "House", commands: [{type: 'rect', x: 10}] }`
     * into strict JSON without touching anything inside quoted strings.
     */
    private fun quoteBareKeysAndSingleStrings(input: String): String {
        val out = StringBuilder(input.length + 32)
        var i = 0
        val n = input.length
        while (i < n) {
            val c = input[i]
            when {
                c == '"' -> {
                    // Copy double-quoted string verbatim
                    out.append(c)
                    i++
                    while (i < n) {
                        val ch = input[i]
                        out.append(ch)
                        if (ch == '\\' && i + 1 < n) {
                            out.append(input[i + 1])
                            i += 2
                            continue
                        }
                        i++
                        if (ch == '"') break
                    }
                }
                c == '\'' -> {
                    // Convert single-quoted string literal to double-quoted JSON string
                    out.append('"')
                    i++
                    while (i < n) {
                        val ch = input[i]
                        if (ch == '\\' && i + 1 < n) {
                            val next = input[i + 1]
                            if (next == '\'') out.append('\'') else { out.append('\\'); out.append(next) }
                            i += 2
                            continue
                        }
                        if (ch == '\'') { i++; break }
                        if (ch == '"') out.append("\\\"") else out.append(ch)
                        i++
                    }
                    out.append('"')
                }
                isIdentStart(c) -> {
                    // Check if this bare identifier is an object key (followed by optional whitespace + ':')
                    // and preceded by '{', ',', or start-of-string (ignoring whitespace).
                    val start = i
                    while (i < n && isIdentPart(input[i])) i++
                    val word = input.substring(start, i)
                    var look = i
                    while (look < n && input[look].isWhitespace()) look++
                    var back = out.length - 1
                    while (back >= 0 && out[back].isWhitespace()) back--
                    val prevOk = back < 0 || out[back] == '{' || out[back] == ','
                    if (prevOk && look < n && input[look] == ':') {
                        out.append('"').append(word).append('"')
                    } else {
                        out.append(word)
                    }
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun isIdentStart(c: Char): Boolean = c.isLetter() || c == '_' || c == '$'
    private fun isIdentPart(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == '$' || c == '-'

    /**
     * Parses the first valid tool call anywhere in [text] (fenced or inline, arbitrarily nested).
     */
    fun parseToolCall(text: String): ParsedToolCall? = parseAllToolCalls(text).firstOrNull()

    /**
     * Extracts all valid tool calls from [text], supporting:
     * - ```tool / ```json / ```tooldraw_canvas / ```run_code fenced blocks
     * - Relaxed JS-object syntax with unquoted keys (`{ title: "House", ... }`)
     * - Named calls with tool name outside `{}` (`draw_canvas { ... }`, `run_code { ... }`)
     * - JSON arrays & OpenAI `function.arguments` wrappers
     * - 1-line `ACTION:` / `TOOL:` shorthand fallback
     */
    fun parseAllToolCalls(text: String): List<ParsedToolCall> {
        val cleaned = stripThinkingBlocks(text)
        if (cleaned.isEmpty()) return emptyList()

        // 1. Prefer explicit fenced blocks first (including malformed ```tooldraw_canvas { ... }```!)
        val fencedResults = mutableListOf<ParsedToolCall>()
        for (m in fencedBlockRegex.findAll(cleaned)) {
            val tag = m.groupValues.getOrNull(1).orEmpty().trim()
            val body = m.groupValues.getOrNull(2).orEmpty().trim()
            if (body.isEmpty()) continue
            val parsedBody = parseJsonSnippet(body)
            if (parsedBody.isNotEmpty()) {
                fencedResults += parsedBody
                continue
            }
            // Handle ```tooldraw_canvas { ... }``` or ```draw_canvas { ... }```
            val strippedTag = when {
                tag.lowercase().startsWith("tool") && tag.length > 4 -> tag.substring(4).trimStart('_', '-', ':')
                tag.equals("tool", true) || tag.equals("json", true) || tag.equals("js", true) -> ""
                else -> tag
            }
            if (strippedTag.isNotEmpty() && body.startsWith("{")) {
                parseNamedObject(strippedTag, body)?.let { fencedResults += it }
            }
        }
        if (fencedResults.isNotEmpty()) return fencedResults

        // 2. Inline named calls like `run_code { language: "python", code: "print(9272928**28)" }`
        val namedInlineResults = extractInlineNamedCalls(cleaned)
        if (namedInlineResults.isNotEmpty()) return namedInlineResults

        // 3. Fallback: scan balanced `{ ... }` and `[ ... ]` structures inline
        val inlineResults = mutableListOf<ParsedToolCall>()
        val candidates = extractBalancedJsonCandidates(cleaned)
        for (cand in candidates) {
            inlineResults += parseJsonSnippet(cand)
        }
        if (inlineResults.isNotEmpty()) return inlineResults

        // 4. Ultra-forgiving 8B-model fallback: `ACTION: open WhatsApp` / `TOOL: tap "Send"` / `TOOL: swipe up`
        val lineCmd = Regex("""^(?:TOOL|ACTION|CMD|NAV)\s*:\s*([a-zA-Z0-9_.-]+)(?:\s+(.+))?$""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
            .find(cleaned)
        if (lineCmd != null) {
            val rawVerb = lineCmd.groupValues[1].trim().lowercase()
            val rest = lineCmd.groupValues.getOrNull(2)?.trim()?.trim('"', '\'').orEmpty()
            val canonical = resolveToolAlias(rawVerb)
            val argObj = JSONObject().put("tool", canonical)
            when (canonical) {
                TOOL_OPEN_APP -> argObj.put("appName", rest)
                TOOL_TAP_ELEMENT -> argObj.put("query", rest)
                TOOL_SCROLL -> argObj.put("direction", rest.ifBlank { "DOWN" }.uppercase())
                TOOL_SWIPE -> argObj.put("direction", rest.ifBlank { "UP" }.uppercase())
                TOOL_KEY -> argObj.put("key", rest.ifBlank { "BACK" }.uppercase())
                TOOL_TYPE -> argObj.put("text", rest)
                TOOL_SMART_NAVIGATE -> argObj.put("goal", rest)
                TOOL_ASK_USER -> argObj.put("question", rest)
                TOOL_RESET_CONTEXT -> Unit
                else -> if (rest.isNotEmpty()) argObj.put("query", rest)
            }
            return listOf(ParsedToolCall(canonical, argObj))
        }
        return emptyList()
    }

    /** Extracts inline `tool_name { ... }` calls where the tool name sits outside the JSON object. */
    private fun extractInlineNamedCalls(text: String): List<ParsedToolCall> {
        val out = mutableListOf<ParsedToolCall>()
        for (m in inlineNamedCallRegex.findAll(text)) {
            val rawName = m.groupValues[1].trim()
            val openIdx = text.indexOf('{', m.range.first)
            if (openIdx == -1) continue
            val closeIdx = findMatchingClose(text, openIdx, '{', '}')
            if (closeIdx == -1) continue
            val objStr = text.substring(openIdx, closeIdx + 1)
            val lower = rawName.lowercase()
            if (lower in setOf("if", "for", "while", "else", "try", "catch", "function", "return", "class", "object", "when", "val", "var")) {
                continue
            }
            val canonical = resolveToolAlias(rawName)
            val looksLikeTool = canonical != rawName.trim() ||
                canonical.contains('_') ||
                canonical in KNOWN_TOOL_NAMES
            if (!looksLikeTool) continue
            parseNamedObject(canonical, objStr)?.let { out += it }
        }
        return out
    }

    private val KNOWN_TOOL_NAMES: Set<String> by lazy {
        setOf(
            TOOL_GET_SCREEN, TOOL_INSPECT_PART, TOOL_FIND_ELEMENT, TOOL_FIND_BY_COLOR, TOOL_READ_PIXEL,
            TOOL_WAIT_FOR_ELEMENT, TOOL_WAIT, TOOL_CAPTURE_REGION, TOOL_TAP, TOOL_TAP_ELEMENT,
            TOOL_DOUBLE_TAP, TOOL_TRIPLE_TAP, TOOL_LONG_PRESS, TOOL_SWIPE, TOOL_SCROLL,
            TOOL_DRAG_AND_DROP, TOOL_PINCH_ZOOM, TOOL_ROTATE_GESTURE, TOOL_MULTI_TOUCH,
            TOOL_DRAW_VECTOR, TOOL_BATCH_ACTIONS, TOOL_SMART_NAVIGATE, TOOL_SCREEN_MAP,
            TOOL_WHATSAPP_ACTION, TOOL_LIST_NAV_TOOLKITS, TOOL_RUN_NAV_TOOLKIT, TOOL_DRAW_CANVAS,
            TOOL_ASK_USER, TOOL_LIST_TEXT_BOXES, TOOL_TAP_TEXT_BOX, TOOL_GET_ELEMENTS_BY_KIND,
            TOOL_CLICK_BY_UID, TOOL_SEARCH_NAV_TOOLS, TOOL_EXEC_NAV_TOOL, TOOL_TYPE, TOOL_CLEAR_TEXT,
            TOOL_PRESS_ENTER, TOOL_SET_CLIPBOARD, TOOL_GET_CLIPBOARD, TOOL_KEY, TOOL_OPEN_APP,
            TOOL_LIST_APPS, TOOL_OPEN_URL, TOOL_SET_VOLUME, TOOL_SAVE_MEMORY, TOOL_SAVE_POCKET,
            TOOL_SHELL, TOOL_FETCH_URL, TOOL_SCHEDULE, TOOL_LIST_TOOLKITS, TOOL_SEARCH_TOOLS,
            TOOL_DESCRIBE_TOOL, TOOL_EXEC_TOOLKIT, TOOL_CREATE_CUSTOM_TOOLKIT, TOOL_CREATE_CUSTOM_TOOL,
            TOOL_RUN_CUSTOM_TOOL, TOOL_TOGGLE_SCRIPT_LOOP, TOOL_STOP_SCRIPT_LOOP, TOOL_LIST_CUSTOM_TOOLS,
            TOOL_DELETE_CUSTOM_TOOL, TOOL_CREATE_FILE, TOOL_READ_FILE, TOOL_APPEND_FILE, TOOL_LIST_FILES,
            TOOL_DELETE_FILE, TOOL_RUN_CODE, TOOL_CREATE_GAME, TOOL_NOTIFY_USER, TOOL_RESET_CONTEXT,
            TOOL_CHESS_BEST_MOVE, TOOL_CHESS_TAP_MOVE, TOOL_CHESS_ANALYZE_SCREEN,
            TOOL_ORCHESTRATE_PROMPT, TOOL_SKYDIVE_ANALYZE,
        )
    }

    /** Maps common 8B-model shorthand verbs and malformed prefixes to canonical Aurora tool names. */
    fun resolveToolAlias(raw: String): String {
        val clean = raw.trim().lowercase().let {
            if (it.startsWith("tool") && it.length > 4 && !it.startsWith("toolkit")) it.removePrefix("tool").trimStart('_', '-')
            else it
        }
        return when (clean) {
            "tap", "click", "press", "hit" -> TOOL_TAP_ELEMENT
            "open", "launch", "start_app" -> TOOL_OPEN_APP
            "type", "write", "enter_text", "input" -> TOOL_TYPE
            "nav", "navigate", "go", "auto_nav", "smart_nav", "smartnavigate" -> TOOL_SMART_NAVIGATE
            "screen", "map", "elements", "ui_map" -> TOOL_SCREEN_MAP
            "whatsapp", "wa", "send_whatsapp" -> TOOL_WHATSAPP_ACTION
            "draw", "sketch", "canvas", "paint", "drawcanvas" -> TOOL_DRAW_CANVAS
            "code", "exec", "exec_code", "execute_code", "run", "python", "runcode" -> TOOL_RUN_CODE
            "ask", "question", "ask_question" -> TOOL_ASK_USER
            "back" -> TOOL_KEY
            "scroll_down", "scroll_up" -> TOOL_SCROLL
            "swipe", "swipe_up", "swipe_down", "swipe_left", "swipe_right" -> TOOL_SWIPE
            "erase_context", "clear_context", "wipe_context", "reset_context" -> TOOL_RESET_CONTEXT
            else -> clean
        }
    }

    /** Balanced-brace extractor respecting JSON string literals and backslash escapes. */
    fun extractBalancedJsonCandidates(text: String): List<String> {
        val results = mutableListOf<String>()
        var i = 0
        val n = text.length
        while (i < n) {
            val ch = text[i]
            if (ch == '{' || ch == '[') {
                val closeTarget = if (ch == '{') '}' else ']'
                var depth = 0
                var inString = false
                var escaped = false
                var j = i
                var foundEnd = -1
                while (j < n) {
                    val c = text[j]
                    if (inString) {
                        if (escaped) {
                            escaped = false
                        } else if (c == '\\') {
                            escaped = true
                        } else if (c == '"') {
                            inString = false
                        }
                    } else {
                        when (c) {
                            '"' -> inString = true
                            ch -> depth++
                            closeTarget -> {
                                depth--
                                if (depth == 0) {
                                    foundEnd = j
                                    break
                                }
                            }
                        }
                    }
                    j++
                }
                if (foundEnd != -1) {
                    results += text.substring(i, foundEnd + 1)
                    i = foundEnd + 1
                    continue
                }
            }
            i++
        }
        return results
    }

    private fun findMatchingClose(text: String, startIdx: Int, openChar: Char, closeChar: Char): Int {
        var depth = 0
        var inString = false
        var quoteChar = '"'
        var escaped = false
        var j = startIdx
        val n = text.length
        while (j < n) {
            val c = text[j]
            if (inString) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == quoteChar) inString = false
            } else {
                when (c) {
                    '"', '\'' -> { inString = true; quoteChar = c }
                    openChar -> depth++
                    closeChar -> {
                        depth--
                        if (depth == 0) return j
                    }
                }
            }
            j++
        }
        return -1
    }

    private fun parseNamedObject(rawName: String, rawObj: String): ParsedToolCall? {
        val fixedObj = repairJson(rawObj)
        val obj = runCatching { JSONObject(fixedObj) }.getOrNull() ?: return null
        if (!obj.has("tool")) obj.put("tool", rawName)
        return normalizeToolObject(obj)?.let { tc ->
            val lower = rawName.trim().lowercase()
            if (lower == "swipe_up" && !tc.args.has("direction")) tc.args.put("direction", "UP")
            if (lower == "swipe_down" && !tc.args.has("direction")) tc.args.put("direction", "DOWN")
            if (lower == "swipe_left" && !tc.args.has("direction")) tc.args.put("direction", "LEFT")
            if (lower == "swipe_right" && !tc.args.has("direction")) tc.args.put("direction", "RIGHT")
            tc
        }
    }

    private fun parseJsonSnippet(raw: String): List<ParsedToolCall> {
        val trimmed = raw.trim()
        // Handle `draw_canvas { title: "House", ... }` inside fenced block
        val prefix = namedCallPrefixRegex.find(trimmed)
        if (prefix != null) {
            val name = prefix.groupValues[1].trim()
            val body = prefix.groupValues[2].trim()
            if (body.startsWith("{")) {
                return listOfNotNull(parseNamedObject(name, body))
            }
        }
        val fixed = repairJson(trimmed)
        if (fixed.startsWith("[")) {
            val arr = runCatching { JSONArray(fixed) }.getOrNull() ?: return emptyList()
            val out = mutableListOf<ParsedToolCall>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                normalizeToolObject(obj)?.let { out += it }
            }
            return out
        }
        if (fixed.startsWith("{")) {
            val obj = runCatching { JSONObject(fixed) }.getOrNull() ?: return emptyList()
            // Handle {"calls": [...]} wrapper gracefully too
            val callsArr = obj.optJSONArray("calls") ?: obj.optJSONArray("tool_calls")
            if (callsArr != null) {
                val out = mutableListOf<ParsedToolCall>()
                for (i in 0 until callsArr.length()) {
                    callsArr.optJSONObject(i)?.let { normalizeToolObject(it)?.let { tc -> out += tc } }
                }
                if (out.isNotEmpty()) return out
            }
            return listOfNotNull(normalizeToolObject(obj))
        }
        return emptyList()
    }

    /**
     * Extracts tool name from `"tool"` or OpenAI `"name"`, and flattens nested
     * `"arguments"`, `"args"`, `"params"`, or `"parameters"` objects (or JSON-stringified objects)
     * onto the top-level args JSONObject without overwriting explicit inner keys.
     */
    private fun normalizeToolObject(json: JSONObject): ParsedToolCall? {
        val rawName = json.optString("tool", "").trim()
            .ifEmpty { json.optString("name", "").trim() }
            .ifEmpty {
                json.optJSONObject("function")?.optString("name", "")?.trim().orEmpty()
            }
        if (rawName.isEmpty() || !rawName.matches(Regex("""^[a-zA-Z0-9_.:-]{2,80}$"""))) {
            return null
        }

        val merged = JSONObject()
        val canonicalName = resolveToolAlias(rawName)
        // Copy top-level keys first (except wrapper keys)
        val keys = json.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k !in NESTED_ARG_KEYS && k != "function") {
                merged.put(k, json.get(k))
            }
        }
        merged.put("tool", canonicalName)
        if (rawName.equals("scroll_down", true) && !merged.has("direction")) merged.put("direction", "DOWN")
        if (rawName.equals("scroll_up", true) && !merged.has("direction")) merged.put("direction", "UP")
        if (rawName.equals("back", true) && !merged.has("key")) merged.put("key", "BACK")

        // Check OpenAI function.arguments wrapper
        json.optJSONObject("function")?.let { fn ->
            val fnArgs = extractNestedObject(fn, "arguments") ?: extractNestedObject(fn, "params")
            if (fnArgs != null) copyInto(fnArgs, merged)
        }

        // Flatten nested arguments / args / params / parameters
        for (wrapperKey in NESTED_ARG_KEYS) {
            val nested = extractNestedObject(json, wrapperKey)
            if (nested != null) {
                copyInto(nested, merged)
            }
        }
        return ParsedToolCall(canonicalName, merged)
    }

    private fun extractNestedObject(parent: JSONObject, key: String): JSONObject? {
        if (!parent.has(key)) return null
        val obj = parent.optJSONObject(key)
        if (obj != null) return obj
        val asString = parent.optString(key, "").trim()
        if (asString.startsWith("{") && asString.endsWith("}")) {
            return runCatching { JSONObject(repairJson(asString)) }.getOrNull()
        }
        return null
    }

    private fun copyInto(src: JSONObject, dest: JSONObject) {
        val it = src.keys()
        while (it.hasNext()) {
            val k = it.next()
            dest.put(k, src.get(k))
        }
    }
}
