package com.example.engine

import android.util.Log
import com.example.data.ApifyAccount
import com.example.security.NetworkSecurityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class McpToolInfo(
    val name: String,
    val description: String,
    val inputSchemaJson: String = "{}",
)

data class McpServerConnection(
    val endpointUrl: String,
    val sessionId: String?,
    val tools: List<McpToolInfo>,
    val accountLabel: String,
)

data class McpToolCallResult(
    val toolName: String,
    val outputText: String,
    val rawJson: String,
    val isError: Boolean,
    val accountLabel: String,
    val updatedSessionId: String? = null,
)

/**
 * Streamable HTTP Model Context Protocol (MCP) JSON-RPC 2.0 client for Apify (`https://mcp.apify.com`).
 * Supports `initialize`, `notifications/initialized`, `tools/list`, and `tools/call`,
 * parses both `application/json` and `text/event-stream` SSE responses, validates endpoints via
 * NetworkSecurityValidator, and automatically fails over across active Apify accounts.
 */
class ApifyMcpClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val rpcCounter = AtomicInteger(1)

    suspend fun connectAndListTools(
        accounts: List<ApifyAccount>,
        rawEndpointUrl: String = DEFAULT_MCP_ENDPOINT,
        toolsFilter: String = "",
        onAccountOutOfCredits: suspend (String) -> Unit,
        onActiveAccountSwitched: suspend (String) -> Unit,
    ): Result<McpServerConnection> = withContext(Dispatchers.IO) {
        val resolvedUrl = normalizeAndValidateEndpoint(
            rawEndpoint = rawEndpointUrl,
            toolsFilter = toolsFilter,
            resolveDns = true,
        ).getOrElse { return@withContext Result.failure(it) }

        val orderedAccounts = orderAccounts(accounts)
        if (orderedAccounts.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Add at least one active Apify API token in Connections & Settings to use Apify MCP.")
            )
        }

        var lastError: String = "Could not connect to Apify MCP server."
        for ((idx, account) in orderedAccounts.withIndex()) {
            val token = ApifyNormalizer.cleanToken(account.token)
            if (token.isBlank()) continue

            val label = account.label.ifBlank { "Apify #${idx + 1}" }
            when (val initOutcome = performInitialize(resolvedUrl, token)) {
                is RpcOutcome.Success -> {
                    val sessionId = initOutcome.sessionId
                    if (!sessionId.isNullOrBlank()) {
                        sendInitializedNotification(resolvedUrl, token, sessionId)
                    }
                    when (val listOutcome = performToolsList(resolvedUrl, token, sessionId)) {
                        is RpcOutcome.Success -> {
                            val tools = parseToolsList(listOutcome.json)
                            if (idx > 0) onActiveAccountSwitched(account.id)
                            return@withContext Result.success(
                                McpServerConnection(
                                    endpointUrl = resolvedUrl,
                                    sessionId = listOutcome.sessionId ?: sessionId,
                                    tools = tools,
                                    accountLabel = label,
                                )
                            )
                        }
                        is RpcOutcome.HttpFailure -> {
                            lastError = listOutcome.message
                            if (listOutcome.isQuota) {
                                onAccountOutOfCredits(account.id)
                                continue
                            }
                            if (listOutcome.isAuth) continue
                            return@withContext Result.failure(Exception(NetworkSecurityValidator.redactSecrets(lastError)))
                        }
                    }
                }
                is RpcOutcome.HttpFailure -> {
                    lastError = initOutcome.message
                    if (initOutcome.isQuota) {
                        onAccountOutOfCredits(account.id)
                        continue
                    }
                    if (initOutcome.isAuth) continue
                    return@withContext Result.failure(Exception(NetworkSecurityValidator.redactSecrets(lastError)))
                }
            }
        }
        Result.failure(Exception(NetworkSecurityValidator.redactSecrets(lastError)))
    }

    suspend fun callTool(
        accounts: List<ApifyAccount>,
        rawEndpointUrl: String = DEFAULT_MCP_ENDPOINT,
        toolsFilter: String = "",
        sessionId: String? = null,
        toolName: String,
        arguments: JSONObject,
        onAccountOutOfCredits: suspend (String) -> Unit,
        onActiveAccountSwitched: suspend (String) -> Unit,
    ): Result<McpToolCallResult> = withContext(Dispatchers.IO) {
        val cleanTool = toolName.trim()
        if (cleanTool.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Select an MCP tool to run."))
        }
        val resolvedUrl = normalizeAndValidateEndpoint(
            rawEndpoint = rawEndpointUrl,
            toolsFilter = toolsFilter,
            resolveDns = true,
        ).getOrElse { return@withContext Result.failure(it) }

        val orderedAccounts = orderAccounts(accounts)
        if (orderedAccounts.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Add at least one active Apify API token in Connections & Settings first.")
            )
        }

        var lastError = "Apify MCP tool call failed."
        for ((idx, account) in orderedAccounts.withIndex()) {
            val token = ApifyNormalizer.cleanToken(account.token)
            if (token.isBlank()) continue
            val label = account.label.ifBlank { "Apify #${idx + 1}" }

            var activeSession = sessionId
            if (activeSession.isNullOrBlank()) {
                when (val init = performInitialize(resolvedUrl, token)) {
                    is RpcOutcome.Success -> {
                        activeSession = init.sessionId
                        if (!activeSession.isNullOrBlank()) {
                            sendInitializedNotification(resolvedUrl, token, activeSession)
                        }
                    }
                    is RpcOutcome.HttpFailure -> {
                        lastError = init.message
                        if (init.isQuota) {
                            onAccountOutOfCredits(account.id)
                            continue
                        }
                        if (init.isAuth) continue
                        return@withContext Result.failure(Exception(NetworkSecurityValidator.redactSecrets(lastError)))
                    }
                }
            }

            var callOutcome = performToolCall(resolvedUrl, token, activeSession, cleanTool, arguments)
            // If cached MCP session expired (HTTP 404/400 mentioning session), re-initialize once
            if (callOutcome is RpcOutcome.HttpFailure && callOutcome.isSessionExpired) {
                val reinit = performInitialize(resolvedUrl, token)
                if (reinit is RpcOutcome.Success) {
                    activeSession = reinit.sessionId
                    if (!activeSession.isNullOrBlank()) {
                        sendInitializedNotification(resolvedUrl, token, activeSession)
                    }
                    callOutcome = performToolCall(resolvedUrl, token, activeSession, cleanTool, arguments)
                }
            }

            when (callOutcome) {
                is RpcOutcome.Success -> {
                    if (idx > 0) onActiveAccountSwitched(account.id)
                    val parsed = parseToolCallResult(
                        toolName = cleanTool,
                        rpcJson = callOutcome.json,
                        accountLabel = label,
                        updatedSessionId = callOutcome.sessionId ?: activeSession,
                    )
                    return@withContext Result.success(parsed)
                }
                is RpcOutcome.HttpFailure -> {
                    lastError = callOutcome.message
                    if (callOutcome.isQuota) {
                        onAccountOutOfCredits(account.id)
                        continue
                    }
                    if (callOutcome.isAuth) continue
                    return@withContext Result.failure(Exception(NetworkSecurityValidator.redactSecrets(lastError)))
                }
            }
        }
        Result.failure(Exception(NetworkSecurityValidator.redactSecrets(lastError)))
    }

    fun normalizeAndValidateEndpoint(
        rawEndpoint: String,
        toolsFilter: String,
        resolveDns: Boolean = false,
    ): Result<String> {
        val base = rawEndpoint.trim().ifBlank { DEFAULT_MCP_ENDPOINT }
        val cleanTools = toolsFilter.trim()
        val withTools = if (cleanTools.isNotBlank() && !base.contains("tools=", ignoreCase = true)) {
            val encoded = URLEncoder.encode(cleanTools, "UTF-8").replace("%2C", ",")
            val sep = if ('?' in base) '&' else '?'
            "$base${sep}tools=$encoded"
        } else {
            base
        }
        return NetworkSecurityValidator.validatePublicHttpsUrl(withTools, resolveDns = resolveDns)
            .map { it.toString() }
    }

    fun parseToolsList(rpcJson: JSONObject): List<McpToolInfo> {
        val resultObj = rpcJson.optJSONObject("result") ?: return emptyList()
        val toolsArray = resultObj.optJSONArray("tools") ?: return emptyList()
        val tools = mutableListOf<McpToolInfo>()
        for (i in 0 until toolsArray.length()) {
            val item = toolsArray.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()
            if (name.isBlank()) continue
            val desc = item.optString("description").trim()
            val schema = item.optJSONObject("inputSchema")?.toString(2) ?: "{}"
            tools += McpToolInfo(
                name = name,
                description = desc,
                inputSchemaJson = schema,
            )
        }
        return tools
    }

    fun parseToolCallResult(
        toolName: String,
        rpcJson: JSONObject,
        accountLabel: String,
        updatedSessionId: String? = null,
    ): McpToolCallResult {
        val errorObj = rpcJson.optJSONObject("error")
        if (errorObj != null) {
            val msg = errorObj.optString("message").ifBlank { "MCP JSON-RPC error (${errorObj.optInt("code")})" }
            return McpToolCallResult(
                toolName = toolName,
                outputText = NetworkSecurityValidator.redactSecrets(msg),
                rawJson = rpcJson.toString(2),
                isError = true,
                accountLabel = accountLabel,
                updatedSessionId = updatedSessionId,
            )
        }

        val resultObj = rpcJson.optJSONObject("result") ?: rpcJson
        val isToolErr = resultObj.optBoolean("isError", false)
        val contentArr = resultObj.optJSONArray("content")
        val textParts = mutableListOf<String>()

        if (contentArr != null) {
            for (i in 0 until contentArr.length()) {
                val block = contentArr.optJSONObject(i) ?: continue
                val type = block.optString("type").lowercase()
                when (type) {
                    "text" -> {
                        val txt = block.optString("text").trim()
                        if (txt.isNotBlank()) textParts += formatPossibleJson(txt)
                    }
                    "resource" -> {
                        val res = block.optJSONObject("resource")
                        val txt = res?.optString("text")?.trim().orEmpty()
                        val uri = res?.optString("uri")?.trim().orEmpty()
                        if (txt.isNotBlank()) textParts += formatPossibleJson(txt)
                        else if (uri.isNotBlank()) textParts += "Resource: $uri"
                    }
                    else -> {
                        val txt = block.optString("text").trim()
                        if (txt.isNotBlank()) textParts += txt else textParts += block.toString(2)
                    }
                }
            }
        }

        val structured = resultObj.opt("structuredContent")
        if (structured != null && structured != JSONObject.NULL && textParts.isEmpty()) {
            textParts += when (structured) {
                is JSONObject -> structured.toString(2)
                is JSONArray -> structured.toString(2)
                else -> structured.toString()
            }
        }

        val combined = textParts.joinToString("\n\n").ifBlank { resultObj.toString(2) }
        return McpToolCallResult(
            toolName = toolName,
            outputText = NetworkSecurityValidator.redactSecrets(combined),
            rawJson = NetworkSecurityValidator.redactSecrets(resultObj.toString(2)),
            isError = isToolErr,
            accountLabel = accountLabel,
            updatedSessionId = updatedSessionId,
        )
    }

    /**
     * Parses either direct `application/json` or `text/event-stream` (`data: {...}`) MCP payloads.
     */
    fun extractJsonRpcPayload(rawBody: String, expectedId: Int? = null): JSONObject? {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return null

        if (trimmed.startsWith("{")) {
            return runCatching { JSONObject(trimmed) }.getOrNull()
        }

        // SSE stream parsing: accumulate multi-line `data:` blocks separated by blank lines
        val candidates = mutableListOf<JSONObject>()
        val dataBuffer = StringBuilder()

        fun flushBuffer() {
            val payload = dataBuffer.toString().trim()
            dataBuffer.setLength(0)
            if (payload.startsWith("{")) {
                runCatching { JSONObject(payload) }.getOrNull()?.let { candidates += it }
            }
        }

        trimmed.lineSequence().forEach { line ->
            val cleanLine = line.trimEnd('\r')
            when {
                cleanLine.isBlank() -> flushBuffer()
                cleanLine.startsWith("data:") -> {
                    val chunk = cleanLine.removePrefix("data:").trimStart()
                    if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                    dataBuffer.append(chunk)
                }
            }
        }
        flushBuffer()

        if (candidates.isEmpty()) return null
        if (expectedId != null) {
            candidates.lastOrNull { it.optInt("id", -1) == expectedId }?.let { return it }
        }
        return candidates.lastOrNull { it.has("result") || it.has("error") } ?: candidates.last()
    }

    private fun performInitialize(url: String, token: String): RpcOutcome {
        val id = rpcCounter.getAndIncrement()
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", "initialize")
            put("params", JSONObject().apply {
                put("protocolVersion", MCP_PROTOCOL_VERSION)
                put("capabilities", JSONObject())
                put("clientInfo", JSONObject().apply {
                    put("name", "RelayDesk")
                    put("version", "1.0.0")
                })
            })
        }
        return executeJsonRpc(url, token, sessionId = null, payload = payload, expectedId = id)
    }

    private fun sendInitializedNotification(url: String, token: String, sessionId: String) {
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("method", "notifications/initialized")
        }
        try {
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json, text/event-stream")
                .header("Mcp-Session-Id", sessionId)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { /* 202 Accepted or 204 expected */ }
        } catch (e: Exception) {
            Log.d(TAG, "notifications/initialized ignored: ${e.message}")
        }
    }

    private fun performToolsList(url: String, token: String, sessionId: String?): RpcOutcome {
        val id = rpcCounter.getAndIncrement()
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", "tools/list")
            put("params", JSONObject())
        }
        return executeJsonRpc(url, token, sessionId = sessionId, payload = payload, expectedId = id)
    }

    private fun performToolCall(
        url: String,
        token: String,
        sessionId: String?,
        toolName: String,
        arguments: JSONObject,
    ): RpcOutcome {
        val id = rpcCounter.getAndIncrement()
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", "tools/call")
            put("params", JSONObject().apply {
                put("name", toolName)
                put("arguments", arguments)
            })
        }
        return executeJsonRpc(url, token, sessionId = sessionId, payload = payload, expectedId = id)
    }

    private fun executeJsonRpc(
        url: String,
        token: String,
        sessionId: String?,
        payload: JSONObject,
        expectedId: Int,
    ): RpcOutcome {
        return try {
            val builder = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json, text/event-stream")
                .header("MCP-Protocol-Version", MCP_PROTOCOL_VERSION)
                .post(payload.toString().toRequestBody(jsonMedia))

            if (!sessionId.isNullOrBlank()) {
                builder.header("Mcp-Session-Id", sessionId)
            }

            client.newCall(builder.build()).execute().use { resp ->
                val respSession = resp.header("Mcp-Session-Id")?.trim()?.takeIf { it.isNotBlank() }
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val lower = body.lowercase()
                    val quota = isQuotaError(resp.code, lower)
                    val auth = resp.code == 401 || (resp.code == 403 && !quota)
                    val sessionExpired = (resp.code == 404 || resp.code == 400) &&
                        !sessionId.isNullOrBlank() &&
                        ("session" in lower || resp.code == 404)
                    return RpcOutcome.HttpFailure(
                        message = friendlyHttpError(resp.code, body),
                        isQuota = quota,
                        isAuth = auth,
                        isSessionExpired = sessionExpired,
                    )
                }
                val parsed = extractJsonRpcPayload(body, expectedId = expectedId)
                    ?: return RpcOutcome.HttpFailure(
                        message = "Apify MCP returned an unrecognized response format.",
                        isQuota = false,
                        isAuth = false,
                        isSessionExpired = false,
                    )
                val rpcErr = parsed.optJSONObject("error")
                if (rpcErr != null) {
                    val errMsg = rpcErr.optString("message").ifBlank { "MCP error (${rpcErr.optInt("code")})" }
                    val lowerErr = errMsg.lowercase()
                    val isQuota = isQuotaError(402, lowerErr)
                    val isAuth = "unauthorized" in lowerErr || "invalid token" in lowerErr
                    if (isQuota || isAuth) {
                        return RpcOutcome.HttpFailure(errMsg, isQuota = isQuota, isAuth = isAuth, isSessionExpired = false)
                    }
                }
                RpcOutcome.Success(parsed, respSession ?: sessionId)
            }
        } catch (_: SocketTimeoutException) {
            RpcOutcome.HttpFailure("Apify MCP timed out. Long Actor runs may take a moment—please retry.", false, false, false)
        } catch (_: UnknownHostException) {
            RpcOutcome.HttpFailure("Cannot reach Apify MCP host. Check internet connection.", false, false, false)
        } catch (e: Exception) {
            Log.e(TAG, "MCP RPC failed", e)
            RpcOutcome.HttpFailure(
                NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "Apify MCP request failed."),
                false,
                false,
                false,
            )
        }
    }

    private fun orderAccounts(accounts: List<ApifyAccount>): List<ApifyAccount> =
        accounts.filter { it.token.isNotBlank() && !it.outOfCredits }
            .sortedByDescending { it.active }

    private fun isQuotaError(code: Int, lowerBody: String): Boolean {
        if (code == 402 || code == 429) return true
        val cues = listOf("usage limit", "monthly usage", "exceeded", "insufficient", "quota", "payment required", "out of credits")
        return cues.any { it in lowerBody }
    }

    private fun friendlyHttpError(code: Int, body: String): String {
        val parsedMsg = extractJsonRpcPayload(body)?.optJSONObject("error")?.optString("message").orEmpty()
        return when {
            code == 401 -> "Apify MCP rejected your token (HTTP 401). Check your Apify API token."
            code == 402 -> "Apify account is out of credits (HTTP 402)."
            code == 403 -> "Apify MCP access denied (HTTP 403)."
            code == 404 -> "Apify MCP endpoint or session not found (HTTP 404)."
            code == 429 -> "Apify MCP rate/quota limit reached (HTTP 429)."
            parsedMsg.isNotBlank() -> parsedMsg.take(180)
            else -> "Apify MCP error (HTTP $code)"
        }
    }

    private fun formatPossibleJson(text: String): String {
        val trimmed = text.trim()
        return when {
            trimmed.startsWith("{") -> runCatching { JSONObject(trimmed).toString(2) }.getOrDefault(text)
            trimmed.startsWith("[") -> runCatching { JSONArray(trimmed).toString(2) }.getOrDefault(text)
            else -> text
        }
    }

    /**
     * Extracts JSON objects (from arrays, wrapped fields like `items`/`results`/`posts`, or single objects)
     * out of an MCP response so scraped results can be imported into Leads.
     */
    fun extractStructuredItems(rawText: String): List<JSONObject> {
        val cleaned = rawText.trim()
        if (cleaned.isBlank()) return emptyList()

        val candidates = mutableListOf<String>()
        candidates += cleaned
        // Extract fenced ```json ... ``` blocks if present
        Regex("""```(?:json)?\s*([\s\S]*?)```""", RegexOption.IGNORE_CASE)
            .findAll(cleaned)
            .forEach { m -> candidates += m.groupValues[1].trim() }

        for (candidate in candidates) {
            val trimmed = candidate.trim()
            if (trimmed.startsWith("[")) {
                val arr = runCatching { JSONArray(trimmed) }.getOrNull()
                if (arr != null) {
                    val out = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
                    if (out.isNotEmpty()) return out
                }
            }
            if (trimmed.startsWith("{")) {
                val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: continue
                for (key in listOf("items", "results", "data", "posts", "jobs", "leads", "actors")) {
                    val nestedArr = obj.optJSONArray(key)
                    if (nestedArr != null) {
                        val out = (0 until nestedArr.length()).mapNotNull { nestedArr.optJSONObject(it) }
                        if (out.isNotEmpty()) return out
                    }
                }
                if (obj.has("title") || obj.has("jobTitle") || obj.has("companyName") ||
                    obj.has("post_url") || obj.has("content") || obj.has("text") || obj.has("url")
                ) {
                    return listOf(obj)
                }
            }
        }
        return emptyList()
    }

    private sealed interface RpcOutcome {
        data class Success(val json: JSONObject, val sessionId: String?) : RpcOutcome
        data class HttpFailure(
            val message: String,
            val isQuota: Boolean,
            val isAuth: Boolean,
            val isSessionExpired: Boolean,
        ) : RpcOutcome
    }

    companion object {
        private const val TAG = "ApifyMcpClient"
        const val DEFAULT_MCP_ENDPOINT = "https://mcp.apify.com"
        const val MCP_PROTOCOL_VERSION = "2025-03-26"
    }
}
