package com.example.agent

import org.json.JSONObject

/**
 * Translates internal agent action identifiers into crisp, human-friendly labels.
 * Guarantees users never see raw snake_case tool names like `tap_element` or `get_screen_state`.
 */
object ToolDisplayMapper {

    fun friendlyTitle(toolName: String, argsJson: String = ""): String {
        val args = runCatching {
            if (argsJson.isBlank()) JSONObject() else JSONObject(argsJson)
        }.getOrDefault(JSONObject())
        return friendlyTitle(toolName, args)
    }

    fun friendlyTitle(toolName: String, args: JSONObject): String = when (toolName) {
        AgentTools.TOOL_GET_SCREEN -> "Reading Screen"
        AgentTools.TOOL_INSPECT_PART -> {
            val region = args.optString("region", "screen").replaceFirstChar { it.uppercase() }
            "Inspecting $region Area"
        }
        AgentTools.TOOL_FIND_ELEMENT -> {
            val q = args.optString("query", "").ifBlank { args.optString("text", "") }
            if (q.isNotBlank()) "Looking for \"${q.take(22)}\"" else "Finding Element"
        }
        AgentTools.TOOL_FIND_BY_COLOR -> {
            val color = args.optString("color", "colored").replaceFirstChar { it.uppercase() }
            "Scanning $color Elements"
        }
        AgentTools.TOOL_READ_PIXEL -> {
            val x = args.optInt("x", 0)
            val y = args.optInt("y", 0)
            "Reading Pixel ($x, $y)"
        }
        AgentTools.TOOL_WAIT_FOR_ELEMENT -> {
            val q = args.optString("query", "").ifBlank { args.optString("text", "") }
            if (q.isNotBlank()) "Waiting for \"${q.take(20)}\"" else "Waiting for Screen"
        }
        AgentTools.TOOL_WAIT -> {
            val ms = args.optLong("durationMs", args.optLong("ms", 1000L)).coerceIn(100L, 30_000L)
            val sec = "%.1f".format(ms / 1000f)
            "Waiting ${sec}s"
        }
        AgentTools.TOOL_CAPTURE_REGION -> "Capturing Screen Region"
        AgentTools.TOOL_TAP_ELEMENT -> {
            val q = args.optString("target", "").ifBlank {
                args.optString("query", "").ifBlank { args.optString("text", "") }
            }
            if (q.isNotBlank()) "Tapping \"${q.take(22)}\"" else "Tapping Button"
        }
        AgentTools.TOOL_TAP -> "Tapping Screen"
        AgentTools.TOOL_DOUBLE_TAP -> "Double-Tapping"
        AgentTools.TOOL_TRIPLE_TAP -> "Triple-Tapping"
        AgentTools.TOOL_LONG_PRESS -> "Pressing & Holding"
        AgentTools.TOOL_SCROLL -> {
            val dir = args.optString("direction", "DOWN").lowercase()
            "Scrolling ${dir.replaceFirstChar { it.uppercase() }}"
        }
        AgentTools.TOOL_SWIPE -> "Swiping Screen"
        AgentTools.TOOL_DRAG_AND_DROP -> "Dragging Item"
        AgentTools.TOOL_PINCH_ZOOM -> {
            val s = args.optDouble("scale", 1.5)
            if (s >= 1.0) "Zooming In" else "Zooming Out"
        }
        AgentTools.TOOL_ROTATE_GESTURE -> "Rotating Gesture"
        AgentTools.TOOL_MULTI_TOUCH -> "Multi-Touch Control"
        AgentTools.TOOL_DRAW_VECTOR -> {
            val shape = args.optString("shape", "shape").replaceFirstChar { it.uppercase() }
            "Drawing $shape"
        }
        AgentTools.TOOL_BATCH_ACTIONS -> "Running Macro Sequence"
        AgentTools.TOOL_SMART_NAVIGATE -> {
            val goal = args.optString("goal", "").ifBlank { args.optString("app", "") }.take(24)
            if (goal.isNotBlank()) "Navigating: $goal" else "Smart Navigation"
        }
        AgentTools.TOOL_SCREEN_MAP -> "Mapping Screen Elements"
        AgentTools.TOOL_WHATSAPP_ACTION -> {
            val act = args.optString("action", "message").replace('_', ' ').replaceFirstChar { it.uppercase() }
            "WhatsApp: $act"
        }
        AgentTools.TOOL_LIST_NAV_TOOLKITS -> "Browsing 125 Nav Toolkits"
        AgentTools.TOOL_RUN_NAV_TOOLKIT -> {
            val tk = args.optString("toolkit", args.optString("app", "Toolkit")).take(18)
            "Running $tk Flow"
        }
        AgentTools.TOOL_DRAW_CANVAS -> "Drawing: ${args.optString("title", "Canvas").take(20)}"
        AgentTools.TOOL_ASK_USER -> "Asking You a Question"
        AgentTools.TOOL_LIST_TEXT_BOXES -> "Scanning All Text Boxes"
        AgentTools.TOOL_TAP_TEXT_BOX -> "Focusing Text Box ${args.optString("target", "").take(12)}"
        AgentTools.TOOL_GET_ELEMENTS_BY_KIND -> "Scanning ${args.optString("kind", "Elements").replaceFirstChar { it.uppercase() }}"
        AgentTools.TOOL_CLICK_BY_UID -> "Clicking Element ${args.optString("uid", "").take(10)}"
        AgentTools.TOOL_SEARCH_NAV_TOOLS -> "Searching Nav Tools"
        AgentTools.TOOL_EXEC_NAV_TOOL -> "Running Nav Action"
        AgentTools.TOOL_TYPE -> {
            val txt = args.optString("text", "")
            val submit = args.optBoolean("submit", false)
            when {
                txt.isNotBlank() && submit -> "Typing & Sending"
                txt.isNotBlank() -> "Typing \"${txt.take(18)}\""
                else -> "Typing Text"
            }
        }
        AgentTools.TOOL_CLEAR_TEXT -> "Clearing Text Field"
        AgentTools.TOOL_PRESS_ENTER -> "Pressing Enter"
        AgentTools.TOOL_SET_CLIPBOARD -> "Copying to Clipboard"
        AgentTools.TOOL_GET_CLIPBOARD -> "Reading Clipboard"
        AgentTools.TOOL_KEY -> {
            val key = args.optString("key", "BACK").lowercase().replace('_', ' ')
            "Pressing ${key.replaceFirstChar { it.uppercase() }}"
        }
        AgentTools.TOOL_OPEN_APP -> {
            val name = args.optString("appName", "").ifBlank {
                args.optString("packageName", "").substringAfterLast('.')
            }
            if (name.isNotBlank()) "Opening ${name.replaceFirstChar { it.uppercase() }.take(22)}" else "Opening App"
        }
        AgentTools.TOOL_LIST_APPS -> "Checking Installed Apps"
        AgentTools.TOOL_OPEN_URL -> "Opening Web Page"
        AgentTools.TOOL_SET_VOLUME -> {
            val pct = args.optInt("levelPercent", 50)
            "Setting Volume to $pct%"
        }
        AgentTools.TOOL_SHELL -> "Running Command"
        AgentTools.TOOL_FETCH_URL -> "Reading Web Article"
        AgentTools.TOOL_SCHEDULE -> "Scheduling Check-In"
        AgentTools.TOOL_SAVE_MEMORY -> "Saving to Memory"
        AgentTools.TOOL_SAVE_POCKET -> "Stashing in Pocket"
        AgentTools.TOOL_LIST_TOOLKITS -> "Browsing Toolkits"
        AgentTools.TOOL_SEARCH_TOOLS -> {
            val q = args.optString("query", "").take(20)
            if (q.isNotBlank()) "Searching \"$q\"" else "Searching Tools"
        }
        AgentTools.TOOL_DESCRIBE_TOOL -> "Inspecting Tool"
        AgentTools.TOOL_EXEC_TOOLKIT -> "Running Toolkit Action"
        AgentTools.TOOL_CREATE_CUSTOM_TOOLKIT -> "Creating Custom Toolkit"
        AgentTools.TOOL_CREATE_CUSTOM_TOOL -> "Building Custom Tool"
        AgentTools.TOOL_RUN_CUSTOM_TOOL -> "Running Custom Tool"
        AgentTools.TOOL_TOGGLE_SCRIPT_LOOP -> "Updating Script Loop"
        AgentTools.TOOL_STOP_SCRIPT_LOOP -> "Stopping Script Loop"
        AgentTools.TOOL_LIST_CUSTOM_TOOLS -> "Listing Custom Tools"
        AgentTools.TOOL_DELETE_CUSTOM_TOOL -> "Removing Custom Tool"
        AgentTools.TOOL_CREATE_FILE -> "Creating File \"${args.optString("path", "file").substringAfterLast('/').take(20)}\""
        AgentTools.TOOL_READ_FILE -> "Reading File \"${args.optString("path", "file").substringAfterLast('/').take(20)}\""
        AgentTools.TOOL_APPEND_FILE -> "Updating File \"${args.optString("path", "file").substringAfterLast('/').take(20)}\""
        AgentTools.TOOL_LIST_FILES -> "Listing Workspace Files"
        AgentTools.TOOL_DELETE_FILE -> "Deleting Workspace File"
        AgentTools.TOOL_RUN_CODE -> "Running ${args.optString("language", "Code").uppercase().take(10)}"
        AgentTools.TOOL_CREATE_GAME -> "Building Game \"${args.optString("title", "Game").take(20)}\""
        AgentTools.TOOL_NOTIFY_USER -> "Sending Completion Alert"
        AgentTools.TOOL_RESET_CONTEXT -> "Resetting Daily Context"
        AgentTools.TOOL_CHESS_BEST_MOVE -> "Calculating Best Chess Move"
        AgentTools.TOOL_CHESS_TAP_MOVE -> "Playing Chess Move ${args.optString("move", "").uppercase()}"
        AgentTools.TOOL_CHESS_ANALYZE_SCREEN -> "Scanning Chess Board"
        AgentTools.TOOL_ORCHESTRATE_PROMPT -> "Routing to ${args.optString("role", "Specialist")} Model"
        AgentTools.TOOL_SKYDIVE_ANALYZE -> "Running GPT Skydive Dive"
        else -> "Performing Action"
    }

    fun pointerCaption(toolName: String, args: JSONObject): String = friendlyTitle(toolName, args)

    fun statusBadge(status: String): String = when (status.lowercase()) {
        "done" -> "Done"
        "pending" -> "Active"
        "paused" -> "Paused"
        "approved" -> "Allowed"
        "denied" -> "Skipped"
        "error" -> "Issue"
        else -> status.replaceFirstChar { it.uppercase() }
    }
}
