package com.example.agent

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import com.example.audio.HapticEngine
import com.example.audio.SoundEffectEngine
import com.example.audio.VoiceEngine
import com.example.automation.CustomScriptRuntime
import com.example.automation.CustomToolDslEngine
import com.example.chess.ChessBoardRect
import com.example.chess.ChessEngine
import com.example.chess.ChessMove
import com.example.chess.ChessPosition
import com.example.context.RollingContextLedger
import com.example.data.ActionReplayFrameEntity
import com.example.data.AgentStepEntity
import com.example.data.AuroraRepository
import com.example.data.AuroraSettings
import com.example.data.ChatMessageEntity
import com.example.data.CustomToolEntity
import com.example.data.ReportCitationEntity
import com.example.data.ScheduledCheckInEntity
import com.example.data.TaskGraphNodeEntity
import com.example.motion.TaskArchetype
import com.example.navigation.MegaNavToolRegistry
import com.example.navigation.NavActionKind
import com.example.navigation.NavigationToolCatalog
import com.example.navigation.NavigationToolkitsCatalog
import com.example.navigation.SmartNavigator
import com.example.navigation.WhatsAppToolkit
import com.example.network.ChatPromptMessage
import com.example.network.OpenAiStreamingClient
import com.example.network.StreamEvent
import com.example.presence.AuroraPresenceMonitor
import com.example.presence.CheckInScheduler
import com.example.presence.ProactiveNotifier
import com.example.service.AgentAccessibilityService
import com.example.toolkits.ToolkitCoreLogic
import com.example.toolkits.ToolkitExecutors
import com.example.toolkits.ToolkitRegistry
import com.example.workspace.WorkspaceSandbox
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Pure JVM-testable helper for detecting repeated unproductive tool loops.
 */
class AntiLoopGuard(private val maxRepeats: Int = 2) {
    private val recent = ArrayDeque<String>()

    fun recordAndCheck(toolName: String, argsCanonical: String, outputHash: Int): String? {
        val sig = "$toolName|$argsCanonical|$outputHash"
        val repeats = recent.count { it == sig }
        recent.addLast(sig)
        while (recent.size > 6) recent.removeFirst()

        if (repeats >= maxRepeats) {
            return "LOOP WARNING: You already ran `$toolName` with identical inputs and received the same result ${repeats + 1} times. Do NOT repeat it again! Try a different approach: use `tap_element` with an `@eN` handle, `find_by_color` for unlabeled buttons, `press_enter` to submit, `inspect_screen_part` to zoom into a zone, or finish and tell the user clearly what is blocking progress."
        }
        return null
    }

    fun reset() {
        recent.clear()
    }
}

/**
 * Autonomous ReAct Agent Loop v1.0.0.
 * - Loads prior conversation context + persistent Room memories into every run
 * - Anti-loop detection prevents repeated scroll/find spirals
 * - Mid-task Follow-Up Queue drains after each tool result without stopping the task
 * - Full-screen frosted takeover lock & AI mouse pointer telemetry during device control
 * - Pause/Resume gate + Stop signal + human-friendly tool labels (zero raw snake_case in UI)
 */
