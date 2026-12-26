package com.example.agent

import android.graphics.Bitmap
import com.example.motion.AuroraMotionState
import com.example.motion.TaskArchetype
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.CopyOnWriteArrayList

data class PendingApproval(
    val id: String,
    val toolName: String,
    val displayTitle: String,
    val description: String,
    val argsPreview: String,
    val decision: CompletableDeferred<Boolean>,
)

data class ReportPayload(
    val sessionId: Long,
    val title: String,
    val markdown: String,
    val sourceUrl: String? = null,
    val summary: String = "",
    val sourcesCount: Int = 0,
)

enum class PointerAnimMode {
    IDLE_DRIFT,
    TRAVEL,
    TAP,
    DOUBLE_TAP,
    TRIPLE_TAP,
    SWIPE,
    MULTI_TOUCH,
    SCAN,
    PIXEL_WATCH,
    GAME_RETICLE,
}

data class GhostTargetBox(
    val label: String,
    val x: Float,
    val y: Float,
    val radiusPx: Float = 56f,
)

data class PointerTelemetry(
    val visible: Boolean = false,
    val x: Float = 540f,
    val y: Float = 1100f,
    val prevX: Float = 540f,
    val prevY: Float = 1100f,
    val label: String = "",
    val clickPulseId: Long = 0L,
    val clickBurstCount: Int = 1,
    val scrollDirX: Float = 0f,
    val scrollDirY: Float = 0f,
    val scrollWaveId: Long = 0L,
    val isDragging: Boolean = false,
    val mode: PointerAnimMode = PointerAnimMode.IDLE_DRIFT,
    val secondaryVisible: Boolean = false,
    val secondaryX: Float = 540f,
    val secondaryY: Float = 1100f,
    val watchX: Float = -1f,
    val watchY: Float = -1f,
    val gameReticle: Boolean = false,
    val lastMoveAtMs: Long = 0L,
)

data class OverlayCommand(
    val type: Type,
    val text: String? = null,
    val report: ReportPayload? = null,
) {
    enum class Type {
        OPEN_PROMPT,
        START_VOICE,
        RESEARCH_CURRENT_URL,
        TRIGGER_CIRCLE_TO_SEND,
        SHOW_REPORT,
        COLLAPSE_TO_ORB,
        OPEN_MAIN_APP,
        WELCOME_BACK,
    }
}

/**
 * Shared state bridge across MainActivity, FloatingAuroraService, AgentTakeoverOverlay,
 * AgentAccessibilityService, CircleToSendOverlay, ProactiveNotifier, and AuroraTileService.
 */
object AgentEventBus {
    val motionState = MutableStateFlow(AuroraMotionState())
    val statusText = MutableStateFlow("Omni is ready")
    val isRunning = MutableStateFlow(false)
    val isPaused = MutableStateFlow(false)
    val isTakeoverActive = MutableStateFlow(false)
    val pointerPassThrough = MutableStateFlow(false)
    val takeoverInputFocused = MutableStateFlow(false)
    val takeoverDrawerExpanded = MutableStateFlow(false)
    val isOverlayRunning = MutableStateFlow(false)
    val isAccessibilityConnected = MutableStateFlow(false)

    // AI Mouse Pointer + motion blur trail + full-screen scroll wave telemetry
    val pointerState = MutableStateFlow(PointerTelemetry())

    // Dynamic Island (Apple-style aurora pill) state + idle tracking
    val dynamicIslandActive = MutableStateFlow(false)
    val lastUserInteractionMs = MutableStateFlow(System.currentTimeMillis())

    // Ghost Rehearsal preview boxes (dry-run before executing)
    val ghostRehearsalTargets = MutableStateFlow<List<GhostTargetBox>>(emptyList())

    // Full-screen Voice Stage visibility & manual STT fallback banner trigger
    val voiceStageVisible = MutableStateFlow(false)
    val manualFallbackRequested = MutableStateFlow(false)

    // Live wake-word state label for Settings diagnostics
    val wakeStatusLabel = MutableStateFlow("Off")

    // Mid-task Follow-Up Prompt FIFO Queue (never cancels running task!)
    private val _queuedFollowUps = MutableStateFlow<List<String>>(emptyList())
    val queuedFollowUps: StateFlow<List<String>> = _queuedFollowUps.asStateFlow()

    // Cached short handles -> center coordinates for color matches (@c1, @c2, ...)
    val colorHandles = CopyOnWriteArrayList<ColorRegionMatch>()

    // Split Island secondary background task indicator
    val secondaryTaskActive = MutableStateFlow(false)
    val secondaryTaskLabel = MutableStateFlow("")

    // Live context detected by AgentAccessibilityService
    val activePackage = MutableStateFlow("")
    val activeBrowserUrl = MutableStateFlow<String?>(null)

