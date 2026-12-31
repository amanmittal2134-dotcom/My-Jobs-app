package com.example.engine

/**
 * Controls how aggressively RelayDesk discovers missing recruitment emails and spends optional API credits.
 */
enum class EmailDiscoveryMode(
    val label: String,
    val shortLabel: String,
    val description: String,
    val allowWebInspection: Boolean,
    val allowSearchApi: Boolean,
    val maxSearchQueriesPerCompany: Int,
    val allowHunterLookup: Boolean,
    val allowHunterVerification: Boolean,
    val maxConcurrency: Int,
) {
    ECONOMY(
        label = "Economy Mode",
        shortLabel = "Economy",
        description = "Local extraction + existing cache only (0 extra API credits).",
        allowWebInspection = false,
        allowSearchApi = false,
        maxSearchQueriesPerCompany = 0,
        allowHunterLookup = false,
        allowHunterVerification = false,
        maxConcurrency = 1,
    ),
    BALANCED(
        label = "Balanced Mode",
        shortLabel = "Balanced",
        description = "Local extraction, official website/careers inspection, and limited search queries.",
        allowWebInspection = true,
        allowSearchApi = true,
        maxSearchQueriesPerCompany = 1,
        allowHunterLookup = true,
        allowHunterVerification = false,
        maxConcurrency = 2,
    ),
    DEEP(
        label = "Deep Discovery Mode",
        shortLabel = "Deep",
        description = "All configured providers, targeted multi-query search, MX & optional Hunter verification within budget.",
        allowWebInspection = true,
        allowSearchApi = true,
        maxSearchQueriesPerCompany = 2,
        allowHunterLookup = true,
        allowHunterVerification = true,
        maxConcurrency = 3,
    );

    companion object {
        fun fromRaw(raw: String?): EmailDiscoveryMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

/**
 * Transparent validation statuses — never marks an email verified from syntax or MX records alone.
 */
enum class EmailValidationStatus(val label: String) {
    VERIFIED_BY_PROVIDER("Verified by Provider"),
    PUBLICLY_LISTED("Publicly Listed"),
    DOMAIN_VALID("Domain Valid"),
    UNVERIFIED("Unverified"),
    INVALID("Invalid"),
    NO_EMAIL_FOUND("No Email Found");

    companion object {
        fun fromRaw(raw: String?): EmailValidationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNVERIFIED
    }
}

/**
 * Filters required for discovering, inspecting, and triaging recruitment contacts on LeadsScreen.
 */
enum class DiscoveryLeadFilter(val label: String) {
    ALL("All"),
    WITH_EMAILS("Jobs with Emails"),
    WITHOUT_EMAILS("Jobs without Emails"),
    DIRECT_RECRUITMENT("Direct Recruitment Emails"),
    VERIFIED_EMAILS("Verified Emails"),
    CAREERS_PAGE("Careers Page Available"),
    READY_TO_APPLY("Ready to Apply"),
    DISCOVERY_FAILED("Discovery Failed"),
}

data class RankedEmailCandidate(
    val email: String,
    val score: Int,
    val sourceField: String,
    val sourceType: String, // TEXT, EXTERNAL_JOB_PAGE, CAREERS_PAGE, WEBSITE, GOOGLE, HUNTER, CACHE
    val sourceUrl: String = "",
    val isExplicitRecruitment: Boolean = false,
    val isGenericContact: Boolean = false,
    val validationStatus: EmailValidationStatus = EmailValidationStatus.PUBLICLY_LISTED,
    val needsManualReview: Boolean = false,
    val reviewReason: String = "",
)

data class EmailValidationResult(
    val email: String,
    val syntaxValid: Boolean,
    val domainValid: Boolean,
    val disposable: Boolean,
    val rejectedReason: String = "",
    val hasMxRecord: Boolean? = null,
    val verifiedByProvider: Boolean = false,
    val status: EmailValidationStatus,
)

data class CompanyWebsiteMatch(
    val websiteUrl: String,
    val domain: String,
    val matchedCompany: Boolean,
    val confidence: Int,
    val reason: String,
)

/**
 * Live progress & telemetry emitted during multi-stage email discovery cycles.
 */
data class DiscoveryProgressStats(
    val isRunning: Boolean = false,
    val isCancelled: Boolean = false,
    val currentStage: String = "",
    val mode: EmailDiscoveryMode = EmailDiscoveryMode.BALANCED,
    val totalScraped: Int = 0,
    val relevantJobs: Int = 0,
    val directEmailsFound: Int = 0,
    val websiteEmailsFound: Int = 0,
    val searchEngineEmailsFound: Int = 0,
    val cachedContactsReused: Int = 0,
    val uniqueCompaniesSearched: Int = 0,
    val applicationLinksFound: Int = 0,
    val failedSearches: Int = 0,
    val searchCallsUsed: Int = 0,
    val searchBudgetCap: Int = 0,
    val processedCount: Int = 0,
    val totalToProcess: Int = 0,
    val lastError: String = "",
) {
    val totalEmailsDiscovered: Int
        get() = directEmailsFound + websiteEmailsFound + searchEngineEmailsFound + cachedContactsReused

    val remainingBudget: Int
        get() = (searchBudgetCap - searchCallsUsed).coerceAtLeast(0)

    val discoverySuccessRatePercent: Int
        get() = if (relevantJobs <= 0) 0 else ((totalEmailsDiscovered * 100.0) / relevantJobs).toInt().coerceIn(0, 100)
}

/**
 * Pure-Kotlin cache TTL policy: 30 days for successful contacts, 7 days for unsuccessful searches.
 */
object DiscoveryCachePolicy {
    const val DAY_MS: Long = 86_400_000L
    const val SUCCESS_CACHE_TTL_MS: Long = 30L * DAY_MS
    const val FAILURE_CACHE_TTL_MS: Long = 7L * DAY_MS

    fun computeExpiryMs(foundUsefulContact: Boolean, nowMs: Long = System.currentTimeMillis()): Long {
        return nowMs + if (foundUsefulContact) SUCCESS_CACHE_TTL_MS else FAILURE_CACHE_TTL_MS
    }

    fun isExpired(expiresAtMs: Long, lastCheckedAtMs: Long, foundUsefulContact: Boolean, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (expiresAtMs > 0L) return nowMs >= expiresAtMs
        if (lastCheckedAtMs <= 0L) return true
        val ttl = if (foundUsefulContact) SUCCESS_CACHE_TTL_MS else FAILURE_CACHE_TTL_MS
        return nowMs - lastCheckedAtMs >= ttl
    }
}
