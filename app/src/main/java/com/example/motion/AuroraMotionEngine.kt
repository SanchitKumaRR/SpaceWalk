package com.example.motion

import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Locked 60/120fps procedural motion & metamorphic liquid-morph engine for Omni.
 * Combines:
 * - Crash-proof AGSL RuntimeShader (API 33+) with automatic volumetric Canvas fallback
 * - Expressive Grok Bot-inspired Omni living eyes (blinks, double-blinks, winks, glances,
 *   curious asymmetric tilts, sleepy slumber, and happy crescents)
 * - Continuous spring cross-morphing between states (outgoing contracts while incoming blooms
 *   with liquid squash-and-stretch impulse — zero instant pops!)
 * - Gyroscopic/drag specular caustic shifting
 * - Zero battery drain: cleanly pauses `withFrameNanos` when lifecycle pauses or hidden
 */
@Composable
fun AuroraMotionCanvas(
    state: AuroraMotionState,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    showObjectMorph: Boolean = true,
    showOmniEyes: Boolean = true,
    gyroTilt: Offset = Offset.Zero,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var timeSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(active, lifecycleOwner) {
        if (!active) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { nanos ->
                    if (lastNanos != 0L) {
                        val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        timeSec += dt * state.phase.speedMul
                    }
                    lastNanos = nanos
                }
            }
        }
    }

    val smoothAudio by animateFloatAsState(
        targetValue = state.audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = AuroraPhysics.DAMPING_RATIO, stiffness = AuroraPhysics.STIFFNESS_SNAP),
        label = "audio_smooth",
    )

    val smoothMorph by animateFloatAsState(
        targetValue = state.morphFraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = AuroraPhysics.DAMPING_RATIO, stiffness = AuroraPhysics.STIFFNESS_EXPAND),
        label = "morph_smooth",
    )

    // True liquid state cross-morph: outgoing archetype contracts while incoming blooms
    var previousArchetype by remember { mutableStateOf(state.archetype) }
    var currentArchetype by remember { mutableStateOf(state.archetype) }
    val morphTransition = remember { Animatable(1f) }
    val morphImpulse = remember { Animatable(0f) }

    LaunchedEffect(state.archetype) {
        if (state.archetype != currentArchetype) {
            previousArchetype = currentArchetype
            currentArchetype = state.archetype
            morphTransition.snapTo(0f)
            morphImpulse.snapTo(1f)
            morphTransition.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.76f, stiffness = 310f),
            )
            morphImpulse.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 280f),
            )
        }
    }

    // Smooth color transitions so mood & state shifts pour organically
    val (rawColA, rawColB, rawColC) = state.effectiveColors()
    val colA by animateColorAsState(
        targetValue = rawColA,
        animationSpec = spring(dampingRatio = AuroraPhysics.DAMPING_RATIO, stiffness = 260f),
        label = "col_a_morph",
    )
    val colB by animateColorAsState(
        targetValue = rawColB,
        animationSpec = spring(dampingRatio = AuroraPhysics.DAMPING_RATIO, stiffness = 260f),
        label = "col_b_morph",
    )
    val colC by animateColorAsState(
        targetValue = rawColC,
        animationSpec = spring(dampingRatio = AuroraPhysics.DAMPING_RATIO, stiffness = 260f),
        label = "col_c_morph",
    )

    // Keep expressive eyes visible in Idle, Approval Gate, Task Complete, and Error Alert (fluidly morphing shape!)
    val eyeVisibleTarget = showOmniEyes && when (state.archetype) {
        TaskArchetype.IDLE,
        TaskArchetype.APPROVAL_GATE,
        TaskArchetype.TASK_COMPLETE,
        TaskArchetype.ERROR_ALERT -> true
        else -> false
    }
    val eyeAlpha by animateFloatAsState(
        targetValue = if (eyeVisibleTarget) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 320f),
        label = "eye_alpha",
    )

    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AuroraAgslShader.createOrNull()
        } else null
    }
    var agslFailed by remember { mutableStateOf(false) }

    // Secondary elastic tilt + organic breathing inertia + liquid squash-stretch on state change
    val combinedTiltX = (state.dragTiltX + gyroTilt.x * 0.65f).coerceIn(-1.2f, 1.2f)
    val combinedTiltY = (state.dragTiltY + gyroTilt.y * 0.65f).coerceIn(-1.2f, 1.2f)
    val harmonicOffsetY = when (state.personality.motion) {
        HarmonicMotion.HEARTBEAT -> sin(timeSec * 2.8f) * sin(timeSec * 2.8f) * 2.4f
        HarmonicMotion.SINE_WAVE -> sin(timeSec * 1.4f) * 2.6f
        HarmonicMotion.GRAVITY_BOUNCE -> -abs(sin(timeSec * 1.8f)) * 3.0f
        else -> sin(timeSec * 1.15f) * 1.8f
    }
    // Gentle organic idle squash/stretch breathing + liquid impulse when morphing states
    val tProg = morphTransition.value.coerceIn(0f, 1.2f)
    val morphWave = sin(tProg.coerceIn(0f, 1f) * PI.toFloat())
    val idleSquash = sin(timeSec * 1.45f) * 0.022f
    val elasticScaleX = 1f + idleSquash + morphWave * 0.13f + abs(combinedTiltX) * 0.06f
    val elasticScaleY = 1f - idleSquash - morphWave * 0.09f + abs(combinedTiltY) * 0.06f

    Box(
        modifier = modifier
            .graphicsLayer {
                translationY = harmonicOffsetY
                scaleX = elasticScaleX
                scaleY = elasticScaleY
                rotationX = (combinedTiltY * 9f).coerceIn(-14f, 14f)
                rotationY = (-combinedTiltX * 9f).coerceIn(-14f, 14f)
                cameraDistance = 12f * density
            }
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(percent = 50)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas

            val rimAngle = timeSec * 0.52f + combinedTiltX * 1.35f - 0.85f
            val baseRadius = min(w, h) * 0.40f
            val center = Offset(w * 0.5f, h * 0.5f)

            // 1. Volumetric Liquid Glass Core (AGSL API 33+ with crash-proof fallback latch)
            val drawnWithAgsl = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader != null && !agslFailed) {
                runCatching {
                    agslShader.setFloatUniform("uResolution", w, h)
                    agslShader.setFloatUniform("uTime", timeSec)
                    agslShader.setFloatUniform("uAudio", smoothAudio)
                    agslShader.setFloatUniform("uMorph", smoothMorph)
                    agslShader.setFloatUniform("uIntensity", state.intensity.amplitude)
                    agslShader.setFloatUniform("uRimAngle", rimAngle)
                    agslShader.setFloatUniform("uShapeMode", state.personality.geometry.ordinal.toFloat())
                    agslShader.setColorUniform("uColorA", toArgbInt(colA))
                    agslShader.setColorUniform("uColorB", toArgbInt(colB))
                    agslShader.setColorUniform("uColorC", toArgbInt(colC))
                    drawRect(brush = ShaderBrush(agslShader), size = size)
                    true
                }.getOrElse {
                    agslFailed = true
                    false
                }
            } else {
                false
            }
            if (!drawnWithAgsl) {
                drawVolumetricFallback(
                    center = center,
                    radius = baseRadius,
                    time = timeSec,
                    audio = smoothAudio,
                    morph = smoothMorph,
                    colA = colA,
                    colB = colB,
                    colC = colC,
                    rimAngle = rimAngle,
                    intensity = state.intensity.amplitude,
                )
            }

            // 2. Crisp translucent outer bubble shell sheen inspired by attached Omni logo
            if (smoothMorph < 0.45f) {
                drawBubbleGlassShell(
                    center = center,
                    radius = baseRadius,
                    time = timeSec,
                    colA = colA,
                    colB = colB,
                    rimAngle = rimAngle,
                    alpha = (1f - smoothMorph * 2.1f).coerceIn(0f, 1f),
                )
            }

            // 3. Ambient Micro-Particles & Restless Satellite Droplets
            drawAmbientParticles(
                center = center,
                radius = baseRadius * 0.94f,
                time = timeSec,
                style = state.personality.particles,
                colA = colA,
                colB = colB,
                colC = colC,
                audio = smoothAudio,
            )

            // 4. Expressive Grok Bot-inspired Omni Eyes (blinks, double-blinks, winks, glances, mood morphs)
            if (eyeAlpha > 0.02f) {
                val isSleepy = state.archetype == TaskArchetype.IDLE &&
                    state.personality.mood == ColorMood.DEEP_INDIGO &&
                    state.intensity == EmotionalIntensity.CALM
                drawOmniEyes(
                    center = center,
                    radius = baseRadius,
                    time = timeSec,
                    gazeX = combinedTiltX,
                    gazeY = combinedTiltY,
                    alpha = eyeAlpha,
                    sleepy = isSleepy,
                    archetype = state.archetype,
                    audio = smoothAudio,
                )
            }

            // 5. Continuous Liquid Cross-Morphing Object Overlays (never instant pop!)
            if (showObjectMorph) {
                val p = morphTransition.value.coerceIn(0f, 1f)
                if (p < 0.98f && previousArchetype != currentArchetype) {
                    val outScale = 1f - 0.45f * p
                    scale(scale = outScale, pivot = center) {
                        rotate(degrees = -18f * p, pivot = center) {
                            drawArchetypeOverlay(
                                archetype = previousArchetype,
                                center = center,
                                radius = baseRadius,
                                time = timeSec,
                                audio = smoothAudio,
                                completionProgress = state.completionProgress,
                                geometry = state.personality.geometry,
                                motion = state.personality.motion,
                                showEyes = showOmniEyes,
                                colA = colA.copy(alpha = (1f - p) * colA.alpha),
                                colB = colB.copy(alpha = (1f - p) * colB.alpha),
                                colC = colC.copy(alpha = (1f - p) * colC.alpha),
                            )
                        }
                    }
                }
                val inScale = 0.52f + 0.48f * morphTransition.value.coerceIn(0f, 1.18f)
                val inAlpha = (p * 1.15f).coerceIn(0f, 1f)
                scale(scale = inScale, pivot = center) {
                    rotate(degrees = (1f - p) * 14f, pivot = center) {
                        drawArchetypeOverlay(
                            archetype = currentArchetype,
                            center = center,
                            radius = baseRadius,
                            time = timeSec,
                            audio = smoothAudio,
                            completionProgress = state.completionProgress,
                            geometry = state.personality.geometry,
                            motion = state.personality.motion,
                            showEyes = showOmniEyes,
                            colA = colA.copy(alpha = inAlpha * colA.alpha),
                            colB = colB.copy(alpha = inAlpha * colB.alpha),
                            colC = colC.copy(alpha = inAlpha * colC.alpha),
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawArchetypeOverlay(
    archetype: TaskArchetype,
    center: Offset,
    radius: Float,
    time: Float,
    audio: Float,
    completionProgress: Float,
    geometry: BaseGeometry,
    motion: HarmonicMotion,
    showEyes: Boolean,
    colA: Color,
    colB: Color,
    colC: Color,
) {
    when (archetype) {
        TaskArchetype.IDLE -> drawIdleGeometryAccent(
            center = center,
            radius = radius,
            time = time,
            geometry = geometry,
            motion = motion,
            colA = colA,
            colB = colB,
            colC = colC,
        )
        TaskArchetype.DEEP_RESEARCH -> drawDeepResearchMorph(center, radius, time, colA, colB, colC)
        TaskArchetype.CODING_TERMINAL -> drawCodingMorph(center, radius, time, colA, colB, colC)
        TaskArchetype.UI_CONTROL -> drawUiControlMorph(center, radius, time, colA, colB)
        TaskArchetype.LISTENING, TaskArchetype.SPEAKING ->
            drawAudioWaveformMorph(center, radius, time, audio, colA, colB, colC)
        TaskArchetype.SEARCHING_BROWSING -> drawSearchingGlobeMorph(center, radius, time, colA, colB)
        TaskArchetype.VISION_SCAN -> drawVisionIrisMorph(center, radius, time, colA, colB, colC)
        TaskArchetype.TASK_COMPLETE ->
            drawTaskCompleteMorph(center, radius, time, completionProgress, colA, colB, drawCheckmark = !showEyes)
        TaskArchetype.APPROVAL_GATE -> drawApprovalGateMorph(center, radius, time, colA, colB, drawCenterDot = !showEyes)
        TaskArchetype.ERROR_ALERT -> drawErrorMorph(center, radius, time, colA, colB, drawBang = !showEyes)
    }
}

private fun DrawScope.drawBubbleGlassShell(
    center: Offset,
    radius: Float,
    time: Float,
    colA: Color,
    colB: Color,
    rimAngle: Float,
    alpha: Float,
) {
    val r = radius * (1.01f + sin(time * 1.45f) * 0.02f)
    // Undulating inner membrane wobble echoing attached bubble sprite
    val innerMembrane = Path()
    val segs = 48
    for (i in 0..segs) {
        val a = (i.toFloat() / segs) * (2f * PI.toFloat())
        val wobble = 1f + 0.055f * sin(a * 3f + time * 1.4f) + 0.032f * cos(a * 2f - time * 1.1f)
        val pr = r * 0.86f * wobble
        val p = center + Offset(cos(a) * pr, sin(a) * pr)
        if (i == 0) innerMembrane.moveTo(p.x, p.y) else innerMembrane.lineTo(p.x, p.y)
    }
    innerMembrane.close()
    drawPath(
        path = innerMembrane,
        brush = Brush.linearGradient(
            listOf(colA.copy(alpha = 0.24f * alpha), Color.Transparent, colB.copy(alpha = 0.26f * alpha)),
            start = center - Offset(r, r),
            end = center + Offset(r, r),
        ),
        style = Stroke(width = (r * 0.048f).coerceAtLeast(1.4f)),
    )

    // Crisp outer glass bubble rim with cyan-violet iridescent sweep
    val lightStart = center + Offset(cos(rimAngle) * r, sin(rimAngle) * r)
    val lightEnd = center - Offset(cos(rimAngle) * r, sin(rimAngle) * r)
    drawCircle(
        brush = Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.85f * alpha),
                0.28f to Color(0xFF9DF2FF).copy(alpha = 0.65f * alpha),
                0.62f to Color(0xFF8A9EFF).copy(alpha = 0.36f * alpha),
                1.0f to Color(0xFFC27CFF).copy(alpha = 0.68f * alpha),
            ),
            start = lightStart,
            end = lightEnd,
        ),
        radius = r,
        center = center,
        style = Stroke(width = (r * 0.032f).coerceAtLeast(1.3f)),
    )

    // Top-left glossy curved crescent reflection
    drawArc(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.68f * alpha), Color.Transparent),
        ),
        startAngle = 198f,
        sweepAngle = 72f,
        useCenter = false,
        topLeft = center - Offset(r * 0.88f, r * 0.88f),
        size = Size(r * 1.76f, r * 1.76f),
        style = Stroke(width = (r * 0.042f).coerceAtLeast(1.5f), cap = StrokeCap.Round),
    )

    // Bottom soft reflected caustic arc
    drawArc(
        color = Color(0xFFBDE8FF).copy(alpha = 0.34f * alpha),
        startAngle = 36f,
        sweepAngle = 82f,
        useCenter = false,
        topLeft = center - Offset(r * 0.86f, r * 0.86f),
        size = Size(r * 1.72f, r * 1.72f),
        style = Stroke(width = (r * 0.025f).coerceAtLeast(1f), cap = StrokeCap.Round),
    )
}