    // Pending approval gate (shown on floating pill AND lock-screen notification)
    val pendingApproval = MutableStateFlow<PendingApproval?>(null)

    // Captured Circle-to-Send region
    val capturedBitmap = MutableStateFlow<Bitmap?>(null)
    val capturedImageBase64 = MutableStateFlow<String?>(null)

    // Latest completed report ready for full-screen morph
    val latestReport = MutableStateFlow<ReportPayload?>(null)

    // Away-mode unread queue summary for "Welcome Back" choreography
    val awayUnreadCount = MutableStateFlow(0)
    val awayLastSummary = MutableStateFlow("")

    // Active HTML5 game / web app to open in full-screen sandboxed GamePlayerModal (title to html)
    val activeGameToPlay = MutableStateFlow<Pair<String, String>?>(null)

    // Active Blob worn over other apps (either classic Omni or ANY orchestrated/project/vault Blob!)
    val activeOverlayBlobSeed = MutableStateFlow(0L)
    val activeOverlayBlobName = MutableStateFlow("Omni")
    val activeOverlayBlobJob = MutableStateFlow("Lead Orchestrator")
    val activeOverlayBlobCustom = MutableStateFlow(false)

    // Morphing half-screen Blob surfaces (Drawing Canvas, Code Execution Console, Interactive Q&A)
    val blobMorphMode = MutableStateFlow(BlobMorphMode.NONE)
    val blobCanvasPayload = MutableStateFlow<BlobCanvasPayload?>(null)
    val blobCodeExecPayload = MutableStateFlow<BlobCodeExecPayload?>(null)
    val blobAskUserPayload = MutableStateFlow<BlobAskUserPayload?>(null)

    // Live Adaptive Pacing telemetry
    val activePacingBadge = MutableStateFlow("Turbo • 110ms")
    val activePacingDelayMs = MutableStateFlow(110L)

    fun showDrawCanvas(payload: BlobCanvasPayload) {
        blobCanvasPayload.value = payload
        blobMorphMode.value = BlobMorphMode.DRAW_CANVAS
        touchInteraction()
    }

    fun showCodeExec(payload: BlobCodeExecPayload) {
        blobCodeExecPayload.value = payload
        blobMorphMode.value = BlobMorphMode.CODE_EXEC
        touchInteraction()
    }

    fun showAskUser(payload: BlobAskUserPayload) {
        blobAskUserPayload.value = payload
        blobMorphMode.value = BlobMorphMode.ASK_USER
        touchInteraction()
    }

    fun submitAskUserAnswer(answer: String) {
        val current = blobAskUserPayload.value
        blobAskUserPayload.value = null
        if (blobMorphMode.value == BlobMorphMode.ASK_USER) {
            blobMorphMode.value = BlobMorphMode.NONE
        }
        current?.answerDeferred?.complete(answer.trim())
    }

    fun dismissBlobMorph() {
        val current = blobAskUserPayload.value
        if (current != null) {
            blobAskUserPayload.value = null
            current.answerDeferred?.complete("")
        }
        blobMorphMode.value = BlobMorphMode.NONE
    }

    fun setAdaptivePacing(decision: PacingDecision) {
        activePacingBadge.value = decision.badgeText
        activePacingDelayMs.value = decision.effectiveDelayMs
    }

    fun setOverlayBlob(seed: Long, name: String, job: String, custom: Boolean = true) {
        activeOverlayBlobSeed.value = seed
        activeOverlayBlobName.value = name.ifBlank { "Omni" }
        activeOverlayBlobJob.value = job.ifBlank { "Companion" }
        activeOverlayBlobCustom.value = custom
    }

    fun resetOverlayBlobToClassic() {
        activeOverlayBlobSeed.value = 0L
        activeOverlayBlobName.value = "Omni"
        activeOverlayBlobJob.value = "Lead Orchestrator"
        activeOverlayBlobCustom.value = false
    }

    fun openGamePlayer(title: String, html: String) {
        activeGameToPlay.value = title to html
    }

    fun closeGamePlayer() {
        activeGameToPlay.value = null
    }

    // One-shot commands between components
    private val _commands = MutableSharedFlow<OverlayCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<OverlayCommand> = _commands.asSharedFlow()

    // Stop signal for active ReAct loop
    private val _stopSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val stopSignal: SharedFlow<Unit> = _stopSignal.asSharedFlow()

    // Direct reply text coming from lock-screen RemoteInput notification
    private val _remoteReplies = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val remoteReplies: SharedFlow<String> = _remoteReplies.asSharedFlow()

    fun emitCommand(command: OverlayCommand) {
        _commands.tryEmit(command)
    }

    fun requestStop() {
        isPaused.value = false
        _queuedFollowUps.value = emptyList()
        _stopSignal.tryEmit(Unit)
    }

