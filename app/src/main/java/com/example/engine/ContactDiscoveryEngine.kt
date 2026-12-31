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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class EnrichedBatchResult(
    val leads: List<JobLead>,
    val updatedCaches: List<CompanyContactCache>,
    val creditSummary: CreditUsageSummary,
    val progressStats: DiscoveryProgressStats = DiscoveryProgressStats(),
)

/**
 * Multi-Stage, Credit-Efficient Recruitment Email Discovery Engine:
 *
 * STEP 1 — Simultaneous local extraction across 20+ Apify JSON fields, HTML, mailto, entities & obfuscations (0 credits).
 * STEP 2 — Existing company contact cache with 30-day success TTL, 7-day failure TTL & domain dedup (0 credits).
 * STEP 3 — External application page inspection (public HTML, SSRF-safe redirects).
 * STEP 4 — Official company website discovery & domain-to-company verification.
 * STEP 5 — Official careers/contact page discovery honoring robots.txt & per-host rate limits.
 * STEP 6 — Search engine enrichment (Serper.dev -> Google CSE -> Apify Google Search) with targeted queries & backoff.
 * STEP 7 — Optional Hunter.io domain search & email verification (only when user supplies Hunter API key).
 * STEP 8 — Application fallback (never discards relevant jobs without email).
 */
