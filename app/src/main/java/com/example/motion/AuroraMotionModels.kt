package com.example.motion

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AuroraAmber
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraEmerald
import com.example.ui.theme.AuroraError
import com.example.ui.theme.AuroraIce
import com.example.ui.theme.AuroraIndigo
import com.example.ui.theme.AuroraRose
import com.example.ui.theme.AuroraRoseGold
import com.example.ui.theme.AuroraSolar
import com.example.ui.theme.AuroraViolet
import java.util.Calendar
import kotlin.math.abs

enum class BaseGeometry(val label: String) {
    LIQUID_SPHERE("Liquid Sphere"),
    BREATHING_DROPLET("Breathing Droplet"),
    AURORA_RING("Aurora Ring"),
    CRYSTAL_PRISM("Crystal Prism"),
    HARMONIC_RIPPLE("Harmonic Ripple"),
    CONSTELLATION("Constellation"),
    NEBULA_CLOUD("Nebula Cloud"),
    ORBIT_CAPSULE("Orbit Capsule"),
}

enum class ColorMood(
    val label: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
) {
    MIDNIGHT_CYAN("Midnight Cyan", AuroraCyan, AuroraIndigo, AuroraEmerald),
    ULTRAVIOLET("Ultraviolet", AuroraViolet, AuroraRose, AuroraCyan),
    ROSE_GOLD("Rose Gold", AuroraRoseGold, AuroraRose, AuroraAmber),
    EMERALD_AURORA("Emerald", AuroraEmerald, AuroraCyan, Color(0xFF1CC5DC)),
    SOLAR("Solar Amber", AuroraSolar, AuroraAmber, AuroraRose),
    DEEP_INDIGO("Deep Indigo", AuroraIndigo, AuroraViolet, AuroraIce),
    FROST_ICE("Frost Ice", AuroraIce, AuroraCyan, Color(0xFF8FB8FF)),
}

enum class HarmonicMotion(val label: String) {
    ORBITAL_DRIFT("Orbital Drift"),
    HEARTBEAT("Heartbeat"),
    SINE_WAVE("Sine Wave"),
    LISSAJOUS("Lissajous"),
    GRAVITY_BOUNCE("Gravity Bounce"),
    LIQUID_SHIMMER("Liquid Shimmer"),
}

enum class ParticleStyle(val label: String) {
    STARDUST("Stardust"),
    SPARK_DRIFT("Spark Drift"),
    ORBIT_NODES("Orbit Nodes"),
}

enum class TaskArchetype(val label: String, val badge: String) {
    IDLE("Idle", "Omni"),
    DEEP_RESEARCH("Deep Research", "Researching"),
    CODING_TERMINAL("Coding / Terminal", "Executing"),
    UI_CONTROL("UI Control", "Controlling"),
    LISTENING("Listening", "Listening"),
    SPEAKING("Speaking", "Speaking"),
    SEARCHING_BROWSING("Searching / Browsing", "Browsing"),
    VISION_SCAN("Vision Scan", "Analyzing"),
    TASK_COMPLETE("Task Complete", "Done"),
    APPROVAL_GATE("Approval Gate", "Review"),
    ERROR_ALERT("Error", "Attention"),
}

enum class ProgressPhase(val label: String, val speedMul: Float) {
    STARTING("Starting", 0.85f),
    ACTIVE("Active", 1.15f),
    REFINING("Refining", 1.35f),
    CONCLUDING("Concluding", 0.7f),
}

enum class EmotionalIntensity(val label: String, val amplitude: Float) {
    CALM("Calm", 0.65f),
    FOCUSED("Focused", 1.0f),
    ENERGETIC("Energetic", 1.35f),
    URGENT("Urgent", 1.6f),
}

/**
 * 8 × 7 × 6 × 3 = 1,008 unique procedural idle personalities.
 */