    fun enqueueFollowUp(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        _queuedFollowUps.update { it + clean }
    }

    fun removeQueuedFollowUp(index: Int) {
        _queuedFollowUps.update { list ->
            if (index in list.indices) list.toMutableList().apply { removeAt(index) } else list
        }
    }

    fun drainFollowUps(): List<String> {
        val snapshot = _queuedFollowUps.value
        if (snapshot.isEmpty()) return emptyList()
        _queuedFollowUps.value = emptyList()
        return snapshot
    }

    fun setPaused(paused: Boolean) {
        isPaused.value = paused
        if (paused) statusText.value = "Paused • Tap Resume"
    }

    fun togglePause() {
        setPaused(!isPaused.value)
    }

    suspend fun awaitIfPaused() {
        while (isPaused.value && isRunning.value) {
            delay(120L)
        }
    }

    fun touchInteraction() {
        lastUserInteractionMs.value = System.currentTimeMillis()
    }

    fun movePointer(
        x: Float,
        y: Float,
        label: String,
        click: Boolean = false,
        dragging: Boolean = false,
        mode: PointerAnimMode = when {
            dragging -> PointerAnimMode.SWIPE
            click -> PointerAnimMode.TAP
            else -> PointerAnimMode.TRAVEL
        },
        clickBurstCount: Int = 1,
        secondaryX: Float? = null,
        secondaryY: Float? = null,
        gameReticle: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        lastUserInteractionMs.value = now
        pointerState.update { cur ->
            cur.copy(
                visible = true,
                prevX = if (cur.visible) cur.x else x,
                prevY = if (cur.visible) cur.y else y,
                x = x,
                y = y,
                label = label,
                clickPulseId = if (click) cur.clickPulseId + 1L else cur.clickPulseId,
                clickBurstCount = if (click) clickBurstCount.coerceIn(1, 3) else cur.clickBurstCount,
                isDragging = dragging,
                mode = mode,
                secondaryVisible = secondaryX != null && secondaryY != null,
                secondaryX = secondaryX ?: cur.secondaryX,
                secondaryY = secondaryY ?: cur.secondaryY,
                gameReticle = gameReticle,
                lastMoveAtMs = now,
            )
        }
    }

    fun setPixelWatchPointer(x: Float, y: Float, label: String = "Watching pixel") {
        val now = System.currentTimeMillis()
        pointerState.update { cur ->
            cur.copy(
                visible = true,
                watchX = x,
                watchY = y,
                mode = PointerAnimMode.PIXEL_WATCH,
                label = label,
                lastMoveAtMs = now,
            )
        }
    }

    fun emitScrollWave(dirX: Float, dirY: Float, label: String) {
        val now = System.currentTimeMillis()
        lastUserInteractionMs.value = now
        pointerState.update { cur ->
            cur.copy(
                visible = true,
                label = label,
                scrollDirX = dirX,
                scrollDirY = dirY,
                scrollWaveId = cur.scrollWaveId + 1L,
                isDragging = false,
                mode = PointerAnimMode.SWIPE,
                lastMoveAtMs = now,
            )
        }
    }

    fun hidePointer() {
        pointerState.update {
            it.copy(
                visible = false,
                isDragging = false,
                secondaryVisible = false,
                watchX = -1f,
                watchY = -1f,
                gameReticle = false,
                mode = PointerAnimMode.IDLE_DRIFT,
                label = "",
            )
        }
    }

    fun setPassThrough(enabled: Boolean) {
        pointerPassThrough.value = enabled
    }

    fun releaseOverlayFocus() {
        takeoverInputFocused.value = false
        takeoverDrawerExpanded.value = false
    }

    fun submitRemoteReply(text: String) {
        if (text.isNotBlank()) _remoteReplies.tryEmit(text.trim())
    }

    fun resolveApproval(approved: Boolean) {
        val current = pendingApproval.value ?: return
        pendingApproval.value = null
        current.decision.complete(approved)
    }

    fun setTaskArchetype(archetype: TaskArchetype, label: String, morph: Float? = null) {
        motionState.value = motionState.value.copy(
            archetype = archetype,
            morphFraction = morph ?: motionState.value.morphFraction,
        )
        statusText.value = label
    }

    fun setCapturedImage(bitmap: Bitmap?, base64: String?) {
        capturedBitmap.value = bitmap
        capturedImageBase64.value = base64
    }

    fun clearCapturedImage() {
        capturedBitmap.value = null
        capturedImageBase64.value = null
    }

    fun recordAwayUpdate(summary: String) {
        awayUnreadCount.value += 1
        awayLastSummary.value = summary
    }

    fun consumeAwayUpdates(): Pair<Int, String> {
        val count = awayUnreadCount.value
        val sum = awayLastSummary.value
        awayUnreadCount.value = 0
        awayLastSummary.value = ""
        return count to sum
    }
}
