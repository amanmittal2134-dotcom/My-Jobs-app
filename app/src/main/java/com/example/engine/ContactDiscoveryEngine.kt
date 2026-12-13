package com.example.engine

import com.example.data.ApifyAccount
import com.example.data.CompanyContactCache
import com.example.data.CreditUsageSummary
import com.example.data.EmailDiscoverySource
import com.example.data.ExtraApiKeys
import com.example.data.JobLead
import com.example.data.JobSourcePlatform
import com.example.data.LeadStatus
import com.example.security.NetworkSecurityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

data class EnrichedBatchResult(
    val leads: List<JobLead>,
    val updatedCaches: List<CompanyContactCache>,
    val creditSummary: CreditUsageSummary,
)

/**
 * Credit-Efficient Google Email & Career Page Finder:
 * 1. Regex First (0 Credits) + off-role / experience mismatch pre-filter.
 * 2. Company Deduplication & Caching (0 Credits reuse + duplicate detection).
 * 3. Single Lightweight Snippet Query per unique missing company (top 3-5 snippets only)
 *    via optional Serper.dev API key, Google Custom Search API key, or Apify Google Search fallback,
 *    with optional Hunter.io domain enrichment.
 * 4. Hard Lookup Cap strictly enforced.
 */
class ContactDiscoveryEngine(
    private val apifyService: ApifyService,
) {

    fun parseRawApifyItem(
        item: JSONObject,
        source: JobSourcePlatform,
        apifyRunId: String,
    ): JobLead {
        val rawTitle = firstNonBlank(
            item.optString("title"),
            item.optString("jobTitle"),
            item.optString("positionName"),
            item.optString("role"),
            item.optString("headline"),
        ).ifBlank {
            val postText = firstNonBlank(
                item.optString("text"),
                item.optString("content"),
                item.optString("postText"),
                item.optString("postContent"),
                item.optString("description"),
            )
            postText.lineSequence().firstOrNull { it.isNotBlank() }?.take(90) ?: "Hiring Opportunity"
        }

        val authorObj = item.optJSONObject("author")
        val rawCompany = firstNonBlank(
            item.optString("companyName"),
            item.optString("company"),
            item.optString("organizationName"),
            item.optJSONObject("company")?.optString("name"),
            authorObj?.optString("company"),
        ).ifBlank {
            val headline = authorObj?.optString("headline").orEmpty()
            Regex("""(?:at|@)\s+([A-Z][A-Za-z0-9&.\- ]{1,40})""")
                .find(headline)
                ?.groupValues?.getOrNull(1)
                ?.trim()
                .orEmpty()
        }

        val location = firstNonBlank(
            item.optString("location"),
            item.optString("jobLocation"),
            item.optString("city"),
            item.optString("place"),
        )

        val experience = firstNonBlank(
            item.optString("experience"),
            item.optString("experienceLevel"),
            item.optString("yearsOfExperience"),
        )

        val jobUrl = firstNonBlank(
            item.optString("jobUrl"),
            item.optString("post_url"),
            item.optString("postUrl"),
            item.optString("url"),
            item.optString("linkedinUrl"),
            item.optString("shareUrl"),
            item.optString("link"),
            item.optString("applyUrl"),
        )

        val description = firstNonBlank(
            item.optString("description"),
            item.optString("descriptionText"),
            item.optString("text"),
            item.optString("content"),
            item.optString("postText"),
            item.optString("postContent"),
            item.optString("jobDescription"),
        )

        val structuredSalary = extractStructuredSalaryFromJson(item)
        val salaryText = structuredSalary.ifBlank {
            ApifyNormalizer.extractSalaryText("$rawTitle\n$description")
        }

        val contactName = firstNonBlank(
            item.optString("recruiterName"),
            item.optString("authorName"),
            authorObj?.optString("name"),
            item.optString("posterName"),
        )

        val combinedText = "$rawTitle\n$rawCompany\n$description\n${item.optString("applyUrl")}\n${item.optString("externalApplyLink")}\n$jobUrl"
        val directEmail = firstNonBlank(
            item.optString("contactEmail"),
            item.optString("email"),
            ApifyNormalizer.extractBestEmail(combinedText)
        ).lowercase()

        val directPhone = firstNonBlank(
            item.optString("contactPhone"),
            item.optString("phone"),
            item.optString("phoneNumber"),
            item.optString("mobile"),
            item.optString("whatsapp"),
            ApifyNormalizer.extractBestPhoneNumber(combinedText),
        )

        val applyFallback = firstNonBlank(
            item.optString("externalApplyLink"),
            item.optString("applyUrl"),
            jobUrl,
        )
        val careerUrl = ApifyNormalizer.extractCareerUrl(combinedText, applyFallback)
        val applicationLink = ApifyNormalizer.extractApplicationOrForumUrl(combinedText, applyFallback)
        val skills = ApifyNormalizer.extractSkills("$rawTitle $description")
        val normalizedComp = ApifyNormalizer.normalizeCompanyName(rawCompany)

        return JobLead(
            jobTitle = rawTitle.take(280),
            companyName = rawCompany.take(180),
            normalizedCompany = normalizedComp,
            location = location.take(180),
            experience = experience.take(90),
            salaryText = salaryText.take(120),
            jobUrl = jobUrl.take(950),
            contactName = contactName.take(140),
            contactEmail = directEmail.take(240),
            contactPhone = directPhone.take(40),
            careerUrl = careerUrl.take(950),
            applicationLink = applicationLink.take(950),
            detectedSkills = skills,
            jobDescription = description.take(14_000),
            sourcePlatform = source.name,
            emailSource = if (directEmail.isNotBlank()) EmailDiscoverySource.TEXT.name else EmailDiscoverySource.NONE.name,
            status = when {
                directEmail.isNotBlank() -> LeadStatus.READY.name
                careerUrl.isNotBlank() || applicationLink.isNotBlank() -> LeadStatus.CAREER_PAGE.name
                else -> LeadStatus.NO_EMAIL.name
            },
            apifyRunId = apifyRunId,
        )
    }

    private fun extractStructuredSalaryFromJson(item: JSONObject): String {
        val rawStr = firstNonBlank(
            item.optString("salary"),
            item.optString("salaryRange"),
            item.optString("ctc"),
            item.optString("compensation"),
            item.optString("pay"),
            item.optString("stipend"),
        )
        if (rawStr.isNotBlank() &&
            !rawStr.startsWith("{") &&
            !rawStr.equals("Not Disclosed", ignoreCase = true) &&
            !rawStr.equals("Not specified", ignoreCase = true)
        ) {
            return rawStr.trim()
        }
        val salaryObj = item.optJSONObject("salary")
            ?: item.optJSONObject("salaryInfo")
            ?: item.optJSONObject("baseSalary")
            ?: return ""
        val minVal = salaryObj.optString("min").ifBlank { salaryObj.optString("minValue") }
        val maxVal = salaryObj.optString("max").ifBlank { salaryObj.optString("maxValue") }
        val currency = salaryObj.optString("currency").ifBlank { salaryObj.optString("currencyCode") }
        val period = salaryObj.optString("unitText").ifBlank { salaryObj.optString("period") }
        return listOfNotNull(
            currency.takeIf { it.isNotBlank() },
            when {
                minVal.isNotBlank() && maxVal.isNotBlank() -> "$minVal - $maxVal"
                minVal.isNotBlank() -> minVal
                maxVal.isNotBlank() -> maxVal
                else -> null
            },
            period.takeIf { it.isNotBlank() },
        ).joinToString(" ").trim()
    }

    suspend fun enrichLeadsCreditEfficiently(
        rawLeads: List<JobLead>,
        existingLeads: List<JobLead>,
        existingCache: List<CompanyContactCache>,
        targetTitles: String,
        targetExperience: String,
        maxGoogleLookups: Int,
        apifyAccounts: List<ApifyAccount>,
        googleActorId: String,
        sourceLabel: String,
        applyRelevanceFilter: Boolean,
        extraApiKeys: ExtraApiKeys = ExtraApiKeys(),
        strictDuplicateGuard: Boolean = true,
        onAccountOutOfCredits: suspend (String) -> Unit,
        onActiveAccountSwitched: suspend (String) -> Unit,
    ): EnrichedBatchResult {
        val cacheByNorm = existingCache.associateBy { it.normalizedCompany }.toMutableMap()
        val emailedCompanies = existingLeads
            .filter {
                it.statusEnum in setOf(
                    LeadStatus.SENT,
                    LeadStatus.REPLIED,
                    LeadStatus.APPLIED_MANUAL,
                    LeadStatus.INTERVIEWING,
                    LeadStatus.OFFER,
                    LeadStatus.REJECTED,
                )
            }
            .mapNotNull { it.normalizedCompany.takeIf { c -> c.isNotBlank() } }
            .toSet()
        val emailedAddresses = existingLeads
            .filter { it.statusEnum in setOf(LeadStatus.SENT, LeadStatus.REPLIED) }
            .mapNotNull { it.contactEmail.lowercase().takeIf { e -> e.isNotBlank() } }
            .toSet()

        var emailsFoundFree = 0
        var googleLookupsUsed = 0
        var careerPagesFound = 0
        val newOrUpdatedCaches = mutableListOf<CompanyContactCache>()

        // Phase 1 & 2: Regex-first + Relevance Pre-Filter + Cache/Duplicate Resolution (0 Credits)
        val stage1 = rawLeads.map { lead ->
            if (applyRelevanceFilter && !ApifyNormalizer.isRelevantForCampaign(
                    lead.jobTitle, lead.jobDescription, lead.experience, targetTitles, targetExperience
                )
            ) {
                return@map lead.copy(status = LeadStatus.FILTERED.name)
            }

            // Already found email via text regex (0 credits)
            if (lead.contactEmail.isNotBlank()) {
                val isDup = strictDuplicateGuard && (
                    lead.contactEmail.lowercase() in emailedAddresses ||
                        (lead.normalizedCompany.isNotBlank() && lead.normalizedCompany in emailedCompanies)
                    )
                if (!isDup) emailsFoundFree++
                if (lead.normalizedCompany.isNotBlank()) {
                    val cached = CompanyContactCache(
                        companyName = lead.companyName,
                        normalizedCompany = lead.normalizedCompany,
                        contactEmail = lead.contactEmail,
                        careerUrl = lead.careerUrl,
                        emailSource = EmailDiscoverySource.TEXT.name,
                    )
                    cacheByNorm[lead.normalizedCompany] = cached
                    newOrUpdatedCaches.add(cached)
                }
                return@map lead.copy(
                    emailSource = EmailDiscoverySource.TEXT.name,
                    status = if (isDup) LeadStatus.DUPLICATE.name else LeadStatus.READY.name
                )
            }

            // Check Company Contact Cache (0 credits)
            val norm = lead.normalizedCompany
            if (norm.isNotBlank()) {
                val cached = cacheByNorm[norm]
                if (cached != null) {
                    if (cached.contactEmail.isNotBlank()) {
                        val isDup = strictDuplicateGuard && (
                            cached.contactEmail.lowercase() in emailedAddresses ||
                                norm in emailedCompanies || cached.emailedCount > 0L
                            )
                        if (!isDup) emailsFoundFree++
                        return@map lead.copy(
                            contactEmail = cached.contactEmail,
                            careerUrl = lead.careerUrl.ifBlank { cached.careerUrl },
                            emailSource = EmailDiscoverySource.CACHE.name,
                            status = if (isDup) LeadStatus.DUPLICATE.name else LeadStatus.READY.name,
                        )
                    } else if (cached.careerUrl.isNotBlank() && lead.careerUrl.isBlank()) {
                        careerPagesFound++
                        return@map lead.copy(
                            careerUrl = cached.careerUrl,
                            status = LeadStatus.CAREER_PAGE.name,
                        )
                    }
                }
            }

            if (lead.careerUrl.isNotBlank()) {
                careerPagesFound++
                lead.copy(status = LeadStatus.CAREER_PAGE.name)
            } else {
                lead
            }
        }

        // Phase 3 & 4: Deduplicate unique missing companies & run at most 1 Google snippet query each up to hard cap
        val missingCompanies = stage1
            .filter {
                it.statusEnum in setOf(LeadStatus.NO_EMAIL, LeadStatus.CAREER_PAGE) &&
                    it.contactEmail.isBlank() &&
                    it.normalizedCompany.isNotBlank() &&
                    (!strictDuplicateGuard || it.normalizedCompany !in emailedCompanies)
            }
            .distinctBy { it.normalizedCompany }

        val googleResultsByNorm = mutableMapOf<String, Pair<String, String>>() // norm -> (email, careerUrl)
        val hasSerper = extraApiKeys.serperApiKey.isNotBlank()
        val hasGoogleCse = extraApiKeys.googleCseApiKey.isNotBlank() && extraApiKeys.googleCseCx.isNotBlank()
        val hasAvailableApify = apifyAccounts.any { it.token.isNotBlank() && !it.outOfCredits }
        val hasAnyLookupProvider = hasSerper || hasGoogleCse || hasAvailableApify

        if (hasAnyLookupProvider && maxGoogleLookups > 0) {
            for (candidate in missingCompanies) {
                if (googleLookupsUsed >= maxGoogleLookups) break
                val query = ApifyNormalizer.buildCompanyGoogleQuery(candidate.companyName)

                val snippetResult: Result<GoogleSnippetResult> = when {
                    hasSerper -> querySerperSnippets(extraApiKeys.serperApiKey.trim(), query)
                    hasGoogleCse -> queryGoogleCseSnippets(
                        apiKey = extraApiKeys.googleCseApiKey.trim(),
                        cx = extraApiKeys.googleCseCx.trim(),
                        query = query,
                    )
                    else -> apifyService.runGoogleSnippetLookupWithFailover(
                        accounts = apifyAccounts,
                        rawGoogleActorId = googleActorId,
                        query = query,
                        onAccountOutOfCredits = onAccountOutOfCredits,
                        onActiveAccountSwitched = onActiveAccountSwitched,
                    )
                }

                googleLookupsUsed++
                snippetResult.onSuccess { snippet ->
                    var email = ApifyNormalizer.extractBestEmail(snippet.combinedSnippetText)
                    val career = ApifyNormalizer.extractCareerUrl(
                        snippet.combinedSnippetText,
                        snippet.topUrls.firstOrNull { u ->
                            val l = u.lowercase()
                            "career" in l || "jobs" in l || "greenhouse" in l || "lever.co" in l
                        }.orEmpty()
                    )

                    // Optional Hunter.io enrichment if user supplied Hunter API key and email is still blank
                    if (email.isBlank() && extraApiKeys.hunterApiKey.isNotBlank()) {
                        val candidateUrl = career.ifBlank { snippet.topUrls.firstOrNull().orEmpty() }
                        val domain = extractCompanyDomain(candidateUrl)
                        if (domain.isNotBlank()) {
                            email = queryHunterDomainEmail(extraApiKeys.hunterApiKey.trim(), domain)
                        }
                    }

                    googleResultsByNorm[candidate.normalizedCompany] = email to career
                    if (email.isNotBlank() || career.isNotBlank()) {
                        val cacheEntry = CompanyContactCache(
                            companyName = candidate.companyName,
                            normalizedCompany = candidate.normalizedCompany,
                            contactEmail = email,
                            careerUrl = career,
                            emailSource = if (email.isNotBlank()) EmailDiscoverySource.GOOGLE.name else EmailDiscoverySource.NONE.name,
                        )
                        cacheByNorm[candidate.normalizedCompany] = cacheEntry
                        newOrUpdatedCaches.add(cacheEntry)
                    }
                }
            }
        }

        // Apply discovered Google results back across all deduplicated leads for those companies
        val finalLeads = stage1.map { lead ->
            if (lead.contactEmail.isNotBlank() || lead.statusEnum == LeadStatus.FILTERED || lead.statusEnum == LeadStatus.DUPLICATE) {
                return@map lead
            }
            val found = googleResultsByNorm[lead.normalizedCompany] ?: return@map lead
            val (foundEmail, foundCareer) = found
            when {
                foundEmail.isNotBlank() -> {
                    val isDup = strictDuplicateGuard && foundEmail.lowercase() in emailedAddresses
                    lead.copy(
                        contactEmail = foundEmail,
                        careerUrl = lead.careerUrl.ifBlank { foundCareer },
                        emailSource = EmailDiscoverySource.GOOGLE.name,
                        status = if (isDup) LeadStatus.DUPLICATE.name else LeadStatus.READY.name,
                    )
                }
                foundCareer.isNotBlank() -> {
                    if (lead.careerUrl.isBlank()) careerPagesFound++
                    lead.copy(
                        careerUrl = lead.careerUrl.ifBlank { foundCareer },
                        status = LeadStatus.CAREER_PAGE.name,
                    )
                }
                else -> lead
            }
        }

        val providerTag = when {
            hasSerper -> "Serper.dev"
            hasGoogleCse -> "Google CSE"
            hasAvailableApify -> "Apify Google"
            else -> "None"
        }

        val summary = CreditUsageSummary(
            jobsScraped = rawLeads.size,
            emailsFoundFree = emailsFoundFree,
            googleLookupsUsed = googleLookupsUsed,
            googleLookupCap = maxGoogleLookups,
            careerPagesFound = careerPagesFound,
            sourceLabel = sourceLabel,
            note = if (!hasAnyLookupProvider && missingCompanies.isNotEmpty() && maxGoogleLookups > 0) {
                "Connect an Apify, Serper.dev, or Google CSE API key in API Keys Hub to look up missing emails."
            } else {
                "Deduplicated ${missingCompanies.size} unique companies ($providerTag)."
            }
        )

        return EnrichedBatchResult(
            leads = finalLeads,
            updatedCaches = newOrUpdatedCaches.distinctBy { it.normalizedCompany },
            creditSummary = summary,
        )
    }

    suspend fun testSerperApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        if (clean.isBlank()) return@withContext Result.failure(IllegalArgumentException("Enter a Serper.dev API key first."))
        querySerperSnippets(clean, "\"careers@\" hiring").map {
            "Serper.dev verified (${it.topUrls.size} live snippets returned)."
        }
    }

    suspend fun testWebhook(webhookUrl: String, webhookSecret: String, eventName: String = "relaydesk.test"): Result<String> =
        withContext(Dispatchers.IO) {
            val cleanUrl = webhookUrl.trim()
            val validUri = NetworkSecurityValidator.validatePublicHttpsUrl(cleanUrl).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            val conn = (validUri.toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = false
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                val safeSecret = NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(webhookSecret)
                if (safeSecret.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $safeSecret")
                }
            }
            try {
                val payload = JSONObject().apply {
                    put("event", eventName)
                    put("app", "RelayDesk")
                    put("timestampMs", System.currentTimeMillis())
                }.toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code in 200..299) {
                    Result.success("Webhook responded HTTP $code.")
                } else {
                    Result.failure(Exception("Webhook returned HTTP $code."))
                }
            } catch (e: Exception) {
                Result.failure(Exception(NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "Webhook request failed.")))
            } finally {
                conn.disconnect()
            }
        }

    private suspend fun querySerperSnippets(apiKey: String, query: String): Result<GoogleSnippetResult> =
        withContext(Dispatchers.IO) {
            val conn = (URL("https://google.serper.dev/search").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                doOutput = true
                setRequestProperty("X-API-KEY", NetworkSecurityValidator.sanitizeHeaderOrProtocolValue(apiKey))
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                val payload = JSONObject().apply {
                    put("q", query)
                    put("num", 5)
                }.toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.readText().orEmpty()
                if (code !in 200..299) {
                    return@withContext Result.failure(Exception("Serper API error (HTTP $code)."))
                }
                val root = JSONObject(body)
                val organic = root.optJSONArray("organic")
                val textBuilder = StringBuilder()
                val urls = mutableListOf<String>()
                if (organic != null) {
                    for (i in 0 until minOf(organic.length(), 5)) {
                        val o = organic.optJSONObject(i) ?: continue
                        val link = o.optString("link")
                        if (link.isNotBlank()) urls.add(link)
                        textBuilder.append(o.optString("title")).append(' ')
                        textBuilder.append(o.optString("snippet")).append(' ')
                        textBuilder.append(link).append('\n')
                    }
                }
                Result.success(GoogleSnippetResult(textBuilder.toString(), urls))
            } catch (e: Exception) {
                Result.failure(Exception(NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "Serper lookup failed.")))
            } finally {
                conn.disconnect()
            }
        }

    private suspend fun queryGoogleCseSnippets(
        apiKey: String,
        cx: String,
        query: String,
    ): Result<GoogleSnippetResult> = withContext(Dispatchers.IO) {
        val encodedQ = URLEncoder.encode(query, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val encodedCx = URLEncoder.encode(cx, "UTF-8")
        val endpoint = "https://www.googleapis.com/customsearch/v1?key=$encodedKey&cx=$encodedCx&num=5&q=$encodedQ"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            instanceFollowRedirects = false
        }
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) {
                return@withContext Result.failure(Exception("Google CSE error (HTTP $code)."))
            }
            val root = JSONObject(body)
            val items = root.optJSONArray("items")
            val textBuilder = StringBuilder()
            val urls = mutableListOf<String>()
            if (items != null) {
                for (i in 0 until minOf(items.length(), 5)) {
                    val o = items.optJSONObject(i) ?: continue
                    val link = o.optString("link")
                    if (link.isNotBlank()) urls.add(link)
                    textBuilder.append(o.optString("title")).append(' ')
                    textBuilder.append(o.optString("snippet")).append(' ')
                    textBuilder.append(link).append('\n')
                }
            }
            Result.success(GoogleSnippetResult(textBuilder.toString(), urls))
        } catch (e: Exception) {
            Result.failure(Exception(NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "Google CSE lookup failed.")))
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun queryHunterDomainEmail(apiKey: String, domain: String): String =
        withContext(Dispatchers.IO) {
            val encodedDomain = URLEncoder.encode(domain, "UTF-8")
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val endpoint = "https://api.hunter.io/v2/domain-search?domain=$encodedDomain&limit=3&api_key=$encodedKey"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = false
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext ""
                val body = conn.inputStream?.bufferedReader()?.readText().orEmpty()
                val emails = JSONObject(body).optJSONObject("data")?.optJSONArray("emails") ?: return@withContext ""
                val found = (0 until emails.length()).mapNotNull { idx ->
                    emails.optJSONObject(idx)?.optString("value")?.takeIf { it.contains("@") }
                }
                ApifyNormalizer.extractBestEmail(found.joinToString("\n"))
            } catch (_: Exception) {
                ""
            } finally {
                conn.disconnect()
            }
        }

    private fun extractCompanyDomain(url: String): String {
        if (url.isBlank()) return ""
        return runCatching {
            val host = URI(url).host.orEmpty().lowercase().removePrefix("www.")
            val blocked = setOf("linkedin.com", "naukri.com", "indeed.com", "glassdoor.com", "greenhouse.io", "lever.co", "ashbyhq.com")
            if (blocked.any { host == it || host.endsWith(".$it") }) "" else host
        }.getOrDefault("")
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
}
