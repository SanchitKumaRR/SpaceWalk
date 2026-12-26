package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.agent.AgentEventBus
import com.example.audio.HapticEngine
import com.example.audio.SoundEffectEngine
import com.example.motion.AuroraMotionCanvas
import com.example.motion.AuroraMotionState
import com.example.motion.BaseGeometry
import com.example.motion.ColorMood
import com.example.motion.EmotionalIntensity
import com.example.motion.HarmonicMotion
import com.example.motion.IdlePersonality
import com.example.motion.ParticleStyle
import com.example.motion.TaskArchetype
import com.example.motion.rememberGyroTilt
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraViolet
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.random.Random

/**
 * Interactive Motion Lab / Preview Animation Gallery.
 * Explore 1,008 idle personalities and all 10 signature object-morph archetypes at 60/120fps.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimationGalleryScreen() {
    val context = LocalContext.current
    val gyro by rememberGyroTilt(enabled = true)

    var personality by remember { mutableStateOf(IdlePersonality()) }
    var archetype by remember { mutableStateOf(TaskArchetype.IDLE) }
    var intensity by remember { mutableStateOf(EmotionalIntensity.FOCUSED) }
    var simAudio by remember { mutableFloatStateOf(0.45f) }
    var morph by remember { mutableFloatStateOf(0f) }

    val previewState = AuroraMotionState(
        personality = personality,
        archetype = archetype,
        intensity = intensity,
        audioLevel = simAudio,
        morphFraction = morph,
        completionProgress = 1f,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Motion Lab", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        text = "${IdlePersonality.TOTAL_COMBINATIONS} idle • ${previewState.totalContextualStates}+ contextual states",
                        style = MaterialTheme.typography.labelSmall,
                        color = AuroraCyan,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = AuroraViolet.copy(alpha = 0.2f),
                    border = androidx.compose.foundation.BorderStroke(0.75.dp, AuroraViolet.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .clickable {
                            personality = IdlePersonality.fromSeed(Random.nextInt(10000))
                            HapticEngine.tapLight(context)
                            SoundEffectEngine.playToolTick()
                            AgentEventBus.motionState.value = previewState.copy(personality = personality)
                        }
                        .testTag("randomize_personality_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Shuffle, null, tint = AuroraViolet, modifier = Modifier.size(16.dp))
                        Text("Shuffle", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    }
                }
            }

            // Live 60/120fps preview stage
            LiquidGlassCard(
                shape = RoundedCornerShape(28.dp),
                accentGlow = personality.mood.primary,
                accentAlpha = 0.35f,
                modifier = Modifier.fillMaxWidth().height(240.dp),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AuroraMotionCanvas(
                        state = previewState,
                        showOmniEyes = archetype == TaskArchetype.IDLE,
                        gyroTilt = gyro,
                        modifier = Modifier.size(188.dp),
                    )
                    Text(
                        text = "${personality.idCode} • ${archetype.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
                    )
                }
            }

            // Object-Morph Archetype selector
            Text("Object Morph Archetypes", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskArchetype.entries.forEach { arch ->
                    SelectorChip(
                        label = arch.label,
                        selected = archetype == arch,
                        accent = AuroraCyan,
                        onClick = {
                            archetype = arch
                            morph = if (arch == TaskArchetype.IDLE) 0f else 0.72f
                            SoundEffectEngine.playMorphExpand()
                            HapticEngine.tapLight(context)
                            AgentEventBus.motionState.value = previewState.copy(archetype = arch, morphFraction = morph)
                        },
                    )
                }
            }

            // Base Geometry
            Text("Idle Geometry", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BaseGeometry.entries.forEach { g ->
                    SelectorChip(
                        label = g.label,
                        selected = personality.geometry == g,
                        accent = AuroraViolet,
                        onClick = { personality = personality.copy(geometry = g) },
                    )
                }
            }

            // Color Mood
            Text("Color Mood", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorMood.entries.forEach { m ->
                    SelectorChip(
                        label = m.label,
                        selected = personality.mood == m,
                        accent = m.primary,
                        onClick = { personality = personality.copy(mood = m) },
                    )
                }
            }

            // Harmonic Motion & Particles
            Text("Harmonic Motion", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HarmonicMotion.entries.forEach { h ->
                    SelectorChip(
                        label = h.label,
                        selected = personality.motion == h,
                        accent = AuroraEmerald,
                        onClick = { personality = personality.copy(motion = h) },
                    )
                }
            }

            Text("Ambient Particles", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ParticleStyle.entries.forEach { p ->
                    SelectorChip(
                        label = p.label,
                        selected = personality.particles == p,
                        accent = AuroraCyan,
                        onClick = { personality = personality.copy(particles = p) },
                    )
                }
            }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Simulated Audio Reactivity: ${(simAudio * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Slider(
                        value = simAudio,
                        onValueChange = { simAudio = it },
                        colors = SliderDefaults.colors(thumbColor = AuroraCyan, activeTrackColor = AuroraCyan),
                    )
                    Text("Morph Capsule Factor: ${(morph * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    Slider(
                        value = morph,
                        onValueChange = { morph = it },
                        colors = SliderDefaults.colors(thumbColor = AuroraViolet, activeTrackColor = AuroraViolet),
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SelectorChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = if (selected) accent.copy(alpha = 0.22f) else Color(0x88131726),
        border = androidx.compose.foundation.BorderStroke(
            0.75.dp,
            if (selected) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
        ),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) TextPrimary else TextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}
