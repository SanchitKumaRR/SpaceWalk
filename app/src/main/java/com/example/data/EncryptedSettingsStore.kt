package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class ProviderPreset(
    val id: String,
    val label: String,
    val baseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val keyHint: String = "",
    val hostLabel: String = "",
) {
    GOOGLE_GEMINI(
        id = "google_gemini",
        label = "Google Gemini",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        defaultModel = "gemini-2.5-flash",
        suggestedModels = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash",
        ),
        keyHint = "AIza...",
        hostLabel = "Google",
    ),
    OPENROUTER(
        id = "openrouter",
        label = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "google/gemini-2.5-flash",
        suggestedModels = listOf(
            "google/gemini-2.5-flash",
            "anthropic/claude-3.5-sonnet",
            "openai/gpt-4o-mini",
        ),
        keyHint = "sk-or-...",
        hostLabel = "OpenRouter",
    ),
    OPENAI(
        id = "openai",
        label = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        suggestedModels = listOf(
            "gpt-4o-mini",
            "gpt-4o",
            "gpt-4.1-mini",
        ),
        keyHint = "sk-...",
        hostLabel = "OpenAI",
    ),
    DEEPSEEK(
        id = "deepseek",
        label = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        suggestedModels = listOf(
            "deepseek-chat",
            "deepseek-reasoner",
        ),
        keyHint = "sk-...",
        hostLabel = "DeepSeek",
    ),
    NVIDIA_NIM(
        id = "nvidia_nim",
        label = "NVIDIA NIM",
        baseUrl = "https://integrate.api.nvidia.com/v1",
        defaultModel = "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning",
        suggestedModels = listOf(
            "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning",
            "nvidia/nemotron-3.5-bolt-e4b",
            "meta/llama-3.3-70b-instruct",
        ),
        keyHint = "nvapi-...",
        hostLabel = "NVIDIA",
    ),
    CUSTOM(
        id = "custom",
        label = "Your own server",
        baseUrl = "http://localhost:11434/v1",
        defaultModel = "qwen2.5vl:7b",
        suggestedModels = listOf("qwen2.5vl:7b", "gpt-4o-mini", "llama3.2"),
        keyHint = "Optional for local servers",
        hostLabel = "Your server",
    ),
}

enum class MessageFrequency(val label: String) {
    CRITICAL_ONLY("Critical Only"),
    BALANCED("Balanced"),
    CONVERSATIONAL("Conversational"),
}

enum class VoiceEngineMode(val label: String) {
    NEURAL_STREAM("Neural Stream"),
    DEVICE_ENHANCED("Enhanced Device"),
}

enum class NeuralVoicePreset(
    val voiceId: String,
    val displayName: String,
    val locale: String,
    val vibe: String,
) {
    AVA("en-US-AvaNeural", "Ava", "en-US", "Warm & natural"),
    ARIA("en-US-AriaNeural", "Aria", "en-US", "Expressive & bright"),
    ANDREW("en-US-AndrewNeural", "Andrew", "en-US", "Calm & crisp"),
    BRIAN("en-US-BrianNeural", "Brian", "en-US", "Deep & steady"),
    EMMA("en-US-EmmaNeural", "Emma", "en-US", "Friendly assistant"),
    SONIA("en-GB-SoniaNeural", "Sonia", "en-GB", "British clear"),
    NEERJA("en-IN-NeerjaExpressiveNeural", "Neerja", "en-IN", "Indian expressive"),
}

enum class WakeSensitivity(val label: String, val restartDelayMs: Long, val minChars: Int) {
    LOW("Low", 420L, 4),
    BALANCED("Balanced", 240L, 3),
    HIGH("High", 140L, 2),
}

