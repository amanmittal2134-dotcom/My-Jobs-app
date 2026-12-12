package com.example.engine

import android.util.Log
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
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
import java.util.concurrent.TimeUnit

/**
 * Multi-provider HTTPS AI client supporting Google Gemini REST API, OpenAI,
 * Anthropic Claude, Groq, OpenRouter, DeepSeek, and any Custom OpenAI-compatible endpoint.
 */
class MultiAiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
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
            maxTokens = 40,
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
        maxTokens: Int = 1800,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val apiKey = NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(profile.apiKey)
            if (apiKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("API key is missing for ${profile.label}."))
            }
            NetworkSecurityValidator.validatePublicHttpsUrl(profile.effectiveBaseUrl).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            NetworkSecurityValidator.validateModelIdentifier(profile.effectiveModel).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            val mergedSystem = listOf(systemPrompt.trim(), profile.systemPersona.trim())
                .filter { it.isNotBlank() }
                .joinToString("\n")

            val raw = when (profile.typeEnum) {
                AiProviderType.GEMINI_API -> callGeminiRest(profile, apiKey, mergedSystem, userPrompt, expectJson, maxTokens)
                AiProviderType.ANTHROPIC -> callAnthropic(profile, apiKey, mergedSystem, userPrompt, maxTokens)
                AiProviderType.OPENAI,
                AiProviderType.GROQ,
                AiProviderType.OPENROUTER,
                AiProviderType.DEEPSEEK,
                AiProviderType.CUSTOM_OPENAI -> callOpenAiCompatible(profile, apiKey, mergedSystem, userPrompt, expectJson, maxTokens)
            }
            val cleaned = if (expectJson) stripCodeFences(raw) else raw.trim()
            if (cleaned.isBlank()) {
                Result.failure(IllegalStateException("${profile.label} returned an empty response."))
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

    private fun callGeminiRest(
        profile: AiProviderProfile,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
        maxTokens: Int,
    ): String {
        val base = profile.effectiveBaseUrl.trimEnd('/')
        val model = NetworkSecurityValidator.validateModelIdentifier(profile.effectiveModel).getOrThrow()
        val url = "$base/models/$model:generateContent"

        val bodyJson = JSONObject().apply {
            if (systemPrompt.isNotBlank()) {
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
                        .put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("maxOutputTokens", maxTokens)
                    if (expectJson) put("responseMimeType", "application/json")
                }
            )
        }

        val request = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .build()

        client.newCall(request).execute().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gemini API HTTP ${resp.code}: ${extractApiError(rawBody)}")
            }
            val root = JSONObject(rawBody)
            val candidates = root.optJSONArray("candidates") ?: return ""
            val first = candidates.optJSONObject(0) ?: return ""
            val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                sb.append(parts.optJSONObject(i)?.optString("text").orEmpty())
            }
            return sb.toString()
        }
    }

    private fun callAnthropic(
        profile: AiProviderProfile,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
    ): String {
        val url = profile.effectiveBaseUrl.trim()
        val bodyJson = JSONObject().apply {
            put("model", profile.effectiveModel.trim())
            put("max_tokens", maxTokens)
            if (systemPrompt.isNotBlank()) put("system", systemPrompt)
            put(
                "messages",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("content", userPrompt)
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
                throw IllegalStateException("Anthropic HTTP ${resp.code}: ${extractApiError(rawBody)}")
            }
            val root = JSONObject(rawBody)
            val content = root.optJSONArray("content") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until content.length()) {
                val block = content.optJSONObject(i)
                if (block?.optString("type") == "text") {
                    sb.append(block.optString("text"))
                }
            }
            return sb.toString()
        }
    }

    private fun callOpenAiCompatible(
        profile: AiProviderProfile,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean,
        maxTokens: Int,
    ): String {
        val url = profile.effectiveBaseUrl.trim()
        val messages = JSONArray().apply {
            if (systemPrompt.isNotBlank()) {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
            }
            put(JSONObject().put("role", "user").put("content", userPrompt))
        }
        val bodyJson = JSONObject().apply {
            put("model", profile.effectiveModel.trim())
            put("messages", messages)
            put("max_tokens", maxTokens)
            if (expectJson && profile.typeEnum != AiProviderType.CUSTOM_OPENAI) {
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

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("${profile.typeEnum.label} HTTP ${resp.code}: ${extractApiError(rawBody)}")
            }
            val root = JSONObject(rawBody)
            val choices = root.optJSONArray("choices") ?: return ""
            val first = choices.optJSONObject(0) ?: return ""
            return first.optJSONObject("message")?.optString("content").orEmpty()
        }
    }

    private fun extractApiError(rawBody: String): String {
        val raw = try {
            val obj = JSONObject(rawBody)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: rawBody.take(160)
        } catch (_: Exception) {
            rawBody.take(160)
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

    private companion object {
        const val TAG = "MultiAiClient"
    }
}
