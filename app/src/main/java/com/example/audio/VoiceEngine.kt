package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.data.NeuralVoicePreset
import com.example.data.VoiceEngineMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sin

/**
 * Upgraded v2.0.0 Voice Engine:
 * - Strict TTS JSON Firewall (never reads raw tool JSON / `<think>` blocks aloud!)
 * - 3-Tier Multilingual TTS:
 *     Tier 1: Optional OpenAI-compatible `/v1/audio/speech` custom endpoint
 *     Tier 2: Built-in zero-key Multilingual Neural Stream (18 languages + Hinglish code-switch)
 *     Tier 3: Enhanced offline device TTS fallback
 * - Custom `AudioRecord` PCM + RMS/ZCR VAD STT engine (ZERO looping `SpeechRecognizer` chimes/timeouts!)
 *   with noise-floor calibration, pre-roll ring buffer, WAV export, optional `/v1/audio/transcriptions`,
 *   and clean manual fallback text prompt signal when no remote STT endpoint is configured.
 */
class VoiceEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var speakingWaveJob: Job? = null
    private var neuralSpeakJob: Job? = null
    private var vadCaptureJob: Job? = null
    @Volatile private var activeAudioRecord: AudioRecord? = null
    @Volatile private var stopVadRequested = false

    @Volatile var isMuted: Boolean = false
    @Volatile var speechRate: Float = 1.0f
    @Volatile var speechPitch: Float = 1.0f
    @Volatile var voiceMode: VoiceEngineMode = VoiceEngineMode.NEURAL_STREAM
    @Volatile var neuralVoiceId: String = NeuralVoicePreset.AVA.voiceId
    @Volatile var preferredLanguageCode: String = "auto"

    // Optional custom endpoints (zero hardcoded keys!)
    @Volatile var customTtsEndpoint: String = ""
    @Volatile var customTtsApiKey: String = ""
    @Volatile var customTtsModel: String = "tts-1"
    @Volatile var customTtsVoice: String = "alloy"
    @Volatile var customSttEndpoint: String = ""
    @Volatile var customSttApiKey: String = ""
    @Volatile var customSttModel: String = "whisper-1"

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _vadState = MutableStateFlow(VadState.IDLE)
    val vadState: StateFlow<VadState> = _vadState.asStateFlow()

    private val _activeVoiceSource = MutableStateFlow("Multilingual Neural Ready")
    val activeVoiceSource: StateFlow<String> = _activeVoiceSource.asStateFlow()

    private val _needsManualFallbackText = MutableStateFlow(false)
    val needsManualFallbackText: StateFlow<Boolean> = _needsManualFallbackText.asStateFlow()

    private val _lastCapturedWavBytes = MutableStateFlow<ByteArray?>(null)
    val lastCapturedWavBytes: StateFlow<ByteArray?> = _lastCapturedWavBytes.asStateFlow()

    fun dismissManualFallback() {
        _needsManualFallbackText.value = false
    }

    private fun ensureTts(onReady: (() -> Unit)? = null) {
        if (ttsReady && tts != null) {
            onReady?.invoke()
            return
        }
        if (tts != null) return
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    runCatching {
                        ttsReady = true
                        tts?.language = Locale.getDefault()
                        pickBestLocalVoice(tts, Locale.getDefault().language)
                        tts?.setSpeechRate(speechRate)
                        tts?.setPitch(speechPitch)
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _isSpeaking.value = true
                                startSpeakingWaveform()
                            }
                            override fun onDone(utteranceId: String?) = stopSpeakingState()
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) = stopSpeakingState()
                        })
                        onReady?.invoke()
                    }
                }
            }
        }
    }

    private fun pickBestLocalVoice(engine: TextToSpeech?, langCode: String) {
        val voices = runCatching { engine?.voices }.getOrNull() ?: return
        val best = voices
            .filter { it.locale?.language.equals(langCode, ignoreCase = true) }
            .sortedByDescending { v ->
                var score = v.quality
                if (v.isNetworkConnectionRequired) score += 120
                if (v.name.contains("neural", ignoreCase = true)) score += 300
                if (v.name.contains("wavenet", ignoreCase = true)) score += 260
                if (v.name.contains("x-iom", ignoreCase = true) || v.name.contains("x-sfg", ignoreCase = true)) score += 180
                if (v.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NETWORK_TIMEOUT_MS)) score += 40
                score
            }
            .firstOrNull { it.quality >= Voice.QUALITY_NORMAL }
        if (best != null) {
            runCatching { engine?.voice = best }
        }
    }

    fun speak(text: String) {
        if (isMuted || text.isBlank()) return
        // STRICT JSON FIREWALL: never speak raw tool JSON or hidden `<think>` traces aloud!
        val clean = SpeechJsonFirewall.sanitizeForSpeech(text).take(1400)
        if (clean.isBlank()) return
        stopSpeaking()

        val segments = MultilingualVoiceRouter.segmentForSpeech(
            text = clean,
            preferredOverrideCode = preferredLanguageCode,
            preferredEnglishVoiceId = neuralVoiceId,
        )
        if (segments.isEmpty()) return

        neuralSpeakJob = scope.launch {
            if (voiceMode == VoiceEngineMode.DEVICE_ENHANCED) {
                val seg = segments.first()
                _activeVoiceSource.value = "Enhanced Device (${seg.languageCode.uppercase()})"
                speakLocalFallback(clean, seg.languageCode)
                return@launch
            }

            // Tier 1: Optional Custom /v1/audio/speech endpoint
            if (customTtsEndpoint.isNotBlank()) {
                _activeVoiceSource.value = "Custom TTS..."
                val customBytes = withContext(Dispatchers.IO) {
                    MultilingualVoiceRouter.synthesizeCustomSpeech(
                        endpointUrl = customTtsEndpoint,
                        apiKey = customTtsApiKey,
                        model = customTtsModel,
                        voice = customTtsVoice,
                        text = clean,
                        speed = speechRate,
                    )
                }
                if (customBytes != null && playMp3BytesAndAwait(customBytes)) {
                    _activeVoiceSource.value = "Custom TTS • $customTtsVoice"
                    return@launch
                }
            }

            // Tier 2: Built-in Zero-Key Multilingual Neural Stream (plays each code-switched segment)
            var anyPlayed = false
            for (seg in segments) {
                _activeVoiceSource.value = "Neural • ${MultilingualVoiceRouter.profileFor(seg.languageCode).displayName}"
                val mp3 = withContext(Dispatchers.IO) {
                    NeuralVoiceClient.synthesizeMp3(
                        text = seg.text,
                        voiceId = seg.neuralVoiceId,
                        rate = speechRate,
                        pitch = speechPitch,
                    )
                }
                if (mp3 != null && playMp3BytesAndAwait(mp3)) {
                    anyPlayed = true
                } else {
                    // Tier 3: Enhanced Device Fallback for this segment
                    _activeVoiceSource.value = "Device Fallback (${seg.languageCode.uppercase()})"
                    speakLocalFallback(seg.text, seg.languageCode)
                    anyPlayed = true
                }
            }
            if (!anyPlayed) {
                speakLocalFallback(clean, segments.first().languageCode)
            }
        }
    }

    private suspend fun playMp3BytesAndAwait(bytes: ByteArray): Boolean = withContext(Dispatchers.Main) {
        val played = kotlinx.coroutines.CompletableDeferred<Boolean>()
        val started = runCatching {
            val temp = File(context.cacheDir, "omni_neural_${UUID.randomUUID().toString().take(6)}.mp3")
            temp.writeBytes(bytes)
            releaseMediaPlayer()
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .build(),
                )
                setDataSource(temp.absolutePath)
                setOnPreparedListener { player ->
                    _isSpeaking.value = true
                    startSpeakingWaveform()
                    player.start()
                }
                setOnCompletionListener {
                    stopSpeakingState()
                    releaseMediaPlayer()
                    runCatching { temp.delete() }
                    played.complete(true)
                }
                setOnErrorListener { _, _, _ ->
                    stopSpeakingState()
                    releaseMediaPlayer()
                    runCatching { temp.delete() }
                    played.complete(false)
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
            true
        }.getOrDefault(false)
        if (!started) false else played.await()
    }

    private fun speakLocalFallback(clean: String, langCode: String) {
        ensureTts {
            runCatching {
                val loc = Locale(langCode.ifBlank { Locale.getDefault().language })
                tts?.language = loc
                pickBestLocalVoice(tts, loc.language)
                tts?.setSpeechRate(speechRate.coerceIn(0.6f, 1.8f))
                tts?.setPitch(speechPitch.coerceIn(0.7f, 1.4f))
                val id = UUID.randomUUID().toString()
                tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, id)
            }
        }
    }

    private fun releaseMediaPlayer() {
        val mp = mediaPlayer ?: return
        mediaPlayer = null
        runCatching { mp.stop() }
        runCatching { mp.release() }
    }

    fun stopSpeaking() {
        neuralSpeakJob?.cancel()
        neuralSpeakJob = null
        releaseMediaPlayer()
        runCatching { tts?.stop() }
        stopSpeakingState()
    }

    private fun startSpeakingWaveform() {
        speakingWaveJob?.cancel()
        speakingWaveJob = scope.launch {
            var t = 0f
            while (_isSpeaking.value) {
                val cadence = 0.28f + 0.58f * abs(sin(t * 7.2f)) * (0.55f + 0.45f * abs(sin(t * 2.1f)))
                _amplitude.value = cadence.coerceIn(0f, 1f)
                t += 0.035f
                delay(35L)
            }
        }
    }

    private fun stopSpeakingState() {
        speakingWaveJob?.cancel()
        _isSpeaking.value = false
        if (!_isListening.value) _amplitude.value = 0f
    }

    /**
     * Custom `AudioRecord` PCM + RMS/ZCR VAD capture.
     * Single-shot, cleanly endpointed, zero looping chimes, zero SpeechRecognizer contention!
     */
    @SuppressLint("MissingPermission")
    fun startListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit = {},
    ) {
        stopSpeaking()
        stopListening()
        _needsManualFallbackText.value = false

        if (!MicOwnershipMutex.acquire(MicOwnershipMutex.Owner.VOICE_CAPTURE)) {
            onError("Microphone busy — please try again.")
            return
        }

        stopVadRequested = false
        _isListening.value = true
        _partialTranscript.value = "Calibrating mic..."
        _vadState.value = VadState.CALIBRATING

        vadCaptureJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 16_000
            val frameSamples = 320 // 20 ms
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (minBuf <= 0) {
                finishVadWithFallback(onError, "Audio input unavailable — type your command below.")
                return@launch
            }
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuf, frameSamples * 8),
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                finishVadWithFallback(onError, "Mic permission needed or unavailable — use manual input.")
                return@launch
            }

            activeAudioRecord = recorder
            val vad = VadStateMachine(sampleRateHz = sampleRate)
            vad.reset()
            val frameBuf = ShortArray(frameSamples)

            try {
                recorder.startRecording()
                while (!stopVadRequested && vad.state != VadState.FINALIZED) {
                    val read = recorder.read(frameBuf, 0, frameSamples)
                    if (read <= 0) {
                        if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_BAD_VALUE) {
                            break
                        }
                        continue
                    }
                    val slice = if (read == frameSamples) frameBuf else frameBuf.copyOf(read)
                    val analysis = vad.processFrame(slice)
                    _amplitude.value = analysis.normalizedLevel
                    _vadState.value = vad.state
                    _partialTranscript.value = when (vad.state) {
                        VadState.CALIBRATING -> "Calibrating room noise..."
                        VadState.WAITING_FOR_SPEECH -> "Listening • Speak now..."
                        VadState.SPEAKING -> "Capturing voice..."
                        VadState.FINALIZED -> "Processing speech..."
                        else -> ""
                    }
                }
            } catch (_: Throwable) {
                finishVadWithFallback(onError, "Mic stopped unexpectedly — use manual input.")
                return@launch
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                if (activeAudioRecord === recorder) activeAudioRecord = null
                _isListening.value = false
                if (!_isSpeaking.value) _amplitude.value = 0f
                MicOwnershipMutex.release(MicOwnershipMutex.Owner.VOICE_CAPTURE)
            }

            if (!vad.hasSpeechCaptured()) {
                _vadState.value = VadState.IDLE
                _partialTranscript.value = ""
                withContext(Dispatchers.Main) {
                    _needsManualFallbackText.value = true
                    onError("No clear speech heard — tap to type or retry.")
                }
                return@launch
            }

            val wavBytes = vad.exportWavBytes()
            _lastCapturedWavBytes.value = wavBytes

            // If user configured a Whisper-compatible STT endpoint, transcribe cleanly!
            val endpoint = customSttEndpoint.trim()
            if (endpoint.isNotEmpty()) {
                _partialTranscript.value = "Transcribing audio..."
                val transcript = MultilingualVoiceRouter.transcribeWav(
                    endpointUrl = endpoint,
                    apiKey = customSttApiKey,
                    model = customSttModel,
                    wavBytes = wavBytes,
                )
                _vadState.value = VadState.IDLE
                _partialTranscript.value = ""
                withContext(Dispatchers.Main) {
                    if (!transcript.isNullOrBlank()) {
                        onResult(transcript)
                    } else {
                        _needsManualFallbackText.value = true
                        onError("Transcription failed — audio saved, type manually below.")
                    }
                }
            } else {
                // Clean, honest fallback: no fake transcription, no looping OS SpeechRecognizer!
                _vadState.value = VadState.IDLE
                _partialTranscript.value = ""
                withContext(Dispatchers.Main) {
                    _needsManualFallbackText.value = true
                    onError("Voice captured (${wavBytes.size / 1024} KB). Add an STT URL in Settings or type your message below.")
                }
            }
        }
    }

    private suspend fun finishVadWithFallback(onError: (String) -> Unit, msg: String) {
        _isListening.value = false
        _amplitude.value = 0f
        _vadState.value = VadState.ERROR
        _partialTranscript.value = ""
        MicOwnershipMutex.release(MicOwnershipMutex.Owner.VOICE_CAPTURE)
        withContext(Dispatchers.Main) {
            _needsManualFallbackText.value = true
            onError(msg)
        }
    }

    fun stopListening() {
        stopVadRequested = true
        vadCaptureJob?.cancel()
        vadCaptureJob = null
        val rec = activeAudioRecord
        activeAudioRecord = null
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        _isListening.value = false
        _vadState.value = VadState.IDLE
        _partialTranscript.value = ""
        if (!_isSpeaking.value) _amplitude.value = 0f
        MicOwnershipMutex.release(MicOwnershipMutex.Owner.VOICE_CAPTURE)
    }

    fun release() {
        stopListening()
        stopSpeaking()
        mainHandler.post {
            runCatching { tts?.shutdown() }
            tts = null
            ttsReady = false
        }
    }
}
