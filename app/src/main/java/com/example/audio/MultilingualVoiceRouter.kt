package com.example.audio

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class LanguageVoiceProfile(
    val code: String,
    val displayName: String,
    val defaultNeuralVoice: String,
)

data class SpeechSegment(
    val text: String,
    val languageCode: String,
    val neuralVoiceId: String,
)

/**
 * 16+ language + Hinglish detector, sentence code-switch segmenter,
 * optional OpenAI-compatible `/v1/audio/speech` custom TTS client,
 * and optional Whisper-compatible `/v1/audio/transcriptions` STT client.
 */
object MultilingualVoiceRouter {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    val PROFILES: List<LanguageVoiceProfile> = listOf(
        LanguageVoiceProfile("en", "English", "en-US-AvaNeural"),
        LanguageVoiceProfile("hi", "Hindi", "hi-IN-SwaraNeural"),
        LanguageVoiceProfile("bn", "Bengali", "bn-IN-TanishaaNeural"),
        LanguageVoiceProfile("ta", "Tamil", "ta-IN-PallaviNeural"),
        LanguageVoiceProfile("te", "Telugu", "te-IN-ShrutiNeural"),
        LanguageVoiceProfile("mr", "Marathi", "mr-IN-AarohiNeural"),
        LanguageVoiceProfile("gu", "Gujarati", "gu-IN-DhwaniNeural"),
        LanguageVoiceProfile("pa", "Punjabi", "pa-IN-OjasNeural"),
        LanguageVoiceProfile("es", "Spanish", "es-ES-ElviraNeural"),
        LanguageVoiceProfile("fr", "French", "fr-FR-DeniseNeural"),
        LanguageVoiceProfile("de", "German", "de-DE-KatjaNeural"),
        LanguageVoiceProfile("pt", "Portuguese", "pt-BR-FranciscaNeural"),
        LanguageVoiceProfile("it", "Italian", "it-IT-ElsaNeural"),
        LanguageVoiceProfile("ja", "Japanese", "ja-JP-NanamiNeural"),
        LanguageVoiceProfile("ko", "Korean", "ko-KR-SunHiNeural"),
        LanguageVoiceProfile("zh", "Chinese", "zh-CN-XiaoxiaoNeural"),
        LanguageVoiceProfile("ar", "Arabic", "ar-SA-ZariyahNeural"),
        LanguageVoiceProfile("ru", "Russian", "ru-RU-SvetlanaNeural"),
    )

    private val hinglishWords = setOf(
        "kya", "hai", "hain", "nahi", "nhi", "bhai", "yaar", "kaise", "kaisa", "kaisi",
        "karo", "karna", "mera", "meri", "tera", "tum", "aap", "acha", "accha", "theek",
        "thik", "haan", "han", "bahut", "bohot", "thoda", "chalo", "abhi", "jaldi",
        "batao", "samajh", "kholo", "band", "chahiye", "mera", "aur", "lekin", "matlab",
    )
    private val spanishWords = setOf("hola", "gracias", "como", "estas", "que", "por", "favor", "buenos", "dias", "para", "pero")
    private val frenchWords = setOf("bonjour", "merci", "comment", "vous", "nous", "avec", "pour", "dans", "est", "pas", "salut")
    private val germanWords = setOf("hallo", "danke", "wie", "geht", "und", "das", "ist", "nicht", "bitte", "guten", "ich")
    private val portugueseWords = setOf("ola", "obrigado", "obrigada", "voce", "nao", "com", "para", "uma", "bom", "dia", "muito")
    private val italianWords = setOf("ciao", "grazie", "come", "stai", "sono", "per", "che", "non", "buongiorno", "molto")

    fun profileFor(code: String): LanguageVoiceProfile =
        PROFILES.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PROFILES.first()