/**
 * Grok Bot-inspired living eye engine:
 * - Natural blinks, double-blinks, and playful occasional single-eye winks
 * - Smooth curious glance saccades (looking around with matching head tilt)
 * - Expressive mood shapes (happy crescents on Task Complete, curious asymmetric eyes
 *   on Approval Gate, droopy slumber eyes late at night, slanted alert on Error)
 */
private fun DrawScope.drawOmniEyes(
    center: Offset,
    radius: Float,
    time: Float,
    gazeX: Float,
    gazeY: Float,
    alpha: Float,
    sleepy: Boolean,
    archetype: TaskArchetype,
    audio: Float,
) {
    // 18-second organic idle choreography cycle
    val tCycle = time % 18f
    var leftBlink = 1f
    var rightBlink = 1f

    fun blinkCurve(start: Float, dur: Float): Float {
        if (tCycle < start || tCycle > start + dur) return 1f
        val u = (tCycle - start) / dur
        return abs(cos(u * PI.toFloat())).coerceAtLeast(0.10f)
    }

    // Single blink, double blink, sleepy slow blink, and cheeky single-eye wink!
    val single1 = blinkCurve(2.8f, 0.19f)
    val dbl1 = blinkCurve(7.4f, 0.16f)
    val dbl2 = blinkCurve(7.68f, 0.17f)
    val winkRight = blinkCurve(12.2f, 0.34f)
    val single2 = blinkCurve(15.6f, 0.21f)

    val commonBlink = min(single1, min(dbl1, min(dbl2, single2)))
    leftBlink = commonBlink
    rightBlink = min(commonBlink, if (archetype == TaskArchetype.IDLE && !sleepy) winkRight else 1f)

    // Curious glance saccades: smoothly shifts look direction across the 18s cycle
    val (glanceX, glanceY, extraTilt) = when {
        archetype == TaskArchetype.APPROVAL_GATE -> Triple(0.06f, -0.05f, 8f)
        archetype == TaskArchetype.TASK_COMPLETE -> Triple(0.0f, -0.08f, 0f)
        archetype == TaskArchetype.ERROR_ALERT -> Triple(0.0f, 0.04f, -4f)
        tCycle in 4.2f..5.9f -> {
            val w = sin(((tCycle - 4.2f) / 1.7f) * PI.toFloat())
            Triple(-0.18f * w + 0.10f, -0.06f * w - 0.10f, -10f * w)
        }
        tCycle in 9.0f..11.2f -> {
            val w = sin(((tCycle - 9.0f) / 2.2f) * PI.toFloat())
            Triple(0.24f * w + 0.08f, -0.18f * w - 0.06f, 9f * w)
        }
        tCycle in 13.4f..14.8f -> {
            val w = sin(((tCycle - 13.4f) / 1.4f) * PI.toFloat())
            Triple(-0.10f * w + 0.12f, 0.10f * w - 0.08f, -6f * w)
        }
        else -> Triple(
            0.12f + sin(time * 0.65f) * 0.04f,
            -0.12f + cos(time * 0.55f) * 0.03f,
            0f,
        )
    }

    val effGazeX = (glanceX + gazeX * 0.22f).coerceIn(-0.36f, 0.36f)
    val effGazeY = (glanceY + gazeY * 0.18f).coerceIn(-0.30f, 0.28f)

    val baseEyeH = radius * when {
        sleepy -> 0.08f
        archetype == TaskArchetype.APPROVAL_GATE -> 0.26f
        archetype == TaskArchetype.TASK_COMPLETE -> 0.19f
        else -> 0.24f + audio * 0.05f
    }
    val eyeW = radius * 0.125f
    val sep = radius * 0.19f
    val gazeOffset = Offset(effGazeX * radius * 0.48f, effGazeY * radius * 0.38f)
    val tiltDeg = -6f + effGazeX * 14f + extraTilt
    val eyeCenterBase = center + gazeOffset

    rotate(degrees = tiltDeg, pivot = eyeCenterBase) {
        for (idx in listOf(-1, 1)) {
            val scalePerspective = if (idx == 1) 0.94f else 1.0f
            val blink = if (idx == -1) leftBlink else rightBlink
            val ew = eyeW * scalePerspective
            val eh = (baseEyeH * scalePerspective * blink).coerceAtLeast(radius * 0.04f)
            val ex = eyeCenterBase.x + idx * sep
            val ey = eyeCenterBase.y
            val corner = CornerRadius(ew * 0.5f, ew * 0.5f)

            // Soft cyan ambient glow
            drawRoundRect(
                color = Color(0xFF8BE9FD).copy(alpha = 0.26f * alpha),
                topLeft = Offset(ex - ew * 0.85f, ey - eh * 0.65f),
                size = Size(ew * 1.7f, eh * 1.3f),
                cornerRadius = CornerRadius(ew * 0.85f, ew * 0.85f),
            )
            // Sleek normal luminous white-cyan pill eye
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF).copy(alpha = 0.96f * alpha),
                        Color(0xFFD8F3FF).copy(alpha = 0.88f * alpha),
                    ),
                    startY = ey - eh * 0.5f,
                    endY = ey + eh * 0.5f,
                ),
                topLeft = Offset(ex - ew * 0.5f, ey - eh * 0.5f),
                size = Size(ew, eh),
                cornerRadius = corner,
            )
        }
    }
}

