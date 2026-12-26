package com.example.audio

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Free Neural TTS streaming client (Microsoft Edge Read-Aloud compatible WebSocket).
 * Zero API key needed — uses SSML <prosody rate pitch> for expressive human voices
 * and safely returns null on network errors/timeouts so VoiceEngine can fall back cleanly.
 */
object NeuralVoiceClient {

    private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    private const val CHROMIUM_FULL_VERSION = "130.0.2849.68"
    private const val WIN_EPOCH = 11644473600L

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    /** Formats a 0.6..1.8 rate multiplier into SSML percentage (e.g. "+15%", "-10%"). */
    fun formatRatePercent(rate: Float): String {
        val pct = ((rate.coerceIn(0.6f, 1.8f) - 1.0f) * 100f).roundToInt()
        return if (pct >= 0) "+${pct}%" else "${pct}%"
    }

    /** Formats a 0.7..1.4 pitch multiplier into SSML Hz shift (e.g. "+8Hz", "-6Hz"). */
    fun formatPitchHz(pitch: Float): String {
        val hz = ((pitch.coerceIn(0.7f, 1.4f) - 1.0f) * 60f).roundToInt()
        return if (hz >= 0) "+${hz}Hz" else "${hz}Hz"
    }

    fun buildSsml(text: String, voiceId: String, rate: Float, pitch: Float): String {
        val escaped = text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
        val lang = voiceId.split("-").take(2).joinToString("-").ifBlank { "en-US" }
        val rateStr = formatRatePercent(rate)
        val pitchStr = formatPitchHz(pitch)
        return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='$lang'>" +
            "<voice name='$voiceId'>" +
            "<prosody rate='$rateStr' pitch='$pitchStr'>$escaped</prosody>" +
            "</voice></speak>"
    }

    /** Computes Edge Sec-MS-GEC token (SHA-256 of rounded Windows filetime ticks + token). */
    private fun generateSecMsGec(): String {
        val unixSec = System.currentTimeMillis() / 1000L
        var ticks = unixSec + WIN_EPOCH
        ticks -= ticks % 300L
        val ticks100ns = ticks * 10_000_000L
        val strToHash = "$ticks100ns$TRUSTED_CLIENT_TOKEN"
        val digest = MessageDigest.getInstance("SHA-256").digest(strToHash.toByteArray(Charsets.US_ASCII))
        return digest.joinToString("") { "%02X".format(it) }
    }

    private fun jsDateString(): String {
        val sdf = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    suspend fun synthesizeMp3(
        text: String,
        voiceId: String,
        rate: Float,
        pitch: Float,
        timeoutMs: Long = 9000L,
    ): ByteArray? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val connectionId = UUID.randomUUID().toString().replace("-", "")
            val requestId = UUID.randomUUID().toString().replace("-", "")
            val url = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
                "?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
                "&Sec-MS-GEC=${generateSecMsGec()}" +
                "&Sec-MS-GEC-Version=1-$CHROMIUM_FULL_VERSION" +
                "&ConnectionId=$connectionId"

            val req = Request.Builder()
                .url(url)
                .addHeader("Pragma", "no-cache")
                .addHeader("Cache-Control", "no-cache")
                .addHeader("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
                .addHeader(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$CHROMIUM_FULL_VERSION Safari/537.36 Edg/$CHROMIUM_FULL_VERSION",
                )
                .build()

            val audioOut = ByteArrayOutputStream()
            var finished = false

            fun complete(result: ByteArray?) {
                if (finished) return
                finished = true
                if (cont.isActive) cont.resume(result)
            }

            val ws = client.newWebSocket(
                req,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        val ts = jsDateString()
                        val configMsg =
                            "X-Timestamp:$ts\r\n" +
                                "Content-Type:application/json; charset=utf-8\r\n" +
                                "Path:speech.config\r\n\r\n" +
                                """{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"audio-24khz-48kbitrate-mono-mp3"}}}}"""
                        webSocket.send(configMsg)

                        val ssml = buildSsml(text, voiceId, rate, pitch)
                        val ssmlMsg =
                            "X-RequestId:$requestId\r\n" +
                                "Content-Type:application/ssml+xml\r\n" +
                                "X-Timestamp:${ts}Z\r\n" +
                                "Path:ssml\r\n\r\n$ssml"
                        webSocket.send(ssmlMsg)
                    }

                    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                        val arr = bytes.toByteArray()
                        if (arr.size < 2) return
                        val headerLen = ((arr[0].toInt() and 0xFF) shl 8) or (arr[1].toInt() and 0xFF)
                        val dataStart = 2 + headerLen
                        if (dataStart < arr.size) {
                            val headerStr = String(arr, 2, headerLen, Charsets.UTF_8)
                            if (headerStr.contains("Path:audio")) {
                                audioOut.write(arr, dataStart, arr.size - dataStart)
                            }
                        }
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (text.contains("Path:turn.end")) {
                            val bytes = audioOut.toByteArray()
                            webSocket.close(1000, "done")
                            complete(if (bytes.size > 256) bytes else null)
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        complete(null)
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        val bytes = audioOut.toByteArray()
                        complete(if (bytes.size > 256) bytes else null)
                    }
                },
            )

            cont.invokeOnCancellation {
                runCatching { ws.cancel() }
            }
        }
    }
}
