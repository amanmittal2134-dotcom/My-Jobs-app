package com.example.engine

import android.util.Log
import com.example.data.ApifyAccount
import com.example.data.CampaignFormState
import com.example.data.JobSourcePlatform
import com.example.data.SortOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class ApifyTestResult(
    val success: Boolean,
    val username: String = "",
    val planName: String = "",
    val remainingCreditsText: String = "",
    val outOfCredits: Boolean = false,
    val message: String = "",
)

data class ApifyRunResult(
    val runId: String,
    val items: List<JSONObject>,
    val usedAccountId: String,
    val failoverNotes: List<String> = emptyList(),
)

data class GoogleSnippetResult(
    val combinedSnippetText: String,
    val topUrls: List<String>,
)

class ApifyQuotaException(message: String) : Exception(message)

class ApifyService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun testAccount(rawToken: String): ApifyTestResult = withContext(Dispatchers.IO) {
        val token = ApifyNormalizer.cleanToken(rawToken)
        if (token.isBlank()) {
            return@withContext ApifyTestResult(false, message = "Enter an Apify API token first.")
        }
        try {
            val req = Request.Builder()
                .url("$BASE_URL/users/me")
                .header("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val isQuota = isQuotaError(resp.code, body)
                    return@withContext ApifyTestResult(
                        success = false,
                        outOfCredits = isQuota,
                        message = friendlyHttpError(resp.code, body, "Apify authentication failed.")
                    )
                }
                val data = safeParseJson(body)?.optJSONObject("data")
                    ?: return@withContext ApifyTestResult(false, message = "Unexpected response from Apify.")

                val username = data.optString("username").ifBlank { data.optString("email", "Apify User") }
                val planObj = data.optJSONObject("plan")
                val planName = planObj?.optString("id")?.ifBlank { "Free" } ?: "Standard"
                val maxMonthlyUsd = planObj?.optDouble("maxMonthlyUsageUsd", -1.0) ?: -1.0

                // Fetch current usage limits for remaining balance
                var creditsText = if (maxMonthlyUsd > 0) "Plan: $planName ($${"%.2f".format(maxMonthlyUsd)}/mo)" else "Plan: $planName"
                var exhausted = false
                try {
                    val limReq = Request.Builder()
                        .url("$BASE_URL/users/me/limits")
                        .header("Authorization", "Bearer $token")
                        .get()
                        .build()
                    client.newCall(limReq).execute().use { limResp ->
                        if (limResp.isSuccessful) {
                            val limData = safeParseJson(limResp.body?.string().orEmpty())?.optJSONObject("data")
                            val current = limData?.optJSONObject("current")
                            val limits = limData?.optJSONObject("limits")
                            val usedUsd = current?.optDouble("monthlyUsageUsd", 0.0) ?: 0.0
                            val maxUsd = limits?.optDouble("maxMonthlyUsageUsd", maxMonthlyUsd) ?: maxMonthlyUsd
                            if (maxUsd > 0) {
                                val remaining = (maxUsd - usedUsd).coerceAtLeast(0.0)
                                exhausted = remaining <= 0.01
                                creditsText = "$${"%.2f".format(remaining)} left of $${"%.2f".format(maxUsd)}"
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Limits endpoint optional
                }

                ApifyTestResult(
                    success = true,
                    username = username,
                    planName = planName,
                    remainingCreditsText = creditsText,
                    outOfCredits = exhausted,
                    message = if (exhausted) "Connected ($username) — out of credits" else "Verified ($username) · $creditsText",
                )
            }
        } catch (e: SocketTimeoutException) {
            ApifyTestResult(false, message = "Apify timed out. Check your connection and retry.")
        } catch (e: UnknownHostException) {
            ApifyTestResult(false, message = "Cannot reach api.apify.com. Check internet access.")
        } catch (e: Exception) {
            Log.e(TAG, "testAccount failed", e)
            ApifyTestResult(false, message = "Could not verify Apify token. Check token format and retry.")
        }
    }

    /**
     * Runs an Apify Actor with automatic mid-run failover across backup accounts when HTTP 402/403/429 quota limits hit.
     */
    suspend fun runCampaignActorWithFailover(
        accounts: List<ApifyAccount>,
        rawActorId: String,
        form: CampaignFormState,
        aiRewrittenQuery: String? = null,
        customPayloadOverride: JSONObject? = null,
        onAccountOutOfCredits: suspend (String) -> Unit,
        onActiveAccountSwitched: suspend (String) -> Unit,
    ): Result<ApifyRunResult> = withContext(Dispatchers.IO) {
        val actorId = ApifyNormalizer.normalizeActorId(rawActorId)
        if (actorId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Configure an Apify Actor ID for ${form.source.label} in Settings."))
        }
        val orderedAccounts = orderAccountsForFailover(accounts)
        if (orderedAccounts.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Add at least one active Apify account in Connections & Settings."))
        }

        if (form.sortBy == SortOption.BOTH) {
            val totalLimit = form.scrapeLimit.coerceAtLeast(2)
            val latestLimit = (totalLimit + 1) / 2
            val topLimit = (totalLimit - latestLimit).coerceAtLeast(1)

            val latestResult = executeSingleSortCampaign(
                orderedAccounts = orderedAccounts,
                actorId = actorId,
                form = form.copy(sortBy = SortOption.DATE, scrapeLimit = latestLimit),
                aiRewrittenQuery = aiRewrittenQuery,
                customPayloadOverride = customPayloadOverride,
                onAccountOutOfCredits = onAccountOutOfCredits,
                onActiveAccountSwitched = onActiveAccountSwitched,
            ).getOrElse { return@withContext Result.failure(it) }

            val topResult = executeSingleSortCampaign(
                orderedAccounts = orderedAccounts,
                actorId = actorId,
                form = form.copy(sortBy = SortOption.TOP_MATCH, scrapeLimit = topLimit),
                aiRewrittenQuery = aiRewrittenQuery,
                customPayloadOverride = customPayloadOverride,
                onAccountOutOfCredits = onAccountOutOfCredits,
                onActiveAccountSwitched = onActiveAccountSwitched,
            ).getOrElse { return@withContext Result.failure(it) }

            val mergedItems = deduplicateApifyItems(latestResult.items + topResult.items).take(form.scrapeLimit)
            val combinedNotes = (latestResult.failoverNotes + topResult.failoverNotes +
                "Combined Latest (${latestResult.items.size}) + Top Matched (${topResult.items.size})")
                .distinct()
            return@withContext Result.success(
                ApifyRunResult(
                    runId = "${latestResult.runId}_${topResult.runId}",
                    items = mergedItems,
                    usedAccountId = topResult.usedAccountId,
                    failoverNotes = combinedNotes,
                )
            )
        }

        executeSingleSortCampaign(
            orderedAccounts = orderedAccounts,
            actorId = actorId,
            form = form,
            aiRewrittenQuery = aiRewrittenQuery,
            customPayloadOverride = customPayloadOverride,
            onAccountOutOfCredits = onAccountOutOfCredits,
            onActiveAccountSwitched = onActiveAccountSwitched,
        )
    }

    private suspend fun executeSingleSortCampaign(
        orderedAccounts: List<ApifyAccount>,
        actorId: String,
        form: CampaignFormState,
        aiRewrittenQuery: String?,
        customPayloadOverride: JSONObject?,
        onAccountOutOfCredits: suspend (String) -> Unit,
        onActiveAccountSwitched: suspend (String) -> Unit,
    ): Result<ApifyRunResult> {
        val baseInput = buildCampaignInputPayload(form, aiRewrittenQuery)
        val inputJson = mergeCustomPayload(baseInput, customPayloadOverride)
        val failoverNotes = mutableListOf<String>()

        for ((index, account) in orderedAccounts.withIndex()) {
            try {
                if (index > 0) {
                    onActiveAccountSwitched(account.id)
                    failoverNotes.add("Switched to backup Apify account: ${account.label}")
                }
                val result = executeActorRun(account.token, actorId, inputJson, maxWaitSeconds = 95)
                return Result.success(
                    ApifyRunResult(
                        runId = result.first,
                        items = result.second,
                        usedAccountId = account.id,
                        failoverNotes = failoverNotes,
                    )
                )
            } catch (quota: ApifyQuotaException) {
                Log.w(TAG, "Apify account ${account.label} hit quota limit: ${quota.message}")
                onAccountOutOfCredits(account.id)
                failoverNotes.add("${account.label} ran out of credits — failing over.")
            } catch (e: Exception) {
                return Result.failure(e)
            }
        }
        return Result.failure(Exception("All configured Apify accounts are out of credits. Add or top up an account in Settings."))
    }

    private fun deduplicateApifyItems(items: List<JSONObject>): List<JSONObject> {
        val seen = LinkedHashSet<String>()
        val unique = mutableListOf<JSONObject>()
        items.forEach { item ->
            val key = listOf(
                item.optString("post_url"),
                item.optString("postUrl"),
                item.optString("jobUrl"),
                item.optString("url"),
                item.optString("linkedinUrl"),
                item.optString("id"),
            ).firstOrNull { it.isNotBlank() }?.trim()?.lowercase()
                ?: (item.optString("text").ifBlank { item.optString("description") }
                    .trim().lowercase().take(120))
            if (key.isBlank() || seen.add(key)) {
                unique.add(item)
            }
        }
        return unique
    }

    /**
     * Runs a single lightweight Google snippet query (max 5 results, 1 page, never full site crawl) with failover.
     */
    suspend fun runGoogleSnippetLookupWithFailover(
        accounts: List<ApifyAccount>,
        rawGoogleActorId: String,
        query: String,
        onAccountOutOfCredits: suspend (String) -> Unit,
        onActiveAccountSwitched: suspend (String) -> Unit,
    ): Result<GoogleSnippetResult> = withContext(Dispatchers.IO) {
        val actorId = ApifyNormalizer.normalizeActorId(rawGoogleActorId).ifBlank { "apify~google-search-scraper" }
        val orderedAccounts = orderAccountsForFailover(accounts)
        if (orderedAccounts.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("No available Apify account with credits for Google lookup."))
        }

        val payload = JSONObject().apply {
            put("queries", query)
            put("maxPagesPerQuery", 1)
            put("resultsPerPage", 5)
            put("mobileResults", false)
            put("includeUnfilteredResults", false)
            put("saveHtml", false)
            put("saveHtmlToKeyValueStore", false)
        }

        for ((index, account) in orderedAccounts.withIndex()) {
            try {
                if (index > 0) onActiveAccountSwitched(account.id)
                val (_, items) = executeActorRun(account.token, actorId, payload, maxWaitSeconds = 55)
                val snippetBuilder = StringBuilder()
                val urls = mutableListOf<String>()

                items.forEach { page ->
                    val organic = page.optJSONArray("organicResults")
                    if (organic != null) {
                        val limit = minOf(organic.length(), 5)
                        for (i in 0 until limit) {
                            val res = organic.optJSONObject(i) ?: continue
                            snippetBuilder.append(res.optString("title")).append(' ')
                            snippetBuilder.append(res.optString("description")).append(' ')
                            val url = res.optString("url")
                            if (url.isNotBlank()) {
                                urls.add(url)
                                snippetBuilder.append(url).append('\n')
                            }
                        }
                    } else {
                        // Flat item schema fallback
                        snippetBuilder.append(page.optString("title")).append(' ')
                        snippetBuilder.append(page.optString("description")).append(' ')
                        snippetBuilder.append(page.optString("snippet")).append(' ')
                        val url = page.optString("url").ifBlank { page.optString("link") }
                        if (url.isNotBlank()) urls.add(url)
                    }
                }
                return@withContext Result.success(
                    GoogleSnippetResult(
                        combinedSnippetText = snippetBuilder.toString(),
                        topUrls = urls.distinct().take(5),
                    )
                )
            } catch (quota: ApifyQuotaException) {
                onAccountOutOfCredits(account.id)
            } catch (e: Exception) {
                return@withContext Result.failure(e)
            }
        }
        Result.failure(Exception("All Apify accounts ran out of credits during Google lookup."))
    }