private fun toArgbInt(color: Color): Int = AndroidColor.argb(
    (color.alpha * 255).toInt(),
    (color.red * 255).toInt(),
    (color.green * 255).toInt(),
    (color.blue * 255).toInt(),
)

private fun DrawScope.drawVolumetricFallback(
    center: Offset,
    radius: Float,
    time: Float,
    audio: Float,
    morph: Float,
    colA: Color,
    colB: Color,
    colC: Color,
    rimAngle: Float,
    intensity: Float,
) {
    val breathe = 1f + sin(time * 1.45f) * 0.045f * intensity + audio * 0.1f
    val r = radius * breathe

    // Outer soft halo strictly bounded inside circle (no square clipping!)
    val haloRadius = (r * 1.20f).coerceAtMost(min(size.width, size.height) * 0.49f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(colA.copy(alpha = 0.28f), colB.copy(alpha = 0.08f), Color.Transparent),
            center = center,
            radius = haloRadius,
        ),
        radius = haloRadius,
        center = center,
    )

    // Rich opaque obsidian-azure-violet orb body (no background bleed!)
    if (morph < 0.15f) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF133B70), Color(0xFF0A1836), Color(0xFF170D33)),
                center = center - Offset(r * 0.18f, r * 0.22f),
                radius = r * 1.08f,
            ),
            radius = r,
            center = center,
        )
    } else {
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF102A54), Color(0xFF081228))),
            topLeft = Offset(center.x - size.width * 0.46f, center.y - r),
            size = Size(size.width * 0.92f, r * 2f),
            cornerRadius = CornerRadius(r * (1f - 0.35f * morph)),
        )
    }

    // Domain-inspired fluid lobes (vibrant luminous aurora ink over opaque core)
    val lobe1 = center + Offset(cos(time * 0.9f) * r * 0.28f, sin(time * 1.1f) * r * 0.24f)
    val lobe2 = center + Offset(cos(time * 0.7f + 2.1f) * r * 0.30f, sin(time * 0.85f + 1.8f) * r * 0.26f)
    val lobe3 = center + Offset(cos(time * 1.05f + 4.2f) * r * 0.22f, sin(time * 0.65f + 3.4f) * r * 0.28f)

    drawCircle(
        brush = Brush.radialGradient(listOf(colA.copy(alpha = 0.80f), Color.Transparent), lobe1, r * 0.80f),
        radius = r * 0.80f,
        center = lobe1,
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(colB.copy(alpha = 0.72f), Color.Transparent), lobe2, r * 0.76f),
        radius = r * 0.76f,
        center = lobe2,
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(colC.copy(alpha = 0.60f), Color.Transparent), lobe3, r * 0.68f),
        radius = r * 0.68f,
        center = lobe3,
    )

    // #1FFFFFFF specular glass rim glow shifting with orientation
    val lightStart = center + Offset(cos(rimAngle) * r, sin(rimAngle) * r)
    val lightEnd = center - Offset(cos(rimAngle) * r, sin(rimAngle) * r)
    drawCircle(
        brush = Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.72f),
                0.3f to colA.copy(alpha = 0.45f),
                0.7f to Color(0x1FFFFFFF),
                1.0f to colB.copy(alpha = 0.52f),
            ),
            start = lightStart,
            end = lightEnd,
        ),
        radius = r,
        center = center,
        style = Stroke(width = (r * 0.045f).coerceAtLeast(1.4f)),
    )

    // Top-left liquid glass glint
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.52f), Color.Transparent),
            center = center + Offset(-r * 0.28f, -r * 0.30f),
            radius = r * 0.34f,
        ),
        radius = r * 0.34f,
        center = center + Offset(-r * 0.28f, -r * 0.30f),
    )
}

