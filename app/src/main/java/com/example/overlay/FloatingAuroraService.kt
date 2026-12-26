package com.example.overlay

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.agent.AgentEventBus
import com.example.agent.OverlayCommand
import com.example.agent.ReActAgentRunner
import com.example.audio.HapticEngine
import com.example.audio.SoundEffectEngine
import com.example.audio.VoiceEngine
import com.example.audio.WakeWordEngine
import com.example.capture.CircleToSendOverlay
import com.example.data.AuroraDatabase
import com.example.data.AuroraRepository
import com.example.data.EncryptedSettingsStore
import com.example.motion.AuroraMotionCanvas
import com.example.motion.AuroraPhysics
import com.example.motion.TaskArchetype
import com.example.network.OpenAiStreamingClient
import com.example.presence.AuroraPresenceMonitor
import com.example.service.AgentAccessibilityService
import com.example.ui.theme.AuroraBrandBadge
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraError
import com.example.ui.theme.AuroraMarkdownView
import com.example.ui.theme.AuroraSpaceWalkTheme
import com.example.ui.theme.AuroraSprings
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.GlassDarkFill
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private enum class OmniMode {
    ORB,
    DYNAMIC_ISLAND,
    PILL,
    PROMPT,
    RADIAL_MENU,
    REPORT,
    CANVAS_HALF,
    CODE_HALF,
    ASK_HALF,
}

/**
 * Floating Dynamic Island Omni Overlay Foreground Service.
 * - Real live background blur behind floating windows on Android 12+ (FLAG_BLUR_BEHIND)
 * - Interruptible spring physics (stiffness = 340, damping = 0.78)
 * - Continuous contour morphing across Orb -> Pill -> Prompt -> Radial Menu -> Full-Screen Report
 * - 1:1 swipe-up rubber-band collapse back into Omni orb
 */
