package com.example.agent

/**
 * Adaptive task pacing engine for Aurora — SpaceWalk.
 * Runs simple, deterministic tasks at **Turbo** speed while automatically
 * slowing down and adding verification headroom on complex or error-prone tasks.
 */
enum class TaskComplexity(
    val label: String,
    val stepDelayMs: Long,
    val postTapSettleMs: Long,
    val pollIntervalMs: Long,
    val maxRetries: Int,
) {
    FAST(
        label = "Turbo",
        stepDelayMs = 110L,
        postTapSettleMs = 75L,
        pollIntervalMs = 60L,
        maxRetries = 1,
    ),
    BALANCED(
        label = "Balanced",
        stepDelayMs = 320L,
        postTapSettleMs = 200L,
        pollIntervalMs = 100L,
        maxRetries = 2,
    ),
    COMPLEX(
        label = "Careful",
        stepDelayMs = 980L,
        postTapSettleMs = 520L,
        pollIntervalMs = 160L,
        maxRetries = 3,
    ),
}

data class PacingDecision(
    val complexity: TaskComplexity,
    val effectiveDelayMs: Long,
    val settleMs: Long,
    val reason: String,
) {
    val badgeText: String get() = "${complexity.label} • ${effectiveDelayMs}ms"
}

object AdaptivePacingEngine {

    private val complexPromptKeywords = listOf(
        "pay", "payment", "checkout", "buy", "purchase", "order", "transfer", "bank",
        "delete", "remove", "uninstall", "reset", "factory", "format",
        "password", "login", "sign in", "2fa", "otp", "verify", "security", "permission",
        "send message", "send email", "reply to", "post ", "publish", "submit form",
        "create game", "build app", "project", "refactor", "debug", "compile",
        "chess", "checkmate", "analyze", "skydive", "research", "compare", "multi-step",
        "draw ", "canvas", "diagram", "code", "script",
    )

    private val fastToolNames = setOf(
        AgentTools.TOOL_GET_SCREEN,
        AgentTools.TOOL_SCREEN_MAP,
        AgentTools.TOOL_LIST_TEXT_BOXES,
        AgentTools.TOOL_GET_ELEMENTS_BY_KIND,
        AgentTools.TOOL_FIND_ELEMENT,
        AgentTools.TOOL_LIST_APPS,
        AgentTools.TOOL_LIST_NAV_TOOLKITS,
        AgentTools.TOOL_SEARCH_NAV_TOOLS,
        AgentTools.TOOL_SEARCH_TOOLS,
        AgentTools.TOOL_TAP_TEXT_BOX,
        AgentTools.TOOL_CLICK_BY_UID,
        AgentTools.TOOL_TAP_ELEMENT,
        AgentTools.TOOL_TAP,
        AgentTools.TOOL_SCROLL,
        AgentTools.TOOL_KEY,
        AgentTools.TOOL_OPEN_APP,
        AgentTools.TOOL_OPEN_URL,
        AgentTools.TOOL_GET_CLIPBOARD,
        AgentTools.TOOL_SET_CLIPBOARD,
    )

    private val complexToolNames = setOf(
        AgentTools.TOOL_SHELL,
        AgentTools.TOOL_RUN_CODE,
        AgentTools.TOOL_CREATE_GAME,
        AgentTools.TOOL_DRAW_CANVAS,
        AgentTools.TOOL_ASK_USER,
        AgentTools.TOOL_WHATSAPP_ACTION,
        AgentTools.TOOL_CHESS_BEST_MOVE,
        AgentTools.TOOL_CHESS_TAP_MOVE,
        AgentTools.TOOL_ORCHESTRATE_PROMPT,
        AgentTools.TOOL_SKYDIVE_ANALYZE,
        AgentTools.TOOL_DELETE_FILE,
        AgentTools.TOOL_DELETE_CUSTOM_TOOL,
        AgentTools.TOOL_BATCH_ACTIONS,
    )

