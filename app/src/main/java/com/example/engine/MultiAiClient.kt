package com.example.engine

import android.util.Log
import com.example.data.AiModelInfo
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
import com.example.data.ModelPricingTier
import com.example.security.NetworkSecurityValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AiBinaryAttachment(
    val fileName: String,
    val mimeType: String,
    val base64Data: String,
)

/**
 * Multi-provider HTTPS AI client supporting Google Gemini REST API, Groq, OpenRouter,
 * Cerebras, SambaNova, Mistral, GitHub Models, Hugging Face, NVIDIA NIM,
 * OpenAI, Anthropic Claude, DeepSeek, and any Custom OpenAI-compatible endpoint.
 */
class MultiAiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testProvider(profile: AiProviderProfile): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        generateText(
            profile = profile,
            systemPrompt = "You are a connectivity verification assistant. Reply with a short 3-word confirmation.",
            userPrompt = "Reply with: Connected and ready.",
            expectJson = false,
            maxTokens = 64,
        ).map { reply ->
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            reply.trim().take(80) to latency
        }
    }

    suspend fun generateText(
        profile: AiProviderProfile,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean = false,
        maxTokens: Int = 2048,
        attachments: List<AiBinaryAttachment> = emptyList(),
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val apiKey = NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(profile.apiKey)
            if (apiKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("API key is missing for ${profile.label}."))
            }
            NetworkSecurityValidator.validatePublicHttpsUrl(profile.effectiveBaseUrl).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            val normalizedModel = NetworkSecurityValidator.normalizeModelIdentifier(
                rawModel = profile.effectiveModel,
                providerType = profile.providerType,
            )
            NetworkSecurityValidator.validateModelIdentifier(normalizedModel).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            val mergedSystem = listOf(systemPrompt.trim(), profile.systemPersona.trim())
                .filter { it.isNotBlank() }
                .joinToString("\n")

            val raw = when (profile.typeEnum) {
                AiProviderType.GEMINI_API -> callGeminiRest(
                    profile = profile,
                    normalizedModel = normalizedModel,
                    apiKey = apiKey,
                    systemPrompt = mergedSystem,
                    userPrompt = userPrompt,
                    expectJson = expectJson,
                    maxTokens = maxTokens,
                    attachments = attachments,
                )
                AiProviderType.ANTHROPIC -> callAnthropic(
                    profile = profile,
                    normalizedModel = normalizedModel,
                    apiKey = apiKey,
                    systemPrompt = mergedSystem,
                    userPrompt = userPrompt,
                    maxTokens = maxTokens,
                    attachments = attachments,
                )
                AiProviderType.OPENAI,
                AiProviderType.GROQ,
                AiProviderType.OPENROUTER,
                AiProviderType.CEREBRAS,
                AiProviderType.SAMBANOVA,
                AiProviderType.MISTRAL,
                AiProviderType.GITHUB_MODELS,
                AiProviderType.HUGGINGFACE,
                AiProviderType.NVIDIA_NIM,
                AiProviderType.DEEPSEEK,
                AiProviderType.CUSTOM_OPENAI -> callOpenAiCompatible(
                    profile = profile,
                    normalizedModel = normalizedModel,
                    apiKey = apiKey,
                    systemPrompt = mergedSystem,
                    userPrompt = userPrompt,
                    expectJson = expectJson,
                    maxTokens = maxTokens,
                    attachments = attachments,
                )
            }
            val sanitized = sanitizeModelReplyText(raw)
            val cleaned = if (expectJson) stripCodeFences(sanitized) else sanitized
            if (cleaned.isBlank()) {
                Result.failure(IllegalStateException("${profile.label} (${normalizedModel}) returned an empty response. Try another model or retry."))
            } else {
                Result.success(cleaned)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val safeMsg = NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "AI provider request failed.")
            Log.w(TAG, "Provider ${profile.label} (${profile.providerType}) failed: $safeMsg")
            Result.failure(IllegalStateException(safeMsg))
        }
    }

    /**
     * Queries the provider's live `/models` endpoint in real time, filtering out inactive or
     * non-chat models (embeddings, TTS, image-only, whisper, moderation) and tagging each
     * model with real-time Free / Free Tier / Paid pricing metadata.
     */
    suspend fun fetchAvailableModels(
        type: AiProviderType,
        rawApiKey: String,
        rawBaseUrl: String = "",
    ): Result<List<AiModelInfo>> = withContext(Dispatchers.IO) {
        val apiKey = NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(rawApiKey)
        if (apiKey.isBlank() && !type.supportsPublicModelCatalog) {
            return@withContext Result.failure(
                IllegalArgumentException("Paste your ${type.label} API key first to fetch live available models.")
            )
        }
        val baseUrl = rawBaseUrl.trim().ifBlank { type.defaultBaseUrl }.trimEnd('/')
        NetworkSecurityValidator.validatePublicHttpsUrl(baseUrl).getOrElse {
            return@withContext Result.failure(it)
        }

        return@withContext try {
            val (modelsUrl, reqBuilder) = when (type) {
                AiProviderType.GEMINI_API -> {
                    val url = "$baseUrl/models?pageSize=100"
                    url to Request.Builder().url(url).header("x-goog-api-key", apiKey).get()
                }
                AiProviderType.ANTHROPIC -> {
                    val url = "https://api.anthropic.com/v1/models"
                    url to Request.Builder()
                        .url(url)
                        .header("x-api-key", apiKey)
                        .header("anthropic-version", "2023-06-01")
                        .get()
                }
                AiProviderType.OPENROUTER -> {
                    val modelsEndpoint = resolveOpenAiModelsEndpoint(baseUrl)
                    val builder = Request.Builder().url(modelsEndpoint).get()
                    if (apiKey.isNotBlank()) {
                        builder.header("Authorization", "Bearer $apiKey")
                    }
                    modelsEndpoint to builder
                }
                else -> {
                    val modelsEndpoint = resolveOpenAiModelsEndpoint(baseUrl)
                    modelsEndpoint to Request.Builder()
                        .url(modelsEndpoint)
                        .header("Authorization", "Bearer $apiKey")
                        .get()
                }
            }

            NetworkSecurityValidator.validatePublicHttpsUrl(modelsUrl).getOrElse {
                return@withContext Result.failure(it)
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("${type.label} HTTP ${resp.code}: ${extractApiError(rawBody)}")
                    )
                }
                val parsed = parseLiveModelsPayload(type, rawBody)
                if (parsed.isEmpty()) {
                    Result.failure(IllegalStateException("No active chat models returned by ${type.label}."))
                } else {
                    Result.success(parsed)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "Failed to fetch live models.")
                )
            )
        }
    }

    private fun resolveOpenAiModelsEndpoint(baseUrl: String): String = when {
        baseUrl.endsWith("/chat/completions") -> baseUrl.removeSuffix("/chat/completions") + "/models"
        baseUrl.endsWith("/models") -> baseUrl
        else -> "$baseUrl/models"
    }

    private fun callGeminiRest(
        profile: AiProviderProfile,
        normalizedModel: String,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
        maxTokens: Int,
        attachments: List<AiBinaryAttachment> = emptyList(),
    ): String {
        val base = profile.effectiveBaseUrl.trimEnd('/')
        val model = NetworkSecurityValidator.validateModelIdentifier(normalizedModel).getOrThrow()
        val url = "$base/models/$model:generateContent"

        fun executeRequest(
            useSystemField: Boolean,
            useJsonMime: Boolean,
            includeAttachments: Boolean,
        ): Pair<Int, String> {
            val combinedUser = if (!useSystemField && systemPrompt.isNotBlank()) {
                "$systemPrompt\n\n$userPrompt"
            } else {
                userPrompt
            }
            val userParts = JSONArray().apply {
                put(JSONObject().put("text", combinedUser))
                if (includeAttachments) {
                    attachments.forEach { att ->
                        if (att.base64Data.isNotBlank()) {
                            put(
                                JSONObject().put(
                                    "inlineData",
                                    JSONObject()
                                        .put("mimeType", att.mimeType)
                                        .put("data", att.base64Data)
                                )
                            )
                        }
                    }
                }
            }
            val bodyJson = JSONObject().apply {
                if (useSystemField && systemPrompt.isNotBlank()) {
                    put(
                        "systemInstruction",
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                    )
                }
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", userParts)
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("maxOutputTokens", maxTokens.coerceAtLeast(1024))
                        if (useJsonMime) put("responseMimeType", "application/json")
                    }
                )
            }
            val request = Request.Builder()
                .url(url)
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json")
                .build()

            return client.newCall(request).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }

        // Gemma models on Google AI Studio don't accept systemInstruction or responseMimeType=application/json.
        val isGemmaModel = model.lowercase().startsWith("gemma")
        var (code, rawBody) = executeRequest(
            useSystemField = !isGemmaModel,
            useJsonMime = expectJson && !isGemmaModel,
            includeAttachments = attachments.isNotEmpty(),
        )
        if (code == 400 && (!isGemmaModel && (expectJson || systemPrompt.isNotBlank()))) {
            val retry = executeRequest(
                useSystemField = false,
                useJsonMime = false,
                includeAttachments = attachments.isNotEmpty(),
            )
            code = retry.first
            rawBody = retry.second
        }
        if (code == 400 && attachments.isNotEmpty() && isGemmaModel) {
            val retryTextOnly = executeRequest(
                useSystemField = false,
                useJsonMime = false,
                includeAttachments = false,
            )
            code = retryTextOnly.first
            rawBody = retryTextOnly.second
        }
        if (code !in 200..299) {
            throw IllegalStateException("Gemini API ($model) HTTP $code: ${extractApiError(rawBody)}")
        }
        val root = JSONObject(rawBody)
        val candidates = root.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            // Skip internal thought summaries if Gemini returns thought=true parts
            if (part.optBoolean("thought", false)) continue
            if (!part.isNull("text")) {
                val t = part.optString("text", "")
                if (t.isNotEmpty()) sb.append(t)
            }
        }
        return sb.toString()
    }

    private fun callAnthropic(
        profile: AiProviderProfile,
        normalizedModel: String,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        attachments: List<AiBinaryAttachment> = emptyList(),
    ): String {
        val url = profile.effectiveBaseUrl.trim()
        val messageContent: Any = if (attachments.isEmpty()) {
            userPrompt
        } else {
            JSONArray().apply {
                attachments.forEach { att ->
                    if (att.base64Data.isBlank()) return@forEach
                    when {
                        att.mimeType.equals("application/pdf", ignoreCase = true) -> {
                            put(
                                JSONObject()
                                    .put("type", "document")
                                    .put(
                                        "source",
                                        JSONObject()
                                            .put("type", "base64")
                                            .put("media_type", "application/pdf")
                                            .put("data", att.base64Data)
                                    )
                            )
                        }
                        att.mimeType.startsWith("image/", ignoreCase = true) -> {
                            put(
                                JSONObject()
                                    .put("type", "image")
                                    .put(
                                        "source",
                                        JSONObject()
                                            .put("type", "base64")
                                            .put("media_type", att.mimeType)
                                            .put("data", att.base64Data)
                                    )
                            )
                        }
                    }
                }
                put(JSONObject().put("type", "text").put("text", userPrompt))
            }
        }
        val bodyJson = JSONObject().apply {
            put("model", normalizedModel)
            put("max_tokens", maxTokens)
            if (systemPrompt.isNotBlank()) put("system", systemPrompt)
            put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", messageContent)
                )
            )
        }

        val request = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .build()

        client.newCall(request).execute().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Anthropic ($normalizedModel) HTTP ${resp.code}: ${extractApiError(rawBody)}")
            }
            val root = JSONObject(rawBody)
            val content = root.optJSONArray("content") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until content.length()) {
                val block = content.optJSONObject(i) ?: continue
                if (block.optString("type") == "text" && !block.isNull("text")) {
                    sb.append(block.optString("text", ""))
                }
            }
            return sb.toString()
        }
    }

    private fun callOpenAiCompatible(
        profile: AiProviderProfile,
        normalizedModel: String,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
        maxTokens: Int,
        attachments: List<AiBinaryAttachment> = emptyList(),
    ): String {
        val url = profile.effectiveBaseUrl.trim()
        val imageAttachments = attachments.filter {
            it.mimeType.startsWith("image/", ignoreCase = true) && it.base64Data.isNotBlank()
        }

        fun executeOpenAiRequest(
            includeResponseFormat: Boolean,
            includeImages: Boolean,
        ): Pair<Int, String> {
            val userContent: Any = if (includeImages && imageAttachments.isNotEmpty()) {
                JSONArray().apply {
                    put(JSONObject().put("type", "text").put("text", userPrompt))
                    imageAttachments.forEach { img ->
                        put(
                            JSONObject()
                                .put("type", "image_url")
                                .put(
                                    "image_url",
                                    JSONObject().put("url", "data:${img.mimeType};base64,${img.base64Data}")
                                )
                        )
                    }
                }
            } else {
                userPrompt
            }
            val messages = JSONArray().apply {
                if (systemPrompt.isNotBlank()) {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                }
                put(JSONObject().put("role", "user").put("content", userContent))
            }
            val bodyJson = JSONObject().apply {
                put("model", normalizedModel)
                put("messages", messages)
                put("max_tokens", maxTokens)
                if (includeResponseFormat) {
                    put("response_format", JSONObject().put("type", "json_object"))
                }
            }

            val reqBuilder = Request.Builder()
                .url(url)
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")

            if (profile.typeEnum == AiProviderType.OPENROUTER) {
                reqBuilder.header("HTTP-Referer", "https://relaydesk.app")
                reqBuilder.header("X-Title", "RelayDesk")
            }

            return client.newCall(reqBuilder.build()).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }

        // Many free models on OpenRouter, Hugging Face, NVIDIA NIM, or Custom endpoints reject json_object response_format.
        val supportsStrictJsonMode = profile.typeEnum in setOf(
            AiProviderType.OPENAI,
            AiProviderType.GROQ,
            AiProviderType.DEEPSEEK,
            AiProviderType.MISTRAL,
            AiProviderType.CEREBRAS,
        )
        val initialJsonFlag = expectJson && supportsStrictJsonMode
        var (code, rawBody) = executeOpenAiRequest(
            includeResponseFormat = initialJsonFlag,
            includeImages = imageAttachments.isNotEmpty(),
        )
        if (code == 400 && initialJsonFlag) {
            val retry = executeOpenAiRequest(
                includeResponseFormat = false,
                includeImages = imageAttachments.isNotEmpty(),
            )
            code = retry.first
            rawBody = retry.second
        }
        // If a text-only OpenRouter/Groq/Cerebras model rejects image_url parts with HTTP 400/422, retry text-only.
        if ((code == 400 || code == 422) && imageAttachments.isNotEmpty()) {
            val retryNoImg = executeOpenAiRequest(
                includeResponseFormat = false,
                includeImages = false,
            )
            code = retryNoImg.first
            rawBody = retryNoImg.second
        }
        if (code !in 200..299) {
            throw IllegalStateException("${profile.typeEnum.label} ($normalizedModel) HTTP $code: ${extractApiError(rawBody)}")
        }
        val root = JSONObject(rawBody)
        val choices = root.optJSONArray("choices") ?: return ""
        val first = choices.optJSONObject(0) ?: return ""
        val messageObj = first.optJSONObject("message")
        val extracted = if (messageObj != null) extractOpenAiChoiceText(messageObj) else ""
        return extracted.ifBlank { extractOpenAiReplyFromPayload(rawBody) }
    }

    private fun extractOpenAiChoiceText(messageObj: JSONObject): String {
        val contentText = if (messageObj.isNull("content")) {
            ""
        } else {
            when (val content = messageObj.opt("content")) {
                is String -> sanitizeModelReplyText(content)
                is JSONArray -> buildString {
                    for (i in 0 until content.length()) {
                        val part = content.optJSONObject(i) ?: continue
                        val partText = if (!part.isNull("text")) sanitizeModelReplyText(part.optString("text", "")) else ""
                        if (partText.isNotBlank()) {
                            if (isNotEmpty()) append('\n')
                            append(partText)
                        }
                    }
                }.trim()
                else -> sanitizeModelReplyText(content?.toString())
            }
        }
        if (contentText.isNotBlank()) return contentText

        for (fallbackKey in listOf("reasoning_content", "reasoning", "text", "refusal")) {
            if (!messageObj.isNull(fallbackKey)) {
                val candidate = sanitizeModelReplyText(messageObj.optString(fallbackKey, ""))
                if (candidate.isNotBlank()) return candidate
            }
        }
        return ""
    }

    private fun extractApiError(rawBody: String): String {
        val raw = try {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: rawBody.take(180)
        } catch (_: Exception) {
            rawBody.take(180)
        }
        return NetworkSecurityValidator.redactSecrets(raw)
    }

    private fun stripCodeFences(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```json").removePrefix("```JSON").removePrefix("```").trim()
            if (text.endsWith("```")) {
                text = text.removeSuffix("```").trim()
            }
        }
        val firstBrace = text.indexOf('{')
        val lastBrace = text.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            text.substring(firstBrace, lastBrace + 1)
        } else text
    }

    companion object {
        private const val TAG = "MultiAiClient"

        /**
         * Strips literal `"null"` strings (commonly produced when Android JSONObject.optString
         * reads a JSON `null` value) and trims whitespace.
         */
        fun sanitizeModelReplyText(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            return if (trimmed.equals("null", ignoreCase = true)) "" else trimmed
        }

        /**
         * Pure JVM extractor for OpenAI-compatible / OpenRouter chat completion JSON payloads.
         * Safely handles `"content": null` (e.g. reasoning models like Nemotron/DeepSeek-R1),
         * array-typed content parts, and `reasoning_content` / `reasoning` fallbacks.
         */
        fun extractOpenAiReplyFromPayload(rawBody: String): String {
            val root = SimpleJson.parseObject(rawBody) ?: return ""
            val choices = root.array("choices") ?: return ""
            val first = choices.firstOrNull() as? Map<*, *> ?: return ""
            val msg = first.obj("message") ?: first
            val contentVal = msg["content"]
            val primary = when (contentVal) {
                is String -> sanitizeModelReplyText(contentVal)
                is List<*> -> contentVal.mapNotNull { item ->
                    val part = item as? Map<*, *> ?: return@mapNotNull null
                    sanitizeModelReplyText(part.str("text")).takeIf { it.isNotBlank() }
                }.joinToString("\n")
                else -> ""
            }
            if (primary.isNotBlank()) return primary
            for (key in listOf("reasoning_content", "reasoning", "text", "refusal")) {
                val candidate = sanitizeModelReplyText(msg.str(key))
                if (candidate.isNotBlank()) return candidate
            }
            return ""
        }

        private val NON_CHAT_MODEL_KEYWORDS = listOf(
            "embed", "embedding", "whisper", "tts", "speech", "audio",
            "dall-e", "imagen", "veo", "sora", "gpt-image", "flux", "sdxl",
            "stable-diffusion", "moderation", "omni-moderation", "guard",
            "rerank", "transcribe", "realtime", "aqa", "babbage", "davinci",
            "robotics", "computer-use", "ocr", "parakeet", "canary", "voxtral",
            "playai", "orpheus", "lyria",
        )

        /**
         * Pure parser for live `/models` JSON payloads across all supported providers.
         * Filters out inactive or non-chat models and classifies each model as Free / Free Tier / Paid.
         */
        fun parseLiveModelsPayload(type: AiProviderType, rawBody: String): List<AiModelInfo> {
            val trimmed = rawBody.trim()
            if (trimmed.isBlank()) return emptyList()

            val models = when (type) {
                AiProviderType.GEMINI_API -> parseGeminiModels(trimmed)
                AiProviderType.OPENROUTER -> parseOpenRouterModels(trimmed)
                AiProviderType.GITHUB_MODELS -> parseGitHubModels(trimmed)
                else -> parseGenericOpenAiModels(type, trimmed)
            }

            return models
                .distinctBy { it.id.lowercase() }
                .sortedWith(
                    compareBy<AiModelInfo> { tierSortWeight(it.pricingTier) }
                        .thenByDescending { modelRelevanceWeight(type, it.id) }
                        .thenBy { it.id.lowercase() }
                )
                .take(150)
        }

        /**
         * Builds fallback preset cards (marked `isLiveVerified = false`) before the user taps Fetch Live Models.
         */
        fun fallbackCatalogModels(type: AiProviderType): List<AiModelInfo> =
            type.suggestedModels.map { id ->
                val (tier, priceLabel) = classifyFallbackModel(type, id)
                AiModelInfo(
                    id = id,
                    displayName = id,
                    pricingTier = tier,
                    priceLabel = priceLabel,
                    isLiveVerified = false,
                )
            }

        private fun parseGeminiModels(rawBody: String): List<AiModelInfo> {
            val root = SimpleJson.parseObject(rawBody) ?: return emptyList()
            val arr = root.array("models") ?: return emptyList()
            return buildList {
                for (item in arr) {
                    val obj = item as? Map<*, *> ?: continue
                    val methods = obj.array("supportedGenerationMethods")
                    val supportsGenerate = methods == null || methods.any {
                        (it as? String)?.equals("generateContent", ignoreCase = true) == true
                    }
                    if (!supportsGenerate) continue
                    val id = obj.str("name").removePrefix("models/").trim()
                    if (id.isBlank() || !isChatCapableModelId(id)) continue
                    // Skip legacy deprecated Gemini 1.0 or vision-only snapshots
                    val lower = id.lowercase()
                    if (lower.startsWith("gemini-1.0") || lower.contains("vision")) continue

                    val display = obj.str("displayName").ifBlank { id }
                    val contextWindow = obj.intVal("inputTokenLimit")
                    val (tier, label) = classifyGeminiModel(lower)
                    add(
                        AiModelInfo(
                            id = id,
                            displayName = display,
                            pricingTier = tier,
                            priceLabel = label,
                            contextWindow = contextWindow,
                            isLiveVerified = true,
                        )
                    )
                }
            }
        }

        private fun parseOpenRouterModels(rawBody: String): List<AiModelInfo> {
            val root = SimpleJson.parseObject(rawBody) ?: return emptyList()
            val arr = root.array("data") ?: return emptyList()
            return buildList {
                for (item in arr) {
                    val obj = item as? Map<*, *> ?: continue
                    val id = obj.str("id")
                    if (id.isBlank() || !isChatCapableModelId(id)) continue

                    val arch = obj.obj("architecture")
                    val outputModalities = arch?.array("output_modalities")
                    if (!outputModalities.isNullOrEmpty()) {
                        val outputsText = outputModalities.any {
                            (it as? String)?.equals("text", ignoreCase = true) == true
                        }
                        if (!outputsText) continue
                    }

                    val name = obj.str("name").ifBlank { id }
                    val contextLen = obj.intVal("context_length")
                    val pricing = obj.obj("pricing")
                    val promptPrice = pricing?.doubleVal("prompt")
                    val completionPrice = pricing?.doubleVal("completion")

                    val isFree = id.endsWith(":free", ignoreCase = true) ||
                        id.equals("openrouter/free", ignoreCase = true) ||
                        (promptPrice != null && completionPrice != null && promptPrice <= 0.0 && completionPrice <= 0.0)

                    val (tier, label) = if (isFree) {
                        ModelPricingTier.FREE to "100% Free"
                    } else if (promptPrice != null && promptPrice > 0.0) {
                        val perMillion = promptPrice * 1_000_000.0
                        val formatted = if (perMillion < 0.01) "<$0.01/1M" else String.format(Locale.US, "$%.2f/1M in", perMillion)
                        ModelPricingTier.PAID to formatted
                    } else {
                        ModelPricingTier.PAID to "Paid"
                    }

                    add(
                        AiModelInfo(
                            id = id,
                            displayName = name,
                            pricingTier = tier,
                            priceLabel = label,
                            contextWindow = contextLen,
                            isLiveVerified = true,
                        )
                    )
                }
            }
        }

        private fun parseGitHubModels(rawBody: String): List<AiModelInfo> {
            val parsed = SimpleJson.parse(rawBody)
            val arr = when (parsed) {
                is List<*> -> parsed
                is Map<*, *> -> parsed.array("data") ?: return emptyList()
                else -> return emptyList()
            }
            return buildList {
                for (item in arr) {
                    val obj = item as? Map<*, *> ?: continue
                    val task = obj.str("task").lowercase()
                    if (task.isNotBlank() && task != "chat-completion" && !task.contains("chat")) continue
                    val id = obj.str("name").ifBlank { obj.str("id") }
                    if (id.isBlank() || !isChatCapableModelId(id)) continue
                    val friendly = obj.str("friendly_name").ifBlank { id }
                    add(
                        AiModelInfo(
                            id = id,
                            displayName = friendly,
                            pricingTier = ModelPricingTier.FREE,
                            priceLabel = "Free w/ GitHub",
                            isLiveVerified = true,
                        )
                    )
                }
            }
        }

        private fun parseGenericOpenAiModels(type: AiProviderType, rawBody: String): List<AiModelInfo> {
            val parsed = SimpleJson.parse(rawBody)
            val arr = when (parsed) {
                is List<*> -> parsed
                is Map<*, *> -> parsed.array("data") ?: parsed.array("models") ?: return emptyList()
                else -> return emptyList()
            }
            return buildList {
                for (item in arr) {
                    val obj = item as? Map<*, *> ?: continue
                    // Groq and some providers include an explicit `active` flag
                    if (obj.containsKey("active") && obj.boolVal("active", default = true) == false) continue
                    // Mistral includes capabilities.completion_chat
                    val caps = obj.obj("capabilities")
                    if (caps != null && caps.containsKey("completion_chat") && caps.boolVal("completion_chat", default = true) == false) {
                        continue
                    }

                    val id = obj.str("id").ifBlank { obj.str("name") }
                    if (id.isBlank() || !isChatCapableModelId(id)) continue

                    val displayName = obj.str("display_name")
                        .ifBlank { obj.str("name") }
                        .ifBlank { id }
                    val contextWindow = obj.intVal("context_window")
                        .takeIf { it > 0 }
                        ?: obj.intVal("max_context_length").takeIf { it > 0 }
                        ?: obj.intVal("context_length")
                    val (tier, priceLabel) = classifyProviderModel(type, id)
                    add(
                        AiModelInfo(
                            id = id,
                            displayName = displayName,
                            pricingTier = tier,
                            priceLabel = priceLabel,
                            contextWindow = contextWindow,
                            isLiveVerified = true,
                        )
                    )
                }
            }
        }

        private fun Map<*, *>.str(key: String): String =
            (this[key] as? String)?.trim().orEmpty()

        private fun Map<*, *>.obj(key: String): Map<*, *>? =
            this[key] as? Map<*, *>

        private fun Map<*, *>.array(key: String): List<*>? =
            this[key] as? List<*>

        private fun Map<*, *>.boolVal(key: String, default: Boolean): Boolean =
            when (val v = this[key]) {
                is Boolean -> v
                is String -> v.equals("true", ignoreCase = true)
                else -> default
            }

        private fun Map<*, *>.intVal(key: String): Int =
            when (val v = this[key]) {
                is Number -> v.toInt()
                is String -> v.trim().toDoubleOrNull()?.toInt() ?: 0
                else -> 0
            }

        private fun Map<*, *>.doubleVal(key: String): Double? =
            when (val v = this[key]) {
                is Number -> v.toDouble()
                is String -> v.trim().toDoubleOrNull()
                else -> null
            }

        private object SimpleJson {
            fun parseObject(input: String): Map<*, *>? = parse(input) as? Map<*, *>

            fun parse(input: String): Any? {
                val p = Parser(input)
                val value = runCatching { p.readValue() }.getOrNull()
                return value
            }

            private class Parser(private val s: String) {
                private var pos = 0

                private fun skipWs() {
                    while (pos < s.length && s[pos].isWhitespace()) pos++
                }

                fun readValue(): Any? {
                    skipWs()
                    if (pos >= s.length) return null
                    return when (s[pos]) {
                        '{' -> readObject()
                        '[' -> readArray()
                        '"' -> readString()
                        't' -> { pos += 4; true }
                        'f' -> { pos += 5; false }
                        'n' -> { pos += 4; null }
                        else -> readNumber()
                    }
                }

                private fun readObject(): Map<String, Any?> {
                    val map = LinkedHashMap<String, Any?>()
                    pos++ // '{'
                    skipWs()
                    if (pos < s.length && s[pos] == '}') {
                        pos++
                        return map
                    }
                    while (pos < s.length) {
                        skipWs()
                        val key = readString()
                        skipWs()
                        if (pos < s.length && s[pos] == ':') pos++
                        val value = readValue()
                        map[key] = value
                        skipWs()
                        if (pos < s.length && s[pos] == ',') {
                            pos++
                            continue
                        }
                        if (pos < s.length && s[pos] == '}') {
                            pos++
                        }
                        break
                    }
                    return map
                }

                private fun readArray(): List<Any?> {
                    val list = ArrayList<Any?>()
                    pos++ // '['
                    skipWs()
                    if (pos < s.length && s[pos] == ']') {
                        pos++
                        return list
                    }
                    while (pos < s.length) {
                        list.add(readValue())
                        skipWs()
                        if (pos < s.length && s[pos] == ',') {
                            pos++
                            continue
                        }
                        if (pos < s.length && s[pos] == ']') {
                            pos++
                        }
                        break
                    }
                    return list
                }

                private fun readString(): String {
                    val sb = StringBuilder()
                    if (pos < s.length && s[pos] == '"') pos++
                    while (pos < s.length) {
                        val c = s[pos++]
                        if (c == '"') break
                        if (c == '\\' && pos < s.length) {
                            when (val esc = s[pos++]) {
                                '"', '\\', '/' -> sb.append(esc)
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'u' -> {
                                    if (pos + 4 <= s.length) {
                                        val hex = s.substring(pos, pos + 4)
                                        pos += 4
                                        hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                    }
                                }
                                else -> sb.append(esc)
                            }
                        } else {
                            sb.append(c)
                        }
                    }
                    return sb.toString()
                }

                private fun readNumber(): Number? {
                    val start = pos
                    while (pos < s.length && s[pos] in "0123456789+-.eE") pos++
                    val token = s.substring(start, pos)
                    return token.toLongOrNull() ?: token.toDoubleOrNull()
                }
            }
        }

        private fun isChatCapableModelId(modelId: String): Boolean {
            val lower = modelId.lowercase()
            if (NON_CHAT_MODEL_KEYWORDS.any { it in lower }) return false
            return true
        }

        private fun classifyGeminiModel(lowerId: String): Pair<ModelPricingTier, String> = when {
            lowerId.contains("flash-lite") || lowerId.contains("flash") || lowerId.startsWith("gemma") ->
                ModelPricingTier.FREE to "Free Tier"
            lowerId.contains("pro") && (lowerId.contains("2.5") || lowerId.contains("exp") || lowerId.contains("preview")) ->
                ModelPricingTier.FREEMIUM to "Free Tier (Limited)"
            else ->
                ModelPricingTier.PAID to "Check Quota"
        }

        private fun classifyProviderModel(type: AiProviderType, modelId: String): Pair<ModelPricingTier, String> =
            when (type) {
                AiProviderType.GROQ -> ModelPricingTier.FREE to "Free Dev Tier"
                AiProviderType.CEREBRAS -> ModelPricingTier.FREE to "Free 1M/day"
                AiProviderType.SAMBANOVA -> ModelPricingTier.FREE to "Free Dev Tier"
                AiProviderType.GITHUB_MODELS -> ModelPricingTier.FREE to "Free w/ GitHub"
                AiProviderType.MISTRAL -> ModelPricingTier.FREEMIUM to "Free Experiment Tier"
                AiProviderType.HUGGINGFACE -> ModelPricingTier.FREEMIUM to "Free Monthly Credits"
                AiProviderType.NVIDIA_NIM -> ModelPricingTier.FREEMIUM to "Free Dev Credits"
                AiProviderType.OPENAI -> ModelPricingTier.PAID to "Paid API"
                AiProviderType.ANTHROPIC -> ModelPricingTier.PAID to "Paid API"
                AiProviderType.DEEPSEEK -> ModelPricingTier.PAID to "Low-Cost Paid"
                AiProviderType.CUSTOM_OPENAI -> {
                    if (modelId.endsWith(":free", ignoreCase = true)) {
                        ModelPricingTier.FREE to "Free"
                    } else {
                        ModelPricingTier.UNKNOWN to "Check Plan"
                    }
                }
                AiProviderType.GEMINI_API -> classifyGeminiModel(modelId.lowercase())
                AiProviderType.OPENROUTER -> {
                    if (modelId.endsWith(":free", ignoreCase = true) || modelId.equals("openrouter/free", ignoreCase = true)) {
                        ModelPricingTier.FREE to "100% Free"
                    } else {
                        ModelPricingTier.PAID to "Paid"
                    }
                }
            }

        private fun classifyFallbackModel(type: AiProviderType, modelId: String): Pair<ModelPricingTier, String> =
            classifyProviderModel(type, modelId)

        private fun tierSortWeight(tier: ModelPricingTier): Int = when (tier) {
            ModelPricingTier.FREE -> 0
            ModelPricingTier.FREEMIUM -> 1
            ModelPricingTier.UNKNOWN -> 2
            ModelPricingTier.PAID -> 3
        }

        private fun modelRelevanceWeight(type: AiProviderType, id: String): Int {
            val lower = id.lowercase()
            if (lower.equals(type.defaultModel, ignoreCase = true)) return 100
            return when {
                lower == "openrouter/free" -> 95
                lower.contains("2.5-flash") && !lower.contains("preview") -> 90
                lower.contains("flash-lite") -> 85
                lower.contains("llama-3.3-70b") -> 85
                lower.contains("llama-4") -> 82
                lower.contains("gpt-4o-mini") || lower.contains("gpt-4.1-mini") -> 80
                lower.contains("mistral-small") -> 80
                lower.contains("deepseek-r1") || lower.contains("deepseek-chat") -> 75
                lower.contains("qwen") -> 70
                lower.contains("flash") -> 68
                lower.contains("gemma-3") -> 65
                lower.contains("pro") -> 55
                else -> 10
            }
        }
    }
}
