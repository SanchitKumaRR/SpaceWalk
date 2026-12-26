package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

enum class GeminiLiveStatus(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting…"),
    LIVE("Gemini Live"),
    SPEAKING("Speaking…"),
    ERROR("Error"),
}

/**
 * Real BYOK Gemini Live API WebSocket client (`BidiGenerateContent`).
 * Streams 16 kHz mono PCM16 mic audio upstream and plays 24 kHz mono PCM16 audio downstream.
 * Uses strictly the user's own Google Gemini API key (zero hardcoded keys, zero mock fallbacks).
 */
class GeminiLiveClient {

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var webSocket: WebSocket? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var micJob: Job? = null

    @Volatile private var micMuted = false
    @Volatile private var setupConfirmed = false

    private val _status = MutableStateFlow(GeminiLiveStatus.DISCONNECTED)
    val status: StateFlow<GeminiLiveStatus> = _status.asStateFlow()

    private val _transcript = MutableStateFlow("")
    val transcript: StateFlow<String> = _transcript.asStateFlow()

    private val _userTranscript = MutableStateFlow("")
    val userTranscript: StateFlow<String> = _userTranscript.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    fun toggleMute() {
        micMuted = !micMuted
        _isMicMuted.value = micMuted
    }

    fun connect(
        apiKey: String,
        model: String = DEFAULT_MODEL,
        voiceName: String = "Puck",
        systemInstruction: String = DEFAULT_SYSTEM_PROMPT,
    ) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            _error.value = "Add your Google Gemini API key (AIza...) in BYOK settings to use Gemini Live."
            _status.value = GeminiLiveStatus.ERROR
            return
        }
        disconnect()
        _error.value = null
        _transcript.value = ""
        _userTranscript.value = ""
        setupConfirmed = false
        _status.value = GeminiLiveStatus.CONNECTING

        val normalizedModel = if (model.trim().startsWith("models/")) model.trim() else "models/${model.trim().ifBlank { DEFAULT_MODEL }}"
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$cleanKey"
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    val setupMsg = JSONObject().put(
                        "setup",
                        JSONObject()
                            .put("model", normalizedModel)
                            .put(
                                "generationConfig",
                                JSONObject()
                                    .put("responseModalities", JSONArray().put("AUDIO"))
                                    .put(
                                        "speechConfig",
                                        JSONObject().put(
                                            "voiceConfig",
                                            JSONObject().put(
                                                "prebuiltVoiceConfig",
                                                JSONObject().put("voiceName", voiceName.ifBlank { "Puck" }),
                                            ),
                                        ),
                                    ),
                            )
                            .put(
                                "inputAudioTranscription",
                                JSONObject(),
                            )
                            .put(
                                "outputAudioTranscription",
                                JSONObject(),
                            )
                            .put(
                                "systemInstruction",
                                JSONObject().put(
                                    "parts",
                                    JSONArray().put(JSONObject().put("text", systemInstruction)),
                                ),
                            ),
                    )
                    ws.send(setupMsg.toString())
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    handleServerJson(text)
                }

                override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                    ws.close(code, reason)
                    stopAudio()
                    if (_status.value != GeminiLiveStatus.ERROR) {
                        _status.value = GeminiLiveStatus.DISCONNECTED
                    }
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    stopAudio()
                    val code = response?.code
                    val detail = when {
                        code == 400 || code == 403 -> "Gemini Live rejected this key or model ($code). Verify your AIza... key has Gemini Live access."
                        code == 404 -> "Live model not found ($code). Try switching to gemini-2.5-flash-native-audio-preview-09-2025."
                        !t.message.isNullOrBlank() -> t.message!!
                        else -> "Unable to reach Gemini Live."
                    }
                    _error.value = detail
                    _status.value = GeminiLiveStatus.ERROR
                }
            },
        )
    }

    fun sendTextMessage(text: String) {
        val clean = text.trim()
        val ws = webSocket ?: return
        if (clean.isEmpty()) return
        _userTranscript.value = clean
        _transcript.value = ""
        val msg = JSONObject().put(
            "clientContent",
            JSONObject()
                .put(
                    "turns",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", clean))),
                    ),
                )
                .put("turnComplete", true),
        )
        ws.send(msg.toString())
    }

    fun disconnect() {
        setupConfirmed = false
        stopAudio()
        runCatching { webSocket?.close(1000, "User ended session") }
        webSocket = null
        _amplitude.value = 0f
        if (_status.value != GeminiLiveStatus.ERROR) {
            _status.value = GeminiLiveStatus.DISCONNECTED
        }
    }

    private fun handleServerJson(raw: String) {
        runCatching {
            val root = JSONObject(raw)
            if (root.has("setupComplete")) {
                setupConfirmed = true
                _status.value = GeminiLiveStatus.LIVE
                startAudioPipeline()
                return
            }

            if (root.has("error")) {
                val errObj = root.optJSONObject("error")
                val msg = errObj?.optString("message").orEmpty().ifBlank { "Gemini Live returned an error." }
                _error.value = msg
                _status.value = GeminiLiveStatus.ERROR
                stopAudio()
                return
            }

            val sc = root.optJSONObject("serverContent") ?: return
            if (sc.optBoolean("interrupted", false)) {
                runCatching { audioTrack?.pause(); audioTrack?.flush(); audioTrack?.play() }
                _status.value = GeminiLiveStatus.LIVE
            }

            sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let { chunk ->
                _userTranscript.value = (_userTranscript.value + chunk).trim()
            }
            sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let { chunk ->
                _transcript.value = (_transcript.value + chunk).trim()
            }

            val modelTurn = sc.optJSONObject("modelTurn")
            val parts = modelTurn?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val txt = part.optString("text", "")
                    if (txt.isNotBlank()) {
                        _transcript.value = (_transcript.value + txt).trim()
                    }
                    val inline = part.optJSONObject("inlineData") ?: continue
                    val mime = inline.optString("mimeType", "")
                    val dataB64 = inline.optString("data", "")
                    if (mime.startsWith("audio/pcm") && dataB64.isNotBlank()) {
                        val pcmBytes = Base64.decode(dataB64, Base64.DEFAULT)
                        playPcmChunk(pcmBytes)
                    }
                }
            }

            if (sc.optBoolean("turnComplete", false) && setupConfirmed) {
                _status.value = GeminiLiveStatus.LIVE
                _amplitude.value = 0f
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startAudioPipeline() {
        stopAudio()
        initAudioTrack()
        micJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(3200)
            val rec = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    INPUT_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2,
                )
            }.getOrNull() ?: return@launch

            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                return@launch
            }
            audioRecord = rec
            runCatching { rec.startRecording() }

            val chunkBytes = ByteArray(3200) // ~100ms at 16kHz PCM16 mono
            while (isActive && setupConfirmed && webSocket != null) {
                val read = rec.read(chunkBytes, 0, chunkBytes.size)
                if (read > 0) {
                    val rms = computeRms(chunkBytes, read)
                    if (!micMuted) {
                        _amplitude.value = (rms / 6500f).coerceIn(0f, 1f)
                        val b64 = Base64.encodeToString(chunkBytes, 0, read, Base64.NO_WRAP)
                        val payload = JSONObject().put(
                            "realtimeInput",
                            JSONObject().put(
                                "mediaChunks",
                                JSONArray().put(
                                    JSONObject()
                                        .put("mimeType", "audio/pcm;rate=16000")
                                        .put("data", b64),
                                ),
                            ),
                        )
                        webSocket?.send(payload.toString())
                    } else {
                        _amplitude.value = 0f
                    }
                }
            }
        }
    }

    private fun initAudioTrack() {
        val minBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4800)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(minBuf * 2)
                .build()
        }.getOrNull() ?: return
        audioTrack = track
        runCatching { track.play() }
    }

    private fun playPcmChunk(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        if (audioTrack == null) initAudioTrack()
        val track = audioTrack ?: return
        _status.value = GeminiLiveStatus.SPEAKING
        _amplitude.value = (computeRms(bytes, bytes.size) / 6500f).coerceIn(0.18f, 1f)
        runCatching { track.write(bytes, 0, bytes.size) }
    }

    private fun stopAudio() {
        micJob?.cancel()
        micJob = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { audioTrack?.pause(); audioTrack?.flush(); audioTrack?.release() }
        audioTrack = null
    }

    private fun computeRms(buf: ByteArray, length: Int): Float {
        if (length < 2) return 0f
        var sum = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < length) {
            val lo = buf[i].toInt() and 0xFF
            val hi = buf[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble()
            sum += sample * sample
            samples++
            i += 2
        }
        return if (samples == 0) 0f else sqrt(sum / samples).toFloat()
    }

    companion object {
        const val INPUT_SAMPLE_RATE = 16000
        const val OUTPUT_SAMPLE_RATE = 24000
        const val DEFAULT_MODEL = "gemini-2.5-flash-native-audio-preview-09-2025"
        val AVAILABLE_VOICES = listOf("Puck", "Kore", "Aoede", "Charon", "Fenrir")
        val AVAILABLE_LIVE_MODELS = listOf(
            "gemini-2.5-flash-native-audio-preview-09-2025",
            "gemini-2.0-flash-live-001",
        )
        const val DEFAULT_SYSTEM_PROMPT =
            "You are SpaceWalk, a calm, concise, and helpful voice assistant. Respond naturally in short spoken sentences."
    }
}