class FloatingAuroraService : Service(), SavedStateRegistryOwner, ViewModelStoreOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var wm: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private var overlayView: ComposeView? = null
    private lateinit var settingsStore: EncryptedSettingsStore
    private lateinit var repository: AuroraRepository
    private lateinit var voiceEngine: VoiceEngine
    private lateinit var wakeWordEngine: WakeWordEngine
    private lateinit var agentRunner: ReActAgentRunner
    private lateinit var takeoverOverlay: AgentTakeoverOverlay
    private var snapAnimator: ValueAnimator? = null

    private var screenW = 1080
    private var screenH = 2400
    private var currentMode = OmniMode.ORB
    private val dockEdgeState = kotlinx.coroutines.flow.MutableStateFlow(DockEdge.NONE)
    private var lastDragDx = 0f
    private var lastBlobX = 0
    private var lastBlobY = 0

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = resources.displayMetrics
        screenW = dm.widthPixels
        screenH = dm.heightPixels

        settingsStore = EncryptedSettingsStore(this)
        repository = AuroraRepository(AuroraDatabase.getInstance(this).auroraDao())
        voiceEngine = VoiceEngine(this)
        agentRunner = ReActAgentRunner(
            context = this,
            repository = repository,
            client = OpenAiStreamingClient(),
            voiceEngine = voiceEngine,
        )
        wakeWordEngine = WakeWordEngine(this) { trailingCmd ->
            SoundEffectEngine.playWakeChime()
            HapticEngine.morphExpand(this)
            if (!trailingCmd.isNullOrBlank()) {
                AgentEventBus.setTaskArchetype(TaskArchetype.LISTENING, "Heard: ${trailingCmd.take(28)}", morph = 1f)
                submitPromptFromOverlay(trailingCmd, attachContext = true)
            } else {
                AgentEventBus.emitCommand(OverlayCommand(OverlayCommand.Type.START_VOICE))
            }
        }

        AuroraPresenceMonitor.register(this)
        val notifStarted = startForegroundSafely()
        if (!notifStarted) {
            stopSelf()
            return
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        AgentEventBus.isOverlayRunning.value = true
        takeoverOverlay = AgentTakeoverOverlay(
            context = this,
            wm = wm,
            lifecycleOwner = this,
            viewModelStoreOwner = this,
            savedStateOwner = this,
            onStopTask = { agentRunner.cancel() },
        )
        createOverlayWindow()

        // Drive full-screen frosted takeover lock + pass-through micro-windows
        serviceScope.launch {
            AgentEventBus.isTakeoverActive.collect { active ->
                takeoverOverlay.setVisible(active)
                overlayView?.alpha = if (active) 0f else 1f
            }
        }
        serviceScope.launch {
            AgentEventBus.pointerPassThrough.collect { passThrough ->
                takeoverOverlay.setPassThrough(passThrough)
            }
        }
        serviceScope.launch {
            AgentEventBus.takeoverInputFocused.collect { focusable ->
                takeoverOverlay.setInputFocusable(focusable)
            }
        }

        // Sync neural voice, multilingual endpoints & wake sensitivity settings dynamically
        serviceScope.launch {
            settingsStore.settings.collect { s ->
                voiceEngine.isMuted = s.voiceMuted
                voiceEngine.voiceMode = s.voiceMode
                voiceEngine.neuralVoiceId = s.neuralVoiceId
                voiceEngine.speechRate = s.voiceSpeed
                voiceEngine.speechPitch = s.voicePitch
                voiceEngine.preferredLanguageCode = s.preferredLanguageCode
                voiceEngine.customTtsEndpoint = s.customTtsEndpoint
                voiceEngine.customTtsApiKey = s.customTtsApiKey
                voiceEngine.customTtsModel = s.customTtsModel
                voiceEngine.customTtsVoice = s.customTtsVoice
                voiceEngine.customSttEndpoint = s.customSttEndpoint
                voiceEngine.customSttApiKey = s.customSttApiKey
                voiceEngine.customSttModel = s.customSttModel
                wakeWordEngine.sensitivity = s.wakeSensitivity
                SoundEffectEngine.enabled = s.sfxEnabled
                HapticEngine.enabled = s.hapticsEnabled
                // Keep active worn Blob synced to floating overlay service
                if (s.activeOverlayBlobCustom && s.activeOverlayBlobSeed != 0L) {
                    AgentEventBus.setOverlayBlob(
                        seed = s.activeOverlayBlobSeed,
                        name = s.activeOverlayBlobName,
                        job = s.activeOverlayBlobJob,
                        custom = true,
                    )
                }
            }
        }

        // Automatically morph floating Omni blob into half-screen Canvas / Code Console / Question Card!
        serviceScope.launch {
            AgentEventBus.blobMorphMode.collect { morphMode ->
                when (morphMode) {
                    com.example.agent.BlobMorphMode.DRAW_CANVAS -> updateWindowForMode(OmniMode.CANVAS_HALF)
                    com.example.agent.BlobMorphMode.CODE_EXEC -> updateWindowForMode(OmniMode.CODE_HALF)
                    com.example.agent.BlobMorphMode.ASK_USER -> updateWindowForMode(OmniMode.ASK_HALF)
                    com.example.agent.BlobMorphMode.NONE -> {
                        if (currentMode in setOf(OmniMode.CANVAS_HALF, OmniMode.CODE_HALF, OmniMode.ASK_HALF)) {
                            updateWindowForMode(OmniMode.ORB)
                        }
                    }
                }
            }
        }

        // Forward direct replies from lock-screen RemoteInput directly into active Omni session
        serviceScope.launch {
            AgentEventBus.remoteReplies.collect { reply ->
                if (AgentEventBus.isRunning.value) {
                    AgentEventBus.enqueueFollowUp(reply)
                } else {
                    submitPromptFromOverlay(reply, attachContext = false)
                }
            }
        }

        // Automatically arm/pause hands-free "Omni" wake-word listener cleanly
        serviceScope.launch {
            kotlinx.coroutines.flow.combine(
                settingsStore.settings,
                AuroraPresenceMonitor.isScreenOn,
                voiceEngine.isListening,
                voiceEngine.isSpeaking,
                AgentEventBus.isRunning,
            ) { s, screenOn, listening, speaking, running ->
                Pair(s.wakeWordEnabled && screenOn, listening || speaking || running)
            }.collect { (shouldArm, busy) ->
                wakeWordEngine.setArmed(shouldArm)
                wakeWordEngine.setPaused(busy)
            }
        }
    }

    private fun startForegroundSafely(): Boolean {
        val notification = buildForegroundNotification()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
            true
        }.getOrElse {
            runCatching { startForeground(NOTIF_ID, notification) }.isSuccess
        }
    }

    override fun onDestroy() {
        AgentEventBus.isOverlayRunning.value = false
        AgentEventBus.isTakeoverActive.value = false
        if (::takeoverOverlay.isInitialized) {
            runCatching { takeoverOverlay.setVisible(false) }
        }
        snapAnimator?.cancel()
        snapAnimator = null
        val v = overlayView
        overlayView = null
        if (v != null) {
            if (v.isAttachedToWindow) {
                runCatching { wm.removeViewImmediate(v) }
            } else {
                runCatching { wm.removeView(v) }
            }
        }
        runCatching { wakeWordEngine.release() }
        runCatching { voiceEngine.release() }
        AuroraPresenceMonitor.unregister(this)
        serviceScope.cancel()
        runCatching {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            store.clear()
        }
        super.onDestroy()
    }

    private fun createOverlayWindow() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val blurPx = settingsStore.settings.value.blurRadiusDp.coerceIn(0, 60)
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenW - dpToPx(86)
            y = (screenH * 0.34f).toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Keep docked ORB window 100% transparent around its circular translucent glass sphere
                // (FLAG_BLUR_BEHIND paints a rectangular blur box behind WRAP_CONTENT overlays)
                flags = flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                blurBehindRadius = 0
            }
        }

        val view = ComposeView(this).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setViewTreeLifecycleOwner(this@FloatingAuroraService)
            setViewTreeViewModelStoreOwner(this@FloatingAuroraService)
            setViewTreeSavedStateRegistryOwner(this@FloatingAuroraService)
            setContent {
                AuroraSpaceWalkTheme {
                    OmniOverlayHost(
                        settingsStore = settingsStore,
                        voiceEngine = voiceEngine,
                        onWindowModeChanged = { mode ->
                            if (mode != OmniMode.ORB && dockEdgeState.value != DockEdge.NONE) {
                                dockEdgeState.value = DockEdge.NONE
                            }
                            updateWindowForMode(mode)
                        },
                        dockEdgeFlow = dockEdgeState,
                        onDragDelta = { dx, dy ->
                            if (dx.isFinite() && dy.isFinite()) {
                                snapAnimator?.cancel()
                                lastDragDx = dx
                                val orbPx = dpToPx(64)
                                val overPull = dpToPx(28)
                                params.x = (params.x + dx.toInt()).coerceIn(-overPull, (screenW - orbPx + overPull).coerceAtLeast(0))
                                params.y = (params.y + dy.toInt()).coerceIn(dpToPx(24), (screenH - dpToPx(84)).coerceAtLeast(dpToPx(24)))
                                updateLayoutSafely()
                            }
                        },
                        onSnapToEdge = {
                            snapAnimator?.cancel()
                            val orbPx = dpToPx(64)
                            val anchor = resolveDisplayCutoutAnchor()
                            val nearNotch = settingsStore.settings.value.dynamicIslandEnabled &&
                                DynamicIslandLogic.isNearNotchCaptureZone(
                                    blobCenterX = params.x + orbPx * 0.5f,
                                    blobCenterY = params.y + orbPx * 0.5f,
                                    screenWidthPx = screenW.toFloat(),
                                    cutoutAnchor = anchor,
                                    captureMaxY = dpToPx(120).toFloat(),
                                )
                            if (nearNotch) {
                                lastBlobX = params.x
                                lastBlobY = params.y
                                dockEdgeState.value = DockEdge.NONE
                                AgentEventBus.dynamicIslandActive.value = true
                                HapticEngine.edgeSnapDetent(this@FloatingAuroraService)
                                SoundEffectEngine.playMorphCollapse()
                                updateWindowForMode(OmniMode.DYNAMIC_ISLAND)
                            } else {
                                val tabPx = dpToPx(36)
                                val dockThresholdPx = dpToPx(18)
                                val edgeMarginPx = dpToPx(10)
                                val nextDock = EdgeDockLogic.resolveDockOnRelease(
                                    currentX = params.x,
                                    screenW = screenW,
                                    orbSizePx = orbPx,
                                    dockThresholdPx = dockThresholdPx,
                                    lastDragDx = lastDragDx,
                                )
                                lastDragDx = 0f
                                dockEdgeState.value = nextDock
                                val startX = params.x
                                val targetX = EdgeDockLogic.snapTargetX(
                                    currentX = startX,
                                    screenW = screenW,
                                    orbSizePx = orbPx,
                                    edgeMarginPx = edgeMarginPx,
                                    dockEdge = nextDock,
                                    tabWidthPx = tabPx,
                                )
                                snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
                                    duration = if (nextDock != DockEdge.NONE) 180L else 220L
                                    interpolator = OvershootInterpolator(if (nextDock != DockEdge.NONE) 0.45f else 0.95f)
                                    addUpdateListener { animator ->
                                        params.x = animator.animatedValue as Int
                                        updateLayoutSafely()
                                    }
                                    start()
                                }
                                HapticEngine.edgeSnapDetent(this@FloatingAuroraService)
                            }
                        },
                        onUndockFromEdge = { fromEdge, dragDx ->
                            snapAnimator?.cancel()
                            dockEdgeState.value = DockEdge.NONE
                            val orbPx = dpToPx(64)
                            val edgeMarginPx = dpToPx(14)
                            val targetX = if (fromEdge == DockEdge.LEFT) {
                                (edgeMarginPx + dragDx.toInt().coerceAtLeast(0)).coerceAtMost((screenW - orbPx - edgeMarginPx).coerceAtLeast(0))
                            } else {
                                (screenW - orbPx - edgeMarginPx + dragDx.toInt().coerceAtMost(0)).coerceAtLeast(edgeMarginPx)
                            }
                            val startX = params.x
                            snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
                                duration = 200L
                                interpolator = OvershootInterpolator(1.05f)
                                addUpdateListener { animator ->
                                    params.x = animator.animatedValue as Int
                                    updateLayoutSafely()
                                }
                                start()
                            }
                            HapticEngine.morphExpand(this@FloatingAuroraService)
                            SoundEffectEngine.playWakeChime()
                        },
                        onSubmitPrompt = { prompt, attachUrl -> submitPromptFromOverlay(prompt, attachUrl) },
                        onTriggerCircleToSend = { launchCircleToSend() },
                        onStopAgent = { agentRunner.cancel() },
                        onOpenFullApp = {
                            runCatching {
                                startActivity(
                                    Intent(this@FloatingAuroraService, MainActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                                )
                            }
                        },
                        onDismissService = { stopSelf() },
                    )
                }
            }
        }
        overlayView = view
        val added = runCatching {
            wm.addView(view, params)
            true
        }.getOrDefault(false)
        if (!added) {
            overlayView = null
            stopSelf()
        }
    }

    private fun updateLayoutSafely() {
        val v = overlayView ?: return
        if (v.isAttachedToWindow) {
            runCatching { wm.updateViewLayout(v, params) }
        }
    }

    private fun resolveDisplayCutoutAnchor(): DynamicIslandLogic.CutoutAnchor {
        val density = resources.displayMetrics.density
        val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            overlayView?.rootWindowInsets?.displayCutout
        } else null
        val rect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            cutout?.boundingRects?.firstOrNull { it.top <= dpToPx(48) }
        } else null
        return DynamicIslandLogic.resolveAnchor(
            screenWidthPx = screenW.toFloat(),
            cutoutLeft = rect?.left,
            cutoutTop = rect?.top,
            cutoutRight = rect?.right,
            cutoutBottom = rect?.bottom,
            density = density,
        )
    }

    private fun updateWindowForMode(mode: OmniMode) {
        currentMode = mode
        val v = overlayView ?: return
        val blurBase = settingsStore.settings.value.blurRadiusDp
        when (mode) {
            OmniMode.ORB -> {
                AgentEventBus.dynamicIslandActive.value = false
                params.gravity = Gravity.TOP or Gravity.START
                params.width = WindowManager.LayoutParams.WRAP_CONTENT
                params.height = WindowManager.LayoutParams.WRAP_CONTENT
                params.flags = (params.flags and
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv() and
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()) or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                if (lastBlobX > 0 || lastBlobY > 0) {
                    params.x = lastBlobX.coerceIn(dpToPx(8), (screenW - dpToPx(72)).coerceAtLeast(dpToPx(8)))
                    params.y = lastBlobY.coerceIn(dpToPx(64), (screenH - dpToPx(120)).coerceAtLeast(dpToPx(64)))
                    lastBlobX = 0
                    lastBlobY = 0
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    params.blurBehindRadius = 0
                }
            }
            OmniMode.DYNAMIC_ISLAND -> {
                AgentEventBus.dynamicIslandActive.value = true
                // Tight WRAP_CONTENT window centered directly on the notch so left/right status bar
                // stays untouched and OEMs don't drop taps on a full-width top-edge bar.
                params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                params.width = WindowManager.LayoutParams.WRAP_CONTENT
                params.height = WindowManager.LayoutParams.WRAP_CONTENT
                params.x = 0
                params.y = 0
                params.flags = (params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()) or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    params.blurBehindRadius = 0
                }
            }
            OmniMode.PILL -> {
                params.gravity = Gravity.TOP or Gravity.START
                params.width = WindowManager.LayoutParams.WRAP_CONTENT
                params.height = WindowManager.LayoutParams.WRAP_CONTENT
                params.flags = (params.flags and
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv() and
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()) or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    params.blurBehindRadius = 0
                }
            }
            OmniMode.PROMPT -> {
                params.gravity = Gravity.TOP or Gravity.START
                params.width = WindowManager.LayoutParams.MATCH_PARENT
                params.height = WindowManager.LayoutParams.WRAP_CONTENT
                params.x = 0
                params.flags = params.flags and
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv() and
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv() and
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Never blur background behind the Prompt textbox — keeps underlying app sharp & zero lag
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    params.blurBehindRadius = 0
                }
            }
            OmniMode.RADIAL_MENU -> {
                params.gravity = Gravity.TOP or Gravity.START
                params.width = WindowManager.LayoutParams.WRAP_CONTENT
                params.height = WindowManager.LayoutParams.WRAP_CONTENT
                params.flags = (params.flags and
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv() and
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()) or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    params.blurBehindRadius = 0
                }
            }
            OmniMode.REPORT -> {
                params.gravity = Gravity.TOP or Gravity.START
                params.width = WindowManager.LayoutParams.MATCH_PARENT
                params.height = WindowManager.LayoutParams.MATCH_PARENT
                params.x = 0
                params.y = 0
                params.flags = params.flags and
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv() and
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv() and
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurBase > 0) {
                    params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                    params.blurBehindRadius = 48
                }
            }
            OmniMode.CANVAS_HALF, OmniMode.CODE_HALF, OmniMode.ASK_HALF -> {
                params.gravity = Gravity.TOP or Gravity.START
                params.width = WindowManager.LayoutParams.MATCH_PARENT
                params.height = WindowManager.LayoutParams.WRAP_CONTENT
                params.x = 0
                params.y = (screenH * 0.24f).toInt().coerceAtLeast(dpToPx(64))
                params.flags = params.flags and
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv() and
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv() and
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    params.blurBehindRadius = 0
                }
            }
        }
        updateLayoutSafely()
    }

    private fun launchCircleToSend() {
        val view = overlayView ?: return
        serviceScope.launch {
            runCatching {
                // Hide overlay for 1 frame so screen capture is completely clean
                view.alpha = 0f
                delay(50L)
                val snap = AgentAccessibilityService.instance?.takeScreenshotClean()
                view.alpha = 1f
                CircleToSendOverlay(
                    context = this@FloatingAuroraService,
                    backgroundBitmap = snap,
                    onCaptured = { bmp, b64 ->
                        AgentEventBus.setCapturedImage(bmp, b64)
                        AgentEventBus.emitCommand(OverlayCommand(OverlayCommand.Type.OPEN_PROMPT))
                    },
                    onDismiss = {
                        AgentEventBus.emitCommand(OverlayCommand(OverlayCommand.Type.COLLAPSE_TO_ORB))
                    },
                ).show()
            }.onFailure {
                view.alpha = 1f
            }
        }
    }

    private fun submitPromptFromOverlay(prompt: String, attachContext: Boolean) {
        val settings = settingsStore.settings.value
        val img = AgentEventBus.capturedImageBase64.value
        val url = if (attachContext) runCatching { AgentAccessibilityService.instance?.getCurrentBrowserUrl() }.getOrNull() else null
        AgentEventBus.clearCapturedImage()
        serviceScope.launch {
            runCatching {
                val sessionId = repository.createSession(title = prompt.take(54), sourceUrl = url)
                agentRunner.runTask(
                    sessionId = sessionId,
                    userPrompt = prompt,
                    settings = settings,
                    imageBase64 = img,
                    attachedUrl = url,
                )
            }.onFailure { err ->
                AgentEventBus.setTaskArchetype(TaskArchetype.ERROR_ALERT, err.message?.take(42) ?: "Task failed", morph = 1f)
                AgentEventBus.isRunning.value = false
            }
        }
    }

    private fun buildForegroundNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_overlay),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = getString(R.string.notification_channel_overlay_desc) },
            )
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_aurora)
            .setContentTitle("Aurora — SpaceWalk")
            .setContentText("Omni is floating • Tap to open")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    companion object {
        private const val CHANNEL_ID = "aurora_omni_overlay"
        private const val NOTIF_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, FloatingAuroraService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingAuroraService::class.java))
        }
    }
}