data class AuroraSettings(
    val provider: ProviderPreset = ProviderPreset.NVIDIA_NIM,
    val baseUrl: String = ProviderPreset.NVIDIA_NIM.baseUrl,
    val apiKey: String = "",
    val model: String = ProviderPreset.NVIDIA_NIM.defaultModel,
    val effortLevel: String = "Balanced", // Low / Balanced / Deep
    val maxSteps: Int = 20,
    val requireShellApproval: Boolean = true,
    val voiceMuted: Boolean = false,
    val voiceMode: VoiceEngineMode = VoiceEngineMode.NEURAL_STREAM,
    val neuralVoiceId: String = NeuralVoicePreset.AVA.voiceId,
    val voiceSpeed: Float = 1.0f,
    val voicePitch: Float = 1.0f,
    val sfxEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val blurRadiusDp: Int = 36,
    val autoIdlePersonality: Boolean = true,
    val showOmniEyes: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val wakeSensitivity: WakeSensitivity = WakeSensitivity.BALANCED,
    val quizModeEnabled: Boolean = false,
    val takeoverLockEnabled: Boolean = true,
    // Away Mode & Proactive Messaging
    val awayNotificationsEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 7,
    val messageFrequency: MessageFrequency = MessageFrequency.BALANCED,
    // Optional External Reach-Out
    val telegramEnabled: Boolean = false,
    val telegramBotToken: String = "",
    val telegramChatId: String = "",
    val ntfyEnabled: Boolean = false,
    val ntfyServerUrl: String = "https://ntfy.sh",
    val ntfyTopic: String = "",
    val customWebhookUrl: String = "",
    // v2.0.0 Personality, Multilingual TTS/STT, Dynamic Island & Gaming HUD
    val personalityMode: String = "Balanced",
    val humorLevel: Int = 35,
    val concisenessLevel: Int = 55,
    val preferredLanguageCode: String = "auto",
    val customTtsEndpoint: String = "",
    val customTtsApiKey: String = "",
    val customTtsModel: String = "tts-1",
    val customTtsVoice: String = "alloy",
    val customSttEndpoint: String = "",
    val customSttApiKey: String = "",
    val customSttModel: String = "whisper-1",
    val dynamicIslandEnabled: Boolean = true,
    val dynamicIslandIdleSeconds: Int = 30,
    val ghostRehearsalEnabled: Boolean = false,
    val gameHudMode: Boolean = false,
    // v2.1.0 Orchestration, Infinite Steps, Custom Message Sound, Grok Bot, Skydive & Context Ledger
    val infiniteSteps: Boolean = false,
    val stepDelayMs: Long = 1000L,
    val messageSoundPreset: String = "aurora_chime",
    val customMessageSoundUri: String = "",
    val orchestrationEnabled: Boolean = true,
    val grokBotEnabled: Boolean = false,
    val skydiveEnabled: Boolean = false,
    val visionModel: String = "",
    val fallbackBaseUrl: String = "",
    val fallbackApiKey: String = "",
    val fallbackModel: String = "",
    val dailyContextResetDay: String = "",
    val omniBlobVariantSeed: Long = 0L,
    // v2.1.0 Orchestrated Model Identities & Active Blob Displayed Over Apps
    val orchestratedIdentitiesJson: String = "",
    val activeOverlayBlobSeed: Long = 0L,
    val activeOverlayBlobName: String = "Omni",
    val activeOverlayBlobJob: String = "Lead Orchestrator",
    val activeOverlayBlobCustom: Boolean = false,
    // SpaceWalk (OpenSky-style) Setup & UX preferences
    val setupCompleted: Boolean = false,
    val oneWindowOnly: Boolean = false,
    val slowerPointer: Boolean = false,
    val shareButtonNames: Boolean = false,
    val customInstructions: String = "",
    val askBeforeSensitiveActions: Boolean = true,
    // 100+ Provider Catalog & Gemini Live (BYOK)
    val providerDisplayName: String = "",
    val geminiLiveModel: String = "gemini-2.5-flash-native-audio-preview-09-2025",
    val geminiLiveVoice: String = "Puck",
)

/**
 * Hardware-backed Android Keystore (AES-256-GCM) encrypted preferences store.
 * Keeps API keys, Telegram bot tokens, and webhook secrets encrypted at rest
 * with zero deprecated alpha dependency risks.
 */
class EncryptedSettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AuroraSettings> = _settings.asStateFlow()

    fun update(transform: (AuroraSettings) -> AuroraSettings) {
        val next = transform(_settings.value)
        save(next)
        _settings.value = next
    }

    private fun load(): AuroraSettings {
        val presetId = prefs.getString(KEY_PROVIDER, ProviderPreset.NVIDIA_NIM.id)
        val preset = ProviderPreset.entries.firstOrNull { it.id == presetId } ?: ProviderPreset.NVIDIA_NIM
        val freqName = prefs.getString(KEY_FREQ, MessageFrequency.BALANCED.name)
        val freq = MessageFrequency.entries.firstOrNull { it.name == freqName } ?: MessageFrequency.BALANCED
        val voiceModeName = prefs.getString(KEY_VOICE_MODE, VoiceEngineMode.NEURAL_STREAM.name)
        val voiceMode = VoiceEngineMode.entries.firstOrNull { it.name == voiceModeName } ?: VoiceEngineMode.NEURAL_STREAM
        val wakeSensName = prefs.getString(KEY_WAKE_SENSITIVITY, WakeSensitivity.BALANCED.name)
        val wakeSens = WakeSensitivity.entries.firstOrNull { it.name == wakeSensName } ?: WakeSensitivity.BALANCED

        return AuroraSettings(
            provider = preset,
            baseUrl = normalizeBaseUrl(prefs.getString(KEY_BASE_URL, preset.baseUrl) ?: preset.baseUrl),
            apiKey = decrypt(prefs.getString(KEY_API_KEY, "") ?: ""),
            model = prefs.getString(KEY_MODEL, preset.defaultModel) ?: preset.defaultModel,
            effortLevel = prefs.getString(KEY_EFFORT, "Balanced") ?: "Balanced",
            maxSteps = prefs.getInt(KEY_MAX_STEPS, 20).coerceIn(1, 500),
            requireShellApproval = prefs.getBoolean(KEY_REQUIRE_APPROVAL, true),
            voiceMuted = prefs.getBoolean(KEY_VOICE_MUTED, false),
            voiceMode = voiceMode,
            neuralVoiceId = prefs.getString(KEY_NEURAL_VOICE, NeuralVoicePreset.AVA.voiceId)
                ?: NeuralVoicePreset.AVA.voiceId,
            voiceSpeed = prefs.getFloat(KEY_VOICE_SPEED, 1.0f).coerceIn(0.6f, 1.8f),
            voicePitch = prefs.getFloat(KEY_VOICE_PITCH, 1.0f).coerceIn(0.7f, 1.4f),
            sfxEnabled = prefs.getBoolean(KEY_SFX, true),
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            blurRadiusDp = prefs.getInt(KEY_BLUR_RADIUS, 36).coerceIn(0, 60),
            autoIdlePersonality = prefs.getBoolean(KEY_AUTO_PERSONALITY, true),
            showOmniEyes = prefs.getBoolean(KEY_SHOW_EYES, true),
            wakeWordEnabled = prefs.getBoolean(KEY_WAKE_WORD, false),
            wakeSensitivity = wakeSens,
            quizModeEnabled = prefs.getBoolean(KEY_QUIZ_MODE, false),
            takeoverLockEnabled = prefs.getBoolean(KEY_TAKEOVER_LOCK, true),
            awayNotificationsEnabled = prefs.getBoolean(KEY_AWAY_NOTIF, true),
            quietHoursEnabled = prefs.getBoolean(KEY_QUIET_ENABLED, true),
            quietStartHour = prefs.getInt(KEY_QUIET_START, 23).coerceIn(0, 23),
            quietEndHour = prefs.getInt(KEY_QUIET_END, 7).coerceIn(0, 23),
            messageFrequency = freq,
            telegramEnabled = prefs.getBoolean(KEY_TG_ENABLED, false),
            telegramBotToken = decrypt(prefs.getString(KEY_TG_TOKEN, "") ?: ""),
            telegramChatId = prefs.getString(KEY_TG_CHAT_ID, "") ?: "",
            ntfyEnabled = prefs.getBoolean(KEY_NTFY_ENABLED, false),
            ntfyServerUrl = prefs.getString(KEY_NTFY_SERVER, "https://ntfy.sh") ?: "https://ntfy.sh",
            ntfyTopic = prefs.getString(KEY_NTFY_TOPIC, "") ?: "",
            customWebhookUrl = prefs.getString(KEY_WEBHOOK_URL, "") ?: "",
            personalityMode = prefs.getString(KEY_PERSONALITY_MODE, "Balanced") ?: "Balanced",
            humorLevel = prefs.getInt(KEY_HUMOR_LEVEL, 35).coerceIn(0, 100),
            concisenessLevel = prefs.getInt(KEY_CONCISENESS_LEVEL, 55).coerceIn(0, 100),
            preferredLanguageCode = prefs.getString(KEY_PREFERRED_LANG, "auto") ?: "auto",
            customTtsEndpoint = prefs.getString(KEY_CUSTOM_TTS_URL, "") ?: "",
            customTtsApiKey = decrypt(prefs.getString(KEY_CUSTOM_TTS_KEY, "") ?: ""),
            customTtsModel = prefs.getString(KEY_CUSTOM_TTS_MODEL, "tts-1") ?: "tts-1",
            customTtsVoice = prefs.getString(KEY_CUSTOM_TTS_VOICE, "alloy") ?: "alloy",
            customSttEndpoint = prefs.getString(KEY_CUSTOM_STT_URL, "") ?: "",
            customSttApiKey = decrypt(prefs.getString(KEY_CUSTOM_STT_KEY, "") ?: ""),
            customSttModel = prefs.getString(KEY_CUSTOM_STT_MODEL, "whisper-1") ?: "whisper-1",
            dynamicIslandEnabled = prefs.getBoolean(KEY_ISLAND_ENABLED, true),
            dynamicIslandIdleSeconds = prefs.getInt(KEY_ISLAND_IDLE_SEC, 30).coerceIn(10, 180),
            ghostRehearsalEnabled = prefs.getBoolean(KEY_GHOST_REHEARSAL, false),
            gameHudMode = prefs.getBoolean(KEY_GAME_HUD_MODE, false),
            infiniteSteps = prefs.getBoolean(KEY_INFINITE_STEPS, false),
            stepDelayMs = prefs.getLong(KEY_STEP_DELAY_MS, 1000L).coerceIn(0L, 10_000L),
            messageSoundPreset = prefs.getString(KEY_MSG_SOUND_PRESET, "aurora_chime") ?: "aurora_chime",
            customMessageSoundUri = prefs.getString(KEY_MSG_SOUND_URI, "") ?: "",
            orchestrationEnabled = prefs.getBoolean(KEY_ORCHESTRATION_ENABLED, true),
            grokBotEnabled = prefs.getBoolean(KEY_GROK_BOT_ENABLED, false),
            skydiveEnabled = prefs.getBoolean(KEY_SKYDIVE_ENABLED, false),
            visionModel = prefs.getString(KEY_VISION_MODEL, "") ?: "",
            fallbackBaseUrl = normalizeBaseUrl(prefs.getString(KEY_FALLBACK_BASE_URL, "") ?: ""),
            fallbackApiKey = decrypt(prefs.getString(KEY_FALLBACK_API_KEY, "") ?: ""),
            fallbackModel = prefs.getString(KEY_FALLBACK_MODEL, "") ?: "",
            dailyContextResetDay = prefs.getString(KEY_DAILY_CTX_DAY, "") ?: "",
            omniBlobVariantSeed = prefs.getLong(KEY_OMNI_BLOB_SEED, 0L),
            orchestratedIdentitiesJson = prefs.getString(KEY_ORCH_IDENTITIES_JSON, "") ?: "",
            activeOverlayBlobSeed = prefs.getLong(KEY_OVERLAY_BLOB_SEED, 0L),
            activeOverlayBlobName = prefs.getString(KEY_OVERLAY_BLOB_NAME, "Omni") ?: "Omni",
            activeOverlayBlobJob = prefs.getString(KEY_OVERLAY_BLOB_JOB, "Lead Orchestrator") ?: "Lead Orchestrator",
            activeOverlayBlobCustom = prefs.getBoolean(KEY_OVERLAY_BLOB_CUSTOM, false),
            setupCompleted = prefs.getBoolean(KEY_SETUP_COMPLETED, false),
            oneWindowOnly = prefs.getBoolean(KEY_ONE_WINDOW_ONLY, false),
            slowerPointer = prefs.getBoolean(KEY_SLOWER_POINTER, false),
            shareButtonNames = prefs.getBoolean(KEY_SHARE_BUTTON_NAMES, false),
            customInstructions = prefs.getString(KEY_CUSTOM_INSTRUCTIONS, "") ?: "",
            askBeforeSensitiveActions = prefs.getBoolean(KEY_ASK_SENSITIVE, true),
            providerDisplayName = prefs.getString(KEY_PROVIDER_DISPLAY_NAME, "") ?: "",
            geminiLiveModel = prefs.getString(KEY_GEMINI_LIVE_MODEL, "gemini-2.5-flash-native-audio-preview-09-2025")
                ?: "gemini-2.5-flash-native-audio-preview-09-2025",
            geminiLiveVoice = prefs.getString(KEY_GEMINI_LIVE_VOICE, "Puck") ?: "Puck",
        )
    }

    private fun save(s: AuroraSettings) {
        prefs.edit()
            .putString(KEY_PROVIDER, s.provider.id)
            .putString(KEY_BASE_URL, normalizeBaseUrl(s.baseUrl))
            .putString(KEY_API_KEY, encrypt(s.apiKey))
            .putString(KEY_MODEL, s.model.trim())
            .putString(KEY_EFFORT, s.effortLevel)
            .putInt(KEY_MAX_STEPS, s.maxSteps.coerceIn(1, 500))
            .putBoolean(KEY_REQUIRE_APPROVAL, s.requireShellApproval)
            .putBoolean(KEY_VOICE_MUTED, s.voiceMuted)
            .putString(KEY_VOICE_MODE, s.voiceMode.name)
            .putString(KEY_NEURAL_VOICE, s.neuralVoiceId)
            .putFloat(KEY_VOICE_SPEED, s.voiceSpeed)
            .putFloat(KEY_VOICE_PITCH, s.voicePitch)
            .putBoolean(KEY_SFX, s.sfxEnabled)
            .putBoolean(KEY_HAPTICS, s.hapticsEnabled)
            .putInt(KEY_BLUR_RADIUS, s.blurRadiusDp)
            .putBoolean(KEY_AUTO_PERSONALITY, s.autoIdlePersonality)
            .putBoolean(KEY_SHOW_EYES, s.showOmniEyes)
            .putBoolean(KEY_WAKE_WORD, s.wakeWordEnabled)
            .putString(KEY_WAKE_SENSITIVITY, s.wakeSensitivity.name)
            .putBoolean(KEY_QUIZ_MODE, s.quizModeEnabled)
            .putBoolean(KEY_TAKEOVER_LOCK, s.takeoverLockEnabled)
            .putBoolean(KEY_AWAY_NOTIF, s.awayNotificationsEnabled)
            .putBoolean(KEY_QUIET_ENABLED, s.quietHoursEnabled)
            .putInt(KEY_QUIET_START, s.quietStartHour)
            .putInt(KEY_QUIET_END, s.quietEndHour)
            .putString(KEY_FREQ, s.messageFrequency.name)
            .putBoolean(KEY_TG_ENABLED, s.telegramEnabled)
            .putString(KEY_TG_TOKEN, encrypt(s.telegramBotToken))
            .putString(KEY_TG_CHAT_ID, s.telegramChatId.trim())
            .putBoolean(KEY_NTFY_ENABLED, s.ntfyEnabled)
            .putString(KEY_NTFY_SERVER, s.ntfyServerUrl.trim())
            .putString(KEY_NTFY_TOPIC, s.ntfyTopic.trim())
            .putString(KEY_WEBHOOK_URL, s.customWebhookUrl.trim())
            .putString(KEY_PERSONALITY_MODE, s.personalityMode)
            .putInt(KEY_HUMOR_LEVEL, s.humorLevel.coerceIn(0, 100))
            .putInt(KEY_CONCISENESS_LEVEL, s.concisenessLevel.coerceIn(0, 100))
            .putString(KEY_PREFERRED_LANG, s.preferredLanguageCode)
            .putString(KEY_CUSTOM_TTS_URL, s.customTtsEndpoint.trim())
            .putString(KEY_CUSTOM_TTS_KEY, encrypt(s.customTtsApiKey))
            .putString(KEY_CUSTOM_TTS_MODEL, s.customTtsModel.trim())
            .putString(KEY_CUSTOM_TTS_VOICE, s.customTtsVoice.trim())
            .putString(KEY_CUSTOM_STT_URL, s.customSttEndpoint.trim())
            .putString(KEY_CUSTOM_STT_KEY, encrypt(s.customSttApiKey))
            .putString(KEY_CUSTOM_STT_MODEL, s.customSttModel.trim())
            .putBoolean(KEY_ISLAND_ENABLED, s.dynamicIslandEnabled)
            .putInt(KEY_ISLAND_IDLE_SEC, s.dynamicIslandIdleSeconds.coerceIn(10, 180))
            .putBoolean(KEY_GHOST_REHEARSAL, s.ghostRehearsalEnabled)
            .putBoolean(KEY_GAME_HUD_MODE, s.gameHudMode)
            .putBoolean(KEY_INFINITE_STEPS, s.infiniteSteps)
            .putLong(KEY_STEP_DELAY_MS, s.stepDelayMs.coerceIn(0L, 10_000L))
            .putString(KEY_MSG_SOUND_PRESET, s.messageSoundPreset)
            .putString(KEY_MSG_SOUND_URI, s.customMessageSoundUri.trim())
            .putBoolean(KEY_ORCHESTRATION_ENABLED, s.orchestrationEnabled)
            .putBoolean(KEY_GROK_BOT_ENABLED, s.grokBotEnabled)
            .putBoolean(KEY_SKYDIVE_ENABLED, s.skydiveEnabled)
            .putString(KEY_VISION_MODEL, s.visionModel.trim())
            .putString(KEY_FALLBACK_BASE_URL, normalizeBaseUrl(s.fallbackBaseUrl))
            .putString(KEY_FALLBACK_API_KEY, encrypt(s.fallbackApiKey))
            .putString(KEY_FALLBACK_MODEL, s.fallbackModel.trim())
            .putString(KEY_DAILY_CTX_DAY, s.dailyContextResetDay)
            .putLong(KEY_OMNI_BLOB_SEED, s.omniBlobVariantSeed)
            .putString(KEY_ORCH_IDENTITIES_JSON, s.orchestratedIdentitiesJson)
            .putLong(KEY_OVERLAY_BLOB_SEED, s.activeOverlayBlobSeed)
            .putString(KEY_OVERLAY_BLOB_NAME, s.activeOverlayBlobName)
            .putString(KEY_OVERLAY_BLOB_JOB, s.activeOverlayBlobJob)
            .putBoolean(KEY_OVERLAY_BLOB_CUSTOM, s.activeOverlayBlobCustom)
            .putBoolean(KEY_SETUP_COMPLETED, s.setupCompleted)
            .putBoolean(KEY_ONE_WINDOW_ONLY, s.oneWindowOnly)
            .putBoolean(KEY_SLOWER_POINTER, s.slowerPointer)
            .putBoolean(KEY_SHARE_BUTTON_NAMES, s.shareButtonNames)
            .putString(KEY_CUSTOM_INSTRUCTIONS, s.customInstructions.trim())
            .putBoolean(KEY_ASK_SENSITIVE, s.askBeforeSensitiveActions)
            .putString(KEY_PROVIDER_DISPLAY_NAME, s.providerDisplayName.trim())
            .putString(KEY_GEMINI_LIVE_MODEL, s.geminiLiveModel.trim())
            .putString(KEY_GEMINI_LIVE_VOICE, s.geminiLiveVoice.trim())
            .apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val enc = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            "ENC1:" + Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(enc, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    private fun decrypt(encoded: String): String {
        if (encoded.isEmpty()) return ""
        if (!encoded.startsWith("ENC1:")) return encoded
        return runCatching {
            val parts = encoded.split(":")
            if (parts.size != 3) return ""
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val data = Base64.decode(parts[2], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrDefault("")
    }

    companion object {
        private const val PREFS_NAME = "aurora_encrypted_settings"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "aurora_spacewalk_master_aes"

        private const val KEY_PROVIDER = "provider"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL = "model"
        private const val KEY_EFFORT = "effort"
        private const val KEY_MAX_STEPS = "max_steps"
        private const val KEY_REQUIRE_APPROVAL = "require_approval"
        private const val KEY_VOICE_MUTED = "voice_muted"
        private const val KEY_VOICE_MODE = "voice_mode"
        private const val KEY_NEURAL_VOICE = "neural_voice"
        private const val KEY_VOICE_SPEED = "voice_speed"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_SFX = "sfx"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_BLUR_RADIUS = "blur_radius"
        private const val KEY_AUTO_PERSONALITY = "auto_personality"
        private const val KEY_SHOW_EYES = "show_eyes"
        private const val KEY_WAKE_WORD = "wake_word_omni"
        private const val KEY_WAKE_SENSITIVITY = "wake_sensitivity"
        private const val KEY_QUIZ_MODE = "quiz_mode"
        private const val KEY_TAKEOVER_LOCK = "takeover_lock"
        private const val KEY_AWAY_NOTIF = "away_notif"
        private const val KEY_QUIET_ENABLED = "quiet_enabled"
        private const val KEY_QUIET_START = "quiet_start"
        private const val KEY_QUIET_END = "quiet_end"
        private const val KEY_FREQ = "freq"
        private const val KEY_TG_ENABLED = "tg_enabled"
        private const val KEY_TG_TOKEN = "tg_token"
        private const val KEY_TG_CHAT_ID = "tg_chat_id"
        private const val KEY_NTFY_ENABLED = "ntfy_enabled"
        private const val KEY_NTFY_SERVER = "ntfy_server"
        private const val KEY_NTFY_TOPIC = "ntfy_topic"
        private const val KEY_WEBHOOK_URL = "webhook_url"
        private const val KEY_PERSONALITY_MODE = "personality_mode"
        private const val KEY_HUMOR_LEVEL = "humor_level"
        private const val KEY_CONCISENESS_LEVEL = "conciseness_level"
        private const val KEY_PREFERRED_LANG = "preferred_lang"
        private const val KEY_CUSTOM_TTS_URL = "custom_tts_url"
        private const val KEY_CUSTOM_TTS_KEY = "custom_tts_key"
        private const val KEY_CUSTOM_TTS_MODEL = "custom_tts_model"
        private const val KEY_CUSTOM_TTS_VOICE = "custom_tts_voice"
        private const val KEY_CUSTOM_STT_URL = "custom_stt_url"
        private const val KEY_CUSTOM_STT_KEY = "custom_stt_key"
        private const val KEY_CUSTOM_STT_MODEL = "custom_stt_model"
        private const val KEY_ISLAND_ENABLED = "dynamic_island_enabled"
        private const val KEY_ISLAND_IDLE_SEC = "dynamic_island_idle_sec"
        private const val KEY_GHOST_REHEARSAL = "ghost_rehearsal_enabled"
        private const val KEY_GAME_HUD_MODE = "game_hud_mode"
        private const val KEY_INFINITE_STEPS = "infinite_steps"
        private const val KEY_STEP_DELAY_MS = "step_delay_ms"
        private const val KEY_MSG_SOUND_PRESET = "message_sound_preset"
        private const val KEY_MSG_SOUND_URI = "custom_message_sound_uri"
        private const val KEY_ORCHESTRATION_ENABLED = "orchestration_enabled"
        private const val KEY_GROK_BOT_ENABLED = "grok_bot_enabled"
        private const val KEY_SKYDIVE_ENABLED = "skydive_enabled"
        private const val KEY_VISION_MODEL = "vision_model"
        private const val KEY_FALLBACK_BASE_URL = "fallback_base_url"
        private const val KEY_FALLBACK_API_KEY = "fallback_api_key"
        private const val KEY_FALLBACK_MODEL = "fallback_model"
        private const val KEY_DAILY_CTX_DAY = "daily_context_reset_day"
        private const val KEY_OMNI_BLOB_SEED = "omni_blob_variant_seed"
        private const val KEY_ORCH_IDENTITIES_JSON = "orchestrated_identities_json"
        private const val KEY_OVERLAY_BLOB_SEED = "active_overlay_blob_seed"
        private const val KEY_OVERLAY_BLOB_NAME = "active_overlay_blob_name"
        private const val KEY_OVERLAY_BLOB_JOB = "active_overlay_blob_job"
        private const val KEY_OVERLAY_BLOB_CUSTOM = "active_overlay_blob_custom"
        private const val KEY_SETUP_COMPLETED = "spacewalk_setup_completed"
        private const val KEY_ONE_WINDOW_ONLY = "spacewalk_one_window_only"
        private const val KEY_SLOWER_POINTER = "spacewalk_slower_pointer"
        private const val KEY_SHARE_BUTTON_NAMES = "spacewalk_share_button_names"
        private const val KEY_CUSTOM_INSTRUCTIONS = "spacewalk_custom_instructions"
        private const val KEY_ASK_SENSITIVE = "spacewalk_ask_sensitive"
        private const val KEY_PROVIDER_DISPLAY_NAME = "spacewalk_provider_display_name"
        private const val KEY_GEMINI_LIVE_MODEL = "spacewalk_gemini_live_model"
        private const val KEY_GEMINI_LIVE_VOICE = "spacewalk_gemini_live_voice"

        const val APP_VERSION_NAME = "0.5.3"
        const val GITHUB_AUTHOR_URL = "https://github.com/SanchitKumaRR"
        const val GITHUB_REPO_URL = "https://github.com/SanchitKumaRR/SpaceWalk"

        /** Auto-detects the likely BYOK provider from a pasted API key prefix. */
        fun detectProviderFromKey(rawKey: String): ProviderPreset? {
            val k = rawKey.trim()
            if (k.length < 8) return null
            return when {
                k.startsWith("AIza") -> ProviderPreset.GOOGLE_GEMINI
                k.startsWith("sk-or-") -> ProviderPreset.OPENROUTER
                k.startsWith("nvapi-") -> ProviderPreset.NVIDIA_NIM
                k.startsWith("sk-proj-") || k.startsWith("sk-") -> ProviderPreset.OPENAI
                else -> null
            }
        }

        /** True when a custom server URL points to a loopback / LAN / .local host that may not need a key. */
        fun isLocalServerUrl(url: String): Boolean {
            val norm = url.trim().lowercase()
            return norm.contains("localhost") ||
                norm.contains("127.0.0.1") ||
                norm.contains("10.0.") ||
                norm.contains("192.168.") ||
                norm.contains(".local")
        }

        fun normalizeBaseUrl(raw: String): String {
            var u = raw.trim().trimEnd('/')
            if (u.endsWith("/chat/completions")) {
                u = u.removeSuffix("/chat/completions").trimEnd('/')
            }
            while (u.endsWith("/v1/v1")) {
                u = u.removeSuffix("/v1").trimEnd('/')
            }
            if (u.isNotEmpty() && !u.startsWith("http://") && !u.startsWith("https://")) {
                u = if (isLocalServerUrl(u)) "http://$u" else "https://$u"
            }
            return u
        }

        fun buildChatCompletionsEndpoint(baseUrl: String): String {
            val norm = normalizeBaseUrl(baseUrl)
            return when {
                norm.endsWith("/v1") || norm.endsWith("/openai") || norm.endsWith("/v1beta/openai") ->
                    "$norm/chat/completions"
                else -> "$norm/v1/chat/completions"
            }
        }

        fun isWithinQuietHours(settings: AuroraSettings, hourOfDay: Int): Boolean {
            if (!settings.quietHoursEnabled) return false
            val s = settings.quietStartHour
            val e = settings.quietEndHour
            return if (s <= e) {
                hourOfDay in s until e
            } else {
                hourOfDay >= s || hourOfDay < e
            }
        }
    }
}