private fun DrawScope.drawAmbientParticles(
    center: Offset,
    radius: Float,
    time: Float,
    style: ParticleStyle,
    colA: Color,
    colB: Color,
    colC: Color,
    audio: Float,
) {
    val count = when (style) {
        ParticleStyle.STARDUST -> 8
        ParticleStyle.SPARK_DRIFT -> 10
        ParticleStyle.ORBIT_NODES -> 5
    }
    for (i in 0 until count) {
        val phase = i * (2f * PI.toFloat() / count)
        val speed = when (style) {
            ParticleStyle.STARDUST -> 0.55f + (i % 3) * 0.18f
            ParticleStyle.SPARK_DRIFT -> 1.15f + (i % 2) * 0.35f
            ParticleStyle.ORBIT_NODES -> 0.85f
        }
        val dist = radius * when (style) {
            ParticleStyle.STARDUST -> 0.58f + 0.32f * sin(time * 0.7f + phase)
            ParticleStyle.SPARK_DRIFT -> 0.45f + 0.48f * ((time * 0.45f + i * 0.17f) % 1f)
            ParticleStyle.ORBIT_NODES -> 0.80f + 0.16f * sin(time * 1.4f + i) + audio * 0.10f
        }
        val angle = phase + time * speed
        val pos = center + Offset(cos(angle) * dist, sin(angle) * dist * 0.82f)
        val color = when (i % 3) {
            0 -> colA
            1 -> colB
            else -> colC
        }
        val dotSize = if (style == ParticleStyle.ORBIT_NODES) radius * 0.068f else radius * 0.032f
        val alpha = if (style == ParticleStyle.SPARK_DRIFT) {
            (1f - ((time * 0.45f + i * 0.17f) % 1f)) * 0.85f
        } else 0.75f
        drawCircle(color.copy(alpha = alpha), radius = dotSize, center = pos)
        if (style == ParticleStyle.ORBIT_NODES) {
            drawCircle(color.copy(alpha = 0.25f), radius = dotSize * 2.1f, center = pos)
        }
    }
}