    /**
     * Loads dataset items from the latest finished run of the specified actor.
     */
    suspend fun loadLatestActorRun(
        accounts: List<ApifyAccount>,
        rawActorId: String,
    ): Result<ApifyRunResult> = withContext(Dispatchers.IO) {
        val actorId = ApifyNormalizer.normalizeActorId(rawActorId)
        val active = orderAccountsForFailover(accounts).firstOrNull()
            ?: accounts.firstOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Add an Apify account in Settings first."))
        if (actorId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Configure an Actor ID in Settings first."))
        }
        try {
            val req = Request.Builder()
                .url("$BASE_URL/acts/$actorId/runs?limit=1&desc=true")
                .header("Authorization", "Bearer ${active.token}")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        Exception(friendlyHttpError(resp.code, body, "Could not load latest Apify run."))
                    )
                }
                val itemsArr = safeParseJson(body)?.optJSONObject("data")?.optJSONArray("items")
                val latestRun = itemsArr?.optJSONObject(0)
                    ?: return@withContext Result.failure(Exception("No previous runs found for Actor $actorId."))

                val runId = latestRun.optString("id")
                val datasetId = latestRun.optString("defaultDatasetId")
                if (datasetId.isBlank()) {
                    return@withContext Result.failure(Exception("Latest Apify run has no dataset yet."))
                }
                val items = fetchDatasetItems(active.token, datasetId)
                Result.success(ApifyRunResult(runId = runId, items = items, usedAccountId = active.id))
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(Exception("Loading latest Apify run timed out. Please retry."))
        } catch (e: Exception) {
            Result.failure(Exception("Unable to load latest Apify run: ${e.localizedMessage ?: "network error"}"))
        }
    }

    private suspend fun executeActorRun(
        token: String,
        actorId: String,
        inputJson: JSONObject,
        maxWaitSeconds: Int,
    ): Pair<String, List<JSONObject>> {
        val cleanTok = ApifyNormalizer.cleanToken(token)
        val startReq = Request.Builder()
            .url("$BASE_URL/acts/$actorId/runs?waitForFinish=30")
            .header("Authorization", "Bearer $cleanTok")
            .post(inputJson.toString().toRequestBody(jsonMedia))
            .build()

        var runId: String
        var status: String
        var datasetId: String

        client.newCall(startReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (isQuotaError(resp.code, body)) {
                    throw ApifyQuotaException(friendlyHttpError(resp.code, body, "Apify account out of credits."))
                }
                throw Exception(friendlyHttpError(resp.code, body, "Apify actor run failed to start."))
            }
            val data = safeParseJson(body)?.optJSONObject("data")
                ?: throw Exception("Apify returned an unexpected response when starting actor.")
            runId = data.optString("id")
            status = data.optString("status")
            datasetId = data.optString("defaultDatasetId")
        }

        var waited = 0
        while (status in setOf("READY", "RUNNING") && waited < maxWaitSeconds) {
            delay(3_000L)
            waited += 3
            val pollReq = Request.Builder()
                .url("$BASE_URL/actor-runs/$runId")
                .header("Authorization", "Bearer $cleanTok")
                .get()
                .build()
            client.newCall(pollReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (isQuotaError(resp.code, body)) {
                        throw ApifyQuotaException("Apify usage limit reached mid-run.")
                    }
                    throw Exception(friendlyHttpError(resp.code, body, "Error checking Apify run status."))
                }
                val data = safeParseJson(body)?.optJSONObject("data")
                status = data?.optString("status").orEmpty()
                datasetId = data?.optString("defaultDatasetId").orEmpty().ifBlank { datasetId }
            }
        }

        if (status in setOf("FAILED", "ABORTED", "TIMED-OUT")) {
            throw Exception("Apify run ended with status: $status.")
        }
        if (datasetId.isBlank()) {
            return runId to emptyList()
        }
        val items = fetchDatasetItems(cleanTok, datasetId)
        return runId to items
    }

    private fun fetchDatasetItems(token: String, datasetId: String): List<JSONObject> {
        val req = Request.Builder()
            .url("$BASE_URL/datasets/$datasetId/items?clean=true&limit=100")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (isQuotaError(resp.code, body)) {
                    throw ApifyQuotaException("Apify credit limit reached fetching results.")
                }
                throw Exception(friendlyHttpError(resp.code, body, "Failed to read Apify dataset."))
            }
            val arr = try {
                JSONArray(body)
            } catch (_: Exception) {
                return emptyList()
            }
            return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        }
    }

    fun buildCampaignInputPayload(
        form: CampaignFormState,
        aiRewrittenQuery: String? = null,
    ): JSONObject {
        val titles = aiRewrittenQuery?.trim().orEmpty().ifBlank {
            form.jobTitles.trim().ifBlank { "Software Engineer" }
        }
        val location = form.location.trim().ifBlank { "India" }
        val sortParam = if (form.sortBy == SortOption.DATE) "date" else "relevance"
        val linkedInSortType = if (form.sortBy == SortOption.DATE) "date_posted" else "relevance"

        return when (form.source) {
            JobSourcePlatform.LINKEDIN_POSTS -> {
                val expanded = if (!aiRewrittenQuery.isNullOrBlank()) {
                    aiRewrittenQuery.trim()
                } else {
                    ApifyNormalizer.buildExpandedLinkedInPostsQuery(titles, location, form.experienceLevel)
                }
                JSONObject().apply {
                    put("keyword", expanded)
                    put("keywords", expanded)
                    put("searchQuery", expanded)
                    // apimaestro/linkedin-posts-search-scraper-no-cookies uses sort_type + date_filter
                    put("sort_type", linkedInSortType)
                    put("sortBy", sortParam)
                    form.postDateFilter.apifyValue?.let { put("date_filter", it) }
                    put("maxResults", form.scrapeLimit)
                    put("limit", form.scrapeLimit)
                }
            }
            JobSourcePlatform.LINKEDIN_JOBS -> {
                val resolvedLoc = ApifyNormalizer.primarySearchLocation(location)
                JSONObject().apply {
                    put("title", titles)
                    put("keywords", titles)
                    put("location", resolvedLoc)
                    put("experienceLevel", form.experienceLevel)
                    put("sortBy", sortParam)
                    put("rows", form.scrapeLimit)
                    put("maxItems", form.scrapeLimit)
                }
            }
            JobSourcePlatform.NAUKRI_JOBS -> {
                val resolvedLoc = ApifyNormalizer.primarySearchLocation(location)
                val naukriUrl = ApifyNormalizer.buildNaukriSearchUrl(titles, location, form.experienceLevel, form.sortBy)
                JSONObject().apply {
                    put("keyword", titles)
                    put("keywords", titles)
                    put("location", resolvedLoc)
                    put("experience", form.experienceLevel)
                    put("sortBy", sortParam)
                    put("maxItems", form.scrapeLimit)
                    put("limit", form.scrapeLimit)
                    put("startUrls", JSONArray().put(JSONObject().put("url", naukriUrl)))
                }
            }
            JobSourcePlatform.INDEED_JOBS -> {
                val resolvedLoc = ApifyNormalizer.primarySearchLocation(location)
                val indeedUrl = ApifyNormalizer.buildIndeedSearchUrl(titles, location, form.sortBy)
                val countryCode = if (ApifyNormalizer.isIndianLocation(location)) "IN" else "US"
                JSONObject().apply {
                    put("position", titles)
                    put("country", countryCode)
                    put("location", resolvedLoc)
                    put("maxItems", form.scrapeLimit)
                    put("sortBy", sortParam)
                    put("parseCompanyDetails", true)
                    put("saveOnlyUniqueItems", true)
                    put("followApplyRedirects", false)
                    put("startUrls", JSONArray().put(JSONObject().put("url", indeedUrl)))
                }
            }
            JobSourcePlatform.DIRECT_LOOKUP -> JSONObject().apply {
                put("queries", titles)
                put("resultsPerPage", 5)
                put("maxPagesPerQuery", 1)
            }
        }
    }

    fun mergeCustomPayload(base: JSONObject, override: JSONObject?): JSONObject {
        val merged = JSONObject(base.toString())
        if (override == null) return merged
        val keys = override.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key.isNotBlank() && !override.isNull(key)) {
                merged.put(key, override.get(key))
            }
        }
        return merged
    }

    private fun orderAccountsForFailover(accounts: List<ApifyAccount>): List<ApifyAccount> {
        val available = accounts.filter { it.token.isNotBlank() && !it.outOfCredits }
        val activeFirst = available.sortedByDescending { it.active }
        return activeFirst
    }

    private fun isQuotaError(code: Int, body: String): Boolean {
        if (code == 402 || code == 429) return true
        val lower = body.lowercase()
        val quotaCues = listOf(
            "usage limit", "monthly usage", "exceeded", "insufficient",
            "quota", "payment required", "out of credits", "actor-memory-limit"
        )
        return (code == 403 && quotaCues.any { it in lower }) || quotaCues.any { it in lower }
    }

    private fun safeParseJson(body: String): JSONObject? {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) return null
        return try {
            JSONObject(trimmed)
        } catch (_: Exception) {
            null
        }
    }

    private fun friendlyHttpError(code: Int, body: String, fallback: String): String {
        val apiMsg = safeParseJson(body)?.optJSONObject("error")?.optString("message").orEmpty()
        return when {
            code == 401 -> "Invalid Apify API token. Re-check your token in Connections & Settings."
            code == 402 -> "Apify account is out of credits (HTTP 402)."
            code == 403 -> if (isQuotaError(code, body)) "Apify usage quota reached (HTTP 403)." else "Apify rejected access (HTTP 403). Check Actor permissions."
            code == 404 -> "Apify Actor not found (HTTP 404). Verify the Actor ID or URL."
            code == 429 -> "Apify rate/usage limit reached (HTTP 429)."
            apiMsg.isNotBlank() && !apiMsg.trimStart().startsWith("<") -> apiMsg.take(180)
            else -> "$fallback (HTTP $code)"
        }
    }

    private companion object {
        const val TAG = "ApifyService"
        const val BASE_URL = "https://api.apify.com/v2"
    }
}