class ContactDiscoveryEngine(
    private val apifyService: ApifyService,
    private val webCrawler: WebEmailCrawler = WebEmailCrawler(),
) {

    fun parseRawApifyItem(
        item: JSONObject,
        source: JobSourcePlatform,
        apifyRunId: String,
    ): JobLead {
        val nowMs = System.currentTimeMillis()
        val authorObj = item.optJSONObject("author")
            ?: item.optJSONObject("poster")
            ?: item.optJSONObject("recruiter")
            ?: item.optJSONObject("hiringManager")
        val companyObj = item.optJSONObject("company")
            ?: item.optJSONObject("hiringOrganization")
        val resharedObj = item.optJSONObject("resharedPost")
            ?: item.optJSONObject("sharedPost")
            ?: item.optJSONObject("quotedPost")
            ?: item.optJSONObject("article")

        // Prefer HTML-cleaned text for human display, while keeping raw HTML/all fields for email extraction
        val displayDescriptionRaw = firstNonBlank(
            item.safeOptString("description"),
            item.safeOptString("descriptionText"),
            item.safeOptString("jobDescriptionText"),
            item.safeOptString("job_description"),
            item.safeOptString("jobDescription"),
            item.safeOptString("text"),
            item.safeOptString("content"),
            item.safeOptString("postText"),
            item.safeOptString("post_text"),
            item.safeOptString("postContent"),
            item.safeOptString("commentary"),
            item.safeOptString("caption"),
            item.safeOptString("message"),
            item.safeOptString("summary"),
            item.safeOptString("fullText"),
            item.safeOptString("body"),
            item.safeOptString("descriptionHtml"),
            item.safeOptString("descriptionHTML"),
            item.safeOptString("jobDescriptionHtml"),
            item.safeOptString("htmlDescription"),
            resharedObj?.safeOptString("text"),
            resharedObj?.safeOptString("description"),
            resharedObj?.safeOptString("content"),
        )
        val cleanDescription = if ('<' in displayDescriptionRaw && '>' in displayDescriptionRaw) {
            EmailContentSanitizer.cleanHtmlToReadableText(displayDescriptionRaw).ifBlank { displayDescriptionRaw }
        } else {
            displayDescriptionRaw
        }

        val rawTitle = firstNonBlank(
            item.safeOptString("title"),
            item.safeOptString("jobTitle"),
            item.safeOptString("positionName"),
            item.safeOptString("role"),
            item.safeOptString("headline"),
        ).ifBlank {
            cleanDescription.lineSequence().firstOrNull { it.isNotBlank() }?.take(90) ?: "Hiring Opportunity"
        }

        val rawCompany = firstNonBlank(
            item.safeOptString("companyName"),
            item.safeOptString("company_name"),
            item.safeOptString("company"),
            item.safeOptString("organizationName"),
            companyObj?.safeOptString("name"),
            authorObj?.safeOptString("company"),
            item.optJSONObject("jobPoster")?.safeOptString("company"),
            item.optJSONObject("recruiter")?.safeOptString("company"),
        ).ifBlank {
            val headline = firstNonBlank(
                authorObj?.safeOptString("headline"),
                item.optJSONObject("recruiter")?.safeOptString("headline"),
                item.optJSONObject("jobPoster")?.safeOptString("headline"),
            )
            Regex("""(?:at|@)\s+([A-Z][A-Za-z0-9&.\- ]{1,40})""")
                .find(headline)
                ?.groupValues?.getOrNull(1)
                ?.trim()
                .orEmpty()
        }.ifBlank {
            ApifyNormalizer.extractCompanyFromPostText("$rawTitle\n$cleanDescription")
        }

        val location = firstNonBlank(
            item.safeOptString("location"),
            item.safeOptString("jobLocation"),
            item.safeOptString("city"),
            item.safeOptString("place"),
        )

        val experience = firstNonBlank(
            item.safeOptString("experience"),
            item.safeOptString("experienceLevel"),
            item.safeOptString("yearsOfExperience"),
        )

        val jobUrl = firstNonBlank(
            item.safeOptString("jobUrl"),
            item.safeOptString("post_url"),
            item.safeOptString("postUrl"),
            item.safeOptString("url"),
            item.safeOptString("linkedinUrl"),
            item.safeOptString("shareUrl"),
            item.safeOptString("link"),
            item.safeOptString("applyUrl"),
        )

        val applyFallback = firstNonBlank(
            item.safeOptString("externalApplyLink"),
            item.safeOptString("applyUrl"),
            jobUrl,
        )

        val companyWebsiteCandidate = firstNonBlank(
            item.safeOptString("companyWebsite"),
            item.safeOptString("companyUrl"),
            item.safeOptString("companyDomain"),
            item.safeOptString("website"),
            companyObj?.safeOptString("website"),
            companyObj?.safeOptString("url"),
            companyObj?.safeOptString("sameAs"),
        )
        val verifiedDomainMatch = if (companyWebsiteCandidate.isNotBlank()) {
            EmailExtractorAndRanker.verifyDomainMatchesCompany(companyWebsiteCandidate, rawCompany)
        } else null
        val companyWebsite = if (verifiedDomainMatch?.matchedCompany == true) {
            verifiedDomainMatch.websiteUrl
        } else ""
        val verifiedDomain = if (verifiedDomainMatch?.matchedCompany == true) {
            verifiedDomainMatch.domain
        } else ""

        // Phase 2: Simultaneous extraction & quality ranking across ALL nested Apify fields
        val itemMap = jsonObjectToMap(item, depth = 0, maxDepth = 4)
        val rankedCandidates = EmailExtractorAndRanker.extractRankedEmailsFromMap(
            item = itemMap,
            companyName = rawCompany,
            sourceUrl = jobUrl.ifBlank { applyFallback },
            verifiedDomain = verifiedDomain,
        )
        val bestCandidate = EmailExtractorAndRanker.pickBestCandidate(rankedCandidates)
        val directEmail = bestCandidate?.email.orEmpty()

        val allTextForFallback = buildString {
            append(rawTitle).append('\n')
            append(rawCompany).append('\n')
            append(displayDescriptionRaw).append('\n')
            append(cleanDescription).append('\n')
            append(item.safeOptString("descriptionHtml")).append('\n')
            append(item.safeOptString("descriptionHTML")).append('\n')
            append(item.safeOptString("jobDescriptionHtml")).append('\n')
            append(item.safeOptString("applyUrl")).append('\n')
            append(item.safeOptString("externalApplyLink")).append('\n')
            append(jobUrl).append('\n')
        }

        val structuredSalary = extractStructuredSalaryFromJson(item)
        val salaryText = structuredSalary.ifBlank {
            ApifyNormalizer.extractSalaryText("$rawTitle\n$cleanDescription")
        }

        val contactName = firstNonBlank(
            item.safeOptString("recruiterName"),
            item.safeOptString("authorName"),
            authorObj?.safeOptString("name"),
            authorObj?.safeOptString("fullName"),
            item.optJSONObject("jobPoster")?.safeOptString("name"),
            item.optJSONObject("hiringManager")?.safeOptString("name"),
            item.safeOptString("posterName"),
        )

        val directPhone = firstNonBlank(
            item.safeOptString("contactPhone"),
            item.safeOptString("phone"),
            item.safeOptString("phoneNumber"),
            item.safeOptString("mobile"),
            item.safeOptString("whatsapp"),
            ApifyNormalizer.extractBestPhoneNumber(allTextForFallback),
        )

        val careerUrl = ApifyNormalizer.extractCareerUrl(allTextForFallback, applyFallback)
        val applicationLink = ApifyNormalizer.extractApplicationOrForumUrl(allTextForFallback, applyFallback)
        val skills = ApifyNormalizer.extractSkills("$rawTitle $cleanDescription")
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
            companyWebsite = companyWebsite.take(450),
            detectedSkills = skills,
            jobDescription = cleanDescription.take(14_000),
            sourcePlatform = source.name,
            emailSource = if (directEmail.isNotBlank()) EmailDiscoverySource.TEXT.name else EmailDiscoverySource.NONE.name,
            emailValidationStatus = if (bestCandidate != null) {
                bestCandidate.validationStatus.name
            } else {
                EmailValidationStatus.NO_EMAIL_FOUND.name
            },
            emailConfidenceScore = bestCandidate?.score ?: 0,
            emailSourceUrl = bestCandidate?.sourceUrl?.ifBlank { jobUrl.ifBlank { applyFallback } }.orEmpty().take(950),
            emailSourceField = bestCandidate?.sourceField.orEmpty().take(120),
            contactNeedsReview = bestCandidate?.needsManualReview ?: false,
            contactReviewReason = bestCandidate?.reviewReason.orEmpty().take(300),
            contactApprovalStatus = when {
                bestCandidate?.needsManualReview == true -> ApprovalStatus.NEEDS_REVIEW.name
                else -> ApprovalStatus.PENDING.name
            },
            applicationApprovalStatus = ApprovalStatus.PENDING.name,
            lastEmailCheckedAtMs = if (directEmail.isNotBlank()) nowMs else 0L,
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
            item.safeOptString("salary"),
            item.safeOptString("salaryRange"),
            item.safeOptString("ctc"),
            item.safeOptString("compensation"),
            item.safeOptString("pay"),
            item.safeOptString("stipend"),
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
        val minVal = salaryObj.safeOptString("min").ifBlank { salaryObj.safeOptString("minValue") }
        val maxVal = salaryObj.safeOptString("max").ifBlank { salaryObj.safeOptString("maxValue") }
        val currency = salaryObj.safeOptString("currency").ifBlank { salaryObj.safeOptString("currencyCode") }
        val period = salaryObj.safeOptString("unitText").ifBlank { salaryObj.safeOptString("period") }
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

    private data class CompanyDiscoveryOutcome(
        val email: String = "",
        val careerUrl: String = "",
        val websiteUrl: String = "",
        val domain: String = "",
        val source: EmailDiscoverySource = EmailDiscoverySource.NONE,
        val sourceUrl: String = "",
        val sourceField: String = "",
        val confidenceScore: Int = 0,
        val validationStatus: EmailValidationStatus = EmailValidationStatus.NO_EMAIL_FOUND,
        val needsManualReview: Boolean = false,
        val reviewReason: String = "",
        val validationCheckedAtMs: Long = 0L,
        val failed: Boolean = false,
        val networkError: Boolean = false,
        val failureReason: String = "",
    )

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
        discoveryMode: EmailDiscoveryMode = EmailDiscoveryMode.BALANCED,
        retryFailedCache: Boolean = false,
        refreshExpiredCache: Boolean = false,
        forceRefresh: Boolean = false,
        onProgress: ((DiscoveryProgressStats) -> Unit)? = null,
        onAccountOutOfCredits: suspend (String) -> Unit,
        onActiveAccountSwitched: suspend (String) -> Unit,
    ): EnrichedBatchResult {
        val nowMs = System.currentTimeMillis()
        val cacheByNorm = existingCache
            .filter { it.normalizedCompany.isNotBlank() }
            .associateBy { it.normalizedCompany }
            .toMutableMap()
        val cacheByDomain = existingCache
            .filter { it.companyDomain.isNotBlank() }
            .associateBy { it.companyDomain.lowercase() }
            .toMutableMap()

        val terminalApplicationStatuses = setOf(
            LeadStatus.SENT,
            LeadStatus.REPLIED,
            LeadStatus.APPLIED_MANUAL,
            LeadStatus.INTERVIEWING,
            LeadStatus.OFFER,
            LeadStatus.REJECTED,
        )
        val emailedCompanies = existingLeads
            .filter { it.statusEnum in terminalApplicationStatuses }
            .mapNotNull { it.normalizedCompany.takeIf { c -> c.isNotBlank() } }
            .toSet()
        val emailedAddresses = existingLeads
            .filter { it.statusEnum in setOf(LeadStatus.SENT, LeadStatus.REPLIED) }
            .mapNotNull { it.contactEmail.lowercase().takeIf { e -> e.isNotBlank() } }
            .toSet()

        val stateMutex = Mutex()
        var directEmailsFound = 0
        var websiteEmailsFound = 0
        var searchEngineEmailsFound = 0
        var cachedContactsReused = 0
        var uniqueCompaniesSearched = 0
        var careerPagesFound = 0
        var applicationLinksFound = 0
        var failedSearches = 0
        var processedCount = 0
        var firstLookupError = ""
        val effectiveBudget = if (discoveryMode.allowSearchApi) maxGoogleLookups.coerceAtLeast(0) else 0
        val budgetTracker = BillableBudgetTracker(effectiveBudget)
        val newOrUpdatedCaches = mutableListOf<CompanyContactCache>()
        val previousEmailsByLeadKey = mutableMapOf<String, String>()
        val forceRefreshKeys = mutableSetOf<String>()

        fun leadKey(lead: JobLead): String =
            lead.id.ifBlank { "${lead.normalizedCompany}|${lead.jobUrl}|${lead.jobTitle}" }

        fun snapshotStats(stage: String, relevantCount: Int, totalToProcess: Int, cancelled: Boolean = false) =
            DiscoveryProgressStats(
                isRunning = !cancelled && stage != "Completed",
                isCancelled = cancelled,
                currentStage = stage,
                mode = discoveryMode,
                totalScraped = rawLeads.size,
                relevantJobs = relevantCount,
                directEmailsFound = directEmailsFound,
                websiteEmailsFound = websiteEmailsFound,
                searchEngineEmailsFound = searchEngineEmailsFound,
                cachedContactsReused = cachedContactsReused,
                uniqueCompaniesSearched = uniqueCompaniesSearched,
                applicationLinksFound = applicationLinksFound,
                failedSearches = failedSearches,
                searchCallsUsed = budgetTracker.usedCount(),
                searchBudgetCap = budgetTracker.effectiveLimit(),
                processedCount = processedCount,
                totalToProcess = totalToProcess,
                lastError = firstLookupError,
            )

        // STEP 1 & STEP 2: Relevance pre-filter, contextual local extraction & TTL-aware DB cache resolution (0 credits)
        val stage1 = rawLeads.map { lead ->
            // Never overwrite manually edited contacts
            if (lead.manualContactEdited && lead.contactEmail.isNotBlank()) {
                return@map lead
            }

            if (applyRelevanceFilter && !ApifyNormalizer.isRelevantForCampaign(
                    lead.jobTitle, lead.jobDescription, lead.experience, targetTitles, targetExperience
                )
            ) {
                return@map lead.copy(status = LeadStatus.FILTERED.name)
            }

            if (lead.bestExternalLink.isNotBlank()) applicationLinksFound++

            val prevEmail = lead.contactEmail.trim().lowercase()
            if (prevEmail.isNotBlank()) {
                previousEmailsByLeadKey[leadKey(lead)] = prevEmail
            }

            val norm = lead.normalizedCompany
            val leadDomain = EmailExtractorAndRanker.extractOfficialDomain(
                lead.companyWebsite.ifBlank { lead.careerUrl.ifBlank { lead.applicationLink } }
            )
            val cached = cacheByNorm[norm] ?: if (leadDomain.isNotBlank()) cacheByDomain[leadDomain] else null
            val cacheExpired = if (cached != null) {
                DiscoveryCachePolicy.isExpired(
                    expiresAtMs = cached.expiresAtMs,
                    lastCheckedAtMs = cached.lastCheckedAtMs.takeIf { it > 0L } ?: (cached.updatedAt?.toDate()?.time ?: 0L),
                    foundUsefulContact = cached.contactEmail.isNotBlank() || cached.careerUrl.isNotBlank(),
                    nowMs = nowMs,
                )
            } else true

            val mustForceRediscover = forceRefresh || (refreshExpiredCache && prevEmail.isNotBlank() && cacheExpired)
            if (mustForceRediscover) {
                // Force fresh check against original source, website, and search providers (bypass stored/cached email)
                forceRefreshKeys.add(leadKey(lead))
                return@map lead.copy(
                    previousContactEmail = prevEmail.ifBlank { lead.previousContactEmail },
                    contactEmail = "",
                    emailValidationStatus = EmailValidationStatus.UNVERIFIED.name,
                    discoveryFailed = false,
                    discoveryFailureReason = "",
                )
            }

            // Step 1: Validate & use direct email already extracted from Apify JSON
            if (lead.contactEmail.isNotBlank()) {
                val valResult = EmailExtractorAndRanker.validateEmailSyntaxAndDomain(lead.contactEmail)
                val isNonRecruit = ContextualEmailClassifier.isNonRecruitmentLocalPart(valResult.email)
                if (valResult.syntaxValid && valResult.domainValid && !valResult.disposable && !isNonRecruit) {
                    val isDup = strictDuplicateGuard && (
                        valResult.email in emailedAddresses ||
                            (lead.normalizedCompany.isNotBlank() && lead.normalizedCompany in emailedCompanies)
                        )
                    if (!isDup) directEmailsFound++
                    val domain = EmailExtractorAndRanker.extractOfficialDomain(lead.companyWebsite.ifBlank { lead.careerUrl })
                    if (lead.normalizedCompany.isNotBlank() && !lead.contactNeedsReview) {
                        val newCache = CompanyContactCache(
                            companyName = lead.companyName,
                            normalizedCompany = lead.normalizedCompany,
                            contactEmail = valResult.email,
                            careerUrl = lead.careerUrl,
                            emailSource = EmailDiscoverySource.TEXT.name,
                            companyDomain = domain,
                            emailSourceUrl = lead.emailSourceUrl.ifBlank { lead.jobUrl },
                            confidenceScore = lead.emailConfidenceScore.takeIf { it > 0 } ?: 95,
                            validationStatus = valResult.status.name,
                            searchFailed = false,
                            lastCheckedAtMs = nowMs,
                            expiresAtMs = DiscoveryCachePolicy.computeExpiryMs(true, nowMs),
                        )
                        cacheByNorm[lead.normalizedCompany] = newCache
                        if (domain.isNotBlank()) cacheByDomain[domain] = newCache
                        newOrUpdatedCaches.add(newCache)
                    }
                    val preservedStatus = if (lead.statusEnum in terminalApplicationStatuses) {
                        lead.status
                    } else if (isDup) {
                        LeadStatus.DUPLICATE.name
                    } else {
                        LeadStatus.READY.name
                    }
                    return@map lead.copy(
                        contactEmail = valResult.email,
                        emailSource = lead.emailSource.ifBlank { EmailDiscoverySource.TEXT.name },
                        emailValidationStatus = lead.emailValidationStatus.ifBlank { valResult.status.name },
                        emailConfidenceScore = lead.emailConfidenceScore.takeIf { it > 0 } ?: 95,
                        lastEmailCheckedAtMs = nowMs,
                        discoveryFailed = false,
                        discoveryFailureReason = "",
                        status = preservedStatus,
                    )
                }
            }

            // Re-scan description text locally using CONTEXTUAL intent classification (never harvests applicant emails!)
            val localCombined = "${lead.jobTitle}\n${lead.jobDescription}\n${lead.applicationLink}"
            val localCandidates = EmailExtractorAndRanker.extractAllValidEmails(localCombined).mapNotNull { em ->
                val verdict = ContextualEmailClassifier.evaluateContext(
                    email = em,
                    surroundingText = localCombined,
                    sourceField = "jobDescription",
                    isExplicitRecruiterField = false,
                    commentAuthorMatchesPostAuthor = null,
                )
                if (!verdict.accept) return@mapNotNull null
                val scored = EmailExtractorAndRanker.scoreCandidate(
                    email = em,
                    sourceType = "TEXT",
                    sourceField = "jobDescription",
                    sourceUrl = lead.jobUrl.ifBlank { lead.applicationLink },
                    companyName = lead.companyName,
                    verifiedDomain = leadDomain,
                )
                if (scored.score <= 0) null else scored.copy(
                    score = (scored.score + verdict.scoreAdjustment).coerceIn(1, 100),
                    needsManualReview = verdict.needsManualReview,
                    reviewReason = if (verdict.needsManualReview) verdict.reason else "",
                )
            }
            val localBest = EmailExtractorAndRanker.pickBestCandidate(localCandidates)
            if (localBest != null && localBest.score >= 60) {
                val isDup = strictDuplicateGuard && (
                    localBest.email in emailedAddresses ||
                        (lead.normalizedCompany.isNotBlank() && lead.normalizedCompany in emailedCompanies)
                    )
                if (!isDup) directEmailsFound++
                val preservedStatus = if (lead.statusEnum in terminalApplicationStatuses) {
                    lead.status
                } else if (isDup) {
                    LeadStatus.DUPLICATE.name
                } else {
                    LeadStatus.READY.name
                }
                return@map lead.copy(
                    contactEmail = localBest.email,
                    emailSource = EmailDiscoverySource.TEXT.name,
                    emailSourceField = localBest.sourceField,
                    emailValidationStatus = localBest.validationStatus.name,
                    emailConfidenceScore = localBest.score,
                    emailSourceUrl = localBest.sourceUrl,
                    contactNeedsReview = localBest.needsManualReview,
                    contactReviewReason = localBest.reviewReason,
                    contactApprovalStatus = if (localBest.needsManualReview) ApprovalStatus.NEEDS_REVIEW.name else lead.contactApprovalStatus,
                    lastEmailCheckedAtMs = nowMs,
                    discoveryFailed = false,
                    discoveryFailureReason = "",
                    status = preservedStatus,
                )
            }

            // Step 2: Check Company Contact Cache (by normalized company OR deduplicated company domain)
            if (cached != null) {
                val shouldUseCachedEmail = cached.contactEmail.isNotBlank() &&
                    (!cacheExpired || !refreshExpiredCache) &&
                    !ContextualEmailClassifier.isNonRecruitmentLocalPart(cached.contactEmail)
                if (shouldUseCachedEmail) {
                    val isDup = strictDuplicateGuard && (
                        cached.contactEmail.lowercase() in emailedAddresses ||
                            norm in emailedCompanies || cached.emailedCount > 0L
                        )
                    if (!isDup) cachedContactsReused++
                    val preservedStatus = if (lead.statusEnum in terminalApplicationStatuses) {
                        lead.status
                    } else if (isDup) {
                        LeadStatus.DUPLICATE.name
                    } else {
                        LeadStatus.READY.name
                    }
                    return@map lead.copy(
                        contactEmail = cached.contactEmail,
                        careerUrl = lead.careerUrl.ifBlank { cached.careerUrl },
                        companyWebsite = lead.companyWebsite.ifBlank {
                            if (cached.companyDomain.isNotBlank()) "https://${cached.companyDomain}" else ""
                        },
                        emailSource = EmailDiscoverySource.CACHE.name,
                        emailValidationStatus = cached.validationStatus.ifBlank { EmailValidationStatus.PUBLICLY_LISTED.name },
                        emailConfidenceScore = cached.confidenceScore.takeIf { it > 0 } ?: 80,
                        emailSourceUrl = cached.emailSourceUrl.ifBlank { cached.careerUrl },
                        lastEmailCheckedAtMs = cached.lastCheckedAtMs.takeIf { it > 0L } ?: nowMs,
                        discoveryFailed = false,
                        discoveryFailureReason = "",
                        status = preservedStatus,
                    )
                } else if (cached.careerUrl.isNotBlank() && lead.careerUrl.isBlank()) {
                    careerPagesFound++
                    return@map lead.copy(
                        careerUrl = cached.careerUrl,
                        companyWebsite = lead.companyWebsite.ifBlank {
                            if (cached.companyDomain.isNotBlank()) "https://${cached.companyDomain}" else ""
                        },
                        status = if (lead.statusEnum in terminalApplicationStatuses) lead.status else LeadStatus.CAREER_PAGE.name,
                    )
                }
            }

            if (lead.careerUrl.isNotBlank()) {
                careerPagesFound++
                if (lead.statusEnum in terminalApplicationStatuses) lead else lead.copy(status = LeadStatus.CAREER_PAGE.name)
            } else {
                lead
            }
        }

        val relevantCount = stage1.count { it.statusEnum != LeadStatus.FILTERED }

        // Build unique candidate companies for Steps 3–7 (avoiding duplicate paid searches for same company or expired negative cache)
        val missingCompanies = stage1
            .filter { lead ->
                val isForced = leadKey(lead) in forceRefreshKeys
                !lead.manualContactEdited &&
                    (isForced || lead.statusEnum in setOf(LeadStatus.NO_EMAIL, LeadStatus.CAREER_PAGE)) &&
                    lead.contactEmail.isBlank() &&
                    (isForced || !strictDuplicateGuard || lead.normalizedCompany.isBlank() || lead.normalizedCompany !in emailedCompanies) &&
                    (lead.normalizedCompany.isNotBlank() || (discoveryMode.allowWebInspection && lead.bestExternalLink.isNotBlank()))
            }
            .filter { lead ->
                if (leadKey(lead) in forceRefreshKeys) return@filter true
                val norm = lead.normalizedCompany
                val cached = if (norm.isNotBlank()) cacheByNorm[norm] else null
                if (cached != null && cached.searchFailed && !retryFailedCache) {
                    val expired = DiscoveryCachePolicy.isExpired(
                        expiresAtMs = cached.expiresAtMs,
                        lastCheckedAtMs = cached.lastCheckedAtMs,
                        foundUsefulContact = false,
                        nowMs = nowMs,
                    )
                    expired // Skip recently failed company inside 7-day negative cache window
                } else true
            }
            .distinctBy { it.normalizedCompany.ifBlank { it.bestExternalLink } }

        onProgress?.invoke(
            snapshotStats(
                stage = if (missingCompanies.isEmpty()) "Completed" else "Stage 3–7: Inspecting ${missingCompanies.size} unique companies",
                relevantCount = relevantCount,
                totalToProcess = missingCompanies.size,
            )
        )

        val outcomesByKey = mutableMapOf<String, CompanyDiscoveryOutcome>()
        val hasSerper = extraApiKeys.serperApiKey.isNotBlank()
        val hasGoogleCse = extraApiKeys.googleCseApiKey.isNotBlank() && extraApiKeys.googleCseCx.isNotBlank()
        val hasAvailableApify = apifyAccounts.any { it.token.isNotBlank() && !it.outOfCredits }
        val hasAnySearchProvider = hasSerper || hasGoogleCse || hasAvailableApify
        val hasHunter = extraApiKeys.hunterApiKey.isNotBlank() &&
            discoveryMode.allowHunterLookup &&
            !budgetTracker.isPaidDiscoveryDisabled()
        var fatalSearchError = false

        val semaphore = Semaphore(discoveryMode.maxConcurrency.coerceIn(1, 3))

        if (missingCompanies.isNotEmpty() && (discoveryMode.allowWebInspection || (discoveryMode.allowSearchApi && hasAnySearchProvider) || hasHunter)) {
            coroutineScope {
                missingCompanies.map { candidate ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            currentCoroutineContext().ensureActive()
                            val companyKey = candidate.normalizedCompany.ifBlank { candidate.bestExternalLink }
                            var outcome = CompanyDiscoveryOutcome(
                                careerUrl = candidate.careerUrl,
                                websiteUrl = candidate.companyWebsite,
                                domain = EmailExtractorAndRanker.extractOfficialDomain(
                                    candidate.companyWebsite.ifBlank { candidate.careerUrl.ifBlank { candidate.applicationLink } }
                                ),
                            )

                            // STEP 3: External application page inspection (public HTML, 0 paid credits)
                            if (discoveryMode.allowWebInspection && outcome.email.isBlank()) {
                                val externalUrl = candidate.applicationLink.ifBlank { candidate.jobUrl }
                                if (externalUrl.isNotBlank()) {
                                    val pageRes = webCrawler.inspectExternalJobPage(
                                        jobUrl = externalUrl,
                                        companyName = candidate.companyName,
                                        verifiedDomain = outcome.domain,
                                    )
                                    val best = pageRes.bestCandidate
                                    if (best != null && best.score >= 60) {
                                        outcome = outcome.copy(
                                            email = best.email,
                                            source = EmailDiscoverySource.EXTERNAL_JOB_PAGE,
                                            sourceUrl = best.sourceUrl.ifBlank { externalUrl },
                                            confidenceScore = best.score,
                                            validationStatus = best.validationStatus,
                                            careerUrl = outcome.careerUrl.ifBlank { pageRes.discoveredCareersUrl },
                                            websiteUrl = outcome.websiteUrl.ifBlank { pageRes.discoveredWebsiteUrl },
                                            domain = outcome.domain.ifBlank { EmailExtractorAndRanker.extractOfficialDomain(pageRes.discoveredWebsiteUrl) },
                                        )
                                        stateMutex.withLock { websiteEmailsFound++ }
                                    } else {
                                        if (pageRes.discoveredCareersUrl.isNotBlank() && outcome.careerUrl.isBlank()) {
                                            outcome = outcome.copy(careerUrl = pageRes.discoveredCareersUrl)
                                        }
                                        if (pageRes.discoveredWebsiteUrl.isNotBlank() && outcome.websiteUrl.isBlank()) {
                                            val dm = EmailExtractorAndRanker.verifyDomainMatchesCompany(pageRes.discoveredWebsiteUrl, candidate.companyName)
                                            if (dm.matchedCompany) {
                                                outcome = outcome.copy(websiteUrl = dm.websiteUrl, domain = dm.domain)
                                            }
                                        }
                                    }
                                }
                            }

                            // STEP 4 & STEP 5: Official company website & careers page discovery (0 paid credits)
                            if (discoveryMode.allowWebInspection && outcome.email.isBlank() && outcome.websiteUrl.isNotBlank() && candidate.companyName.isNotBlank()) {
                                val siteRes = webCrawler.inspectCompanyCareersPages(
                                    companyWebsiteUrl = outcome.websiteUrl,
                                    companyName = candidate.companyName,
                                    maxPagesToCheck = if (discoveryMode == EmailDiscoveryMode.DEEP) 6 else 4,
                                )
                                val best = siteRes.bestCandidate
                                if (best != null && best.score >= 60) {
                                    val discoveredSource = if (best.sourceType == "CAREERS_PAGE") {
                                        EmailDiscoverySource.CAREERS_PAGE
                                    } else {
                                        EmailDiscoverySource.WEBSITE
                                    }
                                    outcome = outcome.copy(
                                        email = best.email,
                                        source = discoveredSource,
                                        sourceUrl = best.sourceUrl.ifBlank { siteRes.discoveredCareersUrl.ifBlank { outcome.websiteUrl } },
                                        confidenceScore = best.score,
                                        validationStatus = best.validationStatus,
                                        careerUrl = outcome.careerUrl.ifBlank { siteRes.discoveredCareersUrl },
                                        websiteUrl = outcome.websiteUrl.ifBlank { siteRes.discoveredWebsiteUrl },
                                    )
                                    stateMutex.withLock { websiteEmailsFound++ }
                                } else {
                                    outcome = outcome.copy(
                                        careerUrl = outcome.careerUrl.ifBlank { siteRes.discoveredCareersUrl },
                                        failureReason = outcome.failureReason.ifBlank { siteRes.failureReason },
                                    )
                                }
                            }

                            // STEP 6: Search Engine Enrichment (Serper.dev -> Google CSE -> Apify Google Search) within strict thread-safe budget
                            if (outcome.email.isBlank() && candidate.companyName.isNotBlank() &&
                                discoveryMode.allowSearchApi && hasAnySearchProvider &&
                                !budgetTracker.isPaidDiscoveryDisabled()
                            ) {
                                val queries = ApifyNormalizer.buildCompanyEnrichmentQueries(
                                    companyName = candidate.companyName,
                                    verifiedDomain = outcome.domain,
                                    maxQueries = discoveryMode.maxSearchQueriesPerCompany,
                                )
                                var companySearchExecuted = false
                                for (query in queries) {
                                    if (outcome.email.isNotBlank()) break
                                    if (fatalSearchError || budgetTracker.isExhausted()) break

                                    val snippetResult = executeSearchWithBackoff(
                                        query = query,
                                        hasSerper = hasSerper,
                                        hasGoogleCse = hasGoogleCse,
                                        extraApiKeys = extraApiKeys,
                                        apifyAccounts = apifyAccounts,
                                        googleActorId = googleActorId,
                                        budgetTracker = budgetTracker,
                                        onFirstCompanySearch = {
                                            stateMutex.withLock {
                                                if (!companySearchExecuted) {
                                                    uniqueCompaniesSearched++
                                                    companySearchExecuted = true
                                                }
                                            }
                                        },
                                        onAccountOutOfCredits = onAccountOutOfCredits,
                                        onActiveAccountSwitched = onActiveAccountSwitched,
                                    )

                                    snippetResult.onSuccess { snippet ->
                                        // Evaluate EACH organic result independently — NEVER concatenate unrelated snippets!
                                        val isolatedResults = snippet.organicResults.ifEmpty {
                                            snippet.topUrls.map { u -> SearchOrganicResult("", "", u) }
                                        }

                                        var verifiedDomain = outcome.domain
                                        var verifiedSiteUrl = outcome.websiteUrl
                                        var snippetCareersUrl = ""
                                        val strictCandidates = mutableListOf<RankedEmailCandidate>()

                                        isolatedResults.forEach { item ->
                                            // Track official company website URL strictly per result
                                            val siteVerdict = ContextualEmailClassifier.evaluateCompanyIdentityMatch(
                                                result = item,
                                                candidateEmail = "",
                                                companyName = candidate.companyName,
                                                knownDomain = verifiedDomain,
                                                jobEmployer = candidate.companyName,
                                            )
                                            if (siteVerdict.level == CompanyIdentityLevel.EXACT_COMPANY) {
                                                if (verifiedDomain.isBlank()) verifiedDomain = siteVerdict.verifiedDomain
                                                if (verifiedSiteUrl.isBlank()) verifiedSiteUrl = siteVerdict.websiteUrl
                                            }

                                            // Careers URL only from verified company result or explicit ATS hosts
                                            val uLower = item.url.lowercase()
                                            if (snippetCareersUrl.isBlank() && (
                                                    (siteVerdict.level == CompanyIdentityLevel.EXACT_COMPANY && ("career" in uLower || "jobs" in uLower || "join-us" in uLower)) ||
                                                        "greenhouse.io" in uLower || "lever.co" in uLower || "ashbyhq.com" in uLower
                                                    )
                                            ) {
                                                snippetCareersUrl = item.url
                                            }

                                            // Extract emails ONLY from this single isolated result with its exact source URL
                                            val singleResultText = "${item.title}\n${item.snippet}\n${item.email}"
                                            val emailsInResult = EmailExtractorAndRanker.extractAllValidEmails(singleResultText)
                                            emailsInResult.forEach { em ->
                                                val identityVerdict = ContextualEmailClassifier.evaluateCompanyIdentityMatch(
                                                    result = item,
                                                    candidateEmail = em,
                                                    companyName = candidate.companyName,
                                                    knownDomain = verifiedDomain,
                                                    jobEmployer = candidate.companyName,
                                                )
                                                // Strictly reject mismatched/unrelated companies!
                                                if (!identityVerdict.accepted) return@forEach

                                                val ctxVerdict = ContextualEmailClassifier.evaluateContext(
                                                    email = em,
                                                    surroundingText = singleResultText,
                                                    sourceField = "searchResult",
                                                    isExplicitRecruiterField = false,
                                                    commentAuthorMatchesPostAuthor = null,
                                                )
                                                if (!ctxVerdict.accept) return@forEach

                                                val scored = EmailExtractorAndRanker.scoreCandidate(
                                                    email = em,
                                                    sourceType = "GOOGLE",
                                                    sourceField = "searchResult",
                                                    sourceUrl = item.url,
                                                    companyName = candidate.companyName,
                                                    verifiedDomain = identityVerdict.verifiedDomain.ifBlank { verifiedDomain },
                                                )
                                                if (scored.score <= 0) return@forEach
                                                val reviewRequired = identityVerdict.needsManualReview || ctxVerdict.needsManualReview
                                                val cappedScore = minOf(
                                                    (scored.score + ctxVerdict.scoreAdjustment).coerceIn(1, 100),
                                                    identityVerdict.confidenceCap,
                                                )
                                                val reason = listOf(
                                                    identityVerdict.reason.takeIf { identityVerdict.needsManualReview },
                                                    ctxVerdict.reason.takeIf { ctxVerdict.needsManualReview },
                                                ).filterNotNull().joinToString(" · ")

                                                strictCandidates.add(
                                                    scored.copy(
                                                        score = cappedScore,
                                                        needsManualReview = reviewRequired,
                                                        reviewReason = reason,
                                                    )
                                                )
                                            }
                                        }

                                        val bestSnippet = EmailExtractorAndRanker.pickBestCandidate(strictCandidates)

                                        outcome = outcome.copy(
                                            domain = verifiedDomain,
                                            websiteUrl = verifiedSiteUrl,
                                            careerUrl = outcome.careerUrl.ifBlank { snippetCareersUrl },
                                        )

                                        if (bestSnippet != null && bestSnippet.score >= 55) {
                                            outcome = outcome.copy(
                                                email = bestSnippet.email,
                                                source = EmailDiscoverySource.GOOGLE,
                                                sourceUrl = bestSnippet.sourceUrl,
                                                sourceField = bestSnippet.sourceField,
                                                confidenceScore = bestSnippet.score,
                                                validationStatus = bestSnippet.validationStatus,
                                                needsManualReview = bestSnippet.needsManualReview,
                                                reviewReason = bestSnippet.reviewReason,
                                                failed = false,
                                                failureReason = "",
                                            )
                                            stateMutex.withLock { searchEngineEmailsFound++ }
                                        } else if (discoveryMode.allowWebInspection && verifiedSiteUrl.isNotBlank() && outcome.email.isBlank()) {
                                            // Follow newly discovered official website's careers page (0 extra paid credits!)
                                            val crawl = webCrawler.inspectCompanyCareersPages(
                                                companyWebsiteUrl = verifiedSiteUrl,
                                                companyName = candidate.companyName,
                                                maxPagesToCheck = if (discoveryMode == EmailDiscoveryMode.DEEP) 5 else 3,
                                            )
                                            val bestSite = crawl.bestCandidate
                                            if (bestSite != null && bestSite.score >= 60) {
                                                outcome = outcome.copy(
                                                    email = bestSite.email,
                                                    source = if (bestSite.sourceType == "CAREERS_PAGE") EmailDiscoverySource.CAREERS_PAGE else EmailDiscoverySource.WEBSITE,
                                                    sourceUrl = bestSite.sourceUrl,
                                                    sourceField = bestSite.sourceField,
                                                    confidenceScore = bestSite.score,
                                                    validationStatus = bestSite.validationStatus,
                                                    needsManualReview = bestSite.needsManualReview,
                                                    reviewReason = bestSite.reviewReason,
                                                    careerUrl = outcome.careerUrl.ifBlank { crawl.discoveredCareersUrl },
                                                    failed = false,
                                                    failureReason = "",
                                                )
                                                stateMutex.withLock { websiteEmailsFound++ }
                                            }
                                        }
                                    }.onFailure { err ->
                                        val msg = NetworkSecurityValidator.redactSecrets(err.localizedMessage ?: "Search failed")
                                        val lower = msg.lowercase()
                                        val isNetErr = "timeout" in lower || "timed out" in lower || "network" in lower ||
                                            "unknown host" in lower || "connect" in lower || "500" in lower ||
                                            "502" in lower || "503" in lower || "504" in lower || "429" in lower
                                        stateMutex.withLock {
                                            if ("budget" !in lower) failedSearches++
                                            if (firstLookupError.isBlank()) firstLookupError = msg
                                            if ("401" in lower || "402" in lower || "403" in lower ||
                                                "out of credits" in lower || "quota" in lower || "invalid" in lower
                                            ) {
                                                fatalSearchError = true
                                            }
                                        }
                                        outcome = outcome.copy(failed = true, networkError = isNetErr, failureReason = msg)
                                    }
                                }
                            }

                            // STEP 7: Optional Hunter.io domain search (STRICTLY budget-gated — never runs when budget is 0!)
                            if (outcome.email.isBlank() && hasHunter && outcome.domain.isNotBlank() &&
                                budgetTracker.tryReserve(1)
                            ) {
                                val hunterBest = queryHunterDomainEmail(extraApiKeys.hunterApiKey.trim(), outcome.domain, candidate.companyName)
                                if (hunterBest != null) {
                                    outcome = outcome.copy(
                                        email = hunterBest.email,
                                        source = EmailDiscoverySource.HUNTER,
                                        sourceUrl = "https://hunter.io/search/${outcome.domain}",
                                        sourceField = "hunter.domainSearch",
                                        confidenceScore = hunterBest.score,
                                        validationStatus = hunterBest.validationStatus,
                                        failed = false,
                                        failureReason = "",
                                    )
                                    stateMutex.withLock { searchEngineEmailsFound++ }
                                }
                            }

                            // Phase 6: DoH MX check & optional budget-gated Hunter email verification (in DEEP mode)
                            if (outcome.email.isNotBlank() && discoveryMode == EmailDiscoveryMode.DEEP) {
                                val emailDomain = outcome.email.substringAfter('@', "")
                                val mxOk = webCrawler.checkMxRecordViaDoH(emailDomain)
                                val checkedAt = System.currentTimeMillis()
                                if (mxOk == false) {
                                    outcome = outcome.copy(
                                        validationStatus = EmailValidationStatus.INVALID,
                                        validationCheckedAtMs = checkedAt,
                                        confidenceScore = 0,
                                        failureReason = "Domain '$emailDomain' has no MX record.",
                                        email = "",
                                        source = EmailDiscoverySource.NONE,
                                    )
                                } else {
                                    val canVerifyHunter = discoveryMode.allowHunterVerification &&
                                        extraApiKeys.hunterApiKey.isNotBlank() &&
                                        !budgetTracker.isPaidDiscoveryDisabled() &&
                                        budgetTracker.tryReserve(1)
                                    val hunterVerified = if (canVerifyHunter) {
                                        verifyEmailViaHunter(extraApiKeys.hunterApiKey.trim(), outcome.email)
                                    } else false
                                    // Never mark VERIFIED_BY_PROVIDER from syntax or MX checks alone
                                    val finalStatus = when {
                                        hunterVerified -> EmailValidationStatus.VERIFIED_BY_PROVIDER
                                        mxOk == true && outcome.validationStatus != EmailValidationStatus.PUBLICLY_LISTED -> EmailValidationStatus.DOMAIN_VALID
                                        outcome.validationStatus == EmailValidationStatus.PUBLICLY_LISTED -> EmailValidationStatus.PUBLICLY_LISTED
                                        mxOk == true -> EmailValidationStatus.DOMAIN_VALID
                                        else -> EmailValidationStatus.UNVERIFIED
                                    }
                                    outcome = outcome.copy(
                                        validationStatus = finalStatus,
                                        validationCheckedAtMs = checkedAt,
                                    )
                                }
                            }

                            // Record cache entry (30d TTL for useful contact, 7d TTL for unsuccessful search)
                            val foundUseful = outcome.email.isNotBlank() || outcome.careerUrl.isNotBlank()
                            val prevFailedCount = cacheByNorm[candidate.normalizedCompany]?.failedAttempts ?: 0L
                            val finalOutcome = if (outcome.email.isBlank() && outcome.failureReason.isBlank() && outcome.careerUrl.isBlank()) {
                                outcome.copy(failed = true, failureReason = "No public recruitment email found.")
                            } else outcome

                            stateMutex.withLock {
                                outcomesByKey[companyKey] = finalOutcome
                                if (candidate.normalizedCompany.isNotBlank()) {
                                    val cacheEntry = CompanyContactCache(
                                        companyName = candidate.companyName,
                                        normalizedCompany = candidate.normalizedCompany,
                                        contactEmail = finalOutcome.email,
                                        careerUrl = finalOutcome.careerUrl,
                                        emailSource = finalOutcome.source.name,
                                        companyDomain = finalOutcome.domain,
                                        emailSourceUrl = finalOutcome.sourceUrl,
                                        confidenceScore = finalOutcome.confidenceScore,
                                        validationStatus = finalOutcome.validationStatus.name,
                                        searchFailed = !foundUseful,
                                        failureReason = if (!foundUseful) finalOutcome.failureReason else "",
                                        lastCheckedAtMs = nowMs,
                                        expiresAtMs = DiscoveryCachePolicy.computeExpiryMs(foundUseful, nowMs),
                                        failedAttempts = if (!foundUseful) prevFailedCount + 1L else 0L,
                                    )
                                    cacheByNorm[candidate.normalizedCompany] = cacheEntry
                                    if (finalOutcome.domain.isNotBlank()) cacheByDomain[finalOutcome.domain] = cacheEntry
                                    newOrUpdatedCaches.add(cacheEntry)
                                }
                                processedCount++
                                onProgress?.invoke(
                                    snapshotStats(
                                        stage = "Inspecting $processedCount/${missingCompanies.size} companies",
                                        relevantCount = relevantCount,
                                        totalToProcess = missingCompanies.size,
                                    )
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
        }

        // DEEP MODE VALIDATION: Run DoH MX + optional budget-gated Hunter verification on ALL emails
        // (direct, cached, website, external page, AND search results) — never skip direct/cached emails!
        val deepValidatedStage1 = if (discoveryMode == EmailDiscoveryMode.DEEP) {
            coroutineScope {
                stage1.map { lead ->
                    if (lead.manualContactEdited || lead.contactEmail.isBlank() || lead.statusEnum == LeadStatus.FILTERED) {
                        return@map async { lead }
                    }
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            val emailDomain = lead.contactEmail.substringAfter('@', "")
                            val mxOk = webCrawler.checkMxRecordViaDoH(emailDomain)
                            val checkedAt = System.currentTimeMillis()
                            if (mxOk == false) {
                                lead.copy(
                                    previousContactEmail = lead.contactEmail,
                                    emailValidationStatus = EmailValidationStatus.INVALID.name,
                                    lastValidationCheckedAtMs = checkedAt,
                                    contactNeedsReview = true,
                                    contactReviewReason = "Domain '$emailDomain' has no MX record.",
                                    contactApprovalStatus = ApprovalStatus.NEEDS_REVIEW.name,
                                )
                            } else {
                                val canVerify = discoveryMode.allowHunterVerification &&
                                    extraApiKeys.hunterApiKey.isNotBlank() &&
                                    !budgetTracker.isPaidDiscoveryDisabled() &&
                                    budgetTracker.tryReserve(1)
                                val hunterVerified = if (canVerify) {
                                    verifyEmailViaHunter(extraApiKeys.hunterApiKey.trim(), lead.contactEmail)
                                } else false
                                val finalStatus = when {
                                    hunterVerified -> EmailValidationStatus.VERIFIED_BY_PROVIDER
                                    lead.validationStatusEnum == EmailValidationStatus.PUBLICLY_LISTED -> EmailValidationStatus.PUBLICLY_LISTED
                                    mxOk == true -> EmailValidationStatus.DOMAIN_VALID
                                    else -> EmailValidationStatus.UNVERIFIED
                                }
                                lead.copy(
                                    emailValidationStatus = finalStatus.name,
                                    lastValidationCheckedAtMs = checkedAt,
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
        } else stage1

        // STEP 8: Apply discovered results back across all matching leads (preserving every job & application history)
        val finalLeads = deepValidatedStage1.map { lead ->
            if (lead.manualContactEdited || lead.contactEmail.isNotBlank() ||
                lead.statusEnum == LeadStatus.FILTERED || lead.statusEnum == LeadStatus.DUPLICATE
            ) {
                return@map lead
            }
            val key = leadKey(lead)
            val prevEmail = previousEmailsByLeadKey[key].orEmpty()
            val companyKey = lead.normalizedCompany.ifBlank { lead.bestExternalLink }
            val outcome = outcomesByKey[companyKey] ?: run {
                // If force-refresh could not run a lookup, keep previous contact rather than wiping it
                if (prevEmail.isNotBlank()) {
                    return@map lead.copy(contactEmail = prevEmail)
                }
                return@map lead
            }
            val mergedCareer = lead.careerUrl.ifBlank { outcome.careerUrl }
            val mergedWebsite = lead.companyWebsite.ifBlank { outcome.websiteUrl }
            val isTerminal = lead.statusEnum in terminalApplicationStatuses

            when {
                outcome.email.isNotBlank() -> {
                    val isDup = strictDuplicateGuard && outcome.email.lowercase() in emailedAddresses && !isTerminal
                    val changed = prevEmail.isNotBlank() && !prevEmail.equals(outcome.email, ignoreCase = true)
                    val nextContactApproval = when {
                        outcome.needsManualReview -> ApprovalStatus.NEEDS_REVIEW.name
                        changed -> ApprovalStatus.PENDING.name
                        else -> lead.contactApprovalStatus
                    }
                    val nextAppApproval = if (changed) ApprovalStatus.PENDING.name else lead.applicationApprovalStatus
                    lead.copy(
                        contactEmail = outcome.email,
                        previousContactEmail = prevEmail.ifBlank { lead.previousContactEmail },
                        careerUrl = mergedCareer,
                        companyWebsite = mergedWebsite,
                        emailSource = outcome.source.name,
                        emailSourceField = outcome.sourceField,
                        emailSourceUrl = outcome.sourceUrl.ifBlank { mergedCareer.ifBlank { lead.jobUrl } },
                        emailConfidenceScore = outcome.confidenceScore,
                        emailValidationStatus = outcome.validationStatus.name,
                        contactNeedsReview = outcome.needsManualReview,
                        contactReviewReason = outcome.reviewReason,
                        contactApprovalStatus = nextContactApproval,
                        applicationApprovalStatus = nextAppApproval,
                        lastEmailCheckedAtMs = nowMs,
                        lastValidationCheckedAtMs = if (outcome.validationCheckedAtMs > 0L) outcome.validationCheckedAtMs else lead.lastValidationCheckedAtMs,
                        discoveryFailed = false,
                        discoveryFailureReason = if (changed) "Updated contact: $prevEmail → ${outcome.email}" else "",
                        status = if (isTerminal) lead.status else if (isDup) LeadStatus.DUPLICATE.name else LeadStatus.READY.name,
                    )
                }
                // Temporary network error during force-refresh: ALWAYS preserve the previous contact!
                prevEmail.isNotBlank() && outcome.networkError -> lead.copy(
                    contactEmail = prevEmail,
                    careerUrl = mergedCareer,
                    companyWebsite = mergedWebsite,
                    discoveryFailed = true,
                    discoveryFailureReason = "Temporary error — kept previous contact (${outcome.failureReason})",
                )
                mergedCareer.isNotBlank() || lead.bestExternalLink.isNotBlank() -> {
                    if (lead.careerUrl.isBlank() && mergedCareer.isNotBlank()) careerPagesFound++
                    lead.copy(
                        contactEmail = prevEmail, // Preserve previous contact if fresh check found none unless manually cleared
                        careerUrl = mergedCareer,
                        companyWebsite = mergedWebsite,
                        emailValidationStatus = if (prevEmail.isNotBlank()) lead.emailValidationStatus else EmailValidationStatus.NO_EMAIL_FOUND.name,
                        lastEmailCheckedAtMs = nowMs,
                        discoveryFailed = outcome.failed,
                        discoveryFailureReason = if (prevEmail.isNotBlank()) "Refresh found no newer email; kept previous contact." else outcome.failureReason,
                        status = if (isTerminal) lead.status else if (prevEmail.isNotBlank()) lead.status else LeadStatus.CAREER_PAGE.name,
                    )
                }
                else -> lead.copy(
                    contactEmail = prevEmail,
                    companyWebsite = mergedWebsite,
                    emailValidationStatus = if (prevEmail.isNotBlank()) lead.emailValidationStatus else EmailValidationStatus.NO_EMAIL_FOUND.name,
                    lastEmailCheckedAtMs = nowMs,
                    discoveryFailed = outcome.failed || prevEmail.isBlank(),
                    discoveryFailureReason = if (prevEmail.isNotBlank()) "Refresh found no newer email; kept previous contact." else outcome.failureReason.ifBlank { "No public recruitment email found." },
                )
            }
        }

        val providerTag = when {
            hasSerper -> "Serper.dev"
            hasGoogleCse -> "Google CSE"
            hasAvailableApify -> "Apify Google"
            else -> "Website/Local only"
        }

        val diagnosticNote = when {
            firstLookupError.isNotBlank() -> "Lookup ($providerTag) note: $firstLookupError"
            discoveryMode == EmailDiscoveryMode.ECONOMY -> "Economy Mode: local extraction & cache only (0 paid credits)."
            effectiveBudget == 0 && missingCompanies.isNotEmpty() -> "Paid discovery disabled (budget = 0). Used local & public website checks only."
            !hasAnySearchProvider && missingCompanies.isNotEmpty() && effectiveBudget > 0 ->
                "Used website inspection ($websiteEmailsFound emails). Add Serper.dev, Google CSE, or Apify key for search enrichment."
            else ->
                "Mode: ${discoveryMode.shortLabel} · $directEmailsFound post, $websiteEmailsFound website, $searchEngineEmailsFound search, $cachedContactsReused cached."
        }

        val finalStats = snapshotStats(
            stage = "Completed",
            relevantCount = relevantCount,
            totalToProcess = missingCompanies.size,
        )
        onProgress?.invoke(finalStats)

        val summary = CreditUsageSummary(
            jobsScraped = rawLeads.size,
            emailsFoundFree = directEmailsFound,
            googleLookupsUsed = budgetTracker.usedCount(),
            googleLookupCap = budgetTracker.effectiveLimit(),
            careerPagesFound = careerPagesFound,
            sourceLabel = sourceLabel,
            note = diagnosticNote,
            relevantJobs = relevantCount,
            websiteEmailsFound = websiteEmailsFound,
            searchEngineEmailsFound = searchEngineEmailsFound,
            cachedContactsReused = cachedContactsReused,
            uniqueCompaniesSearched = uniqueCompaniesSearched,
            applicationLinksFound = applicationLinksFound,
            failedSearches = failedSearches,
            discoveryModeLabel = discoveryMode.label,
        )

        return EnrichedBatchResult(
            leads = finalLeads,
            updatedCaches = newOrUpdatedCaches.distinctBy { it.normalizedCompany },
            creditSummary = summary,
            progressStats = finalStats,
        )
    }

    private suspend fun executeSearchWithBackoff(
        query: String,
        hasSerper: Boolean,
        hasGoogleCse: Boolean,
        extraApiKeys: ExtraApiKeys,
        apifyAccounts: List<ApifyAccount>,
        googleActorId: String,
        budgetTracker: BillableBudgetTracker,
        onFirstCompanySearch: suspend () -> Unit,
        onAccountOutOfCredits: suspend (String) -> Unit,
        onActiveAccountSwitched: suspend (String) -> Unit,
    ): Result<GoogleSnippetResult> {
        var lastErr: Throwable? = null
        for (attempt in 0..2) {
            currentCoroutineContext().ensureActive()
            // Atomically reserve 1 billable request BEFORE every HTTP call including retries & fallbacks!
            if (!budgetTracker.tryReserve(1)) {
                return Result.failure(lastErr ?: Exception("Search budget limit reached (${budgetTracker.usedCount()}/${budgetTracker.effectiveLimit()})."))
            }
            if (attempt == 0) onFirstCompanySearch()
            val result: Result<GoogleSnippetResult> = when {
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
            if (result.isSuccess) return result
            val err = result.exceptionOrNull()
            if (err is CancellationException) throw err
            lastErr = err
            val msg = err?.localizedMessage.orEmpty().lowercase()
            val transient = "429" in msg || "500" in msg || "502" in msg || "503" in msg ||
                "504" in msg || "timeout" in msg || "timed out" in msg
            if (!transient || attempt == 2) break
            delay(EmailExtractorAndRanker.computeBackoffMs(attempt))
        }
        return Result.failure(lastErr ?: Exception("Search lookup failed."))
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
                val organicItems = mutableListOf<SearchOrganicResult>()
                if (organic != null) {
                    for (i in 0 until minOf(organic.length(), 5)) {
                        val o = organic.optJSONObject(i) ?: continue
                        val title = o.safeOptString("title")
                        val snippet = o.safeOptString("snippet")
                        val link = o.safeOptString("link")
                        if (link.isNotBlank()) urls.add(link)
                        organicItems.add(SearchOrganicResult(title = title, snippet = snippet, url = link))
                        textBuilder.append(title).append(' ')
                        textBuilder.append(snippet).append(' ')
                        textBuilder.append(link).append('\n')
                    }
                }
                Result.success(GoogleSnippetResult(textBuilder.toString(), urls, organicItems))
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
            val organicItems = mutableListOf<SearchOrganicResult>()
            if (items != null) {
                for (i in 0 until minOf(items.length(), 5)) {
                    val o = items.optJSONObject(i) ?: continue
                    val title = o.safeOptString("title")
                    val snippet = o.safeOptString("snippet")
                    val link = o.safeOptString("link")
                    if (link.isNotBlank()) urls.add(link)
                    organicItems.add(SearchOrganicResult(title = title, snippet = snippet, url = link))
                    textBuilder.append(title).append(' ')
                    textBuilder.append(snippet).append(' ')
                    textBuilder.append(link).append('\n')
                }
            }
            Result.success(GoogleSnippetResult(textBuilder.toString(), urls, organicItems))
        } catch (e: Exception) {
            Result.failure(Exception(NetworkSecurityValidator.redactSecrets(e.localizedMessage ?: "Google CSE lookup failed.")))
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun queryHunterDomainEmail(
        apiKey: String,
        domain: String,
        companyName: String,
    ): RankedEmailCandidate? = withContext(Dispatchers.IO) {
        val encodedDomain = URLEncoder.encode(domain, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val endpoint = "https://api.hunter.io/v2/domain-search?domain=$encodedDomain&department=hr&limit=5&api_key=$encodedKey"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 10_000
            instanceFollowRedirects = false
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            val body = conn.inputStream?.bufferedReader()?.readText().orEmpty()
            val emails = JSONObject(body).optJSONObject("data")?.optJSONArray("emails") ?: return@withContext null
            val candidates = (0 until emails.length()).mapNotNull { idx ->
                val obj = emails.optJSONObject(idx) ?: return@mapNotNull null
                val email = obj.safeOptString("value").takeIf { it.contains("@") } ?: return@mapNotNull null
                EmailExtractorAndRanker.scoreCandidate(
                    email = email,
                    sourceType = "HUNTER",
                    sourceField = "hunter.domainSearch",
                    sourceUrl = "https://hunter.io/search/$domain",
                    companyName = companyName,
                    verifiedDomain = domain,
                )
            }
            EmailExtractorAndRanker.pickBestCandidate(candidates)
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun verifyEmailViaHunter(apiKey: String, email: String): Boolean = withContext(Dispatchers.IO) {
        val encodedEmail = URLEncoder.encode(email, "UTF-8")
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val endpoint = "https://api.hunter.io/v2/email-verifier?email=$encodedEmail&api_key=$encodedKey"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            instanceFollowRedirects = false
        }
        try {
            if (conn.responseCode !in 200..299) return@withContext false
            val body = conn.inputStream?.bufferedReader()?.readText().orEmpty()
            val status = JSONObject(body).optJSONObject("data")?.safeOptString("status").orEmpty().lowercase()
            status == "valid" || status == "deliverable"
        } catch (_: Exception) {
            false
        } finally {
            conn.disconnect()
        }
    }

    private fun jsonObjectToMap(obj: JSONObject, depth: Int, maxDepth: Int): Map<String, Any?> {
        if (depth > maxDepth) return emptyMap()
        val map = LinkedHashMap<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val raw = obj.opt(key)
            map[key] = jsonValueToKotlin(raw, depth + 1, maxDepth)
        }
        return map
    }

    private fun jsonValueToKotlin(value: Any?, depth: Int, maxDepth: Int): Any? {
        if (value == null || value === JSONObject.NULL) return null
        if (depth > maxDepth) return null
        return when (value) {
            is String -> {
                val trimmed = value.trim()
                if (trimmed.equals("null", true) || trimmed.equals("undefined", true)) null else trimmed
            }
            is JSONObject -> jsonObjectToMap(value, depth, maxDepth)
            is JSONArray -> {
                val limit = minOf(value.length(), 25)
                (0 until limit).mapNotNull { idx -> jsonValueToKotlin(value.opt(idx), depth + 1, maxDepth) }
            }
            else -> value
        }
    }

    private fun JSONObject.safeOptString(key: String): String {
        if (!has(key) || isNull(key)) return ""
        val value = optString(key, "").trim()
        return if (value.equals("null", ignoreCase = true) || value.equals("undefined", ignoreCase = true)) "" else value
    }

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() && !it.trim().equals("null", ignoreCase = true) }?.trim().orEmpty()
}