private fun DrawScope.drawIdleGeometryAccent(
    center: Offset,
    radius: Float,
    time: Float,
    geometry: BaseGeometry,
    motion: HarmonicMotion,
    colA: Color,
    colB: Color,
    colC: Color,
) {
    val stroke = (radius * 0.032f).coerceAtLeast(1.2f)
    when (geometry) {
        BaseGeometry.AURORA_RING -> {
            // Subtle tilted planet ring echoing Aurora AI logo!
            rotate(degrees = -18f + sin(time * 0.4f) * 6f, pivot = center) {
                drawOval(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, colA.copy(alpha = 0.78f), colB.copy(alpha = 0.85f), Color.Transparent),
                    ),
                    topLeft = center - Offset(radius * 1.05f, radius * 0.30f),
                    size = Size(radius * 2.10f, radius * 0.60f),
                    style = Stroke(width = stroke * 1.15f),
                )
            }
        }
        BaseGeometry.CRYSTAL_PRISM -> {
            val sides = 6
            val path = Path()
            for (i in 0..sides) {
                val a = time * 0.45f + i * (2f * PI.toFloat() / sides)
                val pr = radius * 0.72f
                val p = center + Offset(cos(a) * pr, sin(a) * pr)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            drawPath(path, colA.copy(alpha = 0.42f), style = Stroke(stroke))
        }
        BaseGeometry.HARMONIC_RIPPLE -> {
            for (k in 0..2) {
                val prog = (time * 0.55f + k * 0.33f) % 1f
                drawCircle(
                    color = colA.copy(alpha = (1f - prog) * 0.45f),
                    radius = radius * (0.38f + prog * 0.62f),
                    center = center,
                    style = Stroke(stroke),
                )
            }
        }
        BaseGeometry.CONSTELLATION -> {
            val pts = List(5) { idx ->
                val a = idx * 1.25f + time * 0.32f
                val rr = radius * (0.58f + 0.16f * sin(time * 0.9f + idx))
                center + Offset(cos(a) * rr, sin(a) * rr)
            }
            for (i in 0 until pts.size - 1) {
                drawLine(Color.White.copy(alpha = 0.25f), pts[i], pts[i + 1], stroke * 0.7f)
            }
            pts.forEach { drawCircle(Color.White.copy(alpha = 0.8f), radius * 0.042f, it) }
        }
        BaseGeometry.ORBIT_CAPSULE -> {
            rotate(degrees = sin(time * 0.7f) * 18f, pivot = center) {
                drawOval(
                    color = colB.copy(alpha = 0.48f),
                    topLeft = center - Offset(radius * 0.86f, radius * 0.36f),
                    size = Size(radius * 1.72f, radius * 0.72f),
                    style = Stroke(stroke),
                )
            }
        }
        else -> {
            if (motion == HarmonicMotion.LISSAJOUS) {
                val p = center + Offset(sin(time * 2f) * radius * 0.72f, sin(time * 3f) * radius * 0.46f)
                drawCircle(Color.White.copy(alpha = 0.68f), radius * 0.055f, p)
            }
        }
    }
}

