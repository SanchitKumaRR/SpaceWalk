package com.example.audio

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.agent.AgentEventBus
import com.example.data.WakeSensitivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class WakeMatchResult(
    val matched: Boolean,
    val trailingCommand: String?,
)

/**
 * Pure JVM-testable wake phrase detector for "Omni" with configurable sensitivity.
 */
object WakePhraseMatcher {
    private val STRICT_REGEX = Regex(
        """\b(?:hey\s+|ok(?:ay)?\s+|hi\s+)?(?:omni|omny|omnee)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val BALANCED_REGEX = Regex(
        """\b(?:hey\s+|ok(?:ay)?\s+|hi\s+)?(?:omni|omny|omnee|amni|omney|ommi|ony|om\s+me)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val HIGH_REGEX = Regex(
        """\b(?:hey\s+|ok(?:ay)?\s+|hi\s+)?(?:omni|omny|omnee|amni|omney|ommi|on\s+me|homie|army|om\s+ni)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun match(raw: String, sensitivity: WakeSensitivity = WakeSensitivity.BALANCED): WakeMatchResult? {
        val cleaned = raw.trim()
        if (cleaned.length < sensitivity.minChars) return null
        val regex = when (sensitivity) {
            WakeSensitivity.LOW -> STRICT_REGEX
            WakeSensitivity.BALANCED -> BALANCED_REGEX
            WakeSensitivity.HIGH -> HIGH_REGEX
        }
        val m = regex.find(cleaned) ?: return null
        val trailing = cleaned.substring(m.range.last + 1)
            .trimStart(',', '.', '!', '?', ':', '-', ' ')
            .trim()
        return WakeMatchResult(matched = true, trailingCommand = trailing.ifBlank { null })
    }
}

/**
 * Resilient v1.0.0 hands-free wake-word listener for "Omni".
 * Fixes the permanent-pause stall by using a timed handoff cooldown + automatic watchdog recovery,
 * so failed or silent command captures always bring "Omni" listening right back online.
 */
class WakeWordEngine(
    private val context: Context,
    private val onWake: (trailingCommand: String?) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var armed = false
    private var externalPaused = false
    private var listeningActive = false
    private var consecutiveErrors = 0
    private var handOffCooldownUntilMs = 0L

    @Volatile
    var sensitivity: WakeSensitivity = WakeSensitivity.BALANCED

    private val _isArmed = MutableStateFlow(false)
    val isArmed: StateFlow<Boolean> = _isArmed.asStateFlow()

    private val _isHearing = MutableStateFlow(false)
    val isHearing: StateFlow<Boolean> = _isHearing.asStateFlow()

    private val restartRunnable = Runnable {
        if (armed && !externalPaused && System.currentTimeMillis() >= handOffCooldownUntilMs) {
            startCycle()
        } else if (armed && !externalPaused) {
            val remaining = (handOffCooldownUntilMs - System.currentTimeMillis()).coerceAtLeast(150L)
            scheduleRestart(remaining)
        }
    }

    // Watchdog guarantees wake listening NEVER stays permanently dead after any OS quirk
    private val watchdogRunnable = object : Runnable {
        override fun run() {
            if (armed && !externalPaused && !listeningActive &&
                System.currentTimeMillis() >= handOffCooldownUntilMs &&
                hasMicPermission() && isAvailable()
            ) {
                startCycle()
            }
            if (armed) handler.postDelayed(this, 6000L)
        }
    }

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun isAvailable(): Boolean = runCatching {
        SpeechRecognizer.isRecognitionAvailable(context)
    }.getOrDefault(false)

    fun setArmed(enabled: Boolean) {
        handler.post {
            if (enabled == armed) return@post
            armed = enabled
            _isArmed.value = enabled
            consecutiveErrors = 0
            handler.removeCallbacks(watchdogRunnable)
            if (enabled) {
                if (!hasMicPermission()) {
                    AgentEventBus.wakeStatusLabel.value = "Mic permission needed"
                    return@post
                }
                if (!isAvailable()) {
                    AgentEventBus.wakeStatusLabel.value = "Speech engine unavailable"
                    return@post
                }
                handler.postDelayed(watchdogRunnable, 6000L)
                if (!externalPaused) startCycle()
            } else {
                stopCycle()
                AgentEventBus.wakeStatusLabel.value = "Off"
            }
        }
    }

    /** External pause controlled strictly by foreground VoiceEngine / TTS / running task state. */
    fun setPaused(shouldPause: Boolean) {
        handler.post {
            externalPaused = shouldPause
            if (shouldPause) {
                stopCycle()
                if (armed) AgentEventBus.wakeStatusLabel.value = "Paused (busy)"
            } else if (armed && hasMicPermission() && isAvailable()) {
                scheduleRestart(320L)
            }
        }
    }

    private fun startCycle() {
        handler.removeCallbacks(restartRunnable)
        if (!armed || externalPaused || !hasMicPermission() || !isAvailable() || listeningActive) return
        if (MicOwnershipMutex.owner.value == MicOwnershipMutex.Owner.VOICE_CAPTURE) {
            scheduleRestart(1500L)
            return
        }
        if (System.currentTimeMillis() < handOffCooldownUntilMs) {
            scheduleRestart((handOffCooldownUntilMs - System.currentTimeMillis()).coerceAtLeast(300L))
            return
        }
        if (!MicOwnershipMutex.acquire(MicOwnershipMutex.Owner.WAKE_WORD)) {
            scheduleRestart(1800L)
            return
        }

        destroyRecognizer()
        val rec = runCatching { SpeechRecognizer.createSpeechRecognizer(context.applicationContext) }.getOrNull()
        if (rec == null) {
            MicOwnershipMutex.release(MicOwnershipMutex.Owner.WAKE_WORD)
            AgentEventBus.wakeStatusLabel.value = "Paused (speech engine busy)"
            scheduleRestart(3000L)
            return
        }
        recognizer = rec
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                listeningActive = true
                _isHearing.value = true
                consecutiveErrors = 0
                AgentEventBus.wakeStatusLabel.value = "Listening for \"Omni\" (${sensitivity.label})"
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                listeningActive = false
                _isHearing.value = false
            }

            override fun onError(error: Int) {
                listeningActive = false
                _isHearing.value = false
                destroyRecognizer()
                MicOwnershipMutex.release(MicOwnershipMutex.Owner.WAKE_WORD)
                val delayMs = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        armed = false
                        _isArmed.value = false
                        AgentEventBus.wakeStatusLabel.value = "Mic permission needed"
                        return
                    }
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        consecutiveErrors++
                        // Gentle backoff prevents looping chimes/timeouts on quiet devices
                        if (consecutiveErrors >= 4) {
                            AgentEventBus.wakeStatusLabel.value = "Standby (quiet)"
                            8000L
                        } else {
                            (sensitivity.restartDelayMs + consecutiveErrors * 700L).coerceAtMost(4500L)
                        }
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_CLIENT -> {
                        consecutiveErrors++
                        (1800L + consecutiveErrors * 800L).coerceAtMost(9000L)
                    }
                    else -> {
                        consecutiveErrors++
                        (2400L + consecutiveErrors * 900L).coerceAtMost(12000L)
                    }
                }
                if (armed && !externalPaused) {
                    scheduleRestart(delayMs)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val hit = matches.firstNotNullOfOrNull { WakePhraseMatcher.match(it, sensitivity) }
                // Wait for final results if trailing command words are actively being spoken
                if (hit != null && hit.trailingCommand == null) {
                    val onlyExact = matches.any { it.trim().split(Regex("\\s+")).size <= 2 }
                    if (onlyExact) {
                        triggerWakeHandoff(null)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                listeningActive = false
                _isHearing.value = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val hit = matches.firstNotNullOfOrNull { WakePhraseMatcher.match(it, sensitivity) }
                destroyRecognizer()
                if (hit != null) {
                    triggerWakeHandoff(hit.trailingCommand)
                } else if (armed && !externalPaused) {
                    scheduleRestart(sensitivity.restartDelayMs)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 950L)
        }
        val started = runCatching {
            rec.startListening(intent)
            true
        }.getOrDefault(false)
        if (!started) {
            destroyRecognizer()
            scheduleRestart(1600L)
        }
    }

    /** Timed cooldown prevents colliding with VoiceEngine while auto-resuming even if STT fails immediately. */
    private fun triggerWakeHandoff(trailingCommand: String?) {
        listeningActive = false
        _isHearing.value = false
        handOffCooldownUntilMs = System.currentTimeMillis() + if (trailingCommand == null) 2800L else 1200L
        AgentEventBus.wakeStatusLabel.value = "Woke!"
        stopCycle()
        onWake(trailingCommand)
        if (armed && !externalPaused) {
            scheduleRestart(if (trailingCommand == null) 2900L else 1300L)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        handler.removeCallbacks(restartRunnable)
        if (armed && !externalPaused) {
            handler.postDelayed(restartRunnable, delayMs)
        }
    }

    private fun stopCycle() {
        handler.removeCallbacks(restartRunnable)
        listeningActive = false
        _isHearing.value = false
        destroyRecognizer()
        MicOwnershipMutex.release(MicOwnershipMutex.Owner.WAKE_WORD)
    }

    private fun destroyRecognizer() {
        val old = recognizer ?: return
        recognizer = null
        runCatching { old.stopListening() }
        runCatching { old.cancel() }
        runCatching { old.destroy() }
    }

    fun release() {
        handler.post {
            armed = false
            externalPaused = true
            _isArmed.value = false
            handler.removeCallbacks(watchdogRunnable)
            stopCycle()
            AgentEventBus.wakeStatusLabel.value = "Off"
        }
    }
}