@Composable
private fun OmniOverlayHost(
    settingsStore: EncryptedSettingsStore,
    voiceEngine: VoiceEngine,
    dockEdgeFlow: kotlinx.coroutines.flow.StateFlow<DockEdge>,
    onWindowModeChanged: (OmniMode) -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    onSnapToEdge: () -> Unit,
    onUndockFromEdge: (DockEdge, Float) -> Unit,
    onSubmitPrompt: (String, Boolean) -> Unit,
    onTriggerCircleToSend: () -> Unit,
    onStopAgent: () -> Unit,
    onOpenFullApp: () -> Unit,
    onDismissService: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val dockEdge by dockEdgeFlow.collectAsState()

    val settings by settingsStore.settings.collectAsState()
    val motionState by AgentEventBus.motionState.collectAsState()
    val statusText by AgentEventBus.statusText.collectAsState()
    val isRunning by AgentEventBus.isRunning.collectAsState()
    val secondaryActive by AgentEventBus.secondaryTaskActive.collectAsState()
    val approval by AgentEventBus.pendingApproval.collectAsState()
    val capturedBitmap by AgentEventBus.capturedBitmap.collectAsState()
    val latestReport by AgentEventBus.latestReport.collectAsState()
    val activeUrl by AgentEventBus.activeBrowserUrl.collectAsState()
    val voiceAmp by voiceEngine.amplitude.collectAsState()
    val isListening by voiceEngine.isListening.collectAsState()
    val isSpeaking by voiceEngine.isSpeaking.collectAsState()
    val screenOn by AuroraPresenceMonitor.isScreenOn.collectAsState()

    var mode by remember { mutableStateOf(OmniMode.ORB) }
    var promptText by remember { mutableStateOf("") }
    var attachScreen by remember { mutableStateOf(true) }
    var dragTilt by remember { mutableStateOf(Offset.Zero) }
    var reportDragY by remember { mutableFloatStateOf(0f) }

    val lastInteractionMs by AgentEventBus.lastUserInteractionMs.collectAsState()
    val islandActiveFlag by AgentEventBus.dynamicIslandActive.collectAsState()
    val secondaryLabel by AgentEventBus.secondaryTaskLabel.collectAsState()
    var islandExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(islandActiveFlag) {
        if (islandActiveFlag && mode == OmniMode.ORB) {
            mode = OmniMode.DYNAMIC_ISLAND
        }
    }

    // Auto-morph blob into Apple-style aurora Dynamic Island after 30s idle!
    LaunchedEffect(settings.dynamicIslandEnabled, settings.dynamicIslandIdleSeconds, mode, isRunning, isListening, isSpeaking) {
        while (settings.dynamicIslandEnabled && mode == OmniMode.ORB) {
            delay(1000L)
            val shouldMorph = DynamicIslandLogic.shouldAutoMorphForIdle(
                enabled = settings.dynamicIslandEnabled,
                isRunningTask = isRunning,
                isVoiceActive = isListening || isSpeaking,
                isDragging = dragTilt != Offset.Zero,
                alreadyInIsland = false,
                lastInteractionMs = lastInteractionMs,
                nowMs = System.currentTimeMillis(),
                idleThresholdSeconds = settings.dynamicIslandIdleSeconds,
            )
            if (shouldMorph) {
                SoundEffectEngine.playMorphCollapse()
                islandExpanded = false
                mode = OmniMode.DYNAMIC_ISLAND
                break
            }
        }
    }

    LaunchedEffect(mode) {
        // Expand WindowManager immediately when growing; brief 75ms delay on shrink so snap stays smooth
        if (mode == OmniMode.ORB || mode == OmniMode.PILL || mode == OmniMode.RADIAL_MENU) {
            delay(75L)
        }
        onWindowModeChanged(mode)
    }

    // Switch into Dynamic Island Pill automatically when running or approval pending
    LaunchedEffect(isRunning, approval) {
        if ((isRunning || approval != null) && mode == OmniMode.ORB) {
            mode = OmniMode.PILL
        }
    }

    LaunchedEffect(Unit) {
        AgentEventBus.commands.collect { cmd ->
            when (cmd.type) {
                OverlayCommand.Type.OPEN_PROMPT -> {
                    SoundEffectEngine.playMorphExpand()
                    mode = OmniMode.PROMPT
                }
                OverlayCommand.Type.START_VOICE -> {
                    mode = OmniMode.PILL
                    AgentEventBus.setTaskArchetype(TaskArchetype.LISTENING, "Listening...", morph = 1f)
                    voiceEngine.startListening(
                        onResult = { spoken -> onSubmitPrompt(spoken, true) },
                        onError = { msg -> AgentEventBus.setTaskArchetype(TaskArchetype.IDLE, msg, morph = 0f) },
                    )
                }
                OverlayCommand.Type.RESEARCH_CURRENT_URL -> {
                    val u = AgentAccessibilityService.instance?.getCurrentBrowserUrl() ?: activeUrl
                    val p = if (!u.isNullOrBlank()) "Run a deep research report on this URL: $u" else "Research what is on my screen."
                    onSubmitPrompt(p, true)
                    mode = OmniMode.PILL
                }
                OverlayCommand.Type.TRIGGER_CIRCLE_TO_SEND -> onTriggerCircleToSend()
                OverlayCommand.Type.SHOW_REPORT -> {
                    SoundEffectEngine.playMorphExpand()
                    mode = OmniMode.REPORT
                }
                OverlayCommand.Type.COLLAPSE_TO_ORB -> {
                    SoundEffectEngine.playMorphCollapse()
                    mode = OmniMode.ORB
                }
                OverlayCommand.Type.OPEN_MAIN_APP -> onOpenFullApp()
                OverlayCommand.Type.WELCOME_BACK -> {
                    val (count, sum) = AgentEventBus.consumeAwayUpdates()
                    if (count > 0) {
                        SoundEffectEngine.playWelcomeBackChime()
                        AgentEventBus.setTaskArchetype(
                            TaskArchetype.TASK_COMPLETE,
                            "While away: $count task(s) • ${sum.take(28)}",
                            morph = 1f,
                        )
                        mode = OmniMode.PILL
                    }
                }
            }
        }
    }

    val effectiveMotion = motionState.copy(
        audioLevel = if (isListening || isSpeaking) voiceAmp else motionState.audioLevel,
        archetype = when {
            isListening -> TaskArchetype.LISTENING
            isSpeaking -> TaskArchetype.SPEAKING
            else -> motionState.archetype
        },
        dragTiltX = dragTilt.x,
        dragTiltY = dragTilt.y,
        morphFraction = if (mode == OmniMode.ORB) 0f else 1f,
    )

    val containerCorner by animateDpAsState(
        targetValue = when (mode) {
            OmniMode.ORB -> 34.dp
            OmniMode.DYNAMIC_ISLAND -> if (islandExpanded) 28.dp else 20.dp
            OmniMode.PILL -> 28.dp
            OmniMode.PROMPT -> 26.dp
            OmniMode.RADIAL_MENU -> 34.dp
            OmniMode.REPORT -> (20f + (abs(reportDragY) / 14f)).coerceAtMost(36f).dp
            OmniMode.CANVAS_HALF, OmniMode.CODE_HALF, OmniMode.ASK_HALF -> 26.dp
        },
        animationSpec = if (mode == OmniMode.ORB) AuroraSprings.collapse() else AuroraSprings.expand(),
        label = "omni_corner",
    )

    val rimBrush = Brush.linearGradient(
        listOf(AuroraCyan.copy(alpha = 0.55f), Color.White.copy(alpha = 0.14f), AuroraViolet.copy(alpha = 0.50f)),
    )

    // Snappy Dynamic Island liquid morph choreography (no double-stacked size animation lag!)
    val targetMorph by animateFloatAsState(
        targetValue = if (mode == OmniMode.ORB) 0f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 620f),
        label = "omni_liquid_morph",
    )
    val morphMotion = effectiveMotion.copy(morphFraction = targetMorph)

    AnimatedContent(
        targetState = mode,
        transitionSpec = {
            // Pure crisp cross-fade + clipped size morph: prevents text stretching & corner edge glitches!
            val expanding = targetState.ordinal >= initialState.ordinal
            fadeIn(animationSpec = tween(durationMillis = if (expanding) 120 else 90)) togetherWith
                fadeOut(animationSpec = tween(durationMillis = 70)) using
                SizeTransform(clip = true) { _, _ ->
                    spring(dampingRatio = 0.86f, stiffness = 720f)
                }
        },
        label = "omni_mode_liquid_morph",
    ) { activeMode ->
        when (activeMode) {
        OmniMode.ORB -> {
            if (dockEdge != DockEdge.NONE) {
                // Sleek translucent rounded-rectangle edge handle when swiped into a screen edge
                val isLeft = dockEdge == DockEdge.LEFT
                val tabShape = if (isLeft) {
                    RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 12.dp, bottomEnd = 12.dp)
                } else {
                    RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 0.dp, bottomEnd = 0.dp)
                }
                var edgeDragCumX by remember(dockEdge) { mutableFloatStateOf(0f) }
                val undockPx = 28f * context.resources.displayMetrics.density
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(82.dp)
                        .pointerInput(dockEdge) {
                            detectTapGestures(
                                onTap = { onUndockFromEdge(dockEdge, 0f) },
                            )
                        }
                        .pointerInput(dockEdge) {
                            detectDragGestures(
                                onDragStart = { edgeDragCumX = 0f },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    edgeDragCumX += dragAmount.x
                                    if (EdgeDockLogic.shouldUndockOnDrag(dockEdge, edgeDragCumX, undockPx)) {
                                        val savedEdge = dockEdge
                                        val savedDx = edgeDragCumX
                                        edgeDragCumX = 0f
                                        onUndockFromEdge(savedEdge, savedDx)
                                    } else {
                                        onDragDelta(0f, dragAmount.y)
                                    }
                                },
                                onDragEnd = { edgeDragCumX = 0f },
                                onDragCancel = { edgeDragCumX = 0f },
                            )
                        },
                    contentAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .width(15.dp)
                            .height(72.dp)
                            .clip(tabShape)
                            .background(Color(0x8A06070B))
                            .border(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(
                                        AuroraCyan.copy(alpha = 0.70f),
                                        AuroraViolet.copy(alpha = 0.55f),
                                        AuroraCyan.copy(alpha = 0.45f),
                                    ),
                                ),
                                tabShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(30.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.verticalGradient(listOf(AuroraCyan, AuroraViolet)),
                                ),
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        AgentEventBus.touchInteraction()
                                        HapticEngine.tapLight(context)
                                        SoundEffectEngine.playWakeChime()
                                        if (motionState.archetype == TaskArchetype.TASK_COMPLETE && latestReport != null) {
                                            mode = OmniMode.REPORT
                                        } else {
                                            mode = OmniMode.PILL
                                        }
                                    },
                                    onDoubleTap = {
                                        HapticEngine.morphExpand(context)
                                        SoundEffectEngine.playMorphExpand()
                                        mode = OmniMode.RADIAL_MENU
                                    },
                                    onLongPress = {
                                        HapticEngine.morphExpand(context)
                                        SoundEffectEngine.playMorphExpand()
                                        mode = OmniMode.PROMPT
                                    },
                                )
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragTilt = Offset(
                                            (dragAmount.x / 18f).coerceIn(-1f, 1f),
                                            (dragAmount.y / 18f).coerceIn(-1f, 1f),
                                        )
                                        onDragDelta(dragAmount.x, dragAmount.y)
                                    },
                                    onDragEnd = {
                                        dragTilt = Offset.Zero
                                        onSnapToEdge()
                                    },
                                    onDragCancel = { dragTilt = Offset.Zero },
                                )
                            },
                    ) {
                        val wornCustom = AgentEventBus.activeOverlayBlobCustom.collectAsState().value
                        val wornSeed = AgentEventBus.activeOverlayBlobSeed.collectAsState().value
                        if (wornCustom && wornSeed != 0L) {
                            val wornVariant = remember(wornSeed) {
                                com.example.motion.BlobDesignCatalog.resolveVariant(wornSeed)
                            }
                            com.example.motion.ModelBlobAvatar(
                                variant = wornVariant,
                                showEyes = settings.showOmniEyes,
                                modifier = Modifier
                                    .size(60.dp)
                                    .align(Alignment.Center)
                                    .graphicsLayer {
                                        val sx = 1f + abs(dragTilt.x) * 0.12f - abs(dragTilt.y) * 0.05f
                                        val sy = 1f + abs(dragTilt.y) * 0.12f - abs(dragTilt.x) * 0.05f
                                        scaleX = sx
                                        scaleY = sy
                                    },
                            )
                        } else {
                            AuroraMotionCanvas(
                                state = morphMotion,
                                active = screenOn,
                                showOmniEyes = settings.showOmniEyes,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val sx = 1f + abs(dragTilt.x) * 0.12f - abs(dragTilt.y) * 0.05f
                                        val sy = 1f + abs(dragTilt.y) * 0.12f - abs(dragTilt.x) * 0.05f
                                        scaleX = sx
                                        scaleY = sy
                                    },
                            )
                        }
                        if (settings.wakeWordEnabled) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(AuroraCyan)
                                    .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                            )
                        }
                    }
                    if (secondaryActive) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(AuroraEmerald)
                                .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                        )
                    }
                }
            }
        }

        OmniMode.DYNAMIC_ISLAND -> {
            // Apple-style opaque AURORA-colored Dynamic Island pill (same color palette as Omni!)
            val hasActivity = isRunning || isListening || isSpeaking || secondaryActive
            val targetDims = DynamicIslandLogic.pillDimensionsDp(
                expandedCard = islandExpanded,
                hasLiveActivity = hasActivity,
                gameMode = settings.gameHudMode,
            )
            val pillW by animateDpAsState(targetDims.widthDp.dp, AuroraSprings.expand(), label = "di_w")
            val pillH by animateDpAsState(targetDims.heightDp.dp, AuroraSprings.expand(), label = "di_h")
            var pullDownY by remember { mutableFloatStateOf(0f) }
            val auroraIslandBrush = Brush.linearGradient(
                colors = listOf(Color(0xFF020408), Color(0xFF050B16), Color(0xFF061124)),
            )

            val touchApronBottom = if (islandExpanded) 0.dp else 14.dp
            val touchApronSide = if (islandExpanded) 0.dp else 10.dp

            Box(
                modifier = Modifier
                    .testTag("dynamic_island_pill")
                    .semantics {
                        role = Role.Button
                        contentDescription = if (islandExpanded) "Collapse Dynamic Island" else "Expand Dynamic Island"
                    }
                    // Single unified gesture loop so tap never fights drag near the notch/status bar
                    .pointerInput(islandExpanded) {
                        val density = context.resources.displayMetrics.density
                        val tapSlop = viewConfiguration.touchSlop * 1.8f
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            val downPos = down.position
                            val downTime = down.uptimeMillis
                            var maxDist = 0f
                            var lastY = downPos.y
                            var pulled = false
                            pullDownY = 0f

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    val elapsed = change.uptimeMillis - downTime
                                    val pullDp = pullDownY / density
                                    when {
                                        DynamicIslandLogic.shouldUndockOnPull(pullDp) -> {
                                            AgentEventBus.touchInteraction()
                                            HapticEngine.morphExpand(context)
                                            SoundEffectEngine.playMorphExpand()
                                            islandExpanded = false
                                            AgentEventBus.dynamicIslandActive.value = false
                                            mode = OmniMode.ORB
                                        }
                                        maxDist <= tapSlop && elapsed >= 520L -> {
                                            AgentEventBus.touchInteraction()
                                            HapticEngine.morphExpand(context)
                                            islandExpanded = false
                                            AgentEventBus.dynamicIslandActive.value = false
                                            mode = OmniMode.ORB
                                        }
                                        maxDist <= tapSlop -> {
                                            AgentEventBus.touchInteraction()
                                            HapticEngine.tapLight(context)
                                            islandExpanded = !islandExpanded
                                        }
                                    }
                                    pullDownY = 0f
                                    break
                                }
                                val dx = change.position.x - downPos.x
                                val dy = change.position.y - downPos.y
                                val dist = kotlin.math.hypot(dx, dy)
                                if (dist > maxDist) maxDist = dist
                                val stepY = change.position.y - lastY
                                lastY = change.position.y
                                if (dy > tapSlop && abs(dy) > abs(dx)) {
                                    pulled = true
                                }
                                if (pulled) {
                                    pullDownY += stepY
                                    change.consume()
                                }
                            }
                        }
                    }
                    .padding(start = touchApronSide, end = touchApronSide, bottom = touchApronBottom),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier = Modifier
                        .width(pillW)
                        .height(pillH)
                        .clip(RoundedCornerShape(containerCorner))
                        .background(auroraIslandBrush)
                        .border(
                            if (islandExpanded) 1.25.dp else 0.9.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF2DD4FF).copy(alpha = if (islandExpanded) 0.92f else 0.60f),
                                    Color(0xFF67E8F9).copy(alpha = 0.35f),
                                    Color(0xFF8B7BFF).copy(alpha = 0.72f),
                                ),
                            ),
                            RoundedCornerShape(containerCorner),
                        )
                        .padding(horizontal = 12.dp, vertical = if (islandExpanded) 12.dp else 4.dp),
                ) {
                    if (!islandExpanded) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                val wornName = AgentEventBus.activeOverlayBlobName.collectAsState().value
                                val wornCustom = AgentEventBus.activeOverlayBlobCustom.collectAsState().value
                                val wornSeed = AgentEventBus.activeOverlayBlobSeed.collectAsState().value
                                if (wornCustom && wornSeed != 0L) {
                                    val v = remember(wornSeed) { com.example.motion.BlobDesignCatalog.resolveVariant(wornSeed) }
                                    com.example.motion.ModelBlobAvatar(v, modifier = Modifier.size(24.dp), showEyes = true)
                                } else {
                                    AuroraMotionCanvas(
                                        state = morphMotion,
                                        active = screenOn,
                                        showOmniEyes = true,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Text(
                                    text = when {
                                        isListening -> "Listening..."
                                        isSpeaking -> "Speaking..."
                                        secondaryActive && secondaryLabel.isNotBlank() -> secondaryLabel
                                        isRunning -> statusText
                                        settings.gameHudMode -> "Omni Game HUD"
                                        else -> wornName
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (hasActivity) AuroraEmerald else AuroraCyan),
                            )
                        }
                    } else {
                        // J.A.R.V.I.S.-inspired Holographic Dynamic Island HUD
                        val pacingBadge = AgentEventBus.activePacingBadge.collectAsState().value
                        val wornName = AgentEventBus.activeOverlayBlobName.collectAsState().value
                        val wornCustom = AgentEventBus.activeOverlayBlobCustom.collectAsState().value
                        val wornSeed = AgentEventBus.activeOverlayBlobSeed.collectAsState().value
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                // Holographic Arc Ring Core around active Blob
                                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawCircle(
                                            color = Color(0x552DD4FF),
                                            radius = size.minDimension * 0.48f,
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f),
                                        )
                                        drawArc(
                                            color = Color(0xFF2DD4FF),
                                            startAngle = -35f,
                                            sweepAngle = 110f,
                                            useCenter = false,
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.6f),
                                        )
                                        drawArc(
                                            color = Color(0xFF10E59D),
                                            startAngle = 145f,
                                            sweepAngle = 95f,
                                            useCenter = false,
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f),
                                        )
                                    }
                                    if (wornCustom && wornSeed != 0L) {
                                        val v = remember(wornSeed) { com.example.motion.BlobDesignCatalog.resolveVariant(wornSeed) }
                                        com.example.motion.ModelBlobAvatar(v, modifier = Modifier.size(30.dp), showEyes = true)
                                    } else {
                                        AuroraMotionCanvas(
                                            state = morphMotion,
                                            active = screenOn,
                                            showOmniEyes = true,
                                            modifier = Modifier.size(30.dp),
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${wornName.uppercase()} • H.U.D. ONLINE",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                                        color = Color(0xFF2DD4FF),
                                    )
                                    Text(
                                        text = if (secondaryActive && secondaryLabel.isNotBlank()) secondaryLabel else statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Surface(
                                    color = Color(0x222DD4FF),
                                    shape = CircleShape,
                                    modifier = Modifier.border(0.7.dp, Color(0x552DD4FF), CircleShape),
                                ) {
                                    Text(
                                        text = pacingBadge.substringBefore(" "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF67E8F9),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            // Telemetry Readout Strip
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("NAV 10.5K", fontSize = 9.sp, color = Color(0xFF67E8F9))
                                Text("CITY 1.2M", fontSize = 9.sp, color = Color(0xFFA78BFA))
                                Text("BLDG 120", fontSize = 9.sp, color = Color(0xFF10E59D))
                                Text(if (hasActivity) "SYNC ON" else "STANDBY", fontSize = 9.sp, color = Color(0xFF94A3B8))
                            }
                            // Quick Action Controls (Ask, Voice, Canvas, Code, Open App, Close)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = {
                                    islandExpanded = false
                                    AgentEventBus.dynamicIslandActive.value = false
                                    mode = OmniMode.PROMPT
                                }) {
                                    Icon(Icons.Rounded.AutoAwesome, "Ask Omni", tint = AuroraCyan)
                                }
                                IconButton(onClick = {
                                    islandExpanded = false
                                    AgentEventBus.emitCommand(OverlayCommand(OverlayCommand.Type.START_VOICE))
                                }) {
                                    Icon(Icons.Rounded.Mic, "Voice", tint = AuroraViolet)
                                }
                                IconButton(onClick = {
                                    islandExpanded = false
                                    AgentEventBus.showDrawCanvas(com.example.agent.BlobMorphHelpers.starterCanvasPayload())
                                }) {
                                    Icon(Icons.Rounded.Brush, "Open Canvas", tint = Color(0xFF67E8F9))
                                }
                                IconButton(onClick = {
                                    islandExpanded = false
                                    AgentEventBus.showCodeExec(
                                        com.example.agent.BlobCodeExecPayload(
                                            title = "HUD Code Console",
                                            language = "javascript",
                                            code = "console.log('AURORA H.U.D. ONLINE');\nreturn 42 * 2;",
                                            output = "Tap Play to execute",
                                        ),
                                    )
                                }) {
                                    Icon(Icons.Rounded.Code, "Open Code Console", tint = Color(0xFFA78BFA))
                                }
                                IconButton(onClick = {
                                    islandExpanded = false
                                    AgentEventBus.dynamicIslandActive.value = false
                                    onOpenFullApp()
                                }) {
                                    Icon(Icons.Rounded.OpenInFull, "Open App", tint = AuroraEmerald)
                                }
                                IconButton(onClick = {
                                    AgentEventBus.touchInteraction()
                                    islandExpanded = false
                                    AgentEventBus.dynamicIslandActive.value = false
                                    mode = OmniMode.ORB
                                }) {
                                    Icon(Icons.Rounded.Close, "Undock Blob", tint = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        OmniMode.CANVAS_HALF -> {
            val payload = AgentEventBus.blobCanvasPayload.collectAsState().value
                ?: com.example.agent.BlobMorphHelpers.starterCanvasPayload()
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                BlobDrawCanvasPanel(
                    payload = payload,
                    onCollapse = { AgentEventBus.dismissBlobMorph() },
                )
            }
        }

        OmniMode.CODE_HALF -> {
            val payload = AgentEventBus.blobCodeExecPayload.collectAsState().value
                ?: com.example.agent.BlobCodeExecPayload(
                    title = "Aurora Code Console",
                    language = "javascript",
                    code = "console.log('Omni ready!')",
                    output = "Tap Play to execute",
                )
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                BlobCodeExecPanel(
                    payload = payload,
                    onCollapse = { AgentEventBus.dismissBlobMorph() },
                )
            }
        }

        OmniMode.ASK_HALF -> {
            val payload = AgentEventBus.blobAskUserPayload.collectAsState().value
            if (payload != null) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    BlobAskUserPanel(
                        payload = payload,
                        onSubmitAnswer = { ans -> AgentEventBus.submitAskUserAnswer(ans) },
                        onDismiss = { AgentEventBus.dismissBlobMorph() },
                    )
                }
            }
        }

        OmniMode.PILL -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(containerCorner))
                        .background(GlassDarkFill)
                        .border(0.75.dp, rimBrush, RoundedCornerShape(containerCorner))
                        .clickable {
                            if (latestReport != null && motionState.archetype == TaskArchetype.TASK_COMPLETE) {
                                SoundEffectEngine.playMorphExpand()
                                mode = OmniMode.REPORT
                            } else {
                                mode = OmniMode.PROMPT
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AuroraMotionCanvas(
                            state = morphMotion,
                            active = screenOn,
                            showOmniEyes = false,
                            modifier = Modifier.size(38.dp),
                        )
                        Column(modifier = Modifier.padding(end = 4.dp)) {
                            Text(
                                text = motionState.archetype.badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = AuroraCyan,
                            )
                            Text(
                                text = approval?.description ?: statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val gate = approval
                        if (gate != null) {
                            Surface(
                                shape = CircleShape,
                                color = AuroraEmerald.copy(alpha = 0.24f),
                                modifier = Modifier.clickable { AgentEventBus.resolveApproval(true) },
                            ) {
                                Icon(Icons.Rounded.Check, "Approve", tint = AuroraEmerald, modifier = Modifier.padding(12.dp).size(18.dp))
                            }
                            Surface(
                                shape = CircleShape,
                                color = AuroraError.copy(alpha = 0.22f),
                                modifier = Modifier.clickable { AgentEventBus.resolveApproval(false) },
                            ) {
                                Icon(Icons.Rounded.Close, "Deny", tint = AuroraError, modifier = Modifier.padding(12.dp).size(18.dp))
                            }
                        } else if (isRunning) {
                            IconButton(onClick = onStopAgent) {
                                Icon(Icons.Rounded.Stop, "Stop", tint = AuroraError)
                            }
                        } else {
                            IconButton(onClick = {
                                SoundEffectEngine.playMorphCollapse()
                                mode = OmniMode.ORB
                            }) {
                                Icon(Icons.Rounded.Close, "Collapse", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                if (secondaryActive) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(AuroraViolet.copy(alpha = 0.85f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                    )
                }
            }
        }

        OmniMode.RADIAL_MENU -> {
            Box(
                modifier = Modifier.size(196.dp),
                contentAlignment = Alignment.Center,
            ) {
                val actions = listOf(
                    Triple(Icons.Rounded.CropFree, "Circle", onTriggerCircleToSend),
                    Triple(Icons.Rounded.Mic, "Voice") {
                        AgentEventBus.emitCommand(OverlayCommand(OverlayCommand.Type.START_VOICE))
                    },
                    Triple(Icons.Rounded.Public, "Research") {
                        AgentEventBus.emitCommand(OverlayCommand(OverlayCommand.Type.RESEARCH_CURRENT_URL))
                    },
                    Triple(Icons.Rounded.OpenInFull, "Open App") {
                        onOpenFullApp()
                        mode = OmniMode.ORB
                    },
                )
                actions.forEachIndexed { i, (icon, label, action) ->
                    val angle = -Math.PI / 2 + i * (Math.PI / 2)
                    val dx = (cos(angle) * 66f).toFloat()
                    val dy = (sin(angle) * 66f).toFloat()
                    val reveal by animateFloatAsState(
                        targetValue = 1f,
                        animationSpec = AuroraSprings.expand(),
                        label = "radial_$i",
                    )
                    Surface(
                        modifier = Modifier
                            .graphicsLayer {
                                translationX = dx * density * reveal
                                translationY = dy * density * reveal
                                scaleX = 0.6f + 0.4f * reveal
                                scaleY = 0.6f + 0.4f * reveal
                                alpha = reveal
                            },
                        shape = CircleShape,
                        color = GlassDarkFill,
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, rimBrush),
                    ) {
                        IconButton(onClick = {
                            HapticEngine.tapLight(context)
                            action()
                            if (label != "Voice") mode = OmniMode.ORB
                        }) {
                            Icon(icon, label, tint = AuroraCyan, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clickable {
                            SoundEffectEngine.playMorphCollapse()
                            mode = OmniMode.ORB
                        },
                ) {
                    AuroraMotionCanvas(state = morphMotion, active = screenOn, modifier = Modifier.fillMaxSize())
                }
            }
        }

        OmniMode.PROMPT -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(containerCorner))
                    .background(GlassDarkFill)
                    .border(0.75.dp, rimBrush, RoundedCornerShape(containerCorner))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AuroraMotionCanvas(state = morphMotion, active = screenOn, showOmniEyes = true, modifier = Modifier.size(30.dp))
                        Text("Ask Omni", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    }
                    Row {
                        IconButton(onClick = onDismissService) {
                            Icon(Icons.Rounded.GraphicEq, "Dismiss floating orb", tint = TextMuted, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = {
                            SoundEffectEngine.playMorphCollapse()
                            mode = OmniMode.ORB
                        }) {
                            Icon(Icons.Rounded.Close, "Collapse", tint = TextSecondary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                capturedBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Captured region",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                        )
                        Text("Circle-to-Send region attached", style = MaterialTheme.typography.bodySmall, color = AuroraEmerald)
                    }
                }
                val focusRequester = remember { FocusRequester() }
                val keyboardController = LocalSoftwareKeyboardController.current
                LaunchedEffect(Unit) {
                    delay(45L)
                    runCatching {
                        focusRequester.requestFocus()
                        keyboardController?.show()
                    }
                }
                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    placeholder = { Text("Ask anything or research this page...", color = TextMuted) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    shape = RoundedCornerShape(18.dp),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AuroraCyan.copy(alpha = 0.65f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AuroraCyan,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = if (attachScreen) AuroraCyan.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f),
                            border = androidx.compose.foundation.BorderStroke(
                                0.75.dp,
                                if (attachScreen) AuroraCyan.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.14f),
                            ),
                            modifier = Modifier.clickable { attachScreen = !attachScreen },
                        ) {
                            Text(
                                text = if (activeUrl != null) "Attach URL" else "Attach Screen",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (attachScreen) AuroraCyan else TextSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                        IconButton(onClick = onTriggerCircleToSend) {
                            Icon(Icons.Rounded.CropFree, "Circle to Send", tint = AuroraCyan, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = {
                            AgentEventBus.emitCommand(OverlayCommand(OverlayCommand.Type.START_VOICE))
                        }) {
                            Icon(Icons.Rounded.Mic, "Voice", tint = AuroraViolet, modifier = Modifier.size(20.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(AuroraCyan, AuroraViolet)))
                            .clickable {
                                val p = promptText.trim()
                                if (p.isNotEmpty() || capturedBitmap != null) {
                                    if (isRunning && p.isNotEmpty()) {
                                        AgentEventBus.enqueueFollowUp(p)
                                    } else {
                                        onSubmitPrompt(p.ifEmpty { "Analyze this captured image." }, attachScreen)
                                    }
                                    promptText = ""
                                    mode = OmniMode.PILL
                                }
                            },
                    ) {
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Send, if (isRunning) "Queue Follow-Up" else "Send", tint = Color(0xFF060A14), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        OmniMode.REPORT -> {
            val report = latestReport
            val collapseFactor = (abs(reportDragY) / 520f).coerceIn(0f, 0.35f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = reportDragY.coerceAtMost(0f)
                        scaleX = 1f - collapseFactor * 0.45f
                        scaleY = 1f - collapseFactor * 0.55f
                        alpha = (1f - collapseFactor * 0.8f).coerceIn(0.45f, 1f)
                    }
                    .clip(RoundedCornerShape(containerCorner))
                    .background(Color(0xE8080A14))
                    .border(0.75.dp, rimBrush, RoundedCornerShape(containerCorner))
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDrag = { change, drag ->
                                if (drag.y < 0f || reportDragY < 0f) {
                                    change.consume()
                                    reportDragY = (reportDragY + drag.y).coerceAtMost(0f)
                                }
                            },
                            onDragEnd = {
                                if (reportDragY < -190f) {
                                    SoundEffectEngine.playMorphCollapse()
                                    HapticEngine.edgeSnapDetent(context)
                                    reportDragY = 0f
                                    mode = OmniMode.ORB
                                } else {
                                    scope.launch {
                                        val anim = Animatable(reportDragY)
                                        anim.animateTo(0f, AuroraSprings.expand()) { reportDragY = value }
                                    }
                                }
                            },
                            onDragCancel = { reportDragY = 0f },
                        )
                    },
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Drag handle pill hint
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f)),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = report?.title ?: "Aurora Report",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Swipe up to collapse back to Omni",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                        }
                        Row {
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(report?.markdown.orEmpty()))
                            }) {
                                Icon(Icons.Rounded.ContentCopy, "Copy", tint = TextSecondary)
                            }
                            IconButton(onClick = {
                                voiceEngine.speak(report?.markdown.orEmpty())
                            }) {
                                Icon(Icons.Rounded.VolumeUp, "Read Aloud", tint = AuroraCyan)
                            }
                            IconButton(onClick = {
                                runCatching {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, report?.markdown.orEmpty())
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Share report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            }) {
                                Icon(Icons.Rounded.Share, "Share", tint = TextSecondary)
                            }
                            IconButton(onClick = {
                                SoundEffectEngine.playMorphCollapse()
                                mode = OmniMode.ORB
                            }) {
                                Icon(Icons.Rounded.Close, "Close", tint = TextPrimary)
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AuroraMarkdownView(markdown = report?.markdown ?: "No report content yet.")
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            AuroraBrandBadge(compact = true)
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
        }
    }
}