private fun DrawScope.drawDeepResearchMorph(
    center: Offset,
    radius: Float,
    time: Float,
    colA: Color,
    colB: Color,
    colC: Color,
) {
    val stroke = (radius * 0.042f).coerceAtLeast(1.4f)
    // Revolving orbital ring + source nodes
    drawCircle(colA.copy(alpha = 0.34f), radius * 0.74f, center, style = Stroke(stroke * 0.75f))
    drawCircle(colB.copy(alpha = 0.42f), radius * 0.46f, center, style = Stroke(stroke * 0.8f))

    // Revolving source dots
    for (n in 0..3) {
        val a = time * 1.9f + n * (PI.toFloat() / 2f)
        val pos = center + Offset(cos(a) * radius * 0.74f, sin(a) * radius * 0.74f)
        drawCircle(if (n % 2 == 0) colA else colC, stroke * 1.3f, pos)
    }

    // Vertical aurora laser scanning light sheet across aperture lens
    val scanX = center.x + sin(time * 2.6f) * radius * 0.56f
    drawLine(
        brush = Brush.verticalGradient(
            listOf(Color.Transparent, colA, Color.White, colC, Color.Transparent),
            startY = center.y - radius * 0.65f,
            endY = center.y + radius * 0.65f,
        ),
        start = Offset(scanX, center.y - radius * 0.65f),
        end = Offset(scanX, center.y + radius * 0.65f),
        strokeWidth = stroke * 1.3f,
        cap = StrokeCap.Round,
    )

    // Rotating lens radar sweep cone
    rotate(degrees = time * 115f, pivot = center) {
        drawArc(
            brush = Brush.sweepGradient(
                0f to Color.Transparent,
                0.15f to colA.copy(alpha = 0.60f),
                0.16f to Color.Transparent,
                1f to Color.Transparent,
                center = center,
            ),
            startAngle = 0f,
            sweepAngle = 52f,
            useCenter = true,
            topLeft = center - Offset(radius * 0.62f, radius * 0.62f),
            size = Size(radius * 1.24f, radius * 1.24f),
        )
    }

    // Inner prism diamond
    val prism = Path()
    for (i in 0..3) {
        val a = time * 1.4f + i * (PI.toFloat() / 2f)
        val p = center + Offset(cos(a) * radius * 0.24f, sin(a) * radius * 0.24f)
        if (i == 0) prism.moveTo(p.x, p.y) else prism.lineTo(p.x, p.y)
    }
    prism.close()
    drawPath(prism, colC.copy(alpha = 0.30f))
    drawPath(prism, Color.White.copy(alpha = 0.92f), style = Stroke(stroke * 0.8f))
}