class ReActAgentRunner(
    private val context: Context,
    private val repository: AuroraRepository,
    private val client: OpenAiStreamingClient,
    private val shell: ShellExecutor = LocalShellExecutor(),
    private val voiceEngine: VoiceEngine,
) {

    @Volatile
    private var activeJob: Job? = null

    fun cancel() {
        activeJob?.cancel()
        AgentEventBus.isRunning.value = false
        AgentEventBus.isPaused.value = false
        AgentEventBus.isTakeoverActive.value = false
        AgentEventBus.hidePointer()
        AgentEventBus.resolveApproval(false)
        AgentEventBus.setTaskArchetype(TaskArchetype.IDLE, "Stopped", morph = 0f)
    }

    suspend fun runTask(
        sessionId: Long,
        userPrompt: String,
        settings: AuroraSettings,
        imageBase64: String? = null,
        attachedUrl: String? = null,
        onStreamUpdate: (content: String, thinking: String) -> Unit = { _, _ -> },
    ) = coroutineScope {
        val job = launch(Dispatchers.IO) {
            var assistantMsgId: Long? = null
            var finalThinking = ""
            val loopGuard = AntiLoopGuard(maxRepeats = 2)
            try {
                AgentEventBus.isRunning.value = true
                AgentEventBus.isPaused.value = false

                val effectiveUrl = attachedUrl ?: runCatching { AgentAccessibilityService.instance?.getCurrentBrowserUrl() }.getOrNull()
                val activePkg = AgentEventBus.activePackage.value
                val isResearch = userPrompt.contains("research", ignoreCase = true) ||
                    userPrompt.contains("url", ignoreCase = true) ||
                    !effectiveUrl.isNullOrBlank()

                val initialArchetype = when {
                    !imageBase64.isNullOrBlank() -> TaskArchetype.VISION_SCAN
                    isResearch -> TaskArchetype.DEEP_RESEARCH
                    userPrompt.contains("code", ignoreCase = true) || userPrompt.contains("shell", ignoreCase = true) ->
                        TaskArchetype.CODING_TERMINAL
                    else -> TaskArchetype.SEARCHING_BROWSING
                }
                runCatching { SoundEffectEngine.playMorphExpand() }
                runCatching { HapticEngine.morphExpand(context) }
                AgentEventBus.setTaskArchetype(
                    initialArchetype,
                    if (settings.quizModeEnabled) "Quiz mode active..." else if (isResearch) "Analyzing page & context..." else "Omni is thinking...",
                    morph = 1f,
                )

                // Load persistent user memories, daily rolling context ledger (auto-resets daily or at 5,000 chars), & previous session messages
                val memories = runCatching { repository.getEnabledMemories().map { it.content } }.getOrDefault(emptyList())
                val priorMessages = runCatching { repository.getRecentMessages(sessionId, limit = 18) }.getOrDefault(emptyList())
                val ledgerSnap = runCatching {
                    repository.appendDailyContext("user", userPrompt.take(400))
                }.getOrNull()
                val dailyContextSection = ledgerSnap?.let {
                    RollingContextLedger.buildPromptSection(it.dayKey, it.entries)
                }.orEmpty()
                val orchestrationSummary = if (settings.orchestrationEnabled) {
                    val slots = runCatching { repository.getAllModelSlots().filter { it.enabled } }.getOrDefault(emptyList())
                    val baseSummary = "Primary=${settings.model}" +
                        (if (settings.visionModel.isNotBlank()) " | Vision=${settings.visionModel}" else "") +
                        (if (settings.fallbackModel.isNotBlank()) " | Fallback=${settings.fallbackModel}" else "")
                    if (slots.isNotEmpty()) "$baseSummary | CustomSlots=${slots.joinToString { "${it.role}:${it.modelId}" }}" else baseSummary
                } else ""

                val history = mutableListOf<ChatPromptMessage>()
                history += ChatPromptMessage(
                    role = "system",
                    content = AgentTools.buildSystemPrompt(
                        activePackage = activePkg,
                        activeUrl = effectiveUrl,
                        deviceControlAvailable = AgentAccessibilityService.instance != null,
                        memories = memories,
                        quizMode = settings.quizModeEnabled,
                        personalityMode = settings.personalityMode,
                        humorLevel = settings.humorLevel,
                        concisenessLevel = settings.concisenessLevel,
                        dailyContextSection = dailyContextSection,
                        grokBotEnabled = settings.grokBotEnabled,
                        skydiveEnabled = settings.skydiveEnabled,
                        orchestrationSummary = orchestrationSummary,
                    ),
                )

                // Seed DAG Task Graph nodes for visual multi-agent progress card
                val dagNodeIds = mutableListOf<Long>()
                runCatching {
                    val dagSpecs = AuroraIntelligence.buildSampleDagSteps(userPrompt)
                    dagSpecs.forEachIndexed { idx, (role, title, detail) ->
                        dagNodeIds += repository.insertTaskNode(
                            TaskGraphNodeEntity(
                                sessionId = sessionId,
                                nodeKey = "n$idx",
                                roleType = role,
                                title = title,
                                status = if (idx == 0) "running" else "pending",
                                outputPreview = detail,
                            ),
                        )
                    }
                }

                // Inject recent conversation turns (excluding the latest user message we're about to add with full context)
                val historySlice = if (priorMessages.isNotEmpty() && priorMessages.last().role == "user" &&
                    priorMessages.last().content.trim() == userPrompt.trim()
                ) {
                    priorMessages.dropLast(1)
                } else {
                    priorMessages
                }
                for (m in historySlice) {
                    if (m.role == "user" || m.role == "assistant") {
                        val cleaned = m.content.trim().take(2400)
                        if (cleaned.isNotEmpty()) {
                            history += ChatPromptMessage(role = m.role, content = cleaned)
                        }
                    }
                }

                // Auto-fetch visible URL when the user asks to research the current page
                val userTextWithContext = buildString {
                    append(userPrompt)
                    if (!effectiveUrl.isNullOrBlank() && isResearch) {
                        AgentEventBus.setTaskArchetype(TaskArchetype.DEEP_RESEARCH, "Reading Page...", morph = 1f)
                        val fetched = client.fetchReadableUrl(effectiveUrl).getOrNull()
                        append("\n\nActive URL: $effectiveUrl")
                        if (!fetched.isNullOrBlank()) {
                            append("\nExtracted Page Content:\n${fetched.take(4500)}")
                        }
                    }
                }
                history += ChatPromptMessage(role = "user", content = userTextWithContext, imageBase64 = imageBase64)

                assistantMsgId = repository.insertMessage(
                    ChatMessageEntity(
                        sessionId = sessionId,
                        role = "assistant",
                        content = "",
                        thinking = "",
                        attachedUrl = effectiveUrl,
                        isReport = isResearch,
                    ),
                )
                val msgId = assistantMsgId

                var finalContent = ""
                var lastUiPush = 0L
                val maxSteps = if (settings.infiniteSteps) Int.MAX_VALUE else settings.maxSteps.coerceIn(1, 500)
                val stepDelayMs = settings.stepDelayMs.coerceIn(0L, 10_000L)
                var madeGameOrFile = false
                var recentErrors = 0
                var lastToolExecuted = ""
                var step = 0

                while (step < maxSteps) {
                    step++
                    // Honor Pause/Resume cleanly before every LLM turn
                    AgentEventBus.awaitIfPaused()

                    // Inject any queued follow-up prompts waiting before the step starts
                    val preFollowUps = AgentEventBus.drainFollowUps()
                    if (preFollowUps.isNotEmpty()) {
                        history += ChatPromptMessage(
                            role = "user",
                            content = "MID-TASK USER FOLLOW-UP (adapt your plan immediately without stopping):\n" +
                                preFollowUps.joinToString("\n") { "- $it" },
                        )
                    }

                    val contentBuf = StringBuilder()
                    val thinkBuf = StringBuilder()
                    var streamErr: String? = null

                    client.streamChat(settings, history).collect { event ->
                        when (event) {
                            is StreamEvent.ThinkingDelta -> {
                                thinkBuf.append(event.text)
                                val now = System.currentTimeMillis()
                                if (now - lastUiPush >= 42L) {
                                    lastUiPush = now
                                    onStreamUpdate(contentBuf.toString(), (finalThinking + thinkBuf).takeLast(6000))
                                }
                            }
                            is StreamEvent.ContentDelta -> {
                                contentBuf.append(event.text)
                                val now = System.currentTimeMillis()
                                if (now - lastUiPush >= 42L) {
                                    lastUiPush = now
                                    onStreamUpdate(contentBuf.toString(), finalThinking + thinkBuf.toString())
                                }
                            }
                            is StreamEvent.Completed -> {
                                finalContent = event.fullContent.ifEmpty { contentBuf.toString() }
                                finalThinking = (finalThinking + "\n" + event.fullThinking.ifEmpty { thinkBuf.toString() }).trim()
                            }
                            is StreamEvent.Error -> {
                                streamErr = event.message
                            }
                        }
                    }

                    if (streamErr != null) {
                        val errorMsg = "⚠️ $streamErr"
                        runCatching { repository.updateMessage(msgId, errorMsg, finalThinking, isReport = false) }
                        onStreamUpdate(errorMsg, finalThinking)
                        AgentEventBus.setTaskArchetype(TaskArchetype.ERROR_ALERT, streamErr.orEmpty().take(48), morph = 1f)
                        runCatching { SoundEffectEngine.playErrorThud() }
                        runCatching { HapticEngine.errorAlert(context) }
                        return@launch
                    }

                    val parsedTools = AgentTools.parseAllToolCalls(finalContent)
                    if (parsedTools.isEmpty()) {
                        // Drain late follow-ups queued while streaming before truly completing
                        val lateFollowUps = AgentEventBus.drainFollowUps()
                        if (lateFollowUps.isNotEmpty() && step < maxSteps) {
                            history += ChatPromptMessage("assistant", finalContent)
                            history += ChatPromptMessage(
                                role = "user",
                                content = "WAIT — user queued a follow-up before finishing:\n" +
                                    lateFollowUps.joinToString("\n") { "- $it" },
                            )
                            continue
                        }

                        val isReport = isResearch || finalContent.length > 520 || finalContent.contains("## ")
                        runCatching { repository.updateMessage(msgId, finalContent, finalThinking, isReport) }
                        val citations = AuroraIntelligence.extractCitations(finalContent)
                        runCatching {
                            citations.forEach { c ->
                                repository.insertCitation(
                                    ReportCitationEntity(
                                        sessionId = sessionId,
                                        refIndex = c.refIndex,
                                        title = c.title,
                                        url = c.url,
                                        domainTier = c.tier,
                                    ),
                                )
                            }
                            dagNodeIds.forEach { nid -> repository.updateTaskNode(nid, "done", "Completed") }
                        }
                        runCatching {
                            repository.updateSession(
                                sessionId = sessionId,
                                title = userPrompt.take(56),
                                summary = finalContent.replace(Regex("[#*`]"), "").trim().take(180),
                                isReport = isReport,
                                sourceUrl = effectiveUrl,
                            )
                        }
                        onStreamUpdate(finalContent, finalThinking)

                        val reportPayload = ReportPayload(
                            sessionId = sessionId,
                            title = userPrompt.take(64),
                            markdown = finalContent,
                            sourceUrl = effectiveUrl,
                            summary = finalContent.replace(Regex("[#*`]"), "").trim().take(160),
                            sourcesCount = citations.size,
                        )
                        AgentEventBus.latestReport.value = reportPayload
                        AgentEventBus.setTaskArchetype(
                            TaskArchetype.TASK_COMPLETE,
                            if (isReport) "Task complete • Tap to view" else "Done • Tap to view",
                            morph = 1f,
                        )
                        runCatching { SoundEffectEngine.playTaskCompleteChord() }
                        runCatching { HapticEngine.taskDoneDualThrum(context) }

                        runCatching {
                            repository.appendDailyContext(
                                "assistant",
                                finalContent.replace(Regex("[#*`]"), "").trim().take(420),
                            )
                        }
                        val awayNow = runCatching { AuroraPresenceMonitor.isAway(context) }.getOrDefault(false)
                        if (awayNow || madeGameOrFile) {
                            runCatching {
                                ProactiveNotifier.notifyTaskComplete(
                                    context = context,
                                    settings = settings,
                                    title = reportPayload.title,
                                    summary = reportPayload.summary,
                                    forceNotify = madeGameOrFile,
                                )
                            }
                        } else if (!settings.voiceMuted) {
                            val spokenSummary = finalContent
                                .replace(Regex("[#*`>\\[\\]]"), "")
                                .trim()
                                .take(240)
                                .ifBlank { "I completed the task." }
                            runCatching { voiceEngine.speak(spokenSummary) }
                        }
                        return@launch
                    }

                    val combinedFeedback = StringBuilder()
                    for (parsedTool in parsedTools) {
                        val toolName = parsedTool.tool
                        val friendlyLabel = ToolDisplayMapper.friendlyTitle(toolName, parsedTool.args)
                        val stepId = repository.insertStep(
                            AgentStepEntity(
                                sessionId = sessionId,
                                stepIndex = step,
                                toolName = toolName,
                                toolArgsJson = parsedTool.args.toString(),
                                status = "pending",
                                displayLabel = friendlyLabel,
                            ),
                        )

                        runCatching { SoundEffectEngine.playToolTick() }
                        val toolArchetype = when (toolName) {
                            AgentTools.TOOL_SHELL -> TaskArchetype.CODING_TERMINAL
                            AgentTools.TOOL_FETCH_URL, AgentTools.TOOL_OPEN_URL,
                            AgentTools.TOOL_LIST_TOOLKITS, AgentTools.TOOL_SEARCH_TOOLS,
                            AgentTools.TOOL_DESCRIBE_TOOL -> TaskArchetype.DEEP_RESEARCH
                            AgentTools.TOOL_CAPTURE_REGION, AgentTools.TOOL_FIND_ELEMENT,
                            AgentTools.TOOL_FIND_BY_COLOR, AgentTools.TOOL_READ_PIXEL,
                            AgentTools.TOOL_INSPECT_PART, AgentTools.TOOL_WAIT_FOR_ELEMENT,
                            AgentTools.TOOL_LIST_TEXT_BOXES -> TaskArchetype.VISION_SCAN
                            AgentTools.TOOL_TAP, AgentTools.TOOL_TAP_ELEMENT, AgentTools.TOOL_DOUBLE_TAP,
                            AgentTools.TOOL_TRIPLE_TAP, AgentTools.TOOL_LONG_PRESS, AgentTools.TOOL_SWIPE,
                            AgentTools.TOOL_SCROLL, AgentTools.TOOL_DRAG_AND_DROP, AgentTools.TOOL_PINCH_ZOOM,
                            AgentTools.TOOL_ROTATE_GESTURE, AgentTools.TOOL_MULTI_TOUCH,
                            AgentTools.TOOL_DRAW_VECTOR, AgentTools.TOOL_BATCH_ACTIONS,
                            AgentTools.TOOL_TAP_TEXT_BOX, AgentTools.TOOL_TYPE, AgentTools.TOOL_CLEAR_TEXT,
                            AgentTools.TOOL_PRESS_ENTER, AgentTools.TOOL_KEY, AgentTools.TOOL_OPEN_APP,
                            AgentTools.TOOL_SET_VOLUME -> TaskArchetype.UI_CONTROL
                            else -> TaskArchetype.SEARCHING_BROWSING
                        }
                        AgentEventBus.setTaskArchetype(toolArchetype, friendlyLabel, morph = 1f)

                        if (settings.takeoverLockEnabled && AgentTools.isDeviceControlTool(toolName)) {
                            AgentEventBus.isTakeoverActive.value = true
                        }

                        val needsApproval = settings.requireShellApproval && AgentTools.isSensitiveTool(toolName)
                        if (needsApproval) {
                            val decision = CompletableDeferred<Boolean>()
                            AgentEventBus.pendingApproval.value = PendingApproval(
                                id = UUID.randomUUID().toString(),
                                toolName = toolName,
                                displayTitle = friendlyLabel,
                                description = "Allow Omni: $friendlyLabel?",
                                argsPreview = parsedTool.args.toString().take(140),
                                decision = decision,
                            )
                            AgentEventBus.setTaskArchetype(TaskArchetype.APPROVAL_GATE, "Approval needed", morph = 1f)
                            if (AuroraPresenceMonitor.isAway(context)) {
                                ProactiveNotifier.notifyApprovalRequired(
                                    context = context,
                                    settings = settings,
                                    toolName = friendlyLabel,
                                    preview = parsedTool.args.toString(),
                                )
                            }
                            val approved = decision.await()
                            if (!approved) {
                                repository.updateStep(stepId, "denied", "Skipped by user")
                                combinedFeedback.appendLine("Action '$friendlyLabel' was denied by the user. Continue safely without it.")
                                continue
                            }
                        }

                        AgentEventBus.awaitIfPaused()
                        val beforeSnap = if (AgentTools.isDeviceControlTool(toolName)) {
                            AgentEventBus.releaseOverlayFocus()
                            delay(45L)
                            runCatching { AgentAccessibilityService.instance?.getScreenStateSummary(maxNodes = 24) }.getOrNull().orEmpty()
                        } else ""

                        if (toolName in setOf(AgentTools.TOOL_CREATE_FILE, AgentTools.TOOL_CREATE_GAME, AgentTools.TOOL_RUN_CODE)) {
                            madeGameOrFile = true
                        }
                        val toolOutput = executeTool(parsedTool, stepId, sessionId, settings)
                        lastToolExecuted = toolName
                        val looksLikeErr = toolOutput.startsWith("Error", true) ||
                            toolOutput.contains("failed", true) ||
                            toolOutput.contains("not found", true) ||
                            toolOutput.startsWith("Unknown tool", true)
                        recentErrors = if (looksLikeErr) (recentErrors + 1).coerceAtMost(4) else (recentErrors - 1).coerceAtLeast(0)
                        repository.updateStep(stepId, if (looksLikeErr) "error" else "done", toolOutput)
                        runCatching {
                            repository.appendDailyContext("tool", "$friendlyLabel -> ${toolOutput.take(260)}")
                        }

                        if (AgentTools.isDeviceControlTool(toolName)) {
                            val afterSnap = runCatching { AgentAccessibilityService.instance?.getScreenStateSummary(maxNodes = 24) }.getOrNull().orEmpty()
                            val diffPct = AuroraIntelligence.computeTextDiffPercent(beforeSnap, afterSnap)
                            runCatching {
                                repository.insertReplayFrame(
                                    ActionReplayFrameEntity(
                                        sessionId = sessionId,
                                        stepIndex = step,
                                        label = friendlyLabel,
                                        beforeHash = beforeSnap.hashCode().toString(),
                                        afterHash = afterSnap.hashCode().toString(),
                                        diffPercent = diffPct,
                                        summary = "${AgentEventBus.activePackage.value.ifBlank { "Device" }} • ${afterSnap.take(120)}",
                                    ),
                                )
                            }
                        }

                        val loopWarning = loopGuard.recordAndCheck(
                            toolName = toolName,
                            argsCanonical = parsedTool.args.toString().replace(Regex("\\s+"), ""),
                            outputHash = toolOutput.take(300).hashCode(),
                        )
                        combinedFeedback.appendLine("Tool result for `$toolName`:")
                        combinedFeedback.appendLine(toolOutput)
                        if (loopWarning != null) {
                            combinedFeedback.appendLine()
                            combinedFeedback.appendLine(loopWarning)
                        }
                        combinedFeedback.appendLine()
                    }

                    val queuedAfterTool = AgentEventBus.drainFollowUps()
                    if (queuedAfterTool.isNotEmpty()) {
                        combinedFeedback.appendLine("USER QUEUED FOLLOW-UP (apply right now mid-task without restarting):")
                        queuedAfterTool.forEach { combinedFeedback.appendLine("- $it") }
                    }
                    runCatching {
                        if (dagNodeIds.size >= 3) {
                            val stepLabel = if (settings.infiniteSteps) "Step $step/∞" else "Step $step/$maxSteps"
                            repository.updateTaskNode(dagNodeIds[0], "done", "Planned")
                            repository.updateTaskNode(dagNodeIds[1], "done", "Tools ready")
                            repository.updateTaskNode(dagNodeIds[2], "running", stepLabel)
                        }
                    }
                    history += ChatPromptMessage("assistant", finalContent)
                    history += ChatPromptMessage("user", combinedFeedback.toString().trim())
                    // Adaptive Pacing: ultra-fast on simple tasks (~110ms), slows down on complex tasks / errors (~980ms+)
                    val pacing = AdaptivePacingEngine.computeDecision(
                        userPrompt = userPrompt,
                        toolName = lastToolExecuted,
                        stepNumber = step,
                        recentErrors = recentErrors,
                        userConfiguredDelayMs = stepDelayMs,
                        smartNavStepsCount = parsedTools.size,
                    )
                    AgentEventBus.setAdaptivePacing(pacing)
                    if (pacing.effectiveDelayMs > 0L) {
                        AgentEventBus.statusText.value = if (settings.infiniteSteps) {
                            "Step $step/∞ • ${pacing.badgeText}"
                        } else {
                            "Step $step/$maxSteps • ${pacing.badgeText}"
                        }
                        delay(pacing.effectiveDelayMs)
                    }
                    continue
                }

                val wrapUp = finalContent.ifBlank { "Reached maximum autonomous steps ($maxSteps)." }
                runCatching { repository.updateMessage(msgId, wrapUp, finalThinking, isReport = false) }
                AgentEventBus.setTaskArchetype(TaskArchetype.TASK_COMPLETE, "Finished • Tap to view", morph = 1f)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val friendly = "⚠️ Something went wrong: ${t.message ?: "unexpected error"}"
                assistantMsgId?.let { id ->
                    runCatching { repository.updateMessage(id, friendly, finalThinking, isReport = false) }
                }
                runCatching { onStreamUpdate(friendly, finalThinking) }
                AgentEventBus.setTaskArchetype(TaskArchetype.ERROR_ALERT, t.message?.take(44) ?: "Task error", morph = 1f)
                runCatching { SoundEffectEngine.playErrorThud() }
                runCatching { HapticEngine.errorAlert(context) }
            } finally {
                AgentEventBus.isRunning.value = false
                AgentEventBus.isPaused.value = false
                AgentEventBus.isTakeoverActive.value = false
                AgentEventBus.hidePointer()
            }
        }
        activeJob = job
        job.join()
    }

    private suspend fun executeTool(
        call: ParsedToolCall,
        stepId: Long,
        sessionId: Long = 0L,
        settings: AuroraSettings = AuroraSettings(),
    ): String {
        val acc = AgentAccessibilityService.instance
        val args = call.args
        return when (call.tool) {
            AgentTools.TOOL_GET_SCREEN -> acc?.getScreenStateSummary(region = "all") ?: "Accessibility service not enabled."
            AgentTools.TOOL_INSPECT_PART -> {
                val region = args.optString("region", "bottom")
                acc?.getScreenStateSummary(maxNodes = 65, region = region) ?: "Accessibility service not enabled."
            }
            AgentTools.TOOL_FIND_ELEMENT -> {
                val query = args.optString("query", "").ifBlank { args.optString("text", "") }
                acc?.findElementSummary(query) ?: "Accessibility service not enabled."
            }
            AgentTools.TOOL_FIND_BY_COLOR -> {
                val color = args.optString("color", "blue")
                val region = args.optString("region", "all")
                acc?.findByColorSummary(color, region) ?: "Accessibility service not enabled."
            }
            AgentTools.TOOL_WAIT_FOR_ELEMENT -> {
                if (acc == null) return "Accessibility service not enabled."
                val query = args.optString("query", "").ifBlank { args.optString("text", "") }
                val timeoutMs = args.optLong("timeoutMs", 8000L).coerceIn(500L, 30_000L)
                val intervalMs = args.optLong("intervalMs", 400L).coerceIn(150L, 2000L)
                val deadline = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < deadline) {
                    val found = acc.findNodes(query, limit = 5)
                    if (found.isNotEmpty()) {
                        return "Element '$query' appeared!\n${acc.findElementSummary(query)}"
                    }
                    AgentEventBus.setTaskArchetype(TaskArchetype.VISION_SCAN, "Waiting for \"$query\"...", morph = 1f)
                    delay(intervalMs)
                }
                "Timed out after ${timeoutMs}ms waiting for '$query'."
            }
            AgentTools.TOOL_WAIT -> {
                val dur = args.optLong("durationMs", args.optLong("ms", 1000L)).coerceIn(100L, 30_000L)
                val steps = ((dur + 499L) / 500L).toInt().coerceAtLeast(1)
                var remaining = dur
                for (i in 0 until steps) {
                    val sec = "%.1f".format(remaining / 1000f)
                    AgentEventBus.setTaskArchetype(TaskArchetype.SEARCHING_BROWSING, "Waiting ${sec}s...", morph = 1f)
                    val chunk = remaining.coerceAtMost(500L)
                    delay(chunk)
                    remaining -= chunk
                }
                "Waited ${dur}ms."
            }
            AgentTools.TOOL_CAPTURE_REGION -> {
                AgentEventBus.emitCommand(OverlayCommand(OverlayCommand.Type.TRIGGER_CIRCLE_TO_SEND))
                "Circle-to-Send overlay requested."
            }
            AgentTools.TOOL_TAP_ELEMENT -> {
                val query = args.optString("target", "").ifBlank {
                    args.optString("query", "").ifBlank { args.optString("text", "") }
                }
                val matchIndex = args.optInt("matchIndex", 0)
                val (_, msg) = withContext(Dispatchers.Main) { acc?.tapElement(query, matchIndex) ?: (false to "Accessibility unavailable.") }
                delay(320L)
                msg
            }
            AgentTools.TOOL_TAP -> {
                val x = args.optDouble("x", 0.0).toFloat()
                val y = args.optDouble("y", 0.0).toFloat()
                val holdMs = args.optLong("holdMs", 60L)
                val ok = withContext(Dispatchers.Main) { acc?.tapScreen(x, y, holdMs) ?: false }
                delay(280L)
                if (ok) "Tapped ($x, $y) for ${holdMs}ms." else "Tap failed (Accessibility unavailable)."
            }
            AgentTools.TOOL_DOUBLE_TAP -> {
                val query = args.optString("query", "")
                val ok = withContext(Dispatchers.Main) {
                    if (query.isNotBlank() && acc != null) {
                        val node = acc.findNodes(query, 1).firstOrNull()
                        if (node != null) {
                            val b = android.graphics.Rect().also { node.getBoundsInScreen(it) }
                            acc.doubleTapScreen(b.centerX().toFloat(), b.centerY().toFloat())
                        } else false
                    } else {
                        acc?.doubleTapScreen(args.optDouble("x", 0.0).toFloat(), args.optDouble("y", 0.0).toFloat()) ?: false
                    }
                }
                delay(280L)
                if (ok) "Double-tapped target." else "Double-tap failed."
            }
            AgentTools.TOOL_LONG_PRESS -> {
                val query = args.optString("query", "")
                val dur = args.optLong("durationMs", 650L)
                val ok = withContext(Dispatchers.Main) {
                    if (query.isNotBlank() && acc != null) {
                        val node = acc.findNodes(query, 1).firstOrNull()
                        if (node != null) {
                            val b = android.graphics.Rect().also { node.getBoundsInScreen(it) }
                            acc.longPressScreen(b.centerX().toFloat(), b.centerY().toFloat(), dur)
                        } else false
                    } else {
                        acc?.longPressScreen(args.optDouble("x", 0.0).toFloat(), args.optDouble("y", 0.0).toFloat(), dur) ?: false
                    }
                }
                delay(260L)
                if (ok) "Long-pressed target for ${dur}ms." else "Long-press failed."
            }
            AgentTools.TOOL_SCROLL -> {
                if (acc == null) return "Accessibility service not enabled. Enable it in Settings -> Permissions."
                val dir = args.optString("direction", "DOWN").ifBlank { "DOWN" }
                val amt = args.optDouble("amount", 0.65).toFloat()
                val ok = acc.scrollDirectionAwait(dir, amt)
                delay(280L)
                if (ok) "Scrolled $dir." else "Scroll $dir failed (gesture cancelled)."
            }
            AgentTools.TOOL_SWIPE -> {
                if (acc == null) return "Accessibility service not enabled. Enable it in Settings -> Permissions."
                val dir = args.optString("direction", "").trim().uppercase()
                val hasCoords = args.has("x1") || args.has("y1") || args.has("x2") || args.has("y2")
                val ok = if (dir.isNotEmpty() || !hasCoords) {
                    val mapped = when (dir) {
                        "UP" -> "DOWN"     // swipe finger up -> scroll content down
                        "DOWN" -> "UP"     // swipe finger down -> scroll content up
                        "LEFT" -> "RIGHT"  // swipe finger left -> advance right
                        "RIGHT" -> "LEFT"  // swipe finger right -> move left
                        else -> "DOWN"
                    }
                    acc.scrollDirectionAwait(mapped, args.optDouble("amount", 0.65).toFloat())
                } else {
                    val (sw, sh) = acc.getRealScreenDimensions()
                    val x1 = args.optDouble("x1", sw * 0.5).toFloat()
                    val y1 = args.optDouble("y1", sh * 0.68).toFloat()
                    val x2 = args.optDouble("x2", sw * 0.5).toFloat()
                    val y2 = args.optDouble("y2", sh * 0.32).toFloat()
                    val dur = args.optLong("durationMs", 320L)
                    acc.swipeScreenAwait(x1, y1, x2, y2, dur)
                }
                delay(260L)
                if (ok) "Swiped successfully${if (dir.isNotEmpty()) " ($dir)" else ""}." else "Swipe failed (gesture cancelled)."
            }
            AgentTools.TOOL_DRAG_AND_DROP -> {
                val x1 = args.optDouble("x1", 200.0).toFloat()
                val y1 = args.optDouble("y1", 1200.0).toFloat()
                val x2 = args.optDouble("x2", 800.0).toFloat()
                val y2 = args.optDouble("y2", 1200.0).toFloat()
                val hold = args.optLong("holdMs", 250L)
                val dur = args.optLong("durationMs", 550L)
                val ok = withContext(Dispatchers.Main) { acc?.dragAndDrop(x1, y1, x2, y2, hold, dur) ?: false }
                delay(380L)
                if (ok) "Dragged ($x1,$y1) -> ($x2,$y2)." else "Drag-and-drop failed."
            }
            AgentTools.TOOL_SMART_NAVIGATE -> {
                if (acc == null) return "Accessibility service not enabled. Enable it in Settings -> Permissions."
                val plan = SmartNavigator.compilePlan(args)
                val pacing = AdaptivePacingEngine.computeDecision(
                    userPrompt = plan.goal,
                    toolName = AgentTools.TOOL_SMART_NAVIGATE,
                    stepNumber = 1,
                    recentErrors = 0,
                    userConfiguredDelayMs = settings.stepDelayMs,
                    smartNavStepsCount = plan.steps.size,
                )
                AgentEventBus.setAdaptivePacing(pacing)
                SmartNavigator.execute(context, acc, plan)
            }
            AgentTools.TOOL_SCREEN_MAP -> {
                if (acc == null) return "Accessibility service not enabled."
                val inputs = acc.listAllTextBoxesSummary()
                val buttons = acc.getElementsByKindSummary("buttons", "all")
                val texts = acc.getElementsByKindSummary("texts", "all")
                buildString {
                    appendLine("8B PRECISION SCREEN MAP (pkg=${AgentEventBus.activePackage.value.ifBlank { "unknown" }}):")
                    appendLine("[INPUTS @tN]\n${inputs.take(900)}")
                    appendLine("[BUTTONS #uXXXXXXXX]\n${buttons.take(1200)}")
                    appendLine("[TEXTS]\n${texts.take(700)}")
                    appendLine("TIP: Tap exact #uXXXXXXXX via click_by_uid, type into @tN via type_text, or finish all steps in 1 call via smart_navigate.")
                }
            }
            AgentTools.TOOL_WHATSAPP_ACTION -> {
                val action = args.optString("action", "send_message")
                val contact = args.optString("contact", args.optString("name", ""))
                val phone = args.optString("phone", args.optString("number", ""))
                val message = args.optString("message", args.optString("text", args.optString("msg", "")))
                val query = args.optString("query", "")
                val plan = WhatsAppToolkit.buildPlan(action, contact, phone, message, query)
                if (acc == null) {
                    val url = if (phone.isNotBlank() || action.contains("link", true)) {
                        WhatsAppToolkit.buildDirectChatUrl(phone, message)
                    } else null
                    if (url != null) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                        "Opened WhatsApp direct link: $url"
                    } else {
                        "Accessibility not enabled; prepared WhatsApp plan (${plan.steps.size} steps)."
                    }
                } else {
                    SmartNavigator.execute(context, acc, plan)
                }
            }
            AgentTools.TOOL_LIST_NAV_TOOLKITS -> {
                val query = args.optString("query", "")
                val category = args.optString("category", "").ifBlank { null }
                val hits = NavigationToolkitsCatalog.search(query, category, limit = 25)
                val megaCount = MegaNavToolRegistry.totalToolCount
                if (hits.isEmpty()) "No matching nav toolkits for '$query' (125 app toolkits • $megaCount executable nav tools)."
                else "Nav Toolkits (${NavigationToolkitsCatalog.totalToolkitCount} apps • $megaCount tools):\n" +
                    hits.joinToString("\n") { tk ->
                        "${tk.id} [${tk.category}] ${tk.name} — recipes: ${tk.recipes.take(4).joinToString(",") { it.id }}"
                    }
            }
            AgentTools.TOOL_RUN_NAV_TOOLKIT -> {
                val tkRef = args.optString("toolkit", args.optString("id", args.optString("app", "")))
                val recipeRef = args.optString("recipe", args.optString("action", ""))
                val customText = args.optString("text", args.optString("query", ""))
                val tk = NavigationToolkitsCatalog.resolveToolkit(tkRef)
                    ?: return "Nav toolkit '$tkRef' not found. Use list_nav_toolkits first."
                val recipeObj = tk.recipes.firstOrNull {
                    it.id.equals(recipeRef, true) || it.label.contains(recipeRef, true)
                } ?: tk.recipes.firstOrNull()
                    ?: return "Toolkit '${tk.name}' has no recipes."
                val recipeArgs = NavigationToolkitsCatalog.buildRecipeArgs(tk, recipeObj, customText)
                if (acc == null) return "Accessibility not enabled; resolved ${tk.name} recipe '${recipeObj.id}'."
                SmartNavigator.execute(context, acc, SmartNavigator.compilePlan(recipeArgs))
            }
            AgentTools.TOOL_DRAW_CANVAS -> {
                val title = args.optString("title", "Omni Sketch Canvas").ifBlank { "Omni Sketch Canvas" }
                val subtitle = args.optString("subtitle", "Live illustration • Drag to draw on top")
                val bg = args.optString("background", "#090D16").ifBlank { "#090D16" }
                val cmds = BlobMorphHelpers.parseDrawCommands(args)
                val payload = BlobCanvasPayload(
                    title = title,
                    subtitle = subtitle,
                    backgroundHex = bg,
                    commands = if (cmds.isNotEmpty()) cmds else BlobMorphHelpers.starterCanvasPayload().commands,
                )
                AgentEventBus.showDrawCanvas(payload)
                "Morphed Omni blob into half-screen Drawing Canvas '$title' with ${payload.commands.size} vector element(s)."
            }
            AgentTools.TOOL_ASK_USER -> {
                val question = args.optString("question", args.optString("prompt", "How would you like to proceed?")).ifBlank { "How would you like to proceed?" }
                val detail = args.optString("detail", "")
                val options = BlobMorphHelpers.parseAskOptions(args)
                val allowFreeText = args.optBoolean("allowFreeText", true)
                val deferred = CompletableDeferred<String>()
                AgentEventBus.showAskUser(
                    BlobAskUserPayload(
                        id = UUID.randomUUID().toString(),
                        question = question,
                        detail = detail,
                        options = options,
                        allowFreeText = allowFreeText,
                        answerDeferred = deferred,
                    ),
                )
                AgentEventBus.setTaskArchetype(TaskArchetype.APPROVAL_GATE, "Waiting for your answer…", morph = 1f)
                val answer = deferred.await()
                if (answer.isBlank()) "User dismissed the question without replying."
                else "User answered: $answer"
            }
            AgentTools.TOOL_LIST_TEXT_BOXES -> {
                acc?.listAllTextBoxesSummary() ?: "Accessibility service not enabled."
            }
            AgentTools.TOOL_TAP_TEXT_BOX -> {
                val target = args.optString("target", "").ifBlank {
                    args.optString("targetQuery", "").ifBlank { args.optString("query", "") }
                }
                val (_, msg) = withContext(Dispatchers.Main) {
                    acc?.tapTextBox(target) ?: (false to "Accessibility unavailable.")
                }
                delay(180L)
                msg
            }
            AgentTools.TOOL_GET_ELEMENTS_BY_KIND -> {
                val kind = args.optString("kind", "all")
                val zone = args.optString("zone", "all")
                acc?.getElementsByKindSummary(kind, zone) ?: "Accessibility service not enabled."
            }
            AgentTools.TOOL_CLICK_BY_UID -> {
                val uid = args.optString("uid", "")
                val action = args.optString("action", "tap")
                val (_, msg) = withContext(Dispatchers.Main) {
                    acc?.clickByUid(uid, action) ?: (false to "Accessibility unavailable.")
                }
                delay(200L)
                msg
            }
            AgentTools.TOOL_SEARCH_NAV_TOOLS -> {
                val q = args.optString("query", "")
                val cat = args.optString("category", "").ifBlank { null }
                val limit = args.optInt("limit", 15).coerceIn(1, 40)
                val hits = NavigationToolCatalog.search(q, cat, limit)
                if (hits.isEmpty()) "No matching navigation tools for '$q' (total=${NavigationToolCatalog.totalToolCount})."
                else "Nav Tools (${NavigationToolCatalog.totalToolCount} total):\n" +
                    hits.joinToString("\n") { "${it.id} | ${it.name} — ${it.description}" }
            }
            AgentTools.TOOL_EXEC_NAV_TOOL -> {
                val id = args.optString("id", "")
                val spec = NavigationToolCatalog.resolve(id)
                    ?: return "Navigation tool '$id' not found. Use search_nav_tools first."
                val uid = args.optString("uid", "")
                when (spec.action) {
                    NavActionKind.GET_BY_KIND -> acc?.getElementsByKindSummary(spec.kindFilter, spec.zone)
                        ?: "Accessibility unavailable."
                    NavActionKind.CLICK_BY_UID -> withContext(Dispatchers.Main) {
                        acc?.clickByUid(uid, "tap")?.second ?: "Accessibility unavailable."
                    }
                    NavActionKind.DOUBLE_TAP_BY_UID -> withContext(Dispatchers.Main) {
                        acc?.clickByUid(uid, "double_tap")?.second ?: "Accessibility unavailable."
                    }
                    NavActionKind.LONG_PRESS_BY_UID -> withContext(Dispatchers.Main) {
                        acc?.clickByUid(uid, "long_press")?.second ?: "Accessibility unavailable."
                    }
                    NavActionKind.FOCUS_BY_UID -> withContext(Dispatchers.Main) {
                        acc?.clickByUid(uid, "focus")?.second ?: "Accessibility unavailable."
                    }
                    else -> acc?.getElementsByKindSummary(spec.kindFilter, spec.zone) ?: "Accessibility unavailable."
                }
            }
            AgentTools.TOOL_TYPE -> {
                val txt = args.optString("text", "")
                val clearFirst = args.optBoolean("clearFirst", false)
                val targetQuery = args.optString("targetQuery", "")
                val submit = args.optBoolean("submit", false)
                val (_, msg) = withContext(Dispatchers.Main) {
                    acc?.typeText(txt, clearFirst, targetQuery, submit) ?: (false to "Accessibility unavailable.")
                }
                delay(if (submit) 600L else 200L)
                msg
            }
            AgentTools.TOOL_CLEAR_TEXT -> {
                val targetQuery = args.optString("targetQuery", "")
                val ok = withContext(Dispatchers.Main) { acc?.clearText(targetQuery) ?: false }
                if (ok) "Cleared text field." else "No editable field found."
            }
            AgentTools.TOOL_PRESS_ENTER -> {
                val (_, msg) = withContext(Dispatchers.Main) { acc?.pressEnter() ?: (false to "Accessibility unavailable.") }
                delay(500L)
                msg
            }
            AgentTools.TOOL_SET_CLIPBOARD -> {
                val txt = args.optString("text", "")
                withContext(Dispatchers.Main) {
                    runCatching {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Omni", txt))
                        "Copied ${txt.length} chars to clipboard."
                    }.getOrElse { "Clipboard error: ${it.message}" }
                }
            }
            AgentTools.TOOL_GET_CLIPBOARD -> withContext(Dispatchers.Main) {
                runCatching {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    if (clip.isBlank()) "Clipboard is empty." else clip.take(2000)
                }.getOrElse { "Clipboard read failed: ${it.message}" }
            }
            AgentTools.TOOL_KEY -> {
                val key = args.optString("key", "BACK")
                val ok = withContext(Dispatchers.Main) { acc?.pressKey(key) ?: false }
                delay(320L)
                if (ok) "Pressed $key." else "Key $key failed."
            }
            AgentTools.TOOL_OPEN_APP -> {
                val target = args.optString("packageName", "").ifBlank { args.optString("appName", "") }
                val ok = acc?.openApp(target) ?: openAppFallback(target)
                if (!ok) return "Could not open '$target'."
                // Auto-settle delay + fresh numbered screen snapshot so model skips wasted get_screen/scroll loops!
                delay(1150L)
                val fresh = acc?.getScreenStateSummary(maxNodes = 70, region = "all")
                if (fresh != null) "Opened $target. Current screen:\n$fresh" else "Opened $target."
            }
            AgentTools.TOOL_LIST_APPS -> {
                val filter = args.optString("filter", "")
                acc?.listInstalledApps(filter) ?: listAppsFallback(filter)
            }
            AgentTools.TOOL_OPEN_URL -> {
                val raw = args.optString("url", "").trim()
                val clean = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
                val opened = runCatching {
                    val i = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(i)
                    true
                }.getOrDefault(false)
                if (!opened) return "Could not open URL: $clean"
                delay(1250L)
                val fresh = acc?.getScreenStateSummary(maxNodes = 65, region = "all")
                if (fresh != null) "Opened URL: $clean\n$fresh" else "Opened URL: $clean"
            }
            AgentTools.TOOL_SET_VOLUME -> {
                val streamName = args.optString("stream", "media").lowercase()
                val pct = args.optInt("levelPercent", 50).coerceIn(0, 100)
                runCatching {
                    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val stream = when (streamName) {
                        "ring" -> AudioManager.STREAM_RING
                        "alarm" -> AudioManager.STREAM_ALARM
                        "notification" -> AudioManager.STREAM_NOTIFICATION
                        else -> AudioManager.STREAM_MUSIC
                    }
                    val max = am.getStreamMaxVolume(stream)
                    val target = (max * pct / 100f).toInt().coerceIn(0, max)
                    am.setStreamVolume(stream, target, 0)
                    "Set $streamName volume to $pct% ($target/$max)."
                }.getOrElse { "Volume change failed: ${it.message}" }
            }
            AgentTools.TOOL_SAVE_MEMORY -> {
                val content = args.optString("content", "").trim()
                val cat = args.optString("category", "Preference").ifBlank { "Preference" }
                if (content.isBlank()) "Memory content was empty."
                else {
                    repository.addMemory(content, cat)
                    "Saved memory: $content"
                }
            }
            AgentTools.TOOL_SHELL -> {
                val cmd = args.optString("command", "")
                val res = shell.execute(cmd, timeoutSeconds = 30L)
                "exit=${res.exitCode}${if (res.timedOut) " (timeout)" else ""}\n${res.output.take(3000)}"
            }
            AgentTools.TOOL_FETCH_URL -> {
                val url = args.optString("url", "")
                client.fetchReadableUrl(url).getOrElse { "Fetch error: ${it.message}" }
            }
            AgentTools.TOOL_SCHEDULE -> {
                val prompt = args.optString("prompt", "Scheduled check-in")
                val delayMin = args.optLong("delayMinutes", 60L).coerceAtLeast(1L)
                val triggerAt = System.currentTimeMillis() + delayMin * 60_000L
                val id = repository.addCheckIn(
                    ScheduledCheckInEntity(prompt = prompt, triggerAtMillis = triggerAt),
                )
                CheckInScheduler.schedule(context, id, prompt, triggerAt)
                "Scheduled check-in #$id in $delayMin minutes."
            }
            AgentTools.TOOL_READ_PIXEL -> {
                val x = args.optInt("x", 0)
                val y = args.optInt("y", 0)
                val px = acc?.readPixelColorArgb(x, y)
                    ?: return "Pixel read requires Android 11+ Accessibility screenshot access."
                val hex = "#%06X".format(0xFFFFFF and px)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                "Pixel ($x, $y) = $hex (R=$r, G=$g, B=$b)"
            }
            AgentTools.TOOL_TRIPLE_TAP -> {
                val ok = withContext(Dispatchers.Main) {
                    acc?.tripleTapScreen(args.optDouble("x", 540.0).toFloat(), args.optDouble("y", 1100.0).toFloat()) ?: false
                }
                delay(320L)
                if (ok) "Triple-tapped screen." else "Triple-tap failed."
            }
            AgentTools.TOOL_PINCH_ZOOM -> {
                val scale = args.optDouble("scale", 1.6).toFloat()
                val cx = if (args.has("cx")) args.optDouble("cx").toFloat() else null
                val cy = if (args.has("cy")) args.optDouble("cy").toFloat() else null
                val ok = withContext(Dispatchers.Main) { acc?.pinchZoom(scale, cx, cy) ?: false }
                delay(420L)
                if (ok) "Performed pinch zoom (scale=$scale)." else "Pinch zoom failed."
            }
            AgentTools.TOOL_ROTATE_GESTURE -> {
                val angle = args.optDouble("angleDeg", 45.0).toFloat()
                val cx = if (args.has("cx")) args.optDouble("cx").toFloat() else null
                val cy = if (args.has("cy")) args.optDouble("cy").toFloat() else null
                val ok = withContext(Dispatchers.Main) { acc?.rotateGesture(angle, cx, cy) ?: false }
                delay(460L)
                if (ok) "Rotated gesture by ${angle}°." else "Rotate gesture failed."
            }
            AgentTools.TOOL_MULTI_TOUCH -> {
                val arr = args.optJSONArray("strokes") ?: return "Missing strokes array."
                val strokes = mutableListOf<List<Pair<Float, Float>>>()
                for (i in 0 until arr.length()) {
                    val sArr = arr.optJSONArray(i) ?: continue
                    val pts = mutableListOf<Pair<Float, Float>>()
                    for (j in 0 until sArr.length()) {
                        val pt = sArr.optJSONObject(j)
                        if (pt != null) {
                            pts += pt.optDouble("x", 540.0).toFloat() to pt.optDouble("y", 1100.0).toFloat()
                        }
                    }
                    if (pts.isNotEmpty()) strokes += pts
                }
                val dur = args.optLong("durationMs", 340L)
                val gameMode = args.optBoolean("gameReticle", false)
                val ok = withContext(Dispatchers.Main) {
                    acc?.multiTouchStrokes(strokes, durationMs = dur, gameReticle = gameMode) ?: false
                }
                delay(dur + 80L)
                if (ok) "Executed ${strokes.size}-finger multi-touch gesture." else "Multi-touch failed."
            }
            AgentTools.TOOL_DRAW_VECTOR -> {
                val shape = args.optString("shape", "circle")
                val (sw, sh) = acc?.getRealScreenDimensions() ?: (1080 to 2400)
                val cx = args.optDouble("x", sw * 0.5).toFloat()
                val cy = args.optDouble("y", sh * 0.5).toFloat()
                val sz = args.optDouble("size", 280.0).toFloat()
                val pts = ToolkitCoreLogic.buildShapePoints(shape, cx, cy, sz)
                val ok = withContext(Dispatchers.Main) { acc?.drawPolyline(pts, durationMs = 560L) ?: false }
                delay(620L)
                if (ok) "Drew $shape (${pts.size} vertices) centered at ($cx,$cy)." else "Vector draw failed."
            }
            AgentTools.TOOL_BATCH_ACTIONS -> {
                val actions = args.optJSONArray("actions") ?: return "Missing actions array."
                val results = mutableListOf<String>()
                for (i in 0 until actions.length().coerceAtMost(20)) {
                    val item = actions.optJSONObject(i) ?: continue
                    val sub = AgentTools.parseToolCall(item.toString()) ?: continue
                    results += "${i + 1}. ${sub.tool}: ${executeTool(sub, stepId, sessionId, settings).take(120)}"
                }
                results.joinToString("\n")
            }
            AgentTools.TOOL_SAVE_POCKET -> {
                val title = args.optString("title", "Saved snippet").ifBlank { "Saved snippet" }
                val content = args.optString("content", "")
                val type = args.optString("type", "note")
                repository.addPocketItem(title, content, type, args.optString("tags", ""))
                "Stashed '$title' in Omni Pocket."
            }
            AgentTools.TOOL_LIST_TOOLKITS -> {
                val family = args.optString("family", "").ifBlank { null }
                val items = ToolkitRegistry.listToolkits(family)
                buildString {
                    appendLine("Total toolkits: ${ToolkitRegistry.totalToolkitCount} (${ToolkitRegistry.totalVariantCount} variants)")
                    items.take(40).forEach { tk ->
                        appendLine("- ${tk.id} [${tk.familyName}] ${tk.name} (${tk.toolCount} tools)")
                    }
                    if (items.size > 40) appendLine("...and ${items.size - 40} more. Filter by family or use search_tools.")
                }.trim()
            }
            AgentTools.TOOL_SEARCH_TOOLS -> {
                val query = args.optString("query", "")
                val family = args.optString("family", "").ifBlank { null }
                val limit = args.optInt("limit", 12).coerceIn(1, 30)
                val hits = ToolkitRegistry.searchTools(query, family, limit)
                if (hits.isEmpty()) "No matching tools found for '$query'."
                else hits.joinToString("\n") { h ->
                    val v = h.variant
                    "${v.id} | ${v.name} (${v.toolkitName}) — score=${h.score} | ${v.description.take(80)}"
                }
            }
            AgentTools.TOOL_DESCRIBE_TOOL -> {
                val id = args.optString("id", "")
                val v = ToolkitRegistry.resolveVariant(id) ?: return "Tool variant '$id' not found."
                "ID: ${v.id}\nName: ${v.name}\nToolkit: ${v.toolkitId}\nExecutor: ${v.executor}\nAction: ${v.actionKey}\nDefaults: ${v.defaultParams}\nAliases: ${v.aliases.joinToString(", ")}"
            }
            AgentTools.TOOL_EXEC_TOOLKIT -> {
                val id = args.optString("id", "")
                val v = ToolkitRegistry.resolveVariant(id) ?: return "Tool variant '$id' not found."
                ToolkitExecutors.execute(context, v, args) { action, params ->
                    val (sw, sh) = acc?.getRealScreenDimensions() ?: (1080 to 2400)
                    when (v.executor) {
                        com.example.toolkits.ExecutorKind.DRAW_VECTOR -> {
                            val pts = ToolkitCoreLogic.buildShapePoints(
                                shape = action,
                                cx = params["x"]?.toFloatOrNull() ?: (sw * 0.5f),
                                cy = params["y"]?.toFloatOrNull() ?: (sh * 0.5f),
                                sizePx = params["size"]?.toFloatOrNull() ?: 260f,
                            )
                            val ok = acc?.drawPolyline(pts) ?: false
                            if (ok) "Drew vector ${v.name}." else "Drawing ready (${pts.size} points; enable Accessibility to draw live)."
                        }
                        com.example.toolkits.ExecutorKind.CANVA_GESTURE,
                        com.example.toolkits.ExecutorKind.MULTI_TOUCH -> {
                            val ok = if (action.contains("rotate")) acc?.rotateGesture(45f) ?: false
                            else acc?.pinchZoom(if (action.contains("out")) 0.65f else 1.5f) ?: false
                            if (ok) "Performed ${v.name}." else "Multi-touch gesture ready (enable Accessibility)."
                        }
                        com.example.toolkits.ExecutorKind.GAMING_CONTROL -> {
                            val (left, right) = ToolkitCoreLogic.buildDualStickStrokes(
                                sw, sh,
                                moveAngleDeg = params["moveAngle"]?.toFloatOrNull() ?: 0f,
                                aimAngleDeg = params["aimAngle"]?.toFloatOrNull() ?: -20f,
                            )
                            val ok = acc?.multiTouchStrokes(listOf(left, right), durationMs = 280L, label = v.name, gameReticle = true) ?: false
                            if (ok) "Executed gaming dual-stick control: ${v.name}." else "Gaming gesture prepared (enable Accessibility)."
                        }
                        else -> "Executed ${v.name}."
                    }
                }
            }
            AgentTools.TOOL_CREATE_CUSTOM_TOOLKIT -> {
                val name = args.optString("name", "My Custom Toolkit")
                val desc = args.optString("description", "")
                val icon = args.optString("icon", "auto_awesome")
                val id = repository.createOrGetCustomToolkit(name, desc, icon)
                "Created custom toolkit '$name' (id=$id)."
            }
            AgentTools.TOOL_CREATE_CUSTOM_TOOL -> {
                val tkName = args.optString("toolkitName", args.optString("toolkitId", "Custom Automations"))
                val tkId = tkName.toLongOrNull() ?: repository.createOrGetCustomToolkit(tkName)
                val name = args.optString("name", "Custom Tool")
                val desc = args.optString("description", "")
                val scriptJson = args.optString("scriptJson", "").ifBlank {
                    CustomToolDslEngine.buildPixelColorTriggerTemplate()
                }
                val loopEnabled = args.optBoolean("loopEnabled", false)
                val appPkg = args.optString("appPackage", "")
                val maxTicks = args.optInt("maxTicks", 120).coerceIn(1, 1000)
                val intervalMs = args.optLong("intervalMs", 1500L).coerceIn(350L, 60_000L)
                val toolId = repository.createCustomTool(
                    CustomToolEntity(
                        toolkitId = tkId,
                        name = name,
                        description = desc,
                        scriptJson = scriptJson,
                        loopEnabled = loopEnabled,
                        appPackage = appPkg,
                        loopIntervalMs = intervalMs,
                        maxTicks = maxTicks,
                    ),
                )
                "Created custom tool '$name' (id=$toolId, loop=$loopEnabled)."
            }
            AgentTools.TOOL_RUN_CUSTOM_TOOL -> {
                val ref = args.optString("toolId", args.optString("name", ""))
                val tool = repository.getCustomTool(ref) ?: return "Custom tool '$ref' not found."
                val report = CustomScriptRuntime.runOnce(context, repository, tool)
                "Ran '${tool.name}': matched=${report.matchedCondition}, actions=${report.actionsRun}. ${report.logs.joinToString("; ")}"
            }
            AgentTools.TOOL_TOGGLE_SCRIPT_LOOP -> {
                val ref = args.optString("toolId", args.optString("name", ""))
                val enabled = args.optBoolean("enabled", true)
                val tool = repository.getCustomTool(ref) ?: return "Custom tool '$ref' not found."
                repository.setCustomToolLoopEnabled(tool.id, enabled)
                if (enabled) {
                    CustomScriptRuntime.startLoop(context, repository, tool.copy(loopEnabled = true))
                    "Started loop for '${tool.name}'."
                } else {
                    CustomScriptRuntime.stop(tool.id)
                    "Stopped loop for '${tool.name}'."
                }
            }
            AgentTools.TOOL_STOP_SCRIPT_LOOP -> {
                val ref = args.optString("toolId", "").trim()
                if (ref.isEmpty()) {
                    CustomScriptRuntime.stopAll()
                    "Stopped all running script loops."
                } else {
                    val id = ref.toLongOrNull() ?: repository.getCustomTool(ref)?.id ?: return "Script '$ref' not found."
                    CustomScriptRuntime.stop(id)
                    "Stopped script #$id."
                }
            }
            AgentTools.TOOL_LIST_CUSTOM_TOOLS -> {
                val tools = repository.getAllCustomTools()
                if (tools.isEmpty()) "No custom tools created yet."
                else tools.joinToString("\n") { t ->
                    "#${t.id} ${t.name} [loop=${CustomScriptRuntime.isRunning(t.id)}, runs=${t.runCount}] — ${t.description.take(80)}"
                }
            }
            AgentTools.TOOL_DELETE_CUSTOM_TOOL -> {
                val ref = args.optString("toolId", args.optString("name", ""))
                val tool = repository.getCustomTool(ref) ?: return "Custom tool '$ref' not found."
                CustomScriptRuntime.stop(tool.id)
                repository.deleteCustomTool(tool.id)
                "Deleted custom tool '${tool.name}'."
            }
            // ==================== v2.1.0 Workspace File Making, Code Execution & Game Maker ====================
            AgentTools.TOOL_CREATE_FILE -> {
                val path = args.optString("path", "notes/output.txt")
                val content = args.optString("content", "")
                val res = WorkspaceSandbox.writeFile(context, path, content, append = false)
                res.fold(
                    onSuccess = { f ->
                        if (path.endsWith(".html", ignoreCase = true) && args.optBoolean("openPlayer", false)) {
                            AgentEventBus.openGamePlayer(path.substringAfterLast('/'), content)
                        }
                        "Created file '$path' (${f.length()} bytes) in Aurora Workspace."
                    },
                    onFailure = { "File write failed: ${it.message}" },
                )
            }
            AgentTools.TOOL_READ_FILE -> {
                val path = args.optString("path", "")
                WorkspaceSandbox.readFile(context, path).getOrElse { "Read failed: ${it.message}" }.take(6000)
            }
            AgentTools.TOOL_APPEND_FILE -> {
                val path = args.optString("path", "notes/output.txt")
                val content = args.optString("content", "")
                WorkspaceSandbox.writeFile(context, path, content, append = true).fold(
                    onSuccess = { f -> "Appended to '$path' (${f.length()} bytes total)." },
                    onFailure = { "Append failed: ${it.message}" },
                )
            }
            AgentTools.TOOL_LIST_FILES -> {
                val sub = args.optString("subDir", "")
                val files = WorkspaceSandbox.listFiles(context, sub)
                if (files.isEmpty()) "Aurora Workspace is empty. Use create_file or create_game to add files."
                else files.joinToString("\n") { f ->
                    val kind = if (f.isHtmlGame) "GAME/WEB" else "FILE"
                    "[$kind] ${f.relativePath} (${f.sizeBytes} bytes)"
                }
            }
            AgentTools.TOOL_DELETE_FILE -> {
                val path = args.optString("path", "")
                if (WorkspaceSandbox.deleteFile(context, path)) "Deleted '$path'." else "Could not delete '$path'."
            }
            AgentTools.TOOL_RUN_CODE -> {
                val t0 = System.currentTimeMillis()
                val lang = args.optString("language", "javascript")
                val code = args.optString("code", "")
                val title = args.optString("title", "Aurora Code Console")
                val showCanvas = args.optBoolean("showCanvas", true)
                val openPlayer = args.optBoolean("openPlayer", false)
                val pyOrMath = BlobMorphHelpers.evaluateSafePythonOrMath(lang, code)
                val out = pyOrMath ?: WorkspaceSandbox.executeSafeSnippet(lang, code)
                val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                if (showCanvas) {
                    AgentEventBus.showCodeExec(
                        BlobCodeExecPayload(
                            title = title,
                            language = lang,
                            code = code,
                            output = out,
                            isRunning = false,
                            success = !out.startsWith("Error", true),
                            elapsedMs = elapsed,
                        ),
                    )
                }
                if (openPlayer && code.contains("<", ignoreCase = true)) {
                    val wrapped = if (code.contains("<html", true) || code.contains("<!doctype", true)) code
                    else "<!doctype html><html><body style='background:#05070E;color:#fff;font-family:system-ui'>$code</body></html>"
                    AgentEventBus.openGamePlayer(title, wrapped)
                }
                out
            }
            AgentTools.TOOL_CREATE_GAME -> {
                val title = args.optString("title", "Aurora Arcade Game").ifBlank { "Aurora Arcade Game" }
                val genre = args.optString("genre", "snake")
                val providedHtml = args.optString("html", "")
                val html = if (providedHtml.contains("<canvas", true) || providedHtml.contains("<script", true)) {
                    providedHtml
                } else {
                    WorkspaceSandbox.buildStarterGameHtml(genre, title)
                }
                val slug = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "game" }
                val path = args.optString("path", "games/$slug.html").ifBlank { "games/$slug.html" }
                val written = WorkspaceSandbox.writeFile(context, path, html)
                if (written.isFailure) return "Game creation failed: ${written.exceptionOrNull()?.message}"
                AgentEventBus.openGamePlayer(title, html)
                runCatching {
                    ProactiveNotifier.notifyTaskComplete(
                        context = context,
                        settings = settings,
                        title = "Game Ready: $title",
                        summary = "Saved to $path and launched in Aurora Game Player!",
                        forceNotify = true,
                    )
                }
                "Built & launched playable game '$title' at '$path' (${html.length} bytes). User notified with custom alert sound!"
            }
            AgentTools.TOOL_NOTIFY_USER -> {
                val title = args.optString("title", "Omni Update").ifBlank { "Omni Update" }
                val message = args.optString("message", "Your task is complete!")
                runCatching {
                    ProactiveNotifier.notifyTaskComplete(
                        context = context,
                        settings = settings,
                        title = title,
                        summary = message,
                        forceNotify = true,
                    )
                }
                "Sent notification '$title' with custom message sound."
            }
            AgentTools.TOOL_RESET_CONTEXT -> {
                repository.clearDailyContext()
                "Cleared today's 5,000-char context ledger."
            }
            // ==================== v2.1.0 Chess Engine & Board Tapper ====================
            AgentTools.TOOL_CHESS_BEST_MOVE -> {
                val fen = args.optString("fen", ChessPosition.START_FEN).ifBlank { ChessPosition.START_FEN }
                val depth = args.optInt("depth", 3).coerceIn(1, 4)
                val pos = ChessPosition.fromFen(fen) ?: return "Invalid FEN string: '$fen'"
                val res = ChessEngine.findBestMove(pos, depth)
                ChessEngine.formatEvaluationReport(pos, res)
            }
            AgentTools.TOOL_CHESS_TAP_MOVE -> {
                val moveStr = args.optString("move", "")
                val move = ChessMove.fromUci(moveStr) ?: return "Invalid UCI move '$moveStr' (expected e.g. e2e4)."
                val (sw, sh) = acc?.getRealScreenDimensions() ?: (1080 to 2400)
                val rect = ChessBoardRect(
                    left = args.optDouble("boardLeft", sw * 0.04).toFloat(),
                    top = args.optDouble("boardTop", sh * 0.28).toFloat(),
                    right = args.optDouble("boardRight", sw * 0.96).toFloat(),
                    bottom = args.optDouble("boardBottom", sh * 0.72).toFloat(),
                    whiteAtBottom = args.optBoolean("whiteAtBottom", true),
                )
                val fromSq = "${'a' + move.fromCol}${8 - move.fromRow}"
                val toSq = "${'a' + move.toCol}${8 - move.toRow}"
                val p1 = rect.squareCenter(fromSq) ?: return "Could not locate square $fromSq."
                val p2 = rect.squareCenter(toSq) ?: return "Could not locate square $toSq."
                val ok1 = withContext(Dispatchers.Main) { acc?.tapScreen(p1.first, p1.second, 60L) ?: false }
                delay(240L)
                val ok2 = withContext(Dispatchers.Main) { acc?.tapScreen(p2.first, p2.second, 60L) ?: false }
                delay(280L)
                if (ok1 && ok2) "Played chess move $moveStr ($fromSq -> $toSq)."
                else "Tap move prepared ($fromSq -> $toSq); enable Accessibility to tap live."
            }
            AgentTools.TOOL_CHESS_ANALYZE_SCREEN -> {
                val snap = acc?.getScreenStateSummary(maxNodes = 60, region = "all")
                    ?: "Accessibility not enabled. Provide FEN to chess_best_move."
                "Chess Screen Scan:\n$snap\nTip: Extract the board FEN and call chess_best_move {fen, depth:3}, then chess_tap_move {move}."
            }
            // ==================== v2.1.0 Multi-Model Orchestration & GPT Skydive ====================
            AgentTools.TOOL_ORCHESTRATE_PROMPT -> {
                val role = args.optString("role", "Verifier").ifBlank { "Verifier" }
                val prompt = args.optString("prompt", "")
                val routedSettings = when (role.lowercase()) {
                    "vision" -> settings.copy(model = settings.visionModel.ifBlank { settings.model })
                    "fallback", "verifier" -> settings.copy(
                        baseUrl = settings.fallbackBaseUrl.ifBlank { settings.baseUrl },
                        apiKey = settings.fallbackApiKey.ifBlank { settings.apiKey },
                        model = settings.fallbackModel.ifBlank { settings.model },
                    )
                    else -> settings
                }
                val outBuf = StringBuilder()
                var errTxt: String? = null
                client.streamChat(
                    routedSettings,
                    listOf(
                        ChatPromptMessage("system", "You are the $role specialist model inside Aurora — SpaceWalk Orchestrator. Be concise and exact."),
                        ChatPromptMessage("user", prompt),
                    ),
                ).collect { ev ->
                    when (ev) {
                        is StreamEvent.ContentDelta -> outBuf.append(ev.text)
                        is StreamEvent.Completed -> if (outBuf.isEmpty()) outBuf.append(ev.fullContent)
                        is StreamEvent.Error -> errTxt = ev.message
                        else -> Unit
                    }
                }
                if (errTxt != null) "Orchestration [$role] error: $errTxt"
                else "[$role • ${routedSettings.model}]:\n${outBuf.toString().take(2800)}"
            }
            AgentTools.TOOL_SKYDIVE_ANALYZE -> {
                val snap = acc?.getScreenStateSummary(maxNodes = 80, region = "all")
                    ?: "Accessibility not connected; analyze the active conversation & context."
                val activePkg = AgentEventBus.activePackage.value
                val url = AgentEventBus.activeBrowserUrl.value.orEmpty()
                buildString {
                    appendLine("GPT SKYDIVE CAPTURE:")
                    appendLine("App: ${activePkg.ifBlank { "Unknown" }} | URL: ${url.ifBlank { "none" }}")
                    appendLine(snap)
                    appendLine("Now deliver a 4-layer dive: (1) Overview, (2) Elements & Intent, (3) Risks/Gotchas, (4) Action Plan.")
                }
            }
            else -> {
                val mega = MegaNavToolRegistry.resolve(call.tool)
                if (mega != null) {
                    if (acc == null) {
                        "Accessibility not enabled; resolved MegaNav tool '${mega.name}' (${mega.description})."
                    } else {
                        val target = args.optString("target", args.optString("query", ""))
                        val text = args.optString("text", args.optString("message", ""))
                        val dir = args.optString("direction", "DOWN")
                        val plan = MegaNavToolRegistry.toSmartNavPlan(mega, target, text, dir)
                        SmartNavigator.execute(context, acc, plan)
                    }
                } else {
                    repository.updateStep(stepId, "error", "Unknown action")
                    "Unknown tool: ${call.tool}"
                }
            }
        }
    }

    private fun openAppFallback(packageOrName: String): Boolean = runCatching {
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

    private fun listAppsFallback(filter: String): String = runCatching {
        val pm = context.packageManager
        val q = filter.trim().lowercase()
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(main, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }
            .filter { q.isEmpty() || it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
            .sortedBy { it.first.lowercase() }
            .take(40)
            .joinToString("\n") { "${it.first} -> ${it.second}" }
            .ifBlank { "No matching installed apps found." }
    }.getOrDefault("Unable to list apps.")
}
