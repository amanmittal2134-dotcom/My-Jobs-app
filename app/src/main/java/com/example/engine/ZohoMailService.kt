package com.example.engine

import android.util.Base64
import android.util.Log
import com.example.data.JobLead
import com.example.data.LeadStatus
import com.example.data.MailMessage
import com.example.data.RecruiterReplyPreview
import com.example.data.ZohoAuthMode
import com.example.data.ZohoCredentials
import com.example.data.ZohoRegion
import com.example.security.NetworkSecurityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class ParsedZohoCallback(
    val code: String = "",
    val detectedRegion: ZohoRegion? = null,
    val callbackRedirectUri: String? = null,
    val oauthError: String = "",
    val oauthErrorDescription: String = "",
)

data class ZohoTokenExchangeResult(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val accountId: String,
    val accountEmail: String,
    val resolvedRegion: ZohoRegion,
    val resolvedRedirectUri: String,
)

data class ReplySyncMatch(
    val leadId: String,
    val newStatus: LeadStatus,
    val reason: String,
)

/**
 * Supports Zoho Mail Server-Based OAuth2 (all 7 regions) AND standard SSL SMTP/IMAP fallback.
 * Parses every response safely and returns clear human-readable errors.
 */
class ZohoMailService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun buildOAuthAuthorizeUrl(
        region: ZohoRegion,
        clientId: String,
        redirectUri: String = DEFAULT_SERVER_REDIRECT_URI,
    ): String {
        val scopes = URLEncoder.encode(OAUTH_SCOPES, "UTF-8")
        val effectiveRedirect = cleanCredential(redirectUri).ifBlank { DEFAULT_SERVER_REDIRECT_URI }
        val redirect = URLEncoder.encode(effectiveRedirect, "UTF-8")
        val cleanClientId = URLEncoder.encode(cleanCredential(clientId), "UTF-8")
        return "${region.accountsBaseUrl}/oauth/v2/auth?scope=$scopes&client_id=$cleanClientId&response_type=code&access_type=offline&prompt=consent&redirect_uri=$redirect"
    }

    suspend fun exchangeAuthorizationCode(
        region: ZohoRegion,
        clientId: String,
        clientSecret: String,
        redirectUri: String,
        rawCodeOrCallbackUrl: String,
    ): Result<ZohoTokenExchangeResult> = withContext(Dispatchers.IO) {
        val cleanClientId = cleanCredential(clientId)
        val cleanClientSecret = cleanCredential(clientSecret)
        val cleanRedirect = cleanCredential(redirectUri)
        if (cleanClientId.isBlank() || cleanClientSecret.isBlank()) {
            return@withContext Result.failure(
                Exception("Enter both your Zoho Client ID and Client Secret before exchanging the code.")
            )
        }

        val parsed = parseOAuthCallbackInput(rawCodeOrCallbackUrl)
        if (parsed.oauthError.isNotBlank()) {
            return@withContext Result.failure(
                Exception(
                    friendlyZohoError(
                        code = 400,
                        errorKey = parsed.oauthError,
                        detail = parsed.oauthErrorDescription,
                        redirectUri = parsed.callbackRedirectUri ?: cleanRedirect,
                        fallback = "Zoho authorization returned an error.",
                    )
                )
            )
        }
        if (parsed.code.isBlank()) {
            return@withContext Result.failure(
                Exception("No Zoho grant code found. Paste the full redirected URL or the 1000.xxxx code.")
            )
        }

        val effectiveRegion = parsed.detectedRegion ?: region
        val effectiveRedirect = parsed.callbackRedirectUri ?: cleanRedirect

        try {
            val formBuilder = FormBody.Builder()
                .add("code", parsed.code)
                .add("grant_type", "authorization_code")
                .add("client_id", cleanClientId)
                .add("client_secret", cleanClientSecret)
            if (effectiveRedirect.isNotBlank()) {
                formBuilder.add("redirect_uri", effectiveRedirect)
            }

            val req = Request.Builder()
                .url("${effectiveRegion.accountsBaseUrl}/oauth/v2/token")
                .post(formBuilder.build())
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = safeJson(body)
                val errKey = extractZohoErrorKey(json)
                val errDetail = extractZohoErrorDetail(json)
                if (!resp.isSuccessful || json == null || errKey.isNotBlank()) {
                    return@withContext Result.failure(
                        Exception(
                            friendlyZohoError(
                                code = resp.code,
                                errorKey = errKey,
                                detail = errDetail,
                                redirectUri = effectiveRedirect,
                                fallback = "Zoho OAuth code exchange failed on .${effectiveRegion.code}.",
                            )
                        )
                    )
                }
                val accessToken = json.optString("access_token").trim()
                val refreshToken = json.optString("refresh_token").trim()
                val expiresIn = json.optLong("expires_in", 3600L).coerceAtLeast(300L)
                if (accessToken.isBlank()) {
                    return@withContext Result.failure(
                        Exception("Zoho did not return an access token. Verify Client ID, Client Secret, Data Center (.${effectiveRegion.code}), and Redirect URI ($effectiveRedirect).")
                    )
                }

                val accountInfo = fetchZohoAccountInfo(effectiveRegion, accessToken).getOrElse { accErr ->
                    return@withContext Result.failure(accErr)
                }
                Result.success(
                    ZohoTokenExchangeResult(
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        expiresAtMs = System.currentTimeMillis() + (expiresIn - 120) * 1000L,
                        accountId = accountInfo.first,
                        accountEmail = accountInfo.second,
                        resolvedRegion = effectiveRegion,
                        resolvedRedirectUri = effectiveRedirect,
                    )
                )
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(Exception("Zoho OAuth request timed out. Please retry."))
        } catch (e: UnknownHostException) {
            Result.failure(Exception("Cannot reach ${effectiveRegion.accountsBaseUrl}. Check internet access."))
        } catch (e: Exception) {
            Log.e(TAG, "exchangeAuthorizationCode failed", e)
            Result.failure(Exception("Zoho OAuth exchange failed: ${e.localizedMessage ?: "unexpected error"}"))
        }
    }

    suspend fun ensureFreshCredentials(
        creds: ZohoCredentials,
        onCredentialsUpdated: suspend (ZohoCredentials) -> Unit,
    ): Result<ZohoCredentials> = withContext(Dispatchers.IO) {
        if (creds.authModeEnum == ZohoAuthMode.SMTP_IMAP) {
            return@withContext if (creds.accountEmail.isNotBlank() && creds.appPassword.isNotBlank()) {
                Result.success(creds)
            } else {
                Result.failure(Exception("Enter your Zoho email and App Password in Settings."))
            }
        }

        if (creds.accessToken.isNotBlank() && System.currentTimeMillis() < creds.tokenExpiresAtEpochMs && creds.zohoAccountId.isNotBlank()) {
            return@withContext Result.success(creds)
        }

        if (creds.refreshToken.isBlank()) {
            return@withContext if (creds.accessToken.isNotBlank() && creds.zohoAccountId.isNotBlank()) {
                Result.success(creds)
            } else {
                Result.failure(Exception("Zoho Mail OAuth is not connected yet. Connect in Settings."))
            }
        }

        val cleanClientId = cleanCredential(creds.clientId)
        val cleanClientSecret = cleanCredential(creds.clientSecret)
        if (cleanClientId.isBlank() || cleanClientSecret.isBlank()) {
            return@withContext Result.failure(
                Exception("Zoho Client ID or Client Secret is missing. Re-save your OAuth keys in Settings.")
            )
        }

        try {
            val region = creds.regionEnum
            val form = FormBody.Builder()
                .add("refresh_token", cleanCredential(creds.refreshToken))
                .add("grant_type", "refresh_token")
                .add("client_id", cleanClientId)
                .add("client_secret", cleanClientSecret)
                .build()
            val req = Request.Builder()
                .url("${region.accountsBaseUrl}/oauth/v2/token")
                .post(form)
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = safeJson(body)
                val errKey = extractZohoErrorKey(json)
                val errDetail = extractZohoErrorDetail(json)
                if (!resp.isSuccessful || json == null || errKey.isNotBlank()) {
                    return@withContext Result.failure(
                        Exception(
                            friendlyZohoError(
                                code = resp.code,
                                errorKey = errKey,
                                detail = errDetail,
                                redirectUri = creds.redirectUri,
                                fallback = "Zoho session expired. Reconnect Zoho OAuth in Settings.",
                            )
                        )
                    )
                }
                val newAccess = json.optString("access_token").trim()
                if (newAccess.isBlank()) {
                    return@withContext Result.failure(
                        Exception("Zoho refresh returned an empty access token. Reconnect Zoho OAuth in Settings.")
                    )
                }
                val expiresIn = json.optLong("expires_in", 3600L).coerceAtLeast(300L)
                var accountId = creds.zohoAccountId
                var accountEmail = creds.accountEmail
                if (accountId.isBlank() || accountEmail.isBlank()) {
                    fetchZohoAccountInfo(region, newAccess).onSuccess { info ->
                        if (accountId.isBlank()) accountId = info.first
                        if (info.second.isNotBlank()) accountEmail = info.second
                    }
                }
                if (accountId.isBlank()) {
                    return@withContext Result.failure(
                        Exception("Zoho token refreshed, but mailbox account ID could not be loaded. Check Zoho Mail region (.${region.code}) and scopes.")
                    )
                }
                val updated = creds.copy(
                    accessToken = newAccess,
                    tokenExpiresAtEpochMs = System.currentTimeMillis() + (expiresIn - 120) * 1000L,
                    zohoAccountId = accountId,
                    accountEmail = accountEmail,
                    connected = true,
                )
                onCredentialsUpdated(updated)
                Result.success(updated)
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(Exception("Zoho token refresh timed out. Please retry."))
        } catch (e: Exception) {
            Result.failure(Exception("Could not refresh Zoho token: ${e.localizedMessage ?: "check your connection"}"))
        }
    }

    suspend fun fetchMessages(
        creds: ZohoCredentials,
        sentFolder: Boolean,
        onCredentialsUpdated: suspend (ZohoCredentials) -> Unit,
    ): Result<List<MailMessage>> = withContext(Dispatchers.IO) {
        val fresh = ensureFreshCredentials(creds, onCredentialsUpdated).getOrElse {
            return@withContext Result.failure(it)
        }
        if (fresh.authModeEnum == ZohoAuthMode.SMTP_IMAP) {
            return@withContext fetchMessagesViaImap(fresh, sentFolder)
        }

        try {
            val region = fresh.regionEnum
            val folderResult = resolveZohoFolderId(region, fresh.accessToken, fresh.zohoAccountId, sentFolder)
            val folderId = folderResult.getOrElse { folderErr ->
                if (sentFolder) {
                    return@withContext Result.failure(folderErr)
                }
                Log.w(TAG, "Folder lookup skipped for Inbox, querying default messages/view: ${folderErr.message}")
                ""
            }
            val url = buildString {
                append("${region.mailApiBaseUrl}/accounts/${fresh.zohoAccountId}/messages/view?limit=50&start=1&status=all&includeto=true&sortBy=date&sortorder=false")
                if (folderId.isNotBlank()) append("&folderId=$folderId")
            }
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Zoho-oauthtoken ${fresh.accessToken}")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val json = safeJson(body)
                val statusErr = extractZohoStatusError(json)
                if (!resp.isSuccessful || json == null || statusErr != null) {
                    return@withContext Result.failure(
                        Exception(
                            friendlyZohoError(
                                code = statusErr?.first ?: resp.code,
                                errorKey = extractZohoErrorKey(json),
                                detail = statusErr?.second?.ifBlank { extractZohoErrorDetail(json) } ?: extractZohoErrorDetail(json),
                                redirectUri = fresh.redirectUri,
                                fallback = if (sentFolder) "Failed to load Zoho Sent messages." else "Failed to load Zoho Inbox messages.",
                            )
                        )
                    )
                }
                val dataArr = json.optJSONArray("data")
                if (dataArr == null) {
                    val dataObj = json.optJSONObject("data")
                    val errCode = dataObj?.safeOptString("errorCode").orEmpty()
                    if (errCode.isNotBlank()) {
                        return@withContext Result.failure(
                            Exception(
                                friendlyZohoError(
                                    code = resp.code,
                                    errorKey = errCode,
                                    detail = dataObj?.safeOptString("moreInfo").orEmpty(),
                                    redirectUri = fresh.redirectUri,
                                    fallback = "Failed to load Zoho messages.",
                                )
                            )
                        )
                    }
                    return@withContext Result.success(emptyList())
                }
                val messages = (0 until dataArr.length()).mapNotNull { idx ->
                    val m = dataArr.optJSONObject(idx) ?: return@mapNotNull null
                    val msgId = m.safeOptString("messageId")
                    if (msgId.isBlank()) return@mapNotNull null
                    val rawFrom = m.safeOptString("fromAddress")
                        .ifBlank { m.safeOptString("sender") }
                    val rawTo = m.safeOptString("toAddress")
                        .ifBlank { m.safeOptString("recipient") }
                    val rawReceived = m.safeOptString("receivedTime").toLongOrNull()
                        ?: m.safeOptString("sentDateInGMT").toLongOrNull()
                        ?: m.optLong("receivedTime", 0L)
                    val rawStatus = m.safeOptString("status")
                    val rawAttach = m.safeOptString("hasAttachment")
                    MailMessage(
                        messageId = msgId,
                        folderId = m.safeOptString("folderId").ifBlank { folderId },
                        folderType = if (sentFolder) "SENT" else "INBOX",
                        fromAddress = EmailContentSanitizer.cleanAddressField(rawFrom),
                        toAddress = EmailContentSanitizer.cleanAddressField(rawTo),
                        ccAddress = EmailContentSanitizer.cleanAddressField(m.safeOptString("ccAddress")),
                        subject = EmailContentSanitizer.decodeHtmlEntities(
                            m.safeOptString("subject")
                        ).trim().ifBlank { "(No Subject)" },
                        snippet = EmailContentSanitizer.cleanHtmlToReadableText(m.safeOptString("summary")),
                        receivedTimeMs = rawReceived,
                        unread = rawStatus == "0" || m.optInt("status", -1) == 0,
                        hasAttachment = rawAttach == "1" || rawAttach.equals("true", ignoreCase = true) || m.optInt("hasAttachment", 0) == 1,
                    )
                }
                Result.success(messages)
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(Exception("Zoho Mail timed out while fetching messages."))
        } catch (e: UnknownHostException) {
            Result.failure(Exception("Cannot reach Zoho Mail servers. Check your internet connection."))
        } catch (e: Exception) {
            Log.e(TAG, "fetchMessages failed", e)
            Result.failure(Exception("Unable to fetch Zoho messages: ${NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "please try again")}"))
        }
    }

    suspend fun fetchMessageBody(
        creds: ZohoCredentials,
        message: MailMessage,
        onCredentialsUpdated: suspend (ZohoCredentials) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (message.bodyText.isNotBlank()) {
            return@withContext Result.success(EmailContentSanitizer.cleanHtmlToReadableText(message.bodyText))
        }
        val fresh = ensureFreshCredentials(creds, onCredentialsUpdated).getOrElse {
            return@withContext Result.failure(it)
        }
        val fallbackSnippet = EmailContentSanitizer.cleanHtmlToReadableText(message.snippet)
        if (fresh.authModeEnum == ZohoAuthMode.SMTP_IMAP) {
            return@withContext Result.success(fallbackSnippet.ifBlank { "Open in Zoho Mail to view full HTML message." })
        }

        try {
            val urls = buildList {
                if (message.folderId.isNotBlank()) {
                    add("${fresh.regionEnum.mailApiBaseUrl}/accounts/${fresh.zohoAccountId}/folders/${message.folderId}/messages/${message.messageId}/content")
                }
                add("${fresh.regionEnum.mailApiBaseUrl}/accounts/${fresh.zohoAccountId}/messages/${message.messageId}/content")
            }
            for (url in urls) {
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Zoho-oauthtoken ${fresh.accessToken}")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val json = safeJson(body)
                    if (resp.isSuccessful && json != null) {
                        val content = json.optJSONObject("data")?.optString("content").orEmpty()
                        val cleaned = EmailContentSanitizer.cleanHtmlToReadableText(content)
                        if (cleaned.isNotBlank()) {
                            return@withContext Result.success(cleaned)
                        }
                    }
                }
            }
            if (fallbackSnippet.isNotBlank()) {
                Result.success(fallbackSnippet)
            } else {
                Result.success("This email uses rich HTML or image-only layout. Open in Zoho Mail for full view.")
            }
        } catch (_: Exception) {
            if (fallbackSnippet.isNotBlank()) {
                Result.success(fallbackSnippet)
            } else {
                Result.failure(Exception("Timed out reading email body. Please retry."))
            }
        }
    }

    suspend fun sendEmail(
        creds: ZohoCredentials,
        toEmail: String,
        subject: String,
        bodyText: String,
        ccEmail: String = "",
        bccEmail: String = "",
        attachmentFileName: String? = null,
        attachmentPdfBytes: ByteArray? = null,
        onCredentialsUpdated: suspend (ZohoCredentials) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (toEmail.isBlank() || '@' !in toEmail) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid recipient email address."))
        }
        val fresh = ensureFreshCredentials(creds, onCredentialsUpdated).getOrElse {
            return@withContext Result.failure(it)
        }
        if (fresh.authModeEnum == ZohoAuthMode.SMTP_IMAP) {
            return@withContext sendEmailViaSmtp(
                creds = fresh,
                toEmail = toEmail,
                ccEmail = ccEmail,
                bccEmail = bccEmail,
                subject = subject,
                bodyText = bodyText,
                attachmentFileName = attachmentFileName,
                attachmentPdfBytes = attachmentPdfBytes,
            )
        }

        try {
            val region = fresh.regionEnum
            var activeCreds = fresh
            if (activeCreds.accountEmail.isBlank()) {
                val info = fetchZohoAccountInfo(region, activeCreds.accessToken).getOrElse {
                    return@withContext Result.failure(
                        Exception("Could not resolve your Zoho sender email address. Tap Test Mail in Settings first.")
                    )
                }
                activeCreds = activeCreds.copy(
                    zohoAccountId = info.first.ifBlank { activeCreds.zohoAccountId },
                    accountEmail = info.second,
                )
                onCredentialsUpdated(activeCreds)
            }
            if (activeCreds.accountEmail.isBlank()) {
                return@withContext Result.failure(
                    Exception("Zoho Mail sender address is empty. Reconnect Zoho Mail in Settings.")
                )
            }

            var attachmentObj: JSONObject? = null
            if (attachmentPdfBytes != null && attachmentPdfBytes.isNotEmpty() && !attachmentFileName.isNullOrBlank()) {
                attachmentObj = uploadZohoAttachment(region, activeCreds.accessToken, activeCreds.zohoAccountId, attachmentFileName, attachmentPdfBytes)
            }

            val payload = JSONObject().apply {
                put("fromAddress", activeCreds.accountEmail)
                put("toAddress", toEmail.trim())
                if (ccEmail.isNotBlank()) put("ccAddress", ccEmail.trim())
                if (bccEmail.isNotBlank()) put("bccAddress", bccEmail.trim())
                put("subject", subject.ifBlank { "Application" })
                put("content", bodyText.replace("\n", "<br/>"))
                put("mailFormat", "html")
                if (attachmentObj != null) {
                    put("attachments", org.json.JSONArray().put(attachmentObj))
                }
            }

            val req = Request.Builder()
                .url("${region.mailApiBaseUrl}/accounts/${activeCreds.zohoAccountId}/messages")
                .header("Authorization", "Zoho-oauthtoken ${activeCreds.accessToken}")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            client.newCall(req).execute().use { resp ->
                val respBody = resp.body?.string().orEmpty()
                val json = safeJson(respBody)
                if (!resp.isSuccessful || json == null) {
                    return@withContext Result.failure(
                        Exception(
                            friendlyZohoError(
                                code = resp.code,
                                errorKey = extractZohoErrorKey(json),
                                detail = extractZohoErrorDetail(json),
                                redirectUri = activeCreds.redirectUri,
                                fallback = "Failed to send email via Zoho Mail.",
                            )
                        )
                    )
                }
                val msgId = json.optJSONObject("data")?.optString("messageId").orEmpty()
                    .ifBlank { "zoho_${System.currentTimeMillis()}" }
                Result.success(msgId)
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(Exception("Sending email timed out. Check your Sent folder before retrying."))
        } catch (e: Exception) {
            Log.e(TAG, "sendEmail failed", e)
            Result.failure(Exception("Could not send email via Zoho Mail. Verify credentials and retry."))
        }
    }

    suspend fun markMessageReadStatus(
        creds: ZohoCredentials,
        message: MailMessage,
        markAsRead: Boolean,
        onCredentialsUpdated: suspend (ZohoCredentials) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val fresh = ensureFreshCredentials(creds, onCredentialsUpdated).getOrElse {
            return@withContext Result.failure(it)
        }
        if (fresh.authModeEnum == ZohoAuthMode.SMTP_IMAP) {
            return@withContext Result.success(Unit)
        }
        try {
            val payload = JSONObject().apply {
                put("mode", if (markAsRead) "markAsRead" else "markAsUnread")
                put("messageId", org.json.JSONArray().put(message.messageId))
            }
            val req = Request.Builder()
                .url("${fresh.regionEnum.mailApiBaseUrl}/accounts/${fresh.zohoAccountId}/updatemessage")
                .header("Authorization", "Zoho-oauthtoken ${fresh.accessToken}")
                .put(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) Result.success(Unit)
                else Result.failure(Exception("Could not update read status (HTTP ${resp.code})."))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Could not update read status."))
        }
    }

    suspend fun deleteMessage(
        creds: ZohoCredentials,
        message: MailMessage,
        onCredentialsUpdated: suspend (ZohoCredentials) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val fresh = ensureFreshCredentials(creds, onCredentialsUpdated).getOrElse {
            return@withContext Result.failure(it)
        }
        if (fresh.authModeEnum == ZohoAuthMode.SMTP_IMAP) {
            return@withContext Result.success(Unit)
        }
        try {
            val req = Request.Builder()
                .url("${fresh.regionEnum.mailApiBaseUrl}/accounts/${fresh.zohoAccountId}/folders/${message.folderId}/messages/${message.messageId}")
                .header("Authorization", "Zoho-oauthtoken ${fresh.accessToken}")
                .delete()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) Result.success(Unit)
                else Result.failure(Exception("Could not delete message (HTTP ${resp.code})."))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Failed to delete message."))
        }
    }

    suspend fun testConnection(
        creds: ZohoCredentials,
        onCredentialsUpdated: suspend (ZohoCredentials) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (creds.authModeEnum == ZohoAuthMode.SMTP_IMAP) {
            return@withContext testImapConnection(creds)
        }
        val fresh = ensureFreshCredentials(creds, onCredentialsUpdated).getOrElse {
            return@withContext Result.failure(it)
        }
        try {
            val (accId, email) = fetchZohoAccountInfo(fresh.regionEnum, fresh.accessToken).getOrElse {
                return@withContext Result.failure(it)
            }
            onCredentialsUpdated(
                fresh.copy(
                    zohoAccountId = accId,
                    accountEmail = email.ifBlank { fresh.accountEmail },
                    connected = true,
                )
            )
            Result.success("Connected to Zoho Mail ($email · .${fresh.regionEnum.code})")
        } catch (e: Exception) {
            Result.failure(Exception("Zoho connection test failed: ${e.localizedMessage ?: "check credentials"}"))
        }
    }

    /**
     * Matches live Inbox messages against Sent leads to detect recruiter replies & bounce notifications.
     */
    fun detectRepliesAndBounces(
        inboxMessages: List<MailMessage>,
        leads: List<JobLead>,
    ): List<ReplySyncMatch> {
        val sentLeads = leads.filter { it.statusEnum == LeadStatus.SENT && it.contactEmail.isNotBlank() }
        if (sentLeads.isEmpty() || inboxMessages.isEmpty()) return emptyList()

        val matches = mutableListOf<ReplySyncMatch>()
        for (lead in sentLeads) {
            val targetEmail = lead.contactEmail.lowercase()
            val targetDomain = targetEmail.substringAfter('@', "")
            val companyLower = lead.companyName.lowercase()

            val bounce = inboxMessages.firstOrNull { msg ->
                val fromLower = msg.fromAddress.lowercase()
                val text = "${msg.subject} ${msg.snippet}".lowercase()
                val isBounceSender = "mailer-daemon" in fromLower || "postmaster" in fromLower ||
                    "delivery status" in text || "undelivered" in text || "address not found" in text
                isBounceSender && (targetEmail in text || (companyLower.length > 3 && companyLower in text))
            }
            if (bounce != null) {
                matches.add(ReplySyncMatch(lead.id, LeadStatus.BOUNCED, "Bounce detected: ${bounce.subject}"))
                continue
            }

            val reply = inboxMessages.firstOrNull { msg ->
                val fromLower = msg.fromAddress.lowercase()
                val isNotBounce = "mailer-daemon" !in fromLower && "postmaster" !in fromLower
                val domainMatches = targetDomain.isNotBlank() &&
                    targetDomain !in setOf("gmail.com", "yahoo.com", "outlook.com") &&
                    targetDomain in fromLower
                isNotBounce && (targetEmail in fromLower || domainMatches)
            }
            if (reply != null) {
                matches.add(ReplySyncMatch(lead.id, LeadStatus.REPLIED, "Reply from ${reply.fromAddress}"))
            }
        }
        return matches
    }

    /**
     * Identifies unread Inbox messages that are replies from recruiters or matched job leads
     * for the real-time dashboard indicator widget.
     */
    fun findUnreadRecruiterReplies(
        inboxMessages: List<MailMessage>,
        leads: List<JobLead>,
    ): List<RecruiterReplyPreview> {
        val unreadInbox = inboxMessages.filter { it.unread }
        if (unreadInbox.isEmpty()) return emptyList()

        val activeLeads = leads.filter { it.statusEnum != LeadStatus.SKIPPED && it.statusEnum != LeadStatus.FILTERED }
        val byEmail = activeLeads
            .filter { it.contactEmail.isNotBlank() }
            .associateBy { it.contactEmail.trim().lowercase() }

        val freeMailDomains = setOf(
            "gmail.com", "yahoo.com", "outlook.com", "hotmail.com",
            "icloud.com", "proton.me", "protonmail.com", "live.com",
        )
        val byDomain = activeLeads
            .filter { '@' in it.contactEmail }
            .mapNotNull { lead ->
                val dom = lead.contactEmail.trim().lowercase().substringAfter('@')
                if (dom.isBlank() || dom in freeMailDomains) null else dom to lead
            }
            .toMap()

        val recruiterKeywords = listOf(
            "interview", "shortlisted", "talent acquisition", "recruiter",
            "hiring team", "hiring manager", "next round", "technical round",
            "hr team", "assessment", "coding challenge", "offer letter",
            "application for", "your application", "resume review",
        )

        return unreadInbox.mapNotNull { msg ->
            val rawEmail = EmailContentSanitizer.extractRawEmail(msg.fromAddress).lowercase()
            val senderName = EmailContentSanitizer.senderDisplayName(msg.fromAddress)
            val fromLower = msg.fromAddress.lowercase()
            val cleanedSnippet = EmailContentSanitizer.cleanHtmlToReadableText(msg.snippet)
            val combinedText = "${msg.subject} $cleanedSnippet $fromLower".lowercase()

            // Exclude automated bounce & delivery failure notices
            val isBounce = "mailer-daemon" in fromLower ||
                "postmaster" in fromLower ||
                "delivery status" in combinedText ||
                "undelivered" in combinedText ||
                "address not found" in combinedText
            if (isBounce) return@mapNotNull null

            val domain = rawEmail.substringAfter('@', "")
            val directLead = byEmail[rawEmail]
                ?: domain.takeIf { it.isNotBlank() && it !in freeMailDomains }?.let { byDomain[it] }
                ?: activeLeads.firstOrNull { lead ->
                    val company = lead.companyName.trim().lowercase()
                    val title = lead.jobTitle.trim().lowercase()
                    val isReplyThread = msg.subject.trim().startsWith("Re:", ignoreCase = true)
                    (company.length >= 4 && company in combinedText) ||
                        (isReplyThread && title.length >= 6 && title in combinedText)
                }

            val keywordMatch = recruiterKeywords.any { it in combinedText } ||
                rawEmail.startsWith("hr@") ||
                rawEmail.startsWith("careers@") ||
                rawEmail.startsWith("talent@") ||
                rawEmail.startsWith("recruiting@") ||
                rawEmail.startsWith("jobs@")

            if (directLead == null && !keywordMatch) return@mapNotNull null

            val inferredCompany = directLead?.companyName?.takeIf { it.isNotBlank() }
                ?: domain.substringBefore('.')
                    .takeIf { domain.isNotBlank() && domain !in freeMailDomains && it.length >= 2 }
                    ?.replaceFirstChar { it.uppercase() }
                ?: senderName

            RecruiterReplyPreview(
                messageId = msg.messageId,
                leadId = directLead?.id.orEmpty(),
                companyName = inferredCompany,
                jobTitle = directLead?.jobTitle.orEmpty(),
                senderName = senderName.ifBlank { rawEmail },
                senderEmail = rawEmail,
                subject = EmailContentSanitizer.cleanHtmlToReadableText(msg.subject).ifBlank { "(No Subject)" },
                snippet = cleanedSnippet,
                receivedTimeMs = msg.receivedTimeMs,
                directLeadMatch = directLead != null,
            )
        }.sortedByDescending { it.receivedTimeMs }
    }

    // --- PRIVATE ZOHO REST HELPERS ---

    private fun fetchZohoAccountInfo(region: ZohoRegion, accessToken: String): Result<Pair<String, String>> {
        val req = Request.Builder()
            .url("${region.mailApiBaseUrl}/accounts")
            .header("Authorization", "Zoho-oauthtoken $accessToken")
            .get()
            .build()
        return client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val json = safeJson(raw)
            val statusErr = extractZohoStatusError(json)
            if (!resp.isSuccessful || json == null || statusErr != null) {
                return@use Result.failure(
                    Exception(
                        friendlyZohoError(
                            code = statusErr?.first ?: resp.code,
                            errorKey = extractZohoErrorKey(json),
                            detail = statusErr?.second?.ifBlank { extractZohoErrorDetail(json) } ?: extractZohoErrorDetail(json),
                            redirectUri = "",
                            fallback = "Zoho OAuth succeeded, but loading Zoho Mail account failed on .${region.code}. Confirm Zoho Mail is active on this region and ZohoMail.accounts.READ scope was approved.",
                        )
                    )
                )
            }
            val dataArr = json.optJSONArray("data")
            if (dataArr == null || dataArr.length() == 0) {
                return@use Result.failure(
                    Exception("No Zoho Mail mailbox found on .${region.code}. Sign in to mail.zoho.${region.code} once to activate your mailbox.")
                )
            }
            var chosen: JSONObject? = null
            for (i in 0 until dataArr.length()) {
                val acc = dataArr.optJSONObject(i) ?: continue
                if (acc.safeOptString("accountId").isNotBlank()) {
                    if (chosen == null || acc.optBoolean("isDefaultAccount", false)) {
                        chosen = acc
                    }
                    if (acc.optBoolean("isDefaultAccount", false)) break
                }
            }
            val first = chosen ?: dataArr.optJSONObject(0)
                ?: return@use Result.failure(
                    Exception("No Zoho Mail mailbox found on .${region.code}.")
                )
            val accountId = first.safeOptString("accountId")
            val email = first.safeOptString("primaryEmailAddress")
                .ifBlank { first.safeOptString("mailboxAddress") }
            if (accountId.isBlank()) {
                Result.failure(Exception("Zoho returned a mailbox without an accountId on .${region.code}."))
            } else {
                Result.success(accountId to email)
            }
        }
    }

    private fun resolveZohoFolderId(
        region: ZohoRegion,
        accessToken: String,
        accountId: String,
        sent: Boolean,
    ): Result<String> {
        return try {
            val req = Request.Builder()
                .url("${region.mailApiBaseUrl}/accounts/$accountId/folders")
                .header("Authorization", "Zoho-oauthtoken $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = safeJson(raw)
                val statusErr = extractZohoStatusError(json)
                if (!resp.isSuccessful || json == null || statusErr != null) {
                    return@use Result.failure(
                        Exception(
                            friendlyZohoError(
                                code = statusErr?.first ?: resp.code,
                                errorKey = extractZohoErrorKey(json),
                                detail = statusErr?.second?.ifBlank { extractZohoErrorDetail(json) } ?: extractZohoErrorDetail(json),
                                redirectUri = "",
                                fallback = "Could not list Zoho Mail folders (check ZohoMail.folders.READ scope).",
                            )
                        )
                    )
                }
                val arr = json.optJSONArray("data")
                    ?: return@use Result.failure(Exception("Zoho returned no mail folders for this account."))
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val name = f.safeOptString("folderName")
                    val type = f.safeOptString("folderType")
                    val path = f.safeOptString("path")
                    if (matchZohoFolder(name, type, path, sent)) {
                        val id = f.safeOptString("folderId")
                        if (id.isNotBlank()) return@use Result.success(id)
                    }
                }
                Result.failure(Exception("Could not find ${if (sent) "Sent" else "Inbox"} folder in Zoho Mail."))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Could not reach Zoho Mail folders: ${NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "network error")}"))
        }
    }

    private fun uploadZohoAttachment(
        region: ZohoRegion,
        accessToken: String,
        accountId: String,
        fileName: String,
        bytes: ByteArray,
    ): JSONObject? {
        return try {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "attach",
                    fileName,
                    bytes.toRequestBody("application/pdf".toMediaType())
                )
                .build()
            val req = Request.Builder()
                .url("${region.mailApiBaseUrl}/accounts/$accountId/messages/attachments?uploadType=multipart")
                .header("Authorization", "Zoho-oauthtoken $accessToken")
                .post(body)
                .build()
            client.newCall(req).execute().use { resp ->
                val json = safeJson(resp.body?.string().orEmpty()) ?: return null
                json.optJSONArray("data")?.optJSONObject(0) ?: json.optJSONObject("data")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Attachment upload skipped: ${e.message}")
            null
        }
    }

    // --- PURE-KOTLIN TLS SMTP / IMAP FALLBACK ---

    private fun createVerifiedTlsSocket(rawHost: String, port: Int, timeoutMs: Int): SSLSocket {
        val safeHost = NetworkSecurityValidator.validatePublicHost(rawHost).getOrThrow()
        val socket = SSLSocketFactory.getDefault().createSocket(safeHost, port) as SSLSocket
        try {
            socket.soTimeout = timeoutMs
            val params = socket.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            socket.sslParameters = params
            socket.startHandshake()
            val verified = HttpsURLConnection.getDefaultHostnameVerifier().verify(safeHost, socket.session)
            if (!verified) {
                throw SSLHandshakeException("TLS certificate hostname mismatch for $safeHost.")
            }
            return socket
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        }
    }

    private fun sendEmailViaSmtp(
        creds: ZohoCredentials,
        toEmail: String,
        ccEmail: String,
        bccEmail: String,
        subject: String,
        bodyText: String,
        attachmentFileName: String?,
        attachmentPdfBytes: ByteArray?,
    ): Result<String> {
        val host = creds.smtpHost.ifBlank { creds.regionEnum.defaultSmtpHost }
        val port = if (creds.smtpPort > 0) creds.smtpPort else 465
        val safeFrom = NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(creds.accountEmail)
        val safeTo = NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(toEmail)
        val safeCc = NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(ccEmail)
        val safeBcc = NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(bccEmail)
        val safeSubject = NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(subject)
        val safeAttachmentName = attachmentFileName?.let {
            NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(it).replace("\"", "_").replace("\\", "_")
        }
        return try {
            val socket = createVerifiedTlsSocket(host, port, 20_000)
            socket.use { s ->
                val reader = BufferedReader(InputStreamReader(s.inputStream))
                val writer = BufferedWriter(OutputStreamWriter(s.outputStream))

                fun readResp(): String {
                    val sb = StringBuilder()
                    while (true) {
                        val line = reader.readLine() ?: break
                        sb.appendLine(line)
                        if (line.length >= 4 && line[3] == ' ') break
                    }
                    return sb.toString()
                }

                fun sendCmd(cmd: String): String {
                    writer.write("$cmd\r\n")
                    writer.flush()
                    return readResp()
                }

                readResp() // 220 banner
                sendCmd("EHLO relaydesk.local")
                sendCmd("AUTH LOGIN")
                sendCmd(Base64.encodeToString(safeFrom.toByteArray(), Base64.NO_WRAP))
                val authResp = sendCmd(Base64.encodeToString(creds.appPassword.toByteArray(), Base64.NO_WRAP))
                if (!authResp.startsWith("235")) {
                    return Result.failure(Exception("Zoho SMTP login failed. Use a Zoho App-Specific Password if 2FA is enabled."))
                }
                sendCmd("MAIL FROM:<$safeFrom>")
                val allRcpts = listOf(safeTo, safeCc, safeBcc)
                    .flatMap { it.split(",", ";") }
                    .map { NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(it) }
                    .filter { '@' in it && ' ' !in it && '<' !in it && '>' !in it }
                if (allRcpts.isEmpty()) {
                    return Result.failure(Exception("Enter at least one valid recipient email."))
                }
                for (rcpt in allRcpts) {
                    val rcptResp = sendCmd("RCPT TO:<$rcpt>")
                    if (!rcptResp.startsWith("250")) {
                        return Result.failure(Exception("Recipient $rcpt rejected by Zoho SMTP."))
                    }
                }
                sendCmd("DATA")

                // Dot-stuff SMTP body lines beginning with '.' per RFC 5321
                val dotStuffedBody = bodyText
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                    .split("\n")
                    .joinToString("\r\n") { line -> if (line.startsWith(".")) ".$line" else line }

                val boundary = "RelayDesk_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val mime = buildString {
                    append("From: <$safeFrom>\r\n")
                    append("To: <$safeTo>\r\n")
                    if (safeCc.isNotBlank()) append("Cc: $safeCc\r\n")
                    append("Subject: $safeSubject\r\n")
                    append("MIME-Version: 1.0\r\n")
                    if (attachmentPdfBytes != null && attachmentPdfBytes.isNotEmpty() && !safeAttachmentName.isNullOrBlank()) {
                        append("Content-Type: multipart/mixed; boundary=\"$boundary\"\r\n\r\n")
                        append("--$boundary\r\n")
                        append("Content-Type: text/plain; charset=\"UTF-8\"\r\n\r\n")
                        append(dotStuffedBody).append("\r\n\r\n")
                        append("--$boundary\r\n")
                        append("Content-Type: application/pdf; name=\"$safeAttachmentName\"\r\n")
                        append("Content-Transfer-Encoding: base64\r\n")
                        append("Content-Disposition: attachment; filename=\"$safeAttachmentName\"\r\n\r\n")
                        val b64 = Base64.encodeToString(attachmentPdfBytes, Base64.CRLF)
                        append(b64).append("\r\n")
                        append("--$boundary--\r\n")
                    } else {
                        append("Content-Type: text/plain; charset=\"UTF-8\"\r\n\r\n")
                        append(dotStuffedBody).append("\r\n")
                    }
                    append(".")
                }
                val dataResp = sendCmd(mime)
                sendCmd("QUIT")
                if (!dataResp.startsWith("250")) {
                    Result.failure(Exception("Zoho SMTP did not accept message payload."))
                } else {
                    Result.success("smtp_${System.currentTimeMillis()}")
                }
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(Exception("Zoho SMTP connection timed out ($host:$port)."))
        } catch (e: Exception) {
            Log.e(TAG, "SMTP send failed: ${NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "unknown")}")
            Result.failure(Exception("Zoho SMTP error: ${NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "check host, email, and app password")}"))
        }
    }

    private fun testImapConnection(creds: ZohoCredentials): Result<String> {
        val host = creds.imapHost.ifBlank { creds.regionEnum.defaultImapHost }
        val port = if (creds.imapPort > 0) creds.imapPort else 993
        return try {
            val socket = createVerifiedTlsSocket(host, port, 15_000)
            socket.use { s ->
                val reader = BufferedReader(InputStreamReader(s.inputStream))
                val writer = BufferedWriter(OutputStreamWriter(s.outputStream))
                reader.readLine() // greeting
                writer.write("A1 LOGIN \"${escapeImap(creds.accountEmail)}\" \"${escapeImap(creds.appPassword)}\"\r\n")
                writer.flush()
                var ok = false
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("A1 ")) {
                        ok = line.contains("OK", ignoreCase = true)
                        break
                    }
                }
                writer.write("A2 LOGOUT\r\n")
                writer.flush()
                if (ok) Result.success("Connected to Zoho IMAP ($host)")
                else Result.failure(Exception("IMAP login rejected. Enable IMAP in Zoho Mail settings and use an App Password."))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Could not connect to Zoho IMAP ($host:$port): ${NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "TLS or network error")}"))
        }
    }

    private fun fetchMessagesViaImap(creds: ZohoCredentials, sentFolder: Boolean): Result<List<MailMessage>> {
        val host = creds.imapHost.ifBlank { creds.regionEnum.defaultImapHost }
        val port = if (creds.imapPort > 0) creds.imapPort else 993
        return try {
            val socket = createVerifiedTlsSocket(host, port, 20_000)
            socket.use { s ->
                val reader = BufferedReader(InputStreamReader(s.inputStream))
                val writer = BufferedWriter(OutputStreamWriter(s.outputStream))

                fun runTag(tag: String, cmd: String): List<String> {
                    writer.write("$tag $cmd\r\n")
                    writer.flush()
                    val lines = mutableListOf<String>()
                    while (true) {
                        val line = reader.readLine() ?: break
                        lines.add(line)
                        if (line.startsWith("$tag ")) break
                    }
                    return lines
                }

                reader.readLine() // banner
                val loginRes = runTag("A1", "LOGIN \"${escapeImap(creds.accountEmail)}\" \"${escapeImap(creds.appPassword)}\"")
                if (loginRes.lastOrNull()?.contains("OK", ignoreCase = true) != true) {
                    return Result.failure(Exception("Zoho IMAP login failed. Check email and App Password."))
                }

                val candidateFolders = if (sentFolder) listOf("Sent", "Sent Mail", "Sent Items") else listOf("INBOX")
                var selectedFolder = ""
                var selectRes: List<String> = emptyList()
                for (candidate in candidateFolders) {
                    val res = runTag("A2", "EXAMINE \"$candidate\"")
                    if (res.lastOrNull()?.startsWith("A2 OK", ignoreCase = true) == true) {
                        selectedFolder = candidate
                        selectRes = res
                        break
                    }
                    selectRes = res
                }
                if (selectedFolder.isBlank()) {
                    runTag("A9", "LOGOUT")
                    val reason = selectRes.lastOrNull().orEmpty().take(120)
                    return Result.failure(
                        Exception("Zoho IMAP could not open ${if (sentFolder) "Sent" else "INBOX"} folder${if (reason.isNotBlank()) " ($reason)" else ""}.")
                    )
                }

                val existsLine = selectRes.firstOrNull { it.contains("EXISTS", ignoreCase = true) }
                val totalCount = existsLine?.let { Regex("""\*\s+(\d+)\s+EXISTS""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 0
                if (totalCount == 0) {
                    runTag("A9", "LOGOUT")
                    return Result.success(emptyList())
                }

                val startSeq = (totalCount - 29).coerceAtLeast(1)
                val fetchLines = runTag("A3", "FETCH $startSeq:$totalCount (UID FLAGS BODY.PEEK[HEADER.FIELDS (FROM TO SUBJECT DATE)])")
                runTag("A9", "LOGOUT")

                if (fetchLines.lastOrNull()?.startsWith("A3 OK", ignoreCase = true) != true) {
                    val reason = fetchLines.lastOrNull().orEmpty().take(120)
                    return Result.failure(Exception("Zoho IMAP fetch failed${if (reason.isNotBlank()) " ($reason)" else ""}."))
                }

                val messages = parseImapFetchBlocks(
                    fetchLines = fetchLines,
                    folder = selectedFolder,
                    sentFolder = sentFolder,
                    fallbackAccountEmail = creds.accountEmail,
                )
                Result.success(messages.reversed())
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(Exception("Zoho IMAP timed out while syncing mailbox ($host:$port)."))
        } catch (e: Exception) {
            Result.failure(Exception("Unable to sync Zoho IMAP ($host:$port): ${NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "check credentials and IMAP setting.")}"))
        }
    }

    private fun escapeImap(value: String): String =
        NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(value)
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")

    private fun safeJson(raw: String): JSONObject? {
        val t = raw.trim()
        if (!t.startsWith("{")) return null
        return try { JSONObject(t) } catch (_: Exception) { null }
    }

    private fun JSONObject.safeOptString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        val value = optString(key, "").trim()
        return if (value.equals("null", ignoreCase = true) || value.equals("undefined", ignoreCase = true)) "" else value
    }

    private fun stripHtml(raw: String): String =
        EmailContentSanitizer.cleanHtmlToReadableText(raw)

    private fun extractZohoStatusError(json: JSONObject?): Pair<Int, String>? {
        val statusObj = json?.optJSONObject("status") ?: return null
        val code = statusObj.optInt("code", 200)
        if (!isZohoStatusCodeError(code)) return null
        return code to statusObj.safeOptString("description")
    }

    private fun extractZohoErrorKey(json: JSONObject?): String {
        if (json == null) return ""
        val direct = json.safeOptString("error")
        if (direct.isNotBlank()) return direct
        val dataObj = json.optJSONObject("data")
        val dataCode = dataObj?.safeOptString("errorCode").orEmpty()
        if (dataCode.isNotBlank()) return dataCode
        return ""
    }

    private fun extractZohoErrorDetail(json: JSONObject?): String {
        if (json == null) return ""
        val desc = json.safeOptString("error_description")
        if (desc.isNotBlank()) return desc
        val dataObj = json.optJSONObject("data")
        val moreInfo = dataObj?.safeOptString("moreInfo").orEmpty()
        if (moreInfo.isNotBlank()) return moreInfo
        return json.optJSONObject("status")?.safeOptString("description").orEmpty()
    }

    private fun friendlyZohoError(
        code: Int,
        errorKey: String,
        detail: String,
        redirectUri: String,
        fallback: String,
    ): String {
        val suffix = if (detail.isNotBlank()) " ($detail)" else ""
        return when {
            errorKey.equals("invalid_client", ignoreCase = true) ->
                "Invalid Zoho Client ID, Client Secret, or Data Center region (.in vs .com). Tip: paste the full redirected URL so RelayDesk auto-detects your Zoho region.$suffix"
            errorKey.equals("invalid_code", ignoreCase = true) ->
                "Zoho grant code is invalid, already used, expired (codes last 60s), or issued on a different Zoho region. Tap Connect Zoho again and paste the full redirected URL.$suffix"
            errorKey.equals("invalid_redirect_uri", ignoreCase = true) ->
                "Redirect URI mismatch. Zoho API Console's Authorized Redirect URI must match \"$redirectUri\" character-for-character (including https:// and no extra slash).$suffix"
            errorKey.equals("invalid_client_secret", ignoreCase = true) ->
                "Invalid Zoho Client Secret. Re-copy the Client Secret from Zoho API Console.$suffix"
            errorKey.equals("access_denied", ignoreCase = true) ->
                "Zoho access was denied on the consent screen. Tap Connect Zoho and click Accept.$suffix"
            errorKey.equals("INVALID_OAUTHTOKEN", ignoreCase = true) || code == 401 ->
                "Zoho OAuth token expired or invalid. Reconnect Zoho Mail in Settings.$suffix"
            errorKey.equals("INVALID_OAUTHSCOPE", ignoreCase = true) || code == 403 ->
                "Missing Zoho Mail permissions. Reconnect and approve ZohoMail.messages.ALL, ZohoMail.accounts.READ, and ZohoMail.folders.READ.$suffix"
            errorKey.isNotBlank() ->
                "$fallback [$errorKey]$suffix"
            detail.isNotBlank() ->
                "$fallback $detail (HTTP $code)"
            else -> "$fallback (HTTP $code)"
        }
    }

    companion object {
        private const val TAG = "ZohoMailService"
        const val DEFAULT_SERVER_REDIRECT_URI = "https://localhost/zoho-callback"
        const val MOBILE_DEEP_LINK_REDIRECT_URI = "relaydesk://zoho-callback"
        const val OAUTH_SCOPES = "ZohoMail.messages.ALL,ZohoMail.accounts.READ,ZohoMail.folders.READ"

        private val OFFICIAL_ACCOUNTS_HOSTS: Map<String, ZohoRegion> = mapOf(
            "accounts.zoho.in" to ZohoRegion.IN,
            "accounts.zoho.com" to ZohoRegion.COM,
            "accounts.zoho.eu" to ZohoRegion.EU,
            "accounts.zoho.com.au" to ZohoRegion.COM_AU,
            "accounts.zoho.jp" to ZohoRegion.JP,
            "accounts.zoho.ca" to ZohoRegion.CA,
            "accounts.zoho.sa" to ZohoRegion.SA,
        )

        private val LOCATION_TO_REGION: Map<String, ZohoRegion> = mapOf(
            "in" to ZohoRegion.IN,
            "us" to ZohoRegion.COM,
            "com" to ZohoRegion.COM,
            "eu" to ZohoRegion.EU,
            "au" to ZohoRegion.COM_AU,
            "com.au" to ZohoRegion.COM_AU,
            "jp" to ZohoRegion.JP,
            "ca" to ZohoRegion.CA,
            "sa" to ZohoRegion.SA,
        )

        fun cleanCredential(raw: String): String =
            raw.trim()
                .trim('"', '\'', '`')
                .replace("\r", "")
                .replace("\n", "")
                .trim()

        fun resolveOfficialZohoRegionFromAccountsServer(rawAccountsServer: String?): ZohoRegion? {
            if (rawAccountsServer.isNullOrBlank()) return null
            return try {
                val uri = URI(rawAccountsServer.trim())
                if (!uri.scheme.equals("https", ignoreCase = true)) return null
                if (!uri.userInfo.isNullOrBlank()) return null
                if (uri.port != -1 && uri.port != 443) return null
                val host = uri.host?.lowercase() ?: return null
                OFFICIAL_ACCOUNTS_HOSTS[host]
            } catch (_: Exception) {
                null
            }
        }

        fun resolveZohoRegionFromLocation(location: String?): ZohoRegion? {
            if (location.isNullOrBlank()) return null
            return LOCATION_TO_REGION[location.trim().lowercase()]
        }

        /**
         * Parses either a raw Zoho grant code ("1000.xxxx...") OR a full redirected callback URL
         * (e.g. "https://localhost/zoho-callback?code=1000.xxx&location=in&accounts-server=https%3A%2F%2Faccounts.zoho.in").
         * Strictly maps accounts-server only against official Zoho accounts domains.
         */
        fun parseOAuthCallbackInput(rawInput: String): ParsedZohoCallback {
            val cleaned = cleanCredential(rawInput)
            if (cleaned.isBlank()) return ParsedZohoCallback()

            val looksLikeUrl = cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true) ||
                cleaned.startsWith("relaydesk://", ignoreCase = true) ||
                cleaned.contains("?code=", ignoreCase = true) ||
                cleaned.contains("&code=", ignoreCase = true) ||
                cleaned.contains("?error=", ignoreCase = true) ||
                cleaned.startsWith("code=", ignoreCase = true)

            if (!looksLikeUrl) {
                return ParsedZohoCallback(code = cleaned)
            }

            val queryString: String
            val callbackBase: String?
            val qIdx = cleaned.indexOf('?')
            if (qIdx >= 0) {
                val beforeQuery = cleaned.substring(0, qIdx).trim()
                val afterQuery = cleaned.substring(qIdx + 1).substringBefore('#')
                queryString = afterQuery
                callbackBase = if (
                    beforeQuery.startsWith("http://", ignoreCase = true) ||
                    beforeQuery.startsWith("https://", ignoreCase = true) ||
                    beforeQuery.startsWith("relaydesk://", ignoreCase = true)
                ) {
                    beforeQuery
                } else {
                    null
                }
            } else {
                queryString = cleaned.substringBefore('#')
                callbackBase = null
            }

            val params = mutableMapOf<String, String>()
            queryString.split('&').forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val key = urlDecodeSafe(pair.substring(0, eq)).lowercase()
                    val value = urlDecodeSafe(pair.substring(eq + 1))
                    if (key.isNotBlank()) params[key] = value
                }
            }

            val regionFromServer = resolveOfficialZohoRegionFromAccountsServer(params["accounts-server"])
            val regionFromLoc = resolveZohoRegionFromLocation(params["location"])
            val code = params["code"].orEmpty().trim()
            val error = params["error"].orEmpty().trim()
            val errorDesc = params["error_description"].orEmpty().trim()

            return ParsedZohoCallback(
                code = code,
                detectedRegion = regionFromServer ?: regionFromLoc,
                callbackRedirectUri = callbackBase,
                oauthError = error,
                oauthErrorDescription = errorDesc,
            )
        }

        private fun urlDecodeSafe(raw: String): String = try {
            URLDecoder.decode(raw, "UTF-8")
        } catch (_: Exception) {
            raw
        }

        fun isZohoStatusCodeError(code: Int): Boolean = code >= 400 || (code in 100..199)

        fun matchZohoFolder(folderName: String, folderType: String, path: String, sent: Boolean): Boolean {
            val n = folderName.trim().lowercase()
            val t = folderType.trim().lowercase()
            val p = path.trim().lowercase().trim('/')
            return if (sent) {
                t == "sent" || n == "sent" || n == "sent mail" || n == "sent items" || p == "sent" || p == "sent mail"
            } else {
                t == "inbox" || n == "inbox" || p == "inbox"
            }
        }

        private val IMAP_UID_REGEX = Regex("""\bUID\s+(\d+)\b""", RegexOption.IGNORE_CASE)
        private val IMAP_FLAGS_REGEX = Regex("""\bFLAGS\s*\(([^)]*)\)""", RegexOption.IGNORE_CASE)
        private val MIME_WORD_REGEX = Regex("""=\?([^?]+)\?([BQ])\?([^?]*)\?=""", RegexOption.IGNORE_CASE)

        fun isUnreadImapFlags(fetchHeaderLine: String): Boolean {
            val flagsMatch = IMAP_FLAGS_REGEX.find(fetchHeaderLine) ?: return false
            val flags = flagsMatch.groupValues[1].lowercase()
            return "\\seen" !in flags
        }

        fun decodeMimeHeaderWord(raw: String): String {
            if ("=?" !in raw) return raw
            return MIME_WORD_REGEX.replace(raw) { m ->
                val charsetName = m.groupValues[1].trim()
                val encoding = m.groupValues[2].uppercase()
                val data = m.groupValues[3]
                runCatching {
                    val charset = java.nio.charset.Charset.forName(charsetName)
                    val bytes = when (encoding) {
                        "B" -> decodeBase64Mime(data)
                        "Q" -> decodeQuotedPrintableHeader(data)
                        else -> return@runCatching m.value
                    }
                    String(bytes, charset)
                }.getOrDefault(m.value)
            }
        }

        private const val BASE64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

        private fun decodeBase64Mime(input: String): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            var buffer = 0
            var bits = 0
            for (ch in input) {
                if (ch == '=') break
                val idx = BASE64_ALPHABET.indexOf(ch)
                if (idx < 0) continue
                buffer = (buffer shl 6) or idx
                bits += 6
                if (bits >= 8) {
                    bits -= 8
                    out.write((buffer shr bits) and 0xFF)
                }
            }
            return out.toByteArray()
        }

        private fun decodeQuotedPrintableHeader(input: String): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            var i = 0
            while (i < input.length) {
                val c = input[i]
                when {
                    c == '_' -> {
                        out.write(' '.code)
                        i++
                    }
                    c == '=' && i + 2 < input.length -> {
                        val hex = input.substring(i + 1, i + 3).toIntOrNull(16)
                        if (hex != null) {
                            out.write(hex)
                            i += 3
                        } else {
                            out.write(c.code)
                            i++
                        }
                    }
                    else -> {
                        out.write(c.code)
                        i++
                    }
                }
            }
            return out.toByteArray()
        }

        fun parseRfc2822DateMs(rawDate: String): Long {
            val cleaned = rawDate.trim()
                .replace(Regex("""\s*\([^)]*\)\s*$"""), "")
                .trim()
            if (cleaned.isBlank()) return 0L
            val patterns = listOf(
                "EEE, d MMM yyyy HH:mm:ss Z",
                "d MMM yyyy HH:mm:ss Z",
                "EEE, d MMM yyyy HH:mm:ss z",
                "d MMM yyyy HH:mm:ss z",
                "EEE, d MMM yyyy HH:mm Z",
            )
            for (pattern in patterns) {
                val parsed = runCatching {
                    java.text.SimpleDateFormat(pattern, java.util.Locale.US).parse(cleaned)?.time
                }.getOrNull()
                if (parsed != null && parsed > 0L) return parsed
            }
            return 0L
        }

        fun parseImapFetchBlocks(
            fetchLines: List<String>,
            folder: String,
            sentFolder: Boolean,
            fallbackAccountEmail: String,
        ): List<MailMessage> {
            val messages = mutableListOf<MailMessage>()
            var currentId = ""
            var currentUid = ""
            var currentUnread = false
            val headers = mutableMapOf<String, String>()
            var lastHeaderKey = ""

            fun flushMsg() {
                if (currentId.isBlank()) return
                val idSuffix = currentUid.ifBlank { currentId }
                val rawFrom = decodeMimeHeaderWord(headers["from"].orEmpty())
                val rawTo = decodeMimeHeaderWord(headers["to"].orEmpty())
                val rawSubject = decodeMimeHeaderWord(headers["subject"].orEmpty())
                val parsedDate = parseRfc2822DateMs(headers["date"].orEmpty())
                messages.add(
                    MailMessage(
                        messageId = "${folder}_$idSuffix",
                        folderId = folder,
                        folderType = if (sentFolder) "SENT" else "INBOX",
                        fromAddress = EmailContentSanitizer.cleanAddressField(rawFrom).ifBlank { fallbackAccountEmail },
                        toAddress = EmailContentSanitizer.cleanAddressField(rawTo),
                        subject = EmailContentSanitizer.decodeHtmlEntities(rawSubject).trim().ifBlank { "(No Subject)" },
                        snippet = "Synced via Zoho IMAP ($folder)",
                        receivedTimeMs = if (parsedDate > 0L) parsedDate else System.currentTimeMillis(),
                        unread = if (sentFolder) false else currentUnread,
                    )
                )
            }

            for (rawLine in fetchLines) {
                val line = rawLine.trimEnd('\r', '\n')
                if (line.startsWith("* ") && line.contains("FETCH", ignoreCase = true)) {
                    flushMsg()
                    currentId = line.substringAfter("* ").substringBefore(" ").trim()
                    currentUid = IMAP_UID_REGEX.find(line)?.groupValues?.get(1).orEmpty()
                    currentUnread = isUnreadImapFlags(line)
                    headers.clear()
                    lastHeaderKey = ""
                } else if (line == ")" || line.startsWith("A3 ")) {
                    flushMsg()
                    currentId = ""
                    lastHeaderKey = ""
                } else if (currentId.isNotBlank()) {
                    if ((line.startsWith(" ") || line.startsWith("\t")) && lastHeaderKey.isNotBlank()) {
                        headers[lastHeaderKey] = (headers[lastHeaderKey].orEmpty() + " " + line.trim()).trim()
                    } else {
                        val colonIdx = line.indexOf(':')
                        if (colonIdx > 0) {
                            val key = line.substring(0, colonIdx).trim().lowercase()
                            if (key in setOf("from", "to", "subject", "date")) {
                                headers[key] = line.substring(colonIdx + 1).trim()
                                lastHeaderKey = key
                            } else {
                                lastHeaderKey = ""
                            }
                        } else {
                            lastHeaderKey = ""
                        }
                    }
                }
            }
            flushMsg()
            return messages
        }
    }
}