private fun DrawScope.drawCodingMorph(
    center: Offset,
    radius: Float,
    time: Float,
    colA: Color,
    colB: Color,
    colC: Color,
) {
    val stroke = (radius * 0.068f).coerceAtLeast(2f)
    val pulse = 0.92f + 0.08f * sin(time * 4.5f)
    val dx = radius * 0.38f * pulse
    val dy = radius * 0.34f * pulse

    // Left `{` and right `}` neon braces
    val left = Path().apply {
        moveTo(center.x - dx * 0.4f, center.y - dy)
        cubicTo(center.x - dx, center.y - dy, center.x - dx * 0.7f, center.y - dy * 0.2f, center.x - dx * 1.25f, center.y)
        cubicTo(center.x - dx * 0.7f, center.y + dy * 0.2f, center.x - dx, center.y + dy, center.x - dx * 0.4f, center.y + dy)
    }
    val right = Path().apply {
        moveTo(center.x + dx * 0.4f, center.y - dy)
        cubicTo(center.x + dx, center.y - dy, center.x + dx * 0.7f, center.y - dy * 0.2f, center.x + dx * 1.25f, center.y)
        cubicTo(center.x + dx * 0.7f, center.y + dy * 0.2f, center.x + dx, center.y + dy, center.x + dx * 0.4f, center.y + dy)
    }
    drawPath(left, Color.White.copy(alpha = 0.95f), style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(right, colB.copy(alpha = 0.95f), style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))

    // Procedural gliding matrix syntax particles
    for (i in 0..3) {
        val barProg = (time * 1.7f + i * 0.26f) % 1f
        val y = center.y + (i - 1.5f) * radius * 0.14f
        val halfW = radius * (0.06f + 0.18f * sin(barProg * PI.toFloat()))
        val drift = (barProg - 0.5f) * radius * 0.18f
        drawLine(
            color = (if (i % 2 == 0) colC else colA).copy(alpha = 0.85f),
            start = Offset(center.x - halfW + drift, y),
            end = Offset(center.x + halfW + drift, y),
            strokeWidth = stroke * 0.52f,
            cap = StrokeCap.Round,
        )
    }

    // Blinking monospace caret core
    val caretOn = (time * 2.2f).toInt() % 2 == 0
    if (caretOn) {
        drawLine(
            color = Color.White,
            start = Offset(center.x, center.y - radius * 0.16f),
            end = Offset(center.x, center.y + radius * 0.16f),
            strokeWidth = stroke * 0.65f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawUiControlMorph(
    center: Offset,
    radius: Float,
    time: Float,
    colA: Color,
    colB: Color,
) {
    val stroke = (radius * 0.046f).coerceAtLeast(1.6f)
    for (i in 0..1) {
        val p = (time * 1.35f + i * 0.5f) % 1f
        drawCircle(
            color = colA.copy(alpha = (1f - p) * 0.78f),
            radius = radius * (0.14f + p * 0.64f),
            center = center,
            style = Stroke(stroke),
        )
    }
    rotate(degrees = sin(time * 2.1f) * 24f, pivot = center) {
        val cursor = Path().apply {
            moveTo(center.x - radius * 0.08f, center.y - radius * 0.22f)
            lineTo(center.x + radius * 0.24f, center.y + radius * 0.06f)
            lineTo(center.x + radius * 0.04f, center.y + radius * 0.09f)
            lineTo(center.x - radius * 0.05f, center.y + radius * 0.28f)
            close()
        }
        drawPath(cursor, Color.White.copy(alpha = 0.95f))
        drawPath(cursor, colB, style = Stroke(stroke * 0.5f))
    }
}

private fun DrawScope.drawAudioWaveformMorph(
    center: Offset,
    radius: Float,
    time: Float,
    audio: Float,
    colA: Color,
    colB: Color,
    colC: Color,
) {
    val bars = 7
    val spacing = radius * 0.175f
    val barW = (radius * 0.088f).coerceAtLeast(2.2f)
    val energy = (0.36f + audio * 0.88f).coerceIn(0.25f, 1.32f)

    for (i in 0 until bars) {
        val distFromMid = abs(i - bars / 2f) / (bars / 2f)
        val env = 1f - distFromMid * 0.52f
        val wave = 0.42f + 0.58f * abs(sin(time * (5.1f + i * 0.5f) + i * 0.7f))
        val h = radius * 0.98f * env * wave * energy
        val x = center.x + (i - (bars - 1) / 2f) * spacing
        val c = when (i % 3) {
            0 -> colA
            1 -> Color.White
            else -> colB
        }
        drawLine(
            color = c.copy(alpha = 0.95f),
            start = Offset(x, center.y - h * 0.5f),
            end = Offset(x, center.y + h * 0.5f),
            strokeWidth = barW,
            cap = StrokeCap.Round,
        )
    }
    drawCircle(
        color = colC.copy(alpha = 0.28f + audio * 0.35f),
        radius = radius * (0.76f + audio * 0.14f),
        center = center,
        style = Stroke(barW * 0.42f),
    )
}

private fun DrawScope.drawSearchingGlobeMorph(
    center: Offset,
    radius: Float,
    time: Float,
    colA: Color,
    colB: Color,
) {
    val stroke = (radius * 0.042f).coerceAtLeast(1.4f)
    val r = radius * 0.58f
    drawCircle(colA.copy(alpha = 0.85f), r, center, style = Stroke(stroke))
    val phase = abs(cos(time * 1.4f)).coerceAtLeast(0.15f)
    drawOval(
        color = colB.copy(alpha = 0.85f),
        topLeft = center - Offset(r * phase, r),
        size = Size(r * 2f * phase, r * 2f),
        style = Stroke(stroke * 0.85f),
    )
    drawLine(colA.copy(alpha = 0.55f), Offset(center.x - r, center.y), Offset(center.x + r, center.y), stroke * 0.8f)
    val latPhase = sin(time * 1.1f) * r * 0.45f
    drawLine(colB.copy(alpha = 0.45f), Offset(center.x - r * 0.86f, center.y + latPhase), Offset(center.x + r * 0.86f, center.y + latPhase), stroke * 0.65f)
    val a = time * 2.2f
    drawCircle(Color.White, stroke * 1.8f, center + Offset(cos(a) * r, sin(a) * r))
}

private fun DrawScope.drawVisionIrisMorph(
    center: Offset,
    radius: Float,
    time: Float,
    colA: Color,
    colB: Color,
    colC: Color,
) {
    val stroke = (radius * 0.045f).coerceAtLeast(1.4f)
    rotate(degrees = time * 42f, pivot = center) {
        drawCircle(
            color = colA.copy(alpha = 0.88f),
            radius = radius * 0.58f,
            center = center,
            style = Stroke(
                width = stroke,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(radius * 0.28f, radius * 0.14f)),
            ),
        )
    }
    drawCircle(colB.copy(alpha = 0.72f), radius * (0.20f + 0.06f * sin(time * 3f)), center, style = Stroke(stroke))
    val sweepY = center.y + sin(time * 2.8f) * radius * 0.44f
    drawLine(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, colC, Color.White, colC, Color.Transparent),
            startX = center.x - radius * 0.62f,
            endX = center.x + radius * 0.62f,
        ),
        start = Offset(center.x - radius * 0.62f, sweepY),
        end = Offset(center.x + radius * 0.62f, sweepY),
        strokeWidth = stroke * 1.1f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawTaskCompleteMorph(
    center: Offset,
    radius: Float,
    time: Float,
    completionProgress: Float,
    colA: Color,
    colB: Color,
    drawCheckmark: Boolean = true,
) {
    val stroke = (radius * 0.088f).coerceAtLeast(2.4f)
    val bloom = (time * 0.7f) % 1f
    drawCircle(
        color = colA.copy(alpha = (1f - bloom) * 0.56f),
        radius = radius * (0.62f + bloom * 0.44f),
        center = center,
        style = Stroke(stroke * 0.48f),
    )
    if (!drawCheckmark) {
        drawCircle(
            color = colB.copy(alpha = 0.35f),
            radius = radius * 0.84f,
            center = center,
            style = Stroke(stroke * 0.34f),
        )
        return
    }

    val p = if (completionProgress > 0f) completionProgress.coerceIn(0f, 1f) else 1f
    val p1 = center + Offset(-radius * 0.28f, radius * 0.03f)
    val p2 = center + Offset(-radius * 0.06f, radius * 0.25f)
    val p3 = center + Offset(radius * 0.34f, -radius * 0.20f)

    val path = Path().apply {
        moveTo(p1.x, p1.y)
        val seg1 = (p / 0.4f).coerceIn(0f, 1f)
        lineTo(p1.x + (p2.x - p1.x) * seg1, p1.y + (p2.y - p1.y) * seg1)
        if (p > 0.4f) {
            val seg2 = ((p - 0.4f) / 0.6f).coerceIn(0f, 1f)
            lineTo(p2.x + (p3.x - p2.x) * seg2, p2.y + (p3.y - p2.y) * seg2)
        }
    }
    drawPath(path, colB.copy(alpha = 0.55f), style = Stroke(stroke * 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color.White, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawApprovalGateMorph(
    center: Offset,
    radius: Float,
    time: Float,
    colA: Color,
    colB: Color,
    drawCenterDot: Boolean = true,
) {
    val stroke = (radius * 0.06f).coerceAtLeast(1.8f)
    val s = radius * (if (drawCenterDot) 0.44f else 0.78f + 0.05f * sin(time * 4f))
    val diamond = Path().apply {
        moveTo(center.x, center.y - s)
        lineTo(center.x + s, center.y)
        lineTo(center.x, center.y + s)
        lineTo(center.x - s, center.y)
        close()
    }
    drawPath(diamond, colA.copy(alpha = if (drawCenterDot) 0.30f else 0.14f))
    drawPath(diamond, colB.copy(alpha = 0.88f), style = Stroke(stroke, join = StrokeJoin.Round))
    if (drawCenterDot) {
        drawCircle(Color.White, stroke * 1.15f, center)
    }
}

private fun DrawScope.drawErrorMorph(
    center: Offset,
    radius: Float,
    time: Float,
    colA: Color,
    colB: Color,
    drawBang: Boolean = true,
) {
    val stroke = (radius * 0.08f).coerceAtLeast(2f)
    val pulse = 0.9f + 0.1f * sin(time * 6f)
    drawCircle(colA.copy(alpha = 0.24f), radius * 0.72f * pulse, center, style = if (drawBang) androidx.compose.ui.graphics.drawscope.Fill else Stroke(stroke * 0.55f))
    if (drawBang) {
        drawLine(Color.White, center + Offset(0f, -radius * 0.24f), center + Offset(0f, radius * 0.08f), stroke, StrokeCap.Round)
        drawCircle(colB, stroke * 0.72f, center + Offset(0f, radius * 0.26f))
    }
}
