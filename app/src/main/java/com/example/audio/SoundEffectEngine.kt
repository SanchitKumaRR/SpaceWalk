package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class MessageSoundPreset(val id: String, val label: String) {
    AURORA_CHIME("aurora_chime", "Aurora Chime"),
    CRYSTAL_DING("crystal_ding", "Crystal Ding"),
    GAME_FANFARE("game_fanfare", "Game Fanfare"),
    QUANTUM_PING("quantum_ping", "Quantum Ping"),
    WARM_HARP("warm_harp", "Warm Harp"),
    CYBER_BLIP("cyber_blip", "Cyber Blip"),
    CUSTOM_URI("custom_uri", "Custom Audio"),
}

/**
 * Procedural AudioTrack synthesizer — zero external audio assets required.
 * Generates low-pass filtered futuristic UI chimes, morph whooshes, glass-marble
 * tool ticks, lasso snaps, harmonic task-complete chords, 6 custom message alerts,
 * and optional user-selected audio file URI playback.
 */
object SoundEffectEngine {
    private const val SAMPLE_RATE = 44100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var messagePreset: MessageSoundPreset = MessageSoundPreset.AURORA_CHIME

    @Volatile
    var customMessageSoundUri: String = ""

    fun playWakeChime() = playIfEnabled {
        val samples = synthSweep(fStart = 520.0, fEnd = 920.0, durationMs = 210, gain = 0.22f, harmonic = 0.35f)
        playPcm(samples)
    }

    fun playMorphExpand() = playIfEnabled {
        val samples = synthSweep(fStart = 280.0, fEnd = 620.0, durationMs = 190, gain = 0.16f, harmonic = 0.20f)
        playPcm(samples)
    }

    fun playMorphCollapse() = playIfEnabled {
        val samples = synthSweep(fStart = 580.0, fEnd = 250.0, durationMs = 170, gain = 0.14f, harmonic = 0.18f)
        playPcm(samples)
    }

    fun playLassoSnap() = playIfEnabled {
        val samples = synthSweep(fStart = 860.0, fEnd = 1480.0, durationMs = 95, gain = 0.22f, harmonic = 0.28f)
        playPcm(samples)
    }

    fun playToolTick() = playIfEnabled {
        val samples = synthMarbleTick(freq = 1120.0 + (System.nanoTime() % 280), durationMs = 42, gain = 0.14f)
        playPcm(samples)
    }

    fun playTaskCompleteChord() = playIfEnabled {
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50) // C5 E5 G5 C6 luminous chord
        val totalMs = 560
        val count = (SAMPLE_RATE * totalMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            var acc = 0.0
            for (n in notes.indices) {
                val onset = n * 0.048
                if (t >= onset) {
                    val lt = t - onset
                    val env = (1.0 - exp(-lt * 40.0)) * exp(-lt * 5.2)
                    acc += sin(2.0 * PI * notes[n] * lt) * env * 0.26
                }
            }
            out[i] = (acc.coerceIn(-0.92, 0.92) * Short.MAX_VALUE).toInt().toShort()
        }
        playPcm(out)
    }

    fun playWelcomeBackChime() = playIfEnabled {
        val a = synthSweep(fStart = 440.0, fEnd = 659.25, durationMs = 150, gain = 0.16f, harmonic = 0.25f)
        val b = synthSweep(fStart = 659.25, fEnd = 880.0, durationMs = 240, gain = 0.18f, harmonic = 0.22f)
        playPcm(a + b)
    }

    fun playErrorThud() = playIfEnabled {
        val samples = synthSweep(fStart = 210.0, fEnd = 92.0, durationMs = 180, gain = 0.26f, harmonic = 0.1f)
        playPcm(samples)
    }

    /** Plays the user's selected custom message / completion alert sound. */
    fun playMessageAlert(
        context: Context? = null,
        preset: MessageSoundPreset = messagePreset,
        customUri: String = customMessageSoundUri,
    ) = playIfEnabled {
        if (preset == MessageSoundPreset.CUSTOM_URI && context != null && customUri.isNotBlank()) {
            val played = runCatching {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    setDataSource(context.applicationContext, Uri.parse(customUri))
                    prepare()
                    setOnCompletionListener { it.release() }
                    start()
                }
                mp != null
            }.getOrDefault(false)
            if (played) return@playIfEnabled
        }
        when (preset) {
            MessageSoundPreset.CRYSTAL_DING -> {
                val a = synthMarbleTick(1568.0, 260, 0.22f)
                val b = synthMarbleTick(2093.0, 320, 0.16f)
                playPcm(a + b)
            }
            MessageSoundPreset.GAME_FANFARE -> {
                playChord(doubleArrayOf(523.25, 659.25, 783.99, 1046.50, 1318.51), totalMs = 760, stepSec = 0.085)
            }
            MessageSoundPreset.QUANTUM_PING -> {
                playPcm(synthSweep(660.0, 1320.0, 140, 0.20f, 0.45f) + synthSweep(1320.0, 1760.0, 160, 0.16f, 0.25f))
            }
            MessageSoundPreset.WARM_HARP -> {
                playChord(doubleArrayOf(392.00, 493.88, 587.33, 783.99, 987.77), totalMs = 720, stepSec = 0.075)
            }
            MessageSoundPreset.CYBER_BLIP -> {
                playPcm(synthSweep(420.0, 980.0, 90, 0.20f, 0.55f) + synthSweep(980.0, 620.0, 110, 0.16f, 0.35f))
            }
            else -> playChord(doubleArrayOf(523.25, 659.25, 783.99, 1046.50), totalMs = 560, stepSec = 0.048)
        }
    }

    private fun playChord(notes: DoubleArray, totalMs: Int, stepSec: Double) {
        val count = (SAMPLE_RATE * totalMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            var acc = 0.0
            for (n in notes.indices) {
                val onset = n * stepSec
                if (t >= onset) {
                    val lt = t - onset
                    val env = (1.0 - exp(-lt * 40.0)) * exp(-lt * 4.8)
                    acc += sin(2.0 * PI * notes[n] * lt) * env * 0.24
                }
            }
            out[i] = (acc.coerceIn(-0.92, 0.92) * Short.MAX_VALUE).toInt().toShort()
        }
        playPcm(out)
    }

    private fun playIfEnabled(block: () -> Unit) {
        if (!enabled) return
        scope.launch { runCatching(block) }
    }

    private fun synthSweep(
        fStart: Double,
        fEnd: Double,
        durationMs: Int,
        gain: Float,
        harmonic: Float,
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        var prev = 0.0
        for (i in 0 until count) {
            val u = i.toDouble() / count
            val freq = fStart + (fEnd - fStart) * (1.0 - (1.0 - u) * (1.0 - u))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = sin(u * PI) * exp(-u * 1.4)
            val raw = (sin(phase) + harmonic * sin(phase * 2.0) * 0.5) * env * gain
            // Gentle single-pole low-pass filter for velvety glass warmth
            val filtered = prev + 0.32 * (raw - prev)
            prev = filtered
            out[i] = (filtered.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun synthMarbleTick(freq: Double, durationMs: Int, gain: Float): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 95.0)
            val s = sin(2.0 * PI * freq * t) * env * gain
            out[i] = (s.coerceIn(-0.9, 0.9) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun playPcm(pcm: ShortArray) {
        val byteLen = pcm.size * 2
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(byteLen)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(pcm, 0, pcm.size)
        track.play()
        val sleepMs = (pcm.size * 1000L / SAMPLE_RATE) + 60L
        Thread.sleep(sleepMs)
        track.stop()
        track.release()
    }
}
