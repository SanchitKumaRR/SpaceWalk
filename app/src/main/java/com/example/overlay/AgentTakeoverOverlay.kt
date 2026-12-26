package com.example.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.agent.AgentEventBus
import com.example.agent.PointerAnimMode
import com.example.motion.AuroraMotionCanvas
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraError
import com.example.ui.theme.AuroraSpaceWalkTheme
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Full-screen ZERO-BLUR Aurora takeover overlay shown while Omni controls the device.
 * - Crystal clear (no FLAG_BLUR_BEHIND, no hazy veil) with a breathing neon perimeter frame
 * - Strict FLAG_NOT_FOCUSABLE isolation by default so Omni's typing ALWAYS lands in the target app
 * - Control drawer (Stop Task, Pause/Resume, Follow-Up Queue input) stays hidden until you SWIPE UP,
 *   and smoothly tucks away again when you SWIPE DOWN (immediately releasing window focus!)
 * - Plush rounded triangular dart AI pointer matching the user's reference image, aligned 1:1
 *   to exact screen coordinates using view getLocationOnScreen compensation
 */
class AgentTakeoverOverlay(
    private val context: Context,
    private val wm: WindowManager,
    private val lifecycleOwner: LifecycleOwner,
    private val viewModelStoreOwner: ViewModelStoreOwner,
    private val savedStateOwner: SavedStateRegistryOwner,
    private val onStopTask: () -> Unit,
) {
    private var view: ComposeView? = null
    private var params: WindowManager.LayoutParams? = null
    private var attached = false
    private var currentPassThrough = false
    private var currentInputFocusable = false

    fun setVisible(show: Boolean) {
        if (show) {
            if (!attached) {
                AgentEventBus.takeoverDrawerExpanded.value = false
                AgentEventBus.takeoverInputFocused.value = false
                currentPassThrough = false
                currentInputFocusable = false
                createAndAttach()
            }
        } else {
            AgentEventBus.takeoverDrawerExpanded.value = false
            AgentEventBus.takeoverInputFocused.value = false
            detach()
        }
    }

    fun setPassThrough(passThrough: Boolean) {
        currentPassThrough = passThrough
        applyWindowFlags()
    }

    fun setInputFocusable(focusable: Boolean) {
        currentInputFocusable = focusable
        applyWindowFlags()
    }

    private fun applyWindowFlags() {
        val v = view ?: return
        val p = params ?: return
        if (!attached || !v.isAttachedToWindow) return

        var flags = p.flags
        // Touchability: pass through during Omni's own physical gestures
        flags = if (currentPassThrough) {
            flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        // Focusability: ALWAYS NOT_FOCUSABLE unless user explicitly expanded drawer & tapped input!
        val allowFocus = currentInputFocusable && !currentPassThrough
        flags = if (allowFocus) {
            flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (flags != p.flags) {
            p.flags = flags
            runCatching { wm.updateViewLayout(v, p) }
        }
    }

    private fun createAndAttach() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            // Start strictly NOT_FOCUSABLE with ZERO blur so underlying app stays crisp & focused!
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags = flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                blurBehindRadius = 0
            }
        }
        params = lp

        val cv = ComposeView(context).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(viewModelStoreOwner)
            setViewTreeSavedStateRegistryOwner(savedStateOwner)
            setContent {
                AuroraSpaceWalkTheme {
                    TakeoverLockContent(onStopTask = onStopTask)
                }
            }
        }
        view = cv
        attached = runCatching {
            wm.addView(cv, lp)
            true
        }.getOrDefault(false)
        if (!attached) {
            view = null
            params = null
        }
    }

    private fun detach() {
        val v = view ?: return
        view = null
        params = null
        attached = false
        if (v.isAttachedToWindow) {
            runCatching { wm.removeViewImmediate(v) }
        } else {
            runCatching { wm.removeView(v) }
        }
    }
}

private data class TrailSample(val x: Float, val y: Float)