    /**
     * Fast Unicode-block + stopword language detector supporting 18 languages + Hinglish.
     */
    fun detectLanguage(text: String): String {
        val sample = text.trim()
        if (sample.isEmpty()) return "en"

        var devanagari = 0
        var bengali = 0
        var tamil = 0
        var telugu = 0
        var gujarati = 0
        var gurmukhi = 0
        var arabic = 0
        var cyrillic = 0
        var hiraganaKatakana = 0
        var hangul = 0
        var cjk = 0

        for (c in sample) {
            when (c.code) {
                in 0x0900..0x097F -> devanagari++
                in 0x0980..0x09FF -> bengali++
                in 0x0B80..0x0BFF -> tamil++
                in 0x0C00..0x0C7F -> telugu++
                in 0x0A80..0x0AFF -> gujarati++
                in 0x0A00..0x0A7F -> gurmukhi++
                in 0x0600..0x06FF -> arabic++
                in 0x0400..0x04FF -> cyrillic++
                in 0x3040..0x30FF -> hiraganaKatakana++
                in 0xAC00..0xD7AF -> hangul++
                in 0x4E00..0x9FFF -> cjk++
            }
        }

        when {
            hiraganaKatakana > 0 -> return "ja"
            hangul > 0 -> return "ko"
            cjk > 0 -> return "zh"
            arabic > 0 -> return "ar"
            cyrillic > 0 -> return "ru"
            bengali > 0 -> return "bn"
            tamil > 0 -> return "ta"
            telugu > 0 -> return "te"
            gujarati > 0 -> return "gu"
            gurmukhi > 0 -> return "pa"
            devanagari > 0 -> return "hi"
        }

        val words = sample.lowercase().split(Regex("[^a-z]+")).filter { it.length >= 2 }
        if (words.isEmpty()) return "en"

        val counts = mapOf(
            "hi" to words.count { it in hinglishWords },
            "es" to words.count { it in spanishWords },
            "fr" to words.count { it in frenchWords },
            "de" to words.count { it in germanWords },
            "pt" to words.count { it in portugueseWords },
            "it" to words.count { it in italianWords },
        )
        val best = counts.maxByOrNull { it.value }
        return if (best != null && best.value >= 2) best.key else "en"
    }

    /**
     * Splits a reply into sentence-level code-switched segments so mixed Hindi/English/Japanese replies
     * automatically switch to the natural matching neural voice per sentence.
     */
    fun segmentForSpeech(
        text: String,
        preferredOverrideCode: String = "auto",
        preferredEnglishVoiceId: String = "en-US-AvaNeural",
    ): List<SpeechSegment> {
        val rawSentences = text.split(Regex("(?<=[.!?।。！？])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (rawSentences.isEmpty()) return emptyList()

        return rawSentences.map { sentence ->
            val lang = if (preferredOverrideCode != "auto" && preferredOverrideCode.isNotBlank()) {
                preferredOverrideCode
            } else {
                detectLanguage(sentence)
            }
            val voice = if (lang == "en") preferredEnglishVoiceId else profileFor(lang).defaultNeuralVoice
            SpeechSegment(text = sentence, languageCode = lang, neuralVoiceId = voice)
        }
    }

    /**
     * Tier 1: Optional OpenAI-compatible `/v1/audio/speech` endpoint (Kokoro / XTTS / Orpheus / Piper).
     */
    fun synthesizeCustomSpeech(
        endpointUrl: String,
        apiKey: String,
        model: String,
        voice: String,
        text: String,
        speed: Float,
    ): ByteArray? = runCatching {
        val cleanUrl = endpointUrl.trim()
        if (cleanUrl.isEmpty() || !cleanUrl.startsWith("http")) return null
        val target = if (cleanUrl.endsWith("/audio/speech")) cleanUrl else "${cleanUrl.trimEnd('/')}/audio/speech"
        val bodyJson = JSONObject()
            .put("model", model.ifBlank { "tts-1" })
            .put("voice", voice.ifBlank { "alloy" })
            .put("input", text)
            .put("speed", speed.coerceIn(0.6f, 1.8f))
            .toString()
        val reqBuilder = Request.Builder()
            .url(target)
            .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val bytes = resp.body?.bytes() ?: return null
            if (bytes.size > 256) bytes else null
        }
    }.getOrNull()

    /**
     * Optional Whisper-compatible `/v1/audio/transcriptions` STT upload for recorded WAV bytes.
     */
    fun transcribeWav(
        endpointUrl: String,
        apiKey: String,
        model: String,
        wavBytes: ByteArray,
    ): String? = runCatching {
        val cleanUrl = endpointUrl.trim()
        if (cleanUrl.isEmpty() || !cleanUrl.startsWith("http") || wavBytes.size < 200) return null
        val target = if (cleanUrl.endsWith("/audio/transcriptions")) {
            cleanUrl
        } else {
            "${cleanUrl.trimEnd('/')}/audio/transcriptions"
        }
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", model.ifBlank { "whisper-1" })
            .addFormDataPart(
                "file",
                "omni_audio.wav",
                wavBytes.toRequestBody("audio/wav".toMediaType()),
            )
            .build()
        val reqBuilder = Request.Builder().url(target).post(multipart)
        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        }
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val raw = resp.body?.string().orEmpty()
            JSONObject(raw).optString("text", "").trim().ifBlank { null }
        }
    }.getOrNull()
}