@Immutable
data class IdlePersonality(
    val geometry: BaseGeometry = BaseGeometry.LIQUID_SPHERE,
    val mood: ColorMood = ColorMood.MIDNIGHT_CYAN,
    val motion: HarmonicMotion = HarmonicMotion.ORBITAL_DRIFT,
    val particles: ParticleStyle = ParticleStyle.ORBIT_NODES,
) {
    val idCode: String
        get() = "OM-${geometry.ordinal}${mood.ordinal}${motion.ordinal}${particles.ordinal}"

    companion object {
        val TOTAL_COMBINATIONS: Int
            get() = BaseGeometry.entries.size *
                ColorMood.entries.size *
                HarmonicMotion.entries.size *
                ParticleStyle.entries.size

        fun fromSeed(seed: Int): IdlePersonality {
            val s = abs(seed)
            val g = BaseGeometry.entries[s % BaseGeometry.entries.size]
            val m = ColorMood.entries[(s / BaseGeometry.entries.size) % ColorMood.entries.size]
            val h = HarmonicMotion.entries[
                (s / (BaseGeometry.entries.size * ColorMood.entries.size)) % HarmonicMotion.entries.size,
            ]
            val p = ParticleStyle.entries[
                (s / (BaseGeometry.entries.size * ColorMood.entries.size * HarmonicMotion.entries.size)) %
                    ParticleStyle.entries.size,
            ]
            return IdlePersonality(g, m, h, p)
        }

        /**
         * Context-aware idle personality selector driven by time of day, charging state,
         * and recent prompt topic.
         */
        fun autoSelect(
            isCharging: Boolean,
            batteryPercent: Int,
            recentTopic: String = "",
            hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        ): IdlePersonality {
            val lower = recentTopic.lowercase()
            val mood = when {
                lower.contains("code") || lower.contains("kotlin") || lower.contains("terminal") ->
                    ColorMood.ULTRAVIOLET
                lower.contains("research") || lower.contains("url") || lower.contains("http") ->
                    ColorMood.MIDNIGHT_CYAN
                lower.contains("design") || lower.contains("art") || lower.contains("image") ->
                    ColorMood.ROSE_GOLD
                isCharging -> ColorMood.EMERALD_AURORA
                batteryPercent in 1..20 -> ColorMood.SOLAR
                hourOfDay in 5..11 -> ColorMood.FROST_ICE
                hourOfDay in 12..17 -> ColorMood.MIDNIGHT_CYAN
                hourOfDay in 18..21 -> ColorMood.ROSE_GOLD
                else -> ColorMood.DEEP_INDIGO
            }
            val geometry = when {
                isCharging -> BaseGeometry.AURORA_RING
                lower.contains("research") -> BaseGeometry.CRYSTAL_PRISM
                lower.contains("code") -> BaseGeometry.ORBIT_CAPSULE
                hourOfDay in 22..23 || hourOfDay in 0..4 -> BaseGeometry.NEBULA_CLOUD
                else -> BaseGeometry.LIQUID_SPHERE
            }
            val motion = when {
                isCharging -> HarmonicMotion.HEARTBEAT
                hourOfDay in 0..5 -> HarmonicMotion.SINE_WAVE
                lower.contains("search") -> HarmonicMotion.LISSAJOUS
                else -> HarmonicMotion.LIQUID_SHIMMER
            }
            val particles = when {
                isCharging -> ParticleStyle.SPARK_DRIFT
                lower.contains("research") -> ParticleStyle.ORBIT_NODES
                else -> ParticleStyle.STARDUST
            }
            return IdlePersonality(geometry, mood, motion, particles)
        }
    }
}

/**
 * Combined state input to the procedural 60/120fps engine.
 * Archetypes × Phases × Intensities × Audio × Idle Personalities = 1,000+ contextual states.
 */
@Immutable
data class AuroraMotionState(
    val personality: IdlePersonality = IdlePersonality(),
    val archetype: TaskArchetype = TaskArchetype.IDLE,
    val phase: ProgressPhase = ProgressPhase.STARTING,
    val intensity: EmotionalIntensity = EmotionalIntensity.FOCUSED,
    val audioLevel: Float = 0f,       // 0f..1f real-time mic/TTS amplitude
    val morphFraction: Float = 0f,    // 0f orb .. 1f elongated capsule
    val dragTiltX: Float = 0f,        // subtle velocity tilt
    val dragTiltY: Float = 0f,
    val completionProgress: Float = 0f, // 0f..1f checkmark draw progress
) {
    fun effectiveColors(): Triple<Color, Color, Color> = when (archetype) {
        TaskArchetype.TASK_COMPLETE -> Triple(AuroraEmerald, AuroraCyan, Color(0xFF7BFFCA))
        TaskArchetype.ERROR_ALERT -> Triple(AuroraError, AuroraRose, AuroraAmber)
        TaskArchetype.APPROVAL_GATE -> Triple(AuroraAmber, AuroraSolar, AuroraCyan)
        TaskArchetype.CODING_TERMINAL -> Triple(AuroraViolet, AuroraCyan, AuroraIndigo)
        TaskArchetype.DEEP_RESEARCH -> Triple(AuroraCyan, AuroraViolet, AuroraEmerald)
        TaskArchetype.VISION_SCAN -> Triple(AuroraIce, AuroraCyan, AuroraViolet)
        TaskArchetype.LISTENING -> Triple(AuroraCyan, AuroraEmerald, AuroraViolet)
        TaskArchetype.SPEAKING -> Triple(AuroraViolet, AuroraCyan, AuroraRoseGold)
        else -> Triple(personality.mood.primary, personality.mood.secondary, personality.mood.tertiary)
    }

    val totalContextualStates: Int
        get() = TaskArchetype.entries.size *
            ProgressPhase.entries.size *
            EmotionalIntensity.entries.size *
            IdlePersonality.TOTAL_COMBINATIONS
}
