package com.example.network

import com.example.data.AuroraSettings
import com.example.data.EncryptedSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/**
 * Real OpenAI-compatible SSE streaming client (NVIDIA NIM, OpenRouter, Custom).
 * Auto-strips duplicate `/v1` segments, streams both Thinking/Reasoning blocks
 * and Assistant replies token-by-token, and supports multimodal Base64 images.
 */
class OpenAiStreamingClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun streamChat(
        settings: AuroraSettings,
        messages: List<ChatPromptMessage>,
    ): Flow<StreamEvent> = callbackFlow {
        val localNoKeyAllowed = EncryptedSettingsStore.isLocalServerUrl(settings.baseUrl)
        if (settings.apiKey.isBlank() && !localNoKeyAllowed) {
            trySend(StreamEvent.Error("No API key set. Open More → Your AI to paste your key."))
            close()
            return@callbackFlow
        }

        val hasVisionImage = messages.any { !it.imageBase64.isNullOrBlank() && it.role == "user" }
        val candidates = buildModelCandidates(settings, hasVisionImage)

        var lastError = "Request failed"
        var succeeded = false
        var activeCall: Call? = null

        outer@ for ((candIdx, cand) in candidates.withIndex()) {
            val stripImages = cand.stripImages
            val effectiveMessages = if (stripImages) {
                messages.map { m ->
                    if (!m.imageBase64.isNullOrBlank()) {
                        m.copy(
                            imageBase64 = null,
                            content = m.content + "\n[Note: Image attachment stripped automatically after upstream 503/vision error; answer using the screen text & context.]",
                        )
                    } else m
                }
            } else messages

            val maxAttempts = if (candIdx == 0) 3 else 2
            for (attempt in 1..maxAttempts) {
                val req = try {
                    val endpoint = EncryptedSettingsStore.buildChatCompletionsEndpoint(cand.baseUrl)
                    val payload = buildRequestJson(cand.model, settings.effortLevel, effectiveMessages, stream = true)
                    val safeKey = cand.apiKey.trim().filter { it.code in 0x21..0x7E }
                    val reqBuilder = Request.Builder()
                        .url(endpoint)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Accept", "text/event-stream")
                        .addHeader("HTTP-Referer", EncryptedSettingsStore.GITHUB_REPO_URL)
                        .addHeader("X-Title", "SpaceWalk")
                    if (safeKey.isNotEmpty()) {
                        reqBuilder.addHeader("Authorization", "Bearer $safeKey")
                    }
                    reqBuilder
                        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                        .build()
                } catch (t: Throwable) {
                    lastError = "Invalid endpoint or request: ${t.message ?: "check Settings URL"}"
                    continue@outer
                }

                val call = client.newCall(req)
                activeCall = call
                val outcome = runCatching { call.execute() }.getOrElse { err ->
                    lastError = "Network error: ${err.message ?: "Request failed"}"
                    if (attempt < maxAttempts) {
                        kotlinx.coroutines.delay(retryDelayMs(attempt))
                        continue
                    } else break
                }

                var skipCandidate = false
                outcome.use { res ->
                    if (!res.isSuccessful) {
                        val errBody = runCatching { res.body?.string().orEmpty() }.getOrDefault("").take(320)
                        lastError = "HTTP ${res.code} (${cand.model}): ${errBody.ifBlank { res.message }}"
                        if (isRetryableHttpCode(res.code)) {
                            if (attempt < maxAttempts) {
                                kotlinx.coroutines.delay(retryDelayMs(attempt))
                                return@use
                            }
                            skipCandidate = true
                            return@use
                        }
                        if (hasVisionImage && !stripImages && res.code in setOf(400, 415, 422)) {
                            skipCandidate = true
                            return@use
                        }
                        trySend(StreamEvent.Error(lastError))
                        close()
                        return@callbackFlow
                    }

                    val body = res.body
                    if (body == null) {
                        lastError = "Empty response body"
                        return@use
                    }

                    val contentAcc = StringBuilder()
                    val thinkingAcc = StringBuilder()
                    var inThinkTag = false
                    var hadStreamError = false

                    runCatching {
                        BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                            var line: String?
                            while (reader.readLine().also { line = it } != null) {
                                val trimmed = line?.trim().orEmpty()
                                if (!trimmed.startsWith("data:")) continue
                                val data = trimmed.removePrefix("data:").trim()
                                if (data == "[DONE]") break
                                if (data.isEmpty()) continue

                                val json = runCatching { JSONObject(data) }.getOrNull() ?: continue
                                if (!json.isNull("error")) {
                                    val errObj = json.optJSONObject("error")
                                    val errMsg = errObj?.optString("message", "").orEmpty()
                                        .ifBlank { json.optString("error", "API error") }
                                    lastError = errMsg.take(240)
                                    hadStreamError = true
                                    break
                                }
                                val choices = json.optJSONArray("choices") ?: continue
                                if (choices.length() == 0) continue
                                val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: continue

                                val reasoning = delta.optNonNullString("reasoning_content")
                                    .ifEmpty { delta.optNonNullString("reasoning") }
                                if (reasoning.isNotEmpty()) {
                                    thinkingAcc.append(reasoning)
                                    trySend(StreamEvent.ThinkingDelta(reasoning))
                                }

                                val content = delta.optNonNullString("content")
                                if (content.isNotEmpty()) {
                                    var remaining = content
                                    while (remaining.isNotEmpty()) {
                                        if (!inThinkTag) {
                                            val openIdx = remaining.indexOf("<think>")
                                            if (openIdx >= 0) {
                                                val before = remaining.substring(0, openIdx)
                                                if (before.isNotEmpty()) {
                                                    contentAcc.append(before)
                                                    trySend(StreamEvent.ContentDelta(before))
                                                }
                                                inThinkTag = true
                                                remaining = remaining.substring(openIdx + 7)
                                            } else {
                                                contentAcc.append(remaining)
                                                trySend(StreamEvent.ContentDelta(remaining))
                                                remaining = ""
                                            }
                                        } else {
                                            val closeIdx = remaining.indexOf("</think>")
                                            if (closeIdx >= 0) {
                                                val thought = remaining.substring(0, closeIdx)
                                                if (thought.isNotEmpty()) {
                                                    thinkingAcc.append(thought)
                                                    trySend(StreamEvent.ThinkingDelta(thought))
                                                }
                                                inThinkTag = false
                                                remaining = remaining.substring(closeIdx + 8)
                                            } else {
                                                thinkingAcc.append(remaining)
                                                trySend(StreamEvent.ThinkingDelta(remaining))
                                                remaining = ""
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }.onFailure { err ->
                        hadStreamError = true
                        lastError = "Stream interrupted: ${err.message ?: "unknown error"}"
                    }

                    if (!hadStreamError || contentAcc.isNotEmpty()) {
                        trySend(StreamEvent.Completed(contentAcc.toString(), thinkingAcc.toString()))
                        succeeded = true
                        return@use
                    }
                }

                if (succeeded) break@outer
                if (skipCandidate || attempt >= maxAttempts) break
            }
            if (succeeded) break@outer
        }

        if (!succeeded) {
            trySend(StreamEvent.Error(lastError))
        }
        close()
        awaitClose { runCatching { activeCall?.cancel() } }
    }.flowOn(Dispatchers.IO)

    private data class ModelCandidate(
        val baseUrl: String,
        val apiKey: String,
        val model: String,
        val stripImages: Boolean = false,
    )

    private fun buildModelCandidates(settings: AuroraSettings, hasVisionImage: Boolean): List<ModelCandidate> {
        val list = mutableListOf<ModelCandidate>()
        // 1. Dedicated Vision model when image is attached
        if (hasVisionImage && settings.visionModel.isNotBlank()) {
            list += ModelCandidate(settings.baseUrl, settings.apiKey, settings.visionModel.trim(), stripImages = false)
        }
        // 2. Primary configured model
        list += ModelCandidate(settings.baseUrl, settings.apiKey, settings.model.trim(), stripImages = false)
        // 3. Optional Fallback orchestration slot
        if (settings.fallbackModel.isNotBlank()) {
            list += ModelCandidate(
                baseUrl = settings.fallbackBaseUrl.ifBlank { settings.baseUrl },
                apiKey = settings.fallbackApiKey.ifBlank { settings.apiKey },
                model = settings.fallbackModel.trim(),
                stripImages = false,
            )
        }
        // 4. Final graceful text-only fallback when vision / Circle-to-Search triggers 503
        if (hasVisionImage) {
            list += ModelCandidate(
                baseUrl = settings.fallbackBaseUrl.ifBlank { settings.baseUrl },
                apiKey = settings.fallbackApiKey.ifBlank { settings.apiKey },
                model = settings.fallbackModel.ifBlank { settings.model }.trim(),
                stripImages = true,
            )
        }
        return list.distinct()
    }

    private fun JSONObject.optNonNullString(key: String): String =
        if (!has(key) || isNull(key)) "" else optString(key, "")

    suspend fun testConnection(settings: AuroraSettings): Result<String> =
        verifyProviderConnection(
            providerName = settings.provider.hostLabel.ifBlank { settings.provider.label },
            baseUrl = settings.baseUrl,
            apiKey = settings.apiKey,
            model = settings.model,
        )

    /**
     * Checks a BYOK key or custom server with a tiny harmless request (never sends screen/voice).
     * Returns friendly plain-language error messages matching the SpaceWalk design rules.
     */
    suspend fun verifyProviderConnection(
        providerName: String,
        baseUrl: String,
        apiKey: String,
        model: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val localNoKey = EncryptedSettingsStore.isLocalServerUrl(baseUrl)
        if (apiKey.isBlank() && !localNoKey) {
            return@withContext Result.failure(IllegalStateException("Paste your API key first."))
        }
        if (baseUrl.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Enter a server address first."))
        }
        runCatching {
            val endpoint = EncryptedSettingsStore.buildChatCompletionsEndpoint(baseUrl)
            val payload = buildRequestJson(
                model = model.ifBlank { "gpt-4o-mini" },
                effortLevel = "Low",
                messages = listOf(ChatPromptMessage(role = "user", content = "Reply with only: SpaceWalk ready.")),
                stream = false,
                maxTokens = 20,
            )
            val safeKey = apiKey.trim().filter { it.code in 0x21..0x7E }
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .addHeader("Content-Type", "application/json")
            if (safeKey.isNotEmpty()) {
                reqBuilder.addHeader("Authorization", "Bearer $safeKey")
            }
            val request = reqBuilder
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val start = System.currentTimeMillis()
            client.newCall(request).execute().use { res ->
                val ms = System.currentTimeMillis() - start
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val friendly = when (res.code) {
                        401, 403 -> "$providerName didn’t accept your key. Check it and try again."
                        404 -> "Model or address not found on $providerName. Check the model name."
                        429 -> "$providerName is rate-limiting this key right now. Wait a moment and retry."
                        else -> "$providerName returned ${res.code}: ${body.take(140).ifBlank { res.message }}"
                    }
                    error(friendly)
                }
                val json = JSONObject(body)
                val msg = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                val reply = msg?.optNonNullString("content")?.ifBlank { "Ready" } ?: "Ready"
                "Connected to $providerName (${ms}ms) • ${reply.trim().take(28)}"
            }
        }
    }

    suspend fun fetchReadableUrl(url: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = if (url.startsWith("http")) url else "https://$url"
            val req = Request.Builder()
                .url(clean)
                .addHeader("User-Agent", "Mozilla/5.0 AuroraSpaceWalk/1.0")
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val html = res.body?.string().orEmpty()
                html.replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
                    .replace(Regex("<[^>]+>"), " ")
                    .replace(Regex("&nbsp;|&amp;|&quot;|&#39;"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(8000)
            }
        }
    }

    private fun buildRequestJson(
        model: String,
        effortLevel: String,
        messages: List<ChatPromptMessage>,
        stream: Boolean,
        maxTokens: Int = when (effortLevel) {
            "Low" -> 1024
            "Deep" -> 4096
            else -> 2048
        },
    ): JSONObject {
        val msgArr = JSONArray()
        for (m in messages) {
            val obj = JSONObject()
            obj.put("role", m.role)
            if (!m.imageBase64.isNullOrBlank() && m.role == "user") {
                val parts = JSONArray()
                parts.put(JSONObject().put("type", "text").put("text", m.content.ifBlank { "Analyze this image." }))
                parts.put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:image/jpeg;base64,${m.imageBase64}"),
                        ),
                )
                obj.put("content", parts)
            } else {
                obj.put("content", m.content)
            }
            msgArr.put(obj)
        }
        return JSONObject()
            .put("model", model.trim())
            .put("messages", msgArr)
            .put("stream", stream)
            .put("max_tokens", maxTokens)
            .put("temperature", if (effortLevel == "Deep") 0.5 else 0.7)
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun isRetryableHttpCode(code: Int): Boolean = code in setOf(408, 429, 500, 502, 503, 504)

        fun retryDelayMs(attempt: Int): Long = when (attempt) {
            1 -> 900L
            2 -> 2000L
            else -> 3600L
        }
    }
}