@Composable
private fun TakeoverLockContent(onStopTask: () -> Unit) {
    val pointer by AgentEventBus.pointerState.collectAsState()
    val statusText by AgentEventBus.statusText.collectAsState()
    val motionState by AgentEventBus.motionState.collectAsState()
    val isPaused by AgentEventBus.isPaused.collectAsState()
    val queuedFollowUps by AgentEventBus.queuedFollowUps.collectAsState()
    val drawerExpanded by AgentEventBus.takeoverDrawerExpanded.collectAsState()
    val ghostTargets by AgentEventBus.ghostRehearsalTargets.collectAsState()

    val density = LocalDensity.current
    val hostView = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    // Exact screen origin of this overlay view so absolute screen coords map 1:1 to Canvas coords!
    var viewOriginX by remember { mutableIntStateOf(0) }
    var viewOriginY by remember { mutableIntStateOf(0) }

    var followUpInput by remember { mutableStateOf("") }
    var swipeDragY by remember { mutableFloatStateOf(0f) }
    var timeSec by remember { mutableFloatStateOf(0f) }

    val collapseThresholdPx = with(density) { 46.dp.toPx() }
    val expandThresholdPx = with(density) { 46.dp.toPx() }

    fun collapseDrawer() {
        AgentEventBus.takeoverDrawerExpanded.value = false
        AgentEventBus.takeoverInputFocused.value = false
        runCatching { focusManager.clearFocus(force = true) }
        runCatching { keyboard?.hide() }
    }

    // Release focus automatically if drawer closes or Omni starts typing/entering
    LaunchedEffect(drawerExpanded) {
        if (!drawerExpanded) {
            AgentEventBus.takeoverInputFocused.value = false
            runCatching { focusManager.clearFocus(force = true) }
            runCatching { keyboard?.hide() }
        }
    }

    // Continuous 60/120fps clock for breathing halo & smooth trail decay
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (last != 0L) {
                    timeSec += ((nanos - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                }
                last = nanos
            }
        }
    }

    // Compensate absolute screen coordinates into local overlay Canvas coordinates
    val localStartX = pointer.prevX - viewOriginX
    val localStartY = pointer.prevY - viewOriginY
    val localTargetX = pointer.x - viewOriginX
    val localTargetY = pointer.y - viewOriginY

    // Curved quadratic Bézier travel arc with slight overshoot spring!
    val travelAnim = remember { Animatable(1f) }
    LaunchedEffect(pointer.x, pointer.y, pointer.lastMoveAtMs) {
        travelAnim.snapTo(0f)
        travelAnim.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 260f))
    }
    val (arcX, arcY) = PointerChoreography.bezierArcPoint(
        startX = localStartX,
        startY = localStartY,
        endX = localTargetX,
        endY = localTargetY,
        tRaw = travelAnim.value,
    )
    var prevFrameX by remember { mutableFloatStateOf(arcX) }
    var prevFrameY by remember { mutableFloatStateOf(arcY) }
    val vx = arcX - prevFrameX
    val vy = arcY - prevFrameY
    LaunchedEffect(arcX, arcY) {
        prevFrameX = arcX
        prevFrameY = arcY
    }

    val isCursorIdle = (System.currentTimeMillis() - pointer.lastMoveAtMs) > 900L && !pointer.isDragging
    val animX = arcX
    val animY = arcY

    // Motion blur comet trail history
    val trail = remember { mutableStateListOf<TrailSample>() }
    LaunchedEffect(animX, animY, timeSec) {
        val last = trail.lastOrNull()
        if (last == null || hypot(animX - last.x, animY - last.y) > 2.5f) {
            trail.add(TrailSample(animX, animY))
            while (trail.size > 14) trail.removeAt(0)
        } else if (trail.size > 4 && (timeSec * 20f).toInt() % 2 == 0) {
            trail.removeAt(0)
        }
    }

    // Click ripple pulse
    val ripple = remember { Animatable(1f) }
    var lastPulseId by remember { mutableLongStateOf(0L) }
    LaunchedEffect(pointer.clickPulseId) {
        if (pointer.clickPulseId > lastPulseId) {
            lastPulseId = pointer.clickPulseId
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(durationMillis = 440))
        }
    }

    // Full-screen directional scroll wave streak
    val scrollWave = remember { Animatable(1f) }
    var lastWaveId by remember { mutableLongStateOf(0L) }
    LaunchedEffect(pointer.scrollWaveId) {
        if (pointer.scrollWaveId > lastWaveId) {
            lastWaveId = pointer.scrollWaveId
            scrollWave.snapTo(0f)
            scrollWave.animateTo(1f, tween(durationMillis = 520))
        }
    }

    val haloPulse = 0.56f + 0.28f * sin(timeSec * 3.0f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                val loc = IntArray(2)
                hostView.getLocationOnScreen(loc)
                viewOriginX = loc[0]
                viewOriginY = loc[1]
            }
            // ZERO blur & ZERO hazy dark tint — underlying app is 100% razor sharp!
            .background(Color.Transparent)
            // Swipe UP anywhere opens controls; Swipe DOWN anywhere collapses controls;
            // all background taps are consumed so user never accidentally disrupts Omni.
            .pointerInput(drawerExpanded) {
                detectVerticalDragGestures(
                    onDragStart = { swipeDragY = 0f },
                    onDragEnd = {
                        if (!drawerExpanded && swipeDragY < -expandThresholdPx) {
                            AgentEventBus.takeoverDrawerExpanded.value = true
                        } else if (drawerExpanded && swipeDragY > collapseThresholdPx) {
                            collapseDrawer()
                        }
                        swipeDragY = 0f
                    },
                    onDragCancel = { swipeDragY = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        swipeDragY += dragAmount
                    },
                )
            },
    ) {
        // 1. Crisp Glowing Perimeter Halo + Scroll Wave Streaks + Plush Rounded Dart AI Pointer
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val borderW = 3.dp.toPx()

            // Breathing Aurora perimeter lock frame (zero inner haze)
            drawRoundRect(
                brush = Brush.linearGradient(
                    listOf(
                        AuroraCyan.copy(alpha = haloPulse),
                        AuroraViolet.copy(alpha = haloPulse * 0.90f),
                        AuroraEmerald.copy(alpha = haloPulse * 0.80f),
                        AuroraCyan.copy(alpha = haloPulse),
                    ),
                ),
                topLeft = Offset(borderW / 2f, borderW / 2f),
                size = Size(w - borderW, h - borderW),
                cornerRadius = CornerRadius(30.dp.toPx(), 30.dp.toPx()),
                style = Stroke(width = borderW),
            )

            // Full-screen directional scroll/swipe light streaks
            val wp = scrollWave.value
            if (wp < 0.99f) {
                val fade = (1f - wp) * 0.72f
                val isVert = abs(pointer.scrollDirY) >= abs(pointer.scrollDirX)
                if (isVert) {
                    val dir = if (pointer.scrollDirY < 0f) -1f else 1f
                    for (k in 0..4) {
                        val x = w * (0.14f + k * 0.18f)
                        val startY = if (dir < 0f) h * (0.85f - wp * 0.70f) else h * (0.15f + wp * 0.70f)
                        val len = 128.dp.toPx() * (1f - wp * 0.35f)
                        drawLine(
                            brush = Brush.verticalGradient(
                                listOf(Color.Transparent, AuroraCyan.copy(alpha = fade), AuroraViolet.copy(alpha = fade * 0.55f), Color.Transparent),
                                startY = startY - len / 2f,
                                endY = startY + len / 2f,
                            ),
                            start = Offset(x, startY - len / 2f),
                            end = Offset(x, startY + len / 2f),
                            strokeWidth = 2.8.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                } else {
                    val dir = if (pointer.scrollDirX < 0f) -1f else 1f
                    for (k in 0..3) {
                        val y = h * (0.28f + k * 0.15f)
                        val startX = if (dir < 0f) w * (0.85f - wp * 0.70f) else w * (0.15f + wp * 0.70f)
                        val len = 116.dp.toPx() * (1f - wp * 0.35f)
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, AuroraCyan.copy(alpha = fade), AuroraViolet.copy(alpha = fade * 0.55f), Color.Transparent),
                                startX = startX - len / 2f,
                                endX = startX + len / 2f,
                            ),
                            start = Offset(startX - len / 2f, y),
                            end = Offset(startX + len / 2f, y),
                            strokeWidth = 2.8.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }

            // Ghost Rehearsal dry-run target previews
            if (ghostTargets.isNotEmpty()) {
                for (gt in ghostTargets) {
                    val gx = gt.x - viewOriginX
                    val gy = gt.y - viewOriginY
                    val pulseR = gt.radiusPx * (0.94f + 0.08f * sin(timeSec * 4.2f))
                    drawCircle(
                        color = AuroraEmerald.copy(alpha = 0.20f),
                        radius = pulseR,
                        center = Offset(gx, gy),
                    )
                    drawCircle(
                        color = AuroraEmerald.copy(alpha = 0.85f),
                        radius = pulseR,
                        center = Offset(gx, gy),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }

            if (pointer.visible) {
                val ps = density.density
                val dartPath = buildRoundedDartPointerPath(ps)
                val scanOffset = if (pointer.mode == PointerAnimMode.SCAN) {
                    PointerChoreography.scanSweepOffset(timeSec, widthPx = 68f * ps)
                } else 0f

                val pose = PointerChoreography.composePose(
                    baseX = animX + scanOffset,
                    baseY = animY,
                    vx = vx,
                    vy = vy,
                    timeSec = timeSec,
                    tapPulseProgress = ripple.value,
                    isIdle = isCursorIdle,
                    density = ps,
                )

                // Soft cyan motion-blur afterimages along velocity trail
                if (trail.size >= 2) {
                    val stepStart = (trail.size - 8).coerceAtLeast(0)
                    for (i in stepStart until trail.size - 1) {
                        val frac = (i - stepStart + 1).toFloat() / (trail.size - stepStart).toFloat()
                        val sample = trail[i]
                        val dist = hypot(pose.x - sample.x, pose.y - sample.y)
                        if (dist > 3f) {
                            translate(left = sample.x, top = sample.y) {
                                scale(scale = 0.72f + frac * 0.26f, pivot = Offset.Zero) {
                                    drawPath(
                                        path = dartPath,
                                        color = (if (pointer.gameReticle) AuroraEmerald else Color(0xFF38BDF8)).copy(alpha = frac * 0.24f),
                                    )
                                }
                            }
                        }
                    }
                    // Luminous comet ribbon linking tail to dart
                    val tailStart = trail[(trail.size - 6).coerceAtLeast(0)]
                    drawLine(
                        brush = Brush.linearGradient(
                            listOf(
                                Color.Transparent,
                                (if (pointer.gameReticle) AuroraEmerald else Color(0xFF67E8F9)).copy(alpha = 0.56f),
                            ),
                            start = Offset(tailStart.x + 8f * ps, tailStart.y + 8f * ps),
                            end = Offset(pose.x + 6f * ps, pose.y + 6f * ps),
                        ),
                        start = Offset(tailStart.x + 8f * ps, tailStart.y + 8f * ps),
                        end = Offset(pose.x + 6f * ps, pose.y + 6f * ps),
                        strokeWidth = 7f * ps,
                        cap = StrokeCap.Round,
                    )
                }

                // Expanding multi-burst precision click ripple rings (1x, 2x, 3x taps!)
                val rp = ripple.value
                if (rp < 0.99f) {
                    val rings = pointer.clickBurstCount.coerceIn(1, 3)
                    for (k in 0 until rings) {
                        val delayed = (rp - k * 0.16f).coerceIn(0f, 1f)
                        if (delayed in 0.01f..0.98f) {
                            val alpha = (1f - delayed)
                            drawCircle(
                                color = Color(0xFF67E8F9).copy(alpha = alpha * 0.90f),
                                radius = (8f + delayed * (42f + k * 14f)).dp.toPx(),
                                center = Offset(pose.x, pose.y),
                                style = Stroke(width = (3f - delayed * 2f).coerceAtLeast(0.8f).dp.toPx()),
                            )
                        }
                    }
                    drawCircle(
                        color = Color(0xFF38BDF8).copy(alpha = (1f - rp) * 0.30f),
                        radius = (4f + rp * 24f).dp.toPx(),
                        center = Offset(pose.x, pose.y),
                    )
                }

                // Orbiting pixel-trigger watch ring
                if (pointer.watchX >= 0f && pointer.watchY >= 0f) {
                    val wx = pointer.watchX - viewOriginX
                    val wy = pointer.watchY - viewOriginY
                    val (ox, oy) = PointerChoreography.pixelWatchOrbit(wx, wy, timeSec, 26f * ps)
                    drawCircle(
                        color = AuroraEmerald.copy(alpha = 0.68f),
                        radius = 26f * ps,
                        center = Offset(wx, wy),
                        style = Stroke(width = 1.8f * ps),
                    )
                    drawCircle(
                        color = Color(0xFFA7F3D0),
                        radius = 4.5f * ps,
                        center = Offset(ox, oy),
                    )
                }

                // Compact gaming reticle glow around tip during gaming dual-stick controls
                if (pointer.gameReticle) {
                    val rr = (18f + sin(timeSec * 6f) * 3f) * ps
                    drawCircle(
                        color = AuroraEmerald.copy(alpha = 0.85f),
                        radius = rr,
                        center = Offset(pose.x, pose.y),
                        style = Stroke(width = 1.6f * ps),
                    )
                    drawLine(AuroraEmerald, Offset(pose.x - rr - 6f * ps, pose.y), Offset(pose.x - rr + 4f * ps, pose.y), 1.6f * ps)
                    drawLine(AuroraEmerald, Offset(pose.x + rr - 4f * ps, pose.y), Offset(pose.x + rr + 6f * ps, pose.y), 1.6f * ps)
                }

                // Twin phantom dart cursor for pinch, rotate & dual-stick gaming!
                if (pointer.secondaryVisible) {
                    val (pOffX, pOffY) = PointerChoreography.dualCursorPulseOffset(timeSec, 5f * ps)
                    val sx = (pointer.secondaryX - viewOriginX) + pOffX
                    val sy = (pointer.secondaryY - viewOriginY) + pOffY
                    drawRoundedDartPointer(
                        path = dartPath,
                        x = sx,
                        y = sy,
                        ps = ps,
                        scaleX = 0.92f,
                        scaleY = 0.92f,
                        rotationDeg = -sin(timeSec * 3.5f) * 8f,
                        shadowOffsetY = 3f * ps,
                        tint = AuroraViolet,
                    )
                }

                // Primary alive Plush Rounded Triangular Dart Pointer
                drawRoundedDartPointer(
                    path = dartPath,
                    x = pose.x,
                    y = pose.y,
                    ps = ps,
                    scaleX = pose.scaleX,
                    scaleY = pose.scaleY,
                    rotationDeg = pose.rotationDeg,
                    shadowOffsetY = pose.shadowOffsetY,
                    tint = if (pointer.gameReticle) AuroraEmerald else Color(0xFF38BDF8),
                )
            }
        }

        // 2. Compact Pointer Action Pill
        if (pointer.visible && pointer.label.isNotBlank()) {
            val tipX = (animX + 26f * density.density).roundToInt().coerceIn(16, 700)
            val tipY = (animY + 30f * density.density).roundToInt().coerceAtLeast(88)
            Box(
                modifier = Modifier
                    .offset { IntOffset(tipX, tipY) }
                    .clip(CircleShape)
                    .background(Color(0xE6051629))
                    .border(0.9.dp, Color(0xFF67E8F9).copy(alpha = 0.72f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = pointer.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    color = TextPrimary,
                    maxLines = 1,
                )
            }
        }

        // 3. Minimal Top Status Pill
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 42.dp)
                .clip(CircleShape)
                .background(Color(0xDC061326))
                .border(0.75.dp, AuroraCyan.copy(alpha = 0.50f), CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = "Screen locked", tint = AuroraCyan, modifier = Modifier.size(13.dp))
            Text(
                text = if (isPaused) "Omni paused" else "Omni active • ${statusText.take(28)}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 4A. Collapsed Minimal Swipe-Up Handle (NO textbox visible when collapsed!)
        AnimatedVisibility(
            visible = !drawerExpanded,
            enter = fadeIn(tween(140)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(90)) + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xD2061224))
                    .border(0.8.dp, Color(0xFF67E8F9).copy(alpha = 0.55f), CircleShape)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { swipeDragY = 0f },
                            onDragEnd = {
                                if (swipeDragY < -18f) {
                                    AgentEventBus.takeoverDrawerExpanded.value = true
                                }
                                swipeDragY = 0f
                            },
                            onVerticalDrag = { change, dy ->
                                change.consume()
                                swipeDragY += dy
                            },
                        )
                    }
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF67E8F9).copy(alpha = 0.85f)),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Swipe up for controls",
                        tint = AuroraCyan,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Swipe up for controls",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        color = TextPrimary,
                    )
                }
            }
        }

        // 4B. Expanded Control Drawer (ONLY appears on Swipe UP; collapses cleanly on Swipe DOWN!)
        AnimatedVisibility(
            visible = drawerExpanded,
            enter = fadeIn(tween(150)) + slideInVertically(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
            ) { it },
            exit = fadeOut(tween(110)) + slideOutVertically(
                animationSpec = tween(160),
            ) { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xF5071222))
                    .border(
                        1.dp,
                        Brush.linearGradient(listOf(AuroraCyan.copy(alpha = 0.65f), AuroraViolet.copy(alpha = 0.50f))),
                        RoundedCornerShape(24.dp),
                    )
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { swipeDragY = 0f },
                            onDragEnd = {
                                if (swipeDragY > 36f) collapseDrawer()
                                swipeDragY = 0f
                            },
                            onVerticalDrag = { change, dy ->
                                if (dy > 0f || swipeDragY > 0f) {
                                    change.consume()
                                    swipeDragY += dy
                                }
                            },
                        )
                    }
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Swipe-down grab bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { collapseDrawer() }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.34f)),
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Swipe down to hide controls",
                        tint = TextMuted,
                        modifier = Modifier.padding(start = 6.dp).size(16.dp),
                    )
                }

                // Live status + Pause/Resume + Stop Task
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AuroraMotionCanvas(
                        state = motionState,
                        active = true,
                        showOmniEyes = true,
                        modifier = Modifier.size(34.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPaused) "Paused" else "Active Step",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPaused) Color(0xFFFFB84D) else AuroraCyan,
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0x28FFFFFF),
                        modifier = Modifier.clickable { AgentEventBus.togglePause() },
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (isPaused) "Resume task" else "Pause task",
                            tint = AuroraCyan,
                            modifier = Modifier.padding(12.dp).size(18.dp),
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = AuroraError.copy(alpha = 0.28f),
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, AuroraError.copy(alpha = 0.72f)),
                        modifier = Modifier.clickable {
                            collapseDrawer()
                            onStopTask()
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop Task", tint = AuroraError, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Stop Task",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = AuroraError,
                            )
                        }
                    }
                }

                // Queued follow-up chips
                AnimatedVisibility(visible = queuedFollowUps.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        queuedFollowUps.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(AuroraEmerald.copy(alpha = 0.16f))
                                    .border(0.75.dp, AuroraEmerald.copy(alpha = 0.45f), CircleShape)
                                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "Queued: ${item.take(26)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AuroraEmerald,
                                    maxLines = 1,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove queued prompt",
                                    tint = AuroraEmerald,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { AgentEventBus.removeQueuedFollowUp(idx) },
                                )
                            }
                        }
                    }
                }

                // Follow-Up Queue Input (strictly opts in to focus ONLY on explicit user tap!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xB0101B32))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                        .clickable {
                            AgentEventBus.takeoverInputFocused.value = true
                            runCatching {
                                focusRequester.requestFocus()
                                keyboard?.show()
                            }
                        }
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (followUpInput.isEmpty()) {
                            Text(
                                text = "Queue follow-up mid-task...",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted,
                            )
                        }
                        BasicTextField(
                            value = followUpInput,
                            onValueChange = { followUpInput = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = TextPrimary),
                            cursorBrush = SolidColor(AuroraCyan),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { fs ->
                                    AgentEventBus.takeoverInputFocused.value = fs.isFocused
                                },
                        )
                    }
                    IconButton(
                        onClick = {
                            if (followUpInput.isNotBlank()) {
                                AgentEventBus.enqueueFollowUp(followUpInput)
                                followUpInput = ""
                                collapseDrawer()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Queue follow-up",
                            tint = if (followUpInput.isNotBlank()) AuroraEmerald else TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Plush rounded triangular dart pointer matching the user's reference screenshot:
 * thick rounded apex at (0,0), wide rounded upper-right wing, smooth concave inner elbow,
 * and plush rounded lower-left lobe.
 */
private fun buildRoundedDartPointerPath(ps: Float): Path = Path().apply {
    // Exact hotspot apex (top-left rounded tip) near (0, 0)
    moveTo(0.8f * ps, 6.2f * ps)
    cubicTo(
        -0.4f * ps, 1.4f * ps,
        1.6f * ps, -0.6f * ps,
        6.6f * ps, 1.2f * ps,
    )
    // Upper edge sweeping into plush upper-right rounded wing
    lineTo(22.5f * ps, 6.8f * ps)
    cubicTo(
        27.8f * ps, 8.6f * ps,
        28.2f * ps, 14.6f * ps,
        22.8f * ps, 16.8f * ps,
    )
    // Smooth concave inner elbow tuck
    cubicTo(
        18.2f * ps, 18.6f * ps,
        16.2f * ps, 20.6f * ps,
        15.0f * ps, 24.4f * ps,
    )
    // Plush lower rounded lobe curving smoothly back up to apex
    cubicTo(
        13.2f * ps, 29.8f * ps,
        7.6f * ps, 29.8f * ps,
        5.8f * ps, 24.4f * ps,
    )
    close()
}

private fun DrawScope.drawRoundedDartPointer(
    path: Path,
    x: Float,
    y: Float,
    ps: Float,
    scaleX: Float = 1f,
    scaleY: Float = 1f,
    rotationDeg: Float = 0f,
    shadowOffsetY: Float = 3f,
    tint: Color = Color(0xFF38BDF8),
) {
    translate(left = x, top = y) {
        // Subtle bobbing ground drop shadow
        translate(left = 2f * ps, top = shadowOffsetY) {
            rotate(degrees = rotationDeg, pivot = Offset.Zero) {
                scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset.Zero) {
                    drawPath(path = path, color = Color.Black.copy(alpha = 0.28f))
                }
            }
        }
        rotate(degrees = rotationDeg, pivot = Offset.Zero) {
            scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset.Zero) {
                // Soft neon outer halo bloom
                drawPath(
                    path = path,
                    color = tint.copy(alpha = 0.26f),
                    style = Stroke(width = 8.5f * ps, join = StrokeJoin.Round, cap = StrokeCap.Round),
                )
                drawPath(
                    path = path,
                    color = tint.copy(alpha = 0.46f),
                    style = Stroke(width = 4.2f * ps, join = StrokeJoin.Round, cap = StrokeCap.Round),
                )
                // Rich deep navy-slate glossy interior fill
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF0A4A73),
                            Color(0xFF04223B),
                            Color(0xFF020C21),
                        ),
                        start = Offset(2f * ps, 2f * ps),
                        end = Offset(18f * ps, 26f * ps),
                    ),
                )
                // Crisp glowing rim outline
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFA5F3FC),
                            tint,
                            Color(0xFF0EA5E9),
                        ),
                        start = Offset.Zero,
                        end = Offset(26f * ps, 26f * ps),
                    ),
                    style = Stroke(width = 1.9f * ps, join = StrokeJoin.Round, cap = StrokeCap.Round),
                )
            }
        }
    }
}
