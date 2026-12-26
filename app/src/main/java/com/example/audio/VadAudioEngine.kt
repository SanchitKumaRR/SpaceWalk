package com.example.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

enum class VadState {
    IDLE,
    CALIBRATING,
    WAITING_FOR_SPEECH,
    SPEAKING,
    FINALIZED,
    ERROR,
}

data class VadFrameAnalysis(
    val rms: Float,
    val dbfs: Float,
    val normalizedLevel: Float,
    val zcr: Float,
    val isSpeechLikely: Boolean,
)

/**
 * Pure JVM-testable PCM Voice Activity Detection (VAD) processor.
 * Features:
 * - Adaptive ambient noise-floor calibration (first ~300 ms)
 * - Combined RMS energy + Zero-Crossing Rate (ZCR) speech classification
 * - Pre-roll ring buffer (keeps ~400 ms before onset so first syllable is never clipped!)
 * - Clean silence endpointing & max duration cap (zero endless loops or chime storms)
 */
class VadStateMachine(
    val sampleRateHz: Int = 16_000,
    private val preRollFrames: Int = 20, // 20 × 20ms = 400ms
    private val calibrationFrames: Int = 12, // ~240ms
    private val minSpeechFrames: Int = 6, // ~120ms to trigger onset
    private val endSilenceFrames: Int = 34, // ~680ms trailing silence
    private val noSpeechTimeoutFrames: Int = 350, // ~7s hard timeout
    private val maxUtteranceFrames: Int = 1500, // ~30s hard cap
) {
    var state: VadState = VadState.IDLE
        private set

    var noiseFloorRms: Float = 0.008f
        private set

    private var calibCount = 0
    private var calibSum = 0f
    private var speechStreak = 0
    private var silenceStreak = 0
    private var waitFrames = 0
    private var totalUtteranceFrames = 0

    private val preRoll = ArrayDeque<ShortArray>()
    private val captured = mutableListOf<Short>()

    fun reset() {
        state = VadState.CALIBRATING
        noiseFloorRms = 0.008f
        calibCount = 0
        calibSum = 0f
        speechStreak = 0
        silenceStreak = 0
        waitFrames = 0
        totalUtteranceFrames = 0
        preRoll.clear()
        captured.clear()
    }

    fun analyzeFrame(pcm: ShortArray): VadFrameAnalysis {
        if (pcm.isEmpty()) {
            return VadFrameAnalysis(0f, -90f, 0f, 0f, false)
        }
        var sumSq = 0.0
        var crossings = 0
        var prev = pcm[0].toInt()
        for (i in pcm.indices) {
            val s = pcm[i].toInt()
            val norm = s / 32768.0
            sumSq += norm * norm
            if ((s >= 0 && prev < 0) || (s < 0 && prev >= 0)) {
                crossings++
            }
            prev = s
        }
        val rms = sqrt(sumSq / pcm.size).toFloat()
        val dbfs = (20.0 * log10(rms.coerceAtLeast(1e-5f).toDouble())).toFloat()
        val zcr = crossings.toFloat() / pcm.size.toFloat()
        val normLevel = ((dbfs + 52f) / 42f).coerceIn(0f, 1f)
        val threshold = (noiseFloorRms * 2.8f).coerceIn(0.015f, 0.12f)
        val isSpeech = rms >= threshold && zcr in 0.015f..0.48f
        return VadFrameAnalysis(rms, dbfs, normLevel, zcr, isSpeech)
    }

    /**
     * Feeds one 20ms PCM frame. Returns true once an utterance is cleanly finalized or timed out.
     */
    fun processFrame(pcm: ShortArray): VadFrameAnalysis {
        val analysis = analyzeFrame(pcm)
        when (state) {
            VadState.IDLE -> {
                reset()
                return processFrame(pcm)
            }
            VadState.CALIBRATING -> {
                calibSum += analysis.rms
                calibCount++
                preRoll.addLast(pcm.copyOf())
                while (preRoll.size > preRollFrames) preRoll.removeFirst()
                if (calibCount >= calibrationFrames) {
                    noiseFloorRms = (calibSum / calibCount).coerceIn(0.004f, 0.05f)
                    state = VadState.WAITING_FOR_SPEECH
                }
            }
            VadState.WAITING_FOR_SPEECH -> {
                preRoll.addLast(pcm.copyOf())
                while (preRoll.size > preRollFrames) preRoll.removeFirst()
                waitFrames++
                if (analysis.isSpeechLikely) {
                    speechStreak++
                    if (speechStreak >= minSpeechFrames) {
                        state = VadState.SPEAKING
                        silenceStreak = 0
                        totalUtteranceFrames = 0
                        for (frame in preRoll) {
                            for (s in frame) captured.add(s)
                        }
                        preRoll.clear()
                    }
                } else {
                    speechStreak = 0
                    if (waitFrames >= noSpeechTimeoutFrames) {
                        state = VadState.FINALIZED
                    }
                }
            }
            VadState.SPEAKING -> {
                for (s in pcm) captured.add(s)
                totalUtteranceFrames++
                if (analysis.isSpeechLikely) {
                    silenceStreak = 0
                } else {
                    silenceStreak++
                }
                if (silenceStreak >= endSilenceFrames || totalUtteranceFrames >= maxUtteranceFrames) {
                    state = VadState.FINALIZED
                }
            }
            VadState.FINALIZED, VadState.ERROR -> Unit
        }
        return analysis
    }

    fun hasSpeechCaptured(): Boolean = captured.size > sampleRateHz / 4 // > 250ms

    fun exportPcmSamples(): ShortArray = captured.toShortArray()

    fun exportWavBytes(): ByteArray = encodePcm16MonoWav(exportPcmSamples(), sampleRateHz)

    companion object {
        fun encodePcm16MonoWav(samples: ShortArray, sampleRateHz: Int = 16_000): ByteArray {
            val dataBytes = samples.size * 2
            val out = ByteArrayOutputStream(44 + dataBytes)
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(36 + dataBytes)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16) // PCM chunk size
            header.putShort(1) // PCM format
            header.putShort(1) // Mono
            header.putInt(sampleRateHz)
            header.putInt(sampleRateHz * 2) // Byte rate
            header.putShort(2) // Block align
            header.putShort(16) // Bits per sample
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(dataBytes)
            out.write(header.array())

            val pcmBuf = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) pcmBuf.putShort(s)
            out.write(pcmBuf.array())
            return out.toByteArray()
        }
    }
}

/**
 * Hard single-owner microphone mutex so VoiceEngine and WakeWordEngine NEVER collide.
 */
object MicOwnershipMutex {
    enum class Owner { NONE, VOICE_CAPTURE, WAKE_WORD }

    private val _owner = MutableStateFlow(Owner.NONE)
    val owner: StateFlow<Owner> = _owner.asStateFlow()

    @Synchronized
    fun acquire(requester: Owner): Boolean {
        val current = _owner.value
        if (current == Owner.NONE || current == requester) {
            _owner.value = requester
            return true
        }
        // Foreground user voice capture always preempts background wake word
        if (requester == Owner.VOICE_CAPTURE && current == Owner.WAKE_WORD) {
            _owner.value = Owner.VOICE_CAPTURE
            return true
        }
        return false
    }

    @Synchronized
    fun release(requester: Owner) {
        if (_owner.value == requester) {
            _owner.value = Owner.NONE
        }
    }
}