    /** Evaluates initial complexity of the user prompt before the first step runs. */
    fun classifyPrompt(userPrompt: String): TaskComplexity {
        val low = userPrompt.trim().lowercase()
        if (low.isEmpty()) return TaskComplexity.FAST
        val wordCount = low.split(Regex("\\s+")).size
        val hasComplexKeyword = complexPromptKeywords.any { low.contains(it) }
        val clauseCount = low.split(Regex("""(?:,|;|\bthen\b|\band\b|->|→)""")).count { it.trim().isNotBlank() }

        return when {
            hasComplexKeyword || wordCount >= 22 || clauseCount >= 4 -> TaskComplexity.COMPLEX
            wordCount >= 10 || clauseCount >= 2 -> TaskComplexity.BALANCED
            else -> TaskComplexity.FAST
        }
    }

    /**
     * Computes live per-step pacing:
     * - Races through simple taps/scrolls/opens/lookups (`FAST`, 110ms)
     * - Automatically throttles down for complex tools, multi-step plans, or recent errors (`COMPLEX`, up to 1,350ms)
     */
    fun computeDecision(
        userPrompt: String,
        toolName: String,
        stepNumber: Int,
        recentErrors: Int,
        userConfiguredDelayMs: Long = 1000L,
        smartNavStepsCount: Int = 1,
    ): PacingDecision {
        val promptComplexity = classifyPrompt(userPrompt)
        val isComplexTool = toolName in complexToolNames
        val isFastTool = toolName in fastToolNames

        val complexity = when {
            recentErrors >= 2 -> TaskComplexity.COMPLEX
            isComplexTool -> TaskComplexity.COMPLEX
            smartNavStepsCount >= 4 -> TaskComplexity.COMPLEX
            recentErrors == 1 && promptComplexity != TaskComplexity.FAST -> TaskComplexity.COMPLEX
            recentErrors == 1 -> TaskComplexity.BALANCED
            isFastTool && promptComplexity == TaskComplexity.FAST && stepNumber <= 4 -> TaskComplexity.FAST
            isFastTool && stepNumber <= 2 -> TaskComplexity.FAST
            promptComplexity == TaskComplexity.COMPLEX || stepNumber >= 7 -> TaskComplexity.COMPLEX
            promptComplexity == TaskComplexity.BALANCED || smartNavStepsCount >= 2 -> TaskComplexity.BALANCED
            else -> TaskComplexity.FAST
        }

        // Respect a sane ceiling relative to user delay without forcing simple tasks to crawl
        val maxUserCeiling = userConfiguredDelayMs.coerceIn(0L, 4000L)
        val errorBackoffMs = (recentErrors.coerceAtMost(3)) * 220L
        val effectiveDelay = when (complexity) {
            TaskComplexity.FAST -> minOf(TaskComplexity.FAST.stepDelayMs, if (maxUserCeiling > 0L) maxUserCeiling else 110L)
            TaskComplexity.BALANCED -> (TaskComplexity.BALANCED.stepDelayMs + errorBackoffMs).coerceIn(180L, 1100L)
            TaskComplexity.COMPLEX -> maxOf(TaskComplexity.COMPLEX.stepDelayMs, minOf(maxUserCeiling, 1400L)) + errorBackoffMs
        }.coerceIn(0L, 2000L)

        val reason = when {
            recentErrors >= 2 -> "Recovering carefully after $recentErrors errors"
            recentErrors == 1 -> "Slowed after retry"
            isComplexTool -> "Complex action verification"
            smartNavStepsCount >= 4 -> "Multi-step pipeline pacing"
            complexity == TaskComplexity.FAST -> "Simple task turbo speed"
            complexity == TaskComplexity.COMPLEX -> "Complex goal deep care"
            else -> "Standard adaptive speed"
        }

        return PacingDecision(
            complexity = complexity,
            effectiveDelayMs = effectiveDelay,
            settleMs = complexity.postTapSettleMs,
            reason = reason,
        )
    }
}
