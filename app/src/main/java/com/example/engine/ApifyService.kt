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
    val nextPage: Int = 2,
    val nextOffset: Int = items.size,
    val newFingerprints: List<String> = emptyList(),
    val skippedDuplicateCount: Int = 0,
    val isContinuation: Boolean = false,
)

data class GoogleSnippetResult(
    val combinedSnippetText: String,
    val topUrls: List<String>,
    val organicResults: List<SearchOrganicResult> = emptyList(),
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
     * Runs an Apify Actor with automatic mid-run failover across backup accounts when HTTP 402/403/429 quota limits hit,
     * and continues cleanly from [previousCursor] when repeating the same Location + Role + Sort search.
     */
    suspend fun runCampaignActorWithFailover(
        accounts: List<ApifyAccount>,
        rawActorId: String,
        form: CampaignFormState,
        aiRewrittenQuery: String? = null,
        customPayloadOverride: JSONObject? = null,
        previousCursor: ScrapeCursorState? = null,
        existingLeadFingerprints: Set<String> = emptySet(),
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
                previousCursor = previousCursor,
                existingLeadFingerprints = existingLeadFingerprints,
                onAccountOutOfCredits = onAccountOutOfCredits,
                onActiveAccountSwitched = onActiveAccountSwitched,
            ).getOrElse { return@withContext Result.failure(it) }

            val combinedKnown = existingLeadFingerprints +
                previousCursor?.seenKeys.orEmpty() +
                latestResult.newFingerprints

            val topResult = executeSingleSortCampaign(
                orderedAccounts = orderedAccounts,
                actorId = actorId,
                form = form.copy(sortBy = SortOption.TOP_MATCH, scrapeLimit = topLimit),
                aiRewrittenQuery = aiRewrittenQuery,
                customPayloadOverride = customPayloadOverride,
                previousCursor = previousCursor,
                existingLeadFingerprints = combinedKnown,
                onAccountOutOfCredits = onAccountOutOfCredits,
                onActiveAccountSwitched = onActiveAccountSwitched,
            ).getOrElse { return@withContext Result.failure(it) }

            val mergedItems = deduplicateApifyItems(latestResult.items + topResult.items).take(form.scrapeLimit)
            val mergedPrints = mergedItems.map { ScrapeCursorStore.extractItemFingerprint(it) }.filter { it.isNotBlank() }
            val startOff = previousCursor?.nextOffset ?: 0
            val startPage = previousCursor?.nextPage ?: 1
            val combinedNotes = (latestResult.failoverNotes + topResult.failoverNotes +
                "Combined Latest (${latestResult.items.size}) + Top Matched (${topResult.items.size})")
                .distinct()
            return@withContext Result.success(
                ApifyRunResult(
                    runId = "${latestResult.runId}_${topResult.runId}",
                    items = mergedItems,
                    usedAccountId = topResult.usedAccountId,
                    failoverNotes = combinedNotes,
                    nextPage = startPage + 1,
                    nextOffset = startOff + mergedItems.size,
                    newFingerprints = mergedPrints,
                    skippedDuplicateCount = latestResult.skippedDuplicateCount + topResult.skippedDuplicateCount,
                    isContinuation = previousCursor?.hasProgress == true,
                )
            )
        }

        executeSingleSortCampaign(
            orderedAccounts = orderedAccounts,
            actorId = actorId,
            form = form,
            aiRewrittenQuery = aiRewrittenQuery,
            customPayloadOverride = customPayloadOverride,
            previousCursor = previousCursor,
            existingLeadFingerprints = existingLeadFingerprints,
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
        previousCursor: ScrapeCursorState?,
        existingLeadFingerprints: Set<String>,
        onAccountOutOfCredits: suspend (String) -> Unit,
        onActiveAccountSwitched: suspend (String) -> Unit,
    ): Result<ApifyRunResult> {
        val startPage = previousCursor?.nextPage?.coerceAtLeast(1) ?: 1
        val startOffset = previousCursor?.nextOffset?.coerceAtLeast(0) ?: 0
        val isContinuation = previousCursor?.hasProgress == true
        val knownFingerprints = LinkedHashSet<String>(existingLeadFingerprints.size + (previousCursor?.seenKeys?.size ?: 0)).apply {
            addAll(existingLeadFingerprints)
            previousCursor?.seenKeys?.forEach { if (it.isNotBlank()) add(it) }
        }

        val failoverNotes = mutableListOf<String>()

        suspend fun runWithFailoverOnce(
            pageNumber: Int,
            offset: Int,
            limitOverride: Int? = null,
        ): Triple<String, List<JSONObject>, ApifyAccount> {
            val baseInput = buildCampaignInputPayload(
                form = form,
                aiRewrittenQuery = aiRewrittenQuery,
                pageNumber = pageNumber,
                startOffset = offset,
                itemLimitOverride = limitOverride,
            )
            val inputJson = mergeCustomPayload(baseInput, customPayloadOverride)
            for ((index, account) in orderedAccounts.withIndex()) {
                try {
                    if (index > 0) {
                        onActiveAccountSwitched(account.id)
                        failoverNotes.add("Switched to backup Apify account: ${account.label}")
                    }
                    val result = executeActorRun(account.token, actorId, inputJson, maxWaitSeconds = 95)
                    return Triple(result.first, result.second, account)
                } catch (quota: ApifyQuotaException) {
                    Log.w(TAG, "Apify account ${account.label} hit quota limit: ${quota.message}")
                    onAccountOutOfCredits(account.id)
                    failoverNotes.add("${account.label} ran out of credits — failing over.")
                }
            }
            throw Exception("All configured Apify accounts are out of credits. Add or top up an account in Settings.")
        }

        return try {
            val (firstRunId, rawFirst, accountUsed) = runWithFailoverOnce(
                pageNumber = startPage,
                offset = startOffset,
            )
            val firstPartition = partitionFreshItems(rawFirst, knownFingerprints)
            var finalRunId = firstRunId
            var freshItems = firstPartition.freshItems
            var skippedDups = firstPartition.skippedCount

            // Fallback when continuing a search on an Apify Actor that ignores page_number/start and re-returns Page 1:
            // expand fetch window to (startOffset + scrapeLimit) and slice only unseen items beyond previous runs.
            val minAcceptableFresh = minOf(form.scrapeLimit, 3).coerceAtLeast(1)
            if (isContinuation && rawFirst.isNotEmpty() && freshItems.size < minAcceptableFresh) {
                val expandedWindow = (startOffset + form.scrapeLimit + 10).coerceIn(form.scrapeLimit, 150)
                if (expandedWindow > form.scrapeLimit) {
                    val (deepRunId, rawDeep, _) = runWithFailoverOnce(
                        pageNumber = 1,
                        offset = 0,
                        limitOverride = expandedWindow,
                    )
                    val deepPartition = partitionFreshItems(rawDeep, knownFingerprints)
                    if (deepPartition.freshItems.size > freshItems.size) {
                        finalRunId = deepRunId
                        freshItems = deepPartition.freshItems
                        skippedDups = deepPartition.skippedCount
                        failoverNotes.add("Continued past $startOffset previous items via deep window")
                    }
                }
            } else if (isContinuation) {
                failoverNotes.add("Continued from page $startPage (#${startOffset + 1}+)")
            }

            val limitedFresh = freshItems.take(form.scrapeLimit)
            val newFingerprints = limitedFresh.map { ScrapeCursorStore.extractItemFingerprint(it) }
                .filter { it.isNotBlank() }

            val batchAdvance = limitedFresh.size.coerceAtLeast(if (rawFirst.isNotEmpty()) form.scrapeLimit else 0)
            val pagesUsed = ((batchAdvance + form.scrapeLimit.coerceAtLeast(1) - 1) / form.scrapeLimit.coerceAtLeast(1)).coerceAtLeast(1)

            Result.success(
                ApifyRunResult(
                    runId = finalRunId,
                    items = limitedFresh,
                    usedAccountId = accountUsed.id,
                    failoverNotes = failoverNotes.distinct(),
                    nextPage = startPage + pagesUsed,
                    nextOffset = startOffset + limitedFresh.size,
                    newFingerprints = newFingerprints,
                    skippedDuplicateCount = skippedDups,
                    isContinuation = isContinuation,
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal data class FreshPartitionResult(
        val freshItems: List<JSONObject>,
        val skippedCount: Int,
    )

    internal fun partitionFreshItems(
        rawItems: List<JSONObject>,
        alreadySeenFingerprints: Set<String>,
    ): FreshPartitionResult {
        val batchSeen = LinkedHashSet<String>()
        val fresh = mutableListOf<JSONObject>()
        var skipped = 0
        rawItems.forEach { item ->
            val fp = ScrapeCursorStore.extractItemFingerprint(item)
            val isDuplicate = fp.isNotBlank() && (fp in alreadySeenFingerprints || !batchSeen.add(fp))
            if (isDuplicate) {
                skipped++
            } else {
                fresh.add(item)
            }
        }
        return FreshPartitionResult(freshItems = fresh, skippedCount = skipped)
    }

    private fun deduplicateApifyItems(items: List<JSONObject>): List<JSONObject> =
        partitionFreshItems(items, emptySet()).freshItems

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
                val organicItems = mutableListOf<SearchOrganicResult>()

                items.forEach { page ->
                    val organic = page.optJSONArray("organicResults") ?: page.optJSONArray("results")
                    if (organic != null) {
                        val limit = minOf(organic.length(), 5)
                        for (i in 0 until limit) {
                            val res = organic.optJSONObject(i) ?: continue
                            val title = res.safeOptString("title")
                            val desc = res.safeOptString("description").ifBlank { res.safeOptString("snippet") }
                            val email = res.safeOptString("email")
                            val url = res.safeOptString("url").ifBlank { res.safeOptString("link") }
                            organicItems.add(
                                SearchOrganicResult(
                                    title = title,
                                    snippet = desc,
                                    url = url,
                                    email = email,
                                )
                            )
                            snippetBuilder.append(title).append(' ')
                            snippetBuilder.append(desc).append(' ')
                            if (email.isNotBlank()) snippetBuilder.append(email).append(' ')
                            if (url.isNotBlank()) {
                                urls.add(url)
                                snippetBuilder.append(url).append('\n')
                            }
                        }
                    } else {
                        // Flat item schema fallback
                        val title = page.safeOptString("title")
                        val desc = page.safeOptString("description").ifBlank { page.safeOptString("snippet") }
                        val email = page.safeOptString("email")
                        val url = page.safeOptString("url").ifBlank { page.safeOptString("link") }
                        if (title.isNotBlank() || desc.isNotBlank() || url.isNotBlank() || email.isNotBlank()) {
                            organicItems.add(
                                SearchOrganicResult(
                                    title = title,
                                    snippet = desc,
                                    url = url,
                                    email = email,
                                )
                            )
                        }
                        snippetBuilder.append(title).append(' ')
                        snippetBuilder.append(desc).append(' ')
                        if (email.isNotBlank()) snippetBuilder.append(email).append(' ')
                        if (url.isNotBlank()) {
                            urls.add(url)
                            snippetBuilder.append(url).append('\n')
                        }
                    }
                }
                return@withContext Result.success(
                    GoogleSnippetResult(
                        combinedSnippetText = snippetBuilder.toString(),
                        topUrls = urls.distinct().take(5),
                        organicResults = organicItems.take(5),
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
        pageNumber: Int = 1,
        startOffset: Int = 0,
        itemLimitOverride: Int? = null,
    ): JSONObject {
        val titles = aiRewrittenQuery?.trim().orEmpty().ifBlank {
            form.jobTitles.trim().ifBlank { "UI/UX Designer" }
        }
        val location = form.location.trim().ifBlank { "India" }
        val sortParam = if (form.sortBy == SortOption.DATE) "date" else "relevance"
        val linkedInSortType = if (form.sortBy == SortOption.DATE) "date_posted" else "relevance"
        val effectivePage = pageNumber.coerceAtLeast(1)
        val effectiveOffset = startOffset.coerceAtLeast(0)
        val effectiveLimit = (itemLimitOverride ?: form.scrapeLimit).coerceIn(1, 200)

        return when (form.source) {
            JobSourcePlatform.LINKEDIN_POSTS -> {
                val query = when {
                    !aiRewrittenQuery.isNullOrBlank() -> aiRewrittenQuery.trim()
                    form.discoveryMode == com.example.engine.EmailDiscoveryMode.DEEP -> {
                        val targeted = ApifyNormalizer.buildTargetedLinkedInPostQueries(
                            jobTitles = titles,
                            location = location,
                            experience = form.experienceLevel,
                            includeRemoteFreelanceIntern = true,
                            maxQueries = 6,
                        )
                        // Rotate targeted hiring queries cleanly across pagination pages so repeat scrapes hit fresh hiring posts
                        targeted[(effectivePage - 1).coerceAtLeast(0) % targeted.size]
                    }
                    else -> ApifyNormalizer.buildApifyPostSearchQuery(titles, location)
                }
                JSONObject().apply {
                    put("keyword", query)
                    put("keywords", query)
                    put("searchQuery", query)
                    // apimaestro/linkedin-posts-search-scraper-no-cookies uses sort_type, date_filter, page_number & limit
                    put("sort_type", linkedInSortType)
                    put("sortBy", sortParam)
                    form.postDateFilter.apifyValue?.let { put("date_filter", it) }
                    put("page_number", effectivePage)
                    put("page", effectivePage)
                    put("startPage", effectivePage)
                    if (effectiveOffset > 0) put("offset", effectiveOffset)
                    put("maxResults", effectiveLimit)
                    put("limit", effectiveLimit)
                }
            }
            JobSourcePlatform.LINKEDIN_JOBS -> {
                val resolvedLoc = ApifyNormalizer.primarySearchLocation(location)
                val liJobsUrl = ApifyNormalizer.buildLinkedInJobsSearchUrl(titles, location, form.sortBy, effectiveOffset)
                JSONObject().apply {
                    put("title", titles)
                    put("keywords", titles)
                    put("location", resolvedLoc)
                    put("experienceLevel", form.experienceLevel)
                    put("sortBy", sortParam)
                    put("page", effectivePage)
                    if (effectiveOffset > 0) {
                        put("offset", effectiveOffset)
                        put("start", effectiveOffset)
                    }
                    put("rows", effectiveLimit)
                    put("maxItems", effectiveLimit)
                    put("urls", JSONArray().put(liJobsUrl))
                    put("startUrls", JSONArray().put(JSONObject().put("url", liJobsUrl)))
                }
            }
            JobSourcePlatform.NAUKRI_JOBS -> {
                val resolvedLoc = ApifyNormalizer.primarySearchLocation(location)
                val naukriUrl = ApifyNormalizer.buildNaukriSearchUrl(titles, location, form.experienceLevel, form.sortBy, page = effectivePage)
                JSONObject().apply {
                    put("keyword", titles)
                    put("keywords", titles)
                    put("location", resolvedLoc)
                    put("experience", form.experienceLevel)
                    put("sortBy", sortParam)
                    put("page", effectivePage)
                    if (effectiveOffset > 0) put("offset", effectiveOffset)
                    put("maxItems", effectiveLimit)
                    put("limit", effectiveLimit)
                    put("startUrls", JSONArray().put(JSONObject().put("url", naukriUrl)))
                }
            }
            JobSourcePlatform.INDEED_JOBS -> {
                val resolvedLoc = ApifyNormalizer.primarySearchLocation(location)
                val indeedUrl = ApifyNormalizer.buildIndeedSearchUrl(titles, location, form.sortBy, startOffset = effectiveOffset)
                val countryCode = if (ApifyNormalizer.isIndianLocation(location)) "IN" else "US"
                JSONObject().apply {
                    put("position", titles)
                    put("country", countryCode)
                    put("location", resolvedLoc)
                    put("maxItems", effectiveLimit)
                    put("sortBy", sortParam)
                    if (effectiveOffset > 0) put("offset", effectiveOffset)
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

    private fun JSONObject.safeOptString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        val value = optString(key, "").trim()
        return if (value.equals("null", ignoreCase = true) || value.equals("undefined", ignoreCase = true)) "" else value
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
