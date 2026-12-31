package com.example.engine

import java.net.URI
import java.util.concurrent.atomic.AtomicInteger

/**
 * Independent approval state used separately for recipient contact approval
 * and outbound application approval.
 */
enum class ApprovalStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    NEEDS_REVIEW("Needs Review");

    companion object {
        fun fromRaw(raw: String?): ApprovalStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

/**
 * Thread-safe billable API request budget tracker.
 *
 * Strictly enforces the user-configured limit:
 * - A limit <= 0 completely disables all paid discovery requests.
 * - Reservations happen atomically BEFORE firing every HTTP call (including retries and fallbacks).
 * - Never auto-inflates the configured budget.
 */
class BillableBudgetTracker(val limit: Int) {
    private val normalizedLimit: Int = limit.coerceAtLeast(0)
    private val reserved = AtomicInteger(0)

    fun isPaidDiscoveryDisabled(): Boolean = normalizedLimit <= 0

    fun effectiveLimit(): Int = normalizedLimit

    fun usedCount(): Int = reserved.get().coerceAtMost(normalizedLimit)

    fun remaining(): Int = (normalizedLimit - reserved.get()).coerceAtLeast(0)

    fun isExhausted(): Boolean = reserved.get() >= normalizedLimit

    /**
     * Atomically reserves [cost] billable request units before executing an HTTP call.
     * Returns `true` if reserved within budget, `false` if the request must NOT be sent.
     */
    fun tryReserve(cost: Int = 1): Boolean {
        if (cost <= 0) return true
        if (normalizedLimit <= 0) return false
        while (true) {
            val current = reserved.get()
            val next = current + cost
            if (next > normalizedLimit) return false
            if (reserved.compareAndSet(current, next)) return true
        }
    }
}

/**
 * Isolated organic search engine result — never concatenated with unrelated results.
 */
data class SearchOrganicResult(
    val title: String,
    val snippet: String,
    val url: String,
    val email: String = "",
)

/**
 * Result of contextual intent evaluation for an email discovered inside text, comments, or metadata.
 */
data class EmailContextVerdict(
    val accept: Boolean,
    val isRecruiterContext: Boolean,
    val isApplicantComment: Boolean,
    val needsManualReview: Boolean,
    val scoreAdjustment: Int,
    val reason: String,
)

/**
 * Result of strict company / recruitment agency identity verification for a search result or discovered email.
 */
enum class CompanyIdentityLevel {
    EXACT_COMPANY,
    AGENCY_ASSOCIATED,
    UNCERTAIN_REVIEW,
    MISMATCH_REJECTED,
}

data class CompanyIdentityVerdict(
    val level: CompanyIdentityLevel,
    val verifiedDomain: String,
    val websiteUrl: String,
    val needsManualReview: Boolean,
    val confidenceCap: Int,
    val reason: String,
) {
    val accepted: Boolean get() = level != CompanyIdentityLevel.MISMATCH_REJECTED
}

/**
 * Result of evaluating all 10 mandatory safety gates before an automated application send.
 */
data class SendEligibilityResult(
    val allowed: Boolean,
    val blockingReasons: List<String>,
)

/**
 * Lightweight pure-Kotlin snapshot for pre-send gate evaluation so rules can be tested in pure JVM tests.
 */
data class SendGateInput(
    val recipientEmail: String,
    val emailSyntaxValid: Boolean,
    val emailDomainValid: Boolean,
    val emailDisposable: Boolean,
    val emailValidationStatus: EmailValidationStatus,
    val contactApprovalStatus: ApprovalStatus,
    val applicationApprovalStatus: ApprovalStatus,
    val contactNeedsReview: Boolean,
    val isRecipientRelevant: Boolean,
    val jobAvailable: Boolean,
    val isDuplicateApplication: Boolean,
    val hasResumeAttached: Boolean,
    val resumeRequired: Boolean,
    val subject: String,
    val body: String,
    val hasPreviousBounceOrRejection: Boolean,
    val jobTitle: String = "",
    val companyName: String = "",
)

/**
 * Contextual recruitment vs. applicant email classifier.
 * Prevents emailing job seekers who comment on hiring posts, and rejects non-recruitment
 * corporate mailboxes (marketing, sales, billing, privacy, support, tracking).
 */
object ContextualEmailClassifier {

    val RECRUITMENT_INTENT_PHRASES = listOf(
        "send your resume",
        "share your resume",
        "send resume",
        "share your cv",
        "send your cv",
        "send cv",
        "apply at",
        "apply here",
        "apply via",
        "apply to",
        "send your portfolio",
        "share your portfolio",
        "drop your portfolio",
        "drop your resume",
        "drop your cv",
        "interested candidates",
        "email your application",
        "email your resume",
        "submit your resume",
        "submit your cv",
        "submit your application",
        "hiring for",
        "we are hiring",
        "we're hiring",
        "currently hiring",
        "looking to hire",
        "urgent hiring",
        "immediate hiring",
        "join our team",
        "reach out to us",
        "forward your resume",
        "forward your cv",
        "mail your resume",
        "mail your cv",
        "send across your resume",
        "careers page",
        "talent team",
        "hr team",
        "hiring team",
        "recruitment team",
    )

    val APPLICANT_INTENT_PHRASES = listOf(
        "i am interested",
        "i'm interested",
        "im interested",
        "please consider my profile",
        "consider my profile",
        "looking for opportunities",
        "looking for a job",
        "looking for job",
        "open to work",
        "please check my resume",
        "check my resume",
        "find my resume",
        "attached my resume",
        "i need a job",
        "i have applied",
        "already applied",
        "please refer me",
        "can you refer me",
        "kindly refer",
        "here is my email",
        "here's my email",
        "my email is",
        "my contact is",
        "reach me at",
        "contact me at",
        "dm me for my resume",
        "sharing my resume",
        "sharing my cv",
        "sharing my portfolio",
        "please review my profile",
        "i would love to apply",
        "actively looking",
        "job seeker",
        "seeking opportunity",
        "seeking a role",
        "hire me",
        "cfbr",
        "intrested", // common typo in LinkedIn comments
        "interested.",
    )

    val NON_RECRUITMENT_LOCAL_PREFIXES = setOf(
        "marketing", "sales", "billing", "invoice", "invoices", "accounts", "finance",
        "privacy", "dpo", "gdpr", "legal", "compliance", "abuse", "security",
        "support", "help", "helpdesk", "customercare", "service", "feedback",
        "noreply", "no-reply", "no_reply", "donotreply", "do-not-reply",
        "press", "media", "pr", "investor", "investors", "partnerships", "partner",
        "tracking", "track", "analytics", "telemetry", "notifications", "notification",
        "newsletter", "events", "webinar", "ads", "advertising", "sponsor",
        "webmaster", "postmaster", "mailer-daemon", "bounce", "unsubscribe",
    )

    private val NON_RECRUITMENT_FIELD_CUES = listOf(
        "tracking", "analytics", "telemetry", "pixel", "billing", "invoice",
        "payment", "marketing", "privacy", "legal", "meta.ad", "campaignid",
        "utm_", "errorlog", "sentry", "reporter", "applicant", "candidate",
        "likes", "reactions", "likeby", "commenters",
    )

    private val AGENCY_INTENT_PHRASES = listOf(
        "recruitment agency", "staffing", "talent partner", "hiring partner",
        "headhunting", "headhunter", "executive search", "placement",
        "consultancy", "manpower", "recruiting on behalf", "hiring on behalf",
        "on behalf of our client", "our client is hiring", "for our client",
    )

    fun isNonRecruitmentLocalPart(email: String): Boolean {
        val local = email.substringBefore('@').lowercase().substringBefore('+')
        if (local.isBlank()) return true
        return NON_RECRUITMENT_LOCAL_PREFIXES.any { bad ->
            local == bad || local.startsWith("$bad.") || local.startsWith("$bad-") || local.startsWith("${bad}_")
        }
    }

    fun isUnrelatedMetadataField(sourceField: String): Boolean {
        val f = sourceField.lowercase()
        return NON_RECRUITMENT_FIELD_CUES.any { it in f }
    }

    fun isCommentOrReplyField(sourceField: String): Boolean {
        val f = sourceField.lowercase()
        return f.startsWith("comments") || f.startsWith("topcomments") ||
            f.startsWith("replies") || ".comments" in f || ".replies" in f
    }

    /**
     * Classifies an extracted email using its surrounding context window (~±180 chars),
     * source field, and whether a comment author matches the original post author.
     */
    fun evaluateContext(
        email: String,
        surroundingText: String,
        sourceField: String,
        isExplicitRecruiterField: Boolean = false,
        commentAuthorMatchesPostAuthor: Boolean? = null,
    ): EmailContextVerdict {
        val cleanEmail = EmailExtractorAndRanker.sanitizeCandidateEmail(email)
        if (cleanEmail.isBlank() || '@' !in cleanEmail) {
            return EmailContextVerdict(false, false, false, false, -100, "Invalid email")
        }

        if (isNonRecruitmentLocalPart(cleanEmail)) {
            val local = cleanEmail.substringBefore('@')
            return EmailContextVerdict(
                accept = false,
                isRecruiterContext = false,
                isApplicantComment = false,
                needsManualReview = false,
                scoreAdjustment = -100,
                reason = "Rejected non-recruitment mailbox ($local@)",
            )
        }

        if (!isExplicitRecruiterField && isUnrelatedMetadataField(sourceField)) {
            return EmailContextVerdict(
                accept = false,
                isRecruiterContext = false,
                isApplicantComment = false,
                needsManualReview = false,
                scoreAdjustment = -100,
                reason = "Rejected email from unrelated metadata field ($sourceField)",
            )
        }

        val lower = surroundingText.lowercase()
        val window = extractWindowAroundEmail(lower, cleanEmail, radius = 180)
        val hasRecruitmentIntent = RECRUITMENT_INTENT_PHRASES.any { it in window } ||
            RECRUITMENT_INTENT_PHRASES.any { it in lower && window.length < 140 }
        val hasApplicantIntent = APPLICANT_INTENT_PHRASES.any { it in window }
        val inComment = isCommentOrReplyField(sourceField)

        val local = cleanEmail.substringBefore('@')
        val isHrPrefix = EmailExtractorAndRanker.HIGH_PRIORITY_RECRUITMENT_PREFIXES.any { cleanEmail.startsWith(it) }
        val domain = cleanEmail.substringAfter('@')
        val isPersonalDomain = domain in setOf(
            "gmail.com", "yahoo.com", "yahoo.co.in", "outlook.com", "hotmail.com",
            "icloud.com", "live.com", "proton.me", "protonmail.com", "rediffmail.com",
        )

        // Explicit recruitment metadata field (e.g. recruiter.email, jobPosterEmail, contactEmail)
        if (isExplicitRecruiterField) {
            return if (hasApplicantIntent && !hasRecruitmentIntent) {
                EmailContextVerdict(
                    accept = false,
                    isRecruiterContext = false,
                    isApplicantComment = true,
                    needsManualReview = true,
                    scoreAdjustment = -60,
                    reason = "Flagged applicant-intent text inside explicit field ($sourceField)",
                )
            } else {
                EmailContextVerdict(
                    accept = true,
                    isRecruiterContext = true,
                    isApplicantComment = false,
                    needsManualReview = false,
                    scoreAdjustment = 10,
                    reason = "Explicit recruitment contact field ($sourceField)",
                )
            }
        }

        // Comment / reply filtering — highest risk of emailing another job seeker!
        if (inComment) {
            // If we know the commenter is NOT the original post author
            if (commentAuthorMatchesPostAuthor == false) {
                return if (hasApplicantIntent) {
                    EmailContextVerdict(
                        accept = false,
                        isRecruiterContext = false,
                        isApplicantComment = true,
                        needsManualReview = false,
                        scoreAdjustment = -100,
                        reason = "Rejected job-seeker comment by non-author commenter",
                    )
                } else if (isHrPrefix && hasRecruitmentIntent) {
                    // Someone else dropped a company HR inbox with explicit hiring instructions — flag for manual review only
                    EmailContextVerdict(
                        accept = true,
                        isRecruiterContext = true,
                        isApplicantComment = false,
                        needsManualReview = true,
                        scoreAdjustment = -20,
                        reason = "Third-party commenter shared HR email; manual review required",
                    )
                } else {
                    EmailContextVerdict(
                        accept = false,
                        isRecruiterContext = false,
                        isApplicantComment = isPersonalDomain || hasApplicantIntent,
                        needsManualReview = false,
                        scoreAdjustment = -100,
                        reason = "Rejected unverified email in comment by non-author",
                    )
                }
            }

            // Comment author matches post author (common LinkedIn pattern: "Email in first comment!")
            if (commentAuthorMatchesPostAuthor == true) {
                if (hasApplicantIntent && !hasRecruitmentIntent) {
                    return EmailContextVerdict(
                        accept = false,
                        isRecruiterContext = false,
                        isApplicantComment = true,
                        needsManualReview = false,
                        scoreAdjustment = -100,
                        reason = "Rejected applicant-intent phrase in author comment",
                    )
                }
                return EmailContextVerdict(
                    accept = true,
                    isRecruiterContext = hasRecruitmentIntent || isHrPrefix,
                    isApplicantComment = false,
                    needsManualReview = !hasRecruitmentIntent && isPersonalDomain,
                    scoreAdjustment = if (hasRecruitmentIntent) 5 else -5,
                    reason = "Original post author comment",
                )
            }

            // Unknown comment author: require strong recruitment intent AND reject applicant/personal-email comments
            if (hasApplicantIntent || (isPersonalDomain && !hasRecruitmentIntent)) {
                return EmailContextVerdict(
                    accept = false,
                    isRecruiterContext = false,
                    isApplicantComment = true,
                    needsManualReview = false,
                    scoreAdjustment = -100,
                    reason = "Rejected likely job-seeker comment (unknown author)",
                )
            }
            if (!hasRecruitmentIntent && !isHrPrefix) {
                return EmailContextVerdict(
                    accept = false,
                    isRecruiterContext = false,
                    isApplicantComment = false,
                    needsManualReview = false,
                    scoreAdjustment = -100,
                    reason = "Rejected comment email without recruitment intent",
                )
            }
            return EmailContextVerdict(
                accept = true,
                isRecruiterContext = hasRecruitmentIntent,
                isApplicantComment = false,
                needsManualReview = true,
                scoreAdjustment = -15,
                reason = "Recruitment email in comment with unknown author; review required",
            )
        }

        // Main job description / post body / careers page
        if (hasApplicantIntent && !hasRecruitmentIntent) {
            return EmailContextVerdict(
                accept = false,
                isRecruiterContext = false,
                isApplicantComment = true,
                needsManualReview = true,
                scoreAdjustment = -80,
                reason = "Rejected email paired with applicant-intent text ($local@)",
            )
        }

        if (hasRecruitmentIntent) {
            return EmailContextVerdict(
                accept = true,
                isRecruiterContext = true,
                isApplicantComment = false,
                needsManualReview = false,
                scoreAdjustment = 8,
                reason = "Confirmed recruitment application instructions",
            )
        }

        // No explicit intent phrase: corporate HR/careers emails accepted; personal emails flagged for review
        return if (isPersonalDomain && !isHrPrefix) {
            EmailContextVerdict(
                accept = true,
                isRecruiterContext = false,
                isApplicantComment = false,
                needsManualReview = true,
                scoreAdjustment = -15,
                reason = "Personal email in post without explicit hiring phrase; manual review recommended",
            )
        } else {
            EmailContextVerdict(
                accept = true,
                isRecruiterContext = isHrPrefix,
                isApplicantComment = false,
                needsManualReview = false,
                scoreAdjustment = 0,
                reason = "Listed in primary job content ($sourceField)",
            )
        }
    }

    private fun extractWindowAroundEmail(lowerText: String, cleanEmail: String, radius: Int): String {
        if (lowerText.isBlank()) return ""
        val idx = lowerText.indexOf(cleanEmail.lowercase())
        if (idx < 0) {
            val local = cleanEmail.substringBefore('@').lowercase()
            val localIdx = if (local.length >= 3) lowerText.indexOf(local) else -1
            if (localIdx < 0) return lowerText.take(radius * 2)
            val start = (localIdx - radius).coerceAtLeast(0)
            val end = (localIdx + local.length + radius).coerceAtMost(lowerText.length)
            return lowerText.substring(start, end)
        }
        val start = (idx - radius).coerceAtLeast(0)
        val end = (idx + cleanEmail.length + radius).coerceAtMost(lowerText.length)
        return lowerText.substring(start, end)
    }

    /**
     * Strictly verifies whether a single isolated search result (and optional candidate email)
     * belongs to [companyName] / [knownDomain] / [jobEmployer], or to a recruitment agency
     * explicitly associated with the vacancy. Rejects unrelated companies.
     */
    fun evaluateCompanyIdentityMatch(
        result: SearchOrganicResult,
        candidateEmail: String,
        companyName: String,
        knownDomain: String = "",
        jobEmployer: String = "",
    ): CompanyIdentityVerdict {
        val targetCompany = companyName.ifBlank { jobEmployer }.trim()
        val emailDomain = candidateEmail.substringAfter('@', "").lowercase().removePrefix("www.")
        val resultDomain = EmailExtractorAndRanker.extractOfficialDomain(result.url)
        val cleanKnownDomain = knownDomain.lowercase().removePrefix("www.").trim()
        val combinedText = "${result.title} ${result.snippet}".lowercase()
        val targetNorm = ApifyNormalizer.normalizeCompanyName(targetCompany)
        val employerNorm = ApifyNormalizer.normalizeCompanyName(jobEmployer)

        fun domainMatchesKnown(d: String): Boolean {
            if (d.isBlank() || cleanKnownDomain.isBlank()) return false
            return d == cleanKnownDomain || d.endsWith(".$cleanKnownDomain")
        }

        val emailMatchesKnown = domainMatchesKnown(emailDomain)
        val urlMatchesKnown = domainMatchesKnown(resultDomain)

        val emailMatchesCompany = if (emailDomain.isNotBlank() && targetCompany.isNotBlank()) {
            EmailExtractorAndRanker.verifyDomainMatchesCompany(emailDomain, targetCompany).matchedCompany ||
                (jobEmployer.isNotBlank() && EmailExtractorAndRanker.verifyDomainMatchesCompany(emailDomain, jobEmployer).matchedCompany)
        } else false

        val urlMatchesCompany = if (resultDomain.isNotBlank() && targetCompany.isNotBlank()) {
            EmailExtractorAndRanker.verifyDomainMatchesCompany(resultDomain, targetCompany).matchedCompany ||
                (jobEmployer.isNotBlank() && EmailExtractorAndRanker.verifyDomainMatchesCompany(resultDomain, jobEmployer).matchedCompany)
        } else false

        val mentionsCompany = (targetNorm.length >= 3 && ApifyNormalizer.normalizeCompanyName(combinedText).contains(targetNorm)) ||
            (targetCompany.length >= 3 && combinedText.contains(targetCompany.lowercase())) ||
            (employerNorm.length >= 3 && ApifyNormalizer.normalizeCompanyName(combinedText).contains(employerNorm))

        val isAgencyContext = AGENCY_INTENT_PHRASES.any { it in combinedText } ||
            AGENCY_INTENT_PHRASES.any { it in result.url.lowercase() } ||
            "staffing" in emailDomain || "recruit" in emailDomain || "talent" in emailDomain || "consult" in emailDomain

        val websiteUrl = if (result.url.startsWith("http", ignoreCase = true) && resultDomain.isNotBlank()) {
            runCatching {
                val u = URI(result.url)
                "${u.scheme ?: "https"}://${u.host}"
            }.getOrDefault("https://$resultDomain")
        } else if (cleanKnownDomain.isNotBlank()) {
            "https://$cleanKnownDomain"
        } else ""

        // 1. Strict known registered domain match
        if (emailMatchesKnown || (candidateEmail.isBlank() && urlMatchesKnown)) {
            return CompanyIdentityVerdict(
                level = CompanyIdentityLevel.EXACT_COMPANY,
                verifiedDomain = cleanKnownDomain,
                websiteUrl = websiteUrl,
                needsManualReview = false,
                confidenceCap = 95,
                reason = "Matches registered company domain ($cleanKnownDomain)",
            )
        }

        // 2. Strong company domain match (email domain matches company OR result URL matches company & email aligns)
        if (emailMatchesCompany) {
            return CompanyIdentityVerdict(
                level = CompanyIdentityLevel.EXACT_COMPANY,
                verifiedDomain = emailDomain,
                websiteUrl = if (urlMatchesCompany) websiteUrl else "https://$emailDomain",
                needsManualReview = false,
                confidenceCap = 88,
                reason = "Email domain ($emailDomain) matches '$targetCompany'",
            )
        }

        // 3. No email yet — verify URL identity strictly
        if (candidateEmail.isBlank()) {
            return if (urlMatchesCompany) {
                CompanyIdentityVerdict(
                    level = CompanyIdentityLevel.EXACT_COMPANY,
                    verifiedDomain = resultDomain,
                    websiteUrl = websiteUrl,
                    needsManualReview = false,
                    confidenceCap = 85,
                    reason = "Result URL domain ($resultDomain) matches '$targetCompany'",
                )
            } else {
                CompanyIdentityVerdict(
                    level = CompanyIdentityLevel.MISMATCH_REJECTED,
                    verifiedDomain = "",
                    websiteUrl = "",
                    needsManualReview = false,
                    confidenceCap = 0,
                    reason = "Search result URL domain ($resultDomain) does not match '$targetCompany'",
                )
            }
        }

        // 4. External recruitment agency explicitly associated with the vacancy/company
        if (isAgencyContext && mentionsCompany) {
            return CompanyIdentityVerdict(
                level = CompanyIdentityLevel.AGENCY_ASSOCIATED,
                verifiedDomain = emailDomain.ifBlank { resultDomain },
                websiteUrl = websiteUrl,
                needsManualReview = true,
                confidenceCap = 72,
                reason = "External recruitment agency email ($emailDomain) explicitly references '$targetCompany' — review recommended",
            )
        }

        // 5. Email hosted on official company page URL, but third-party mail domain (e.g. Gmail or parent group)
        if ((urlMatchesKnown || urlMatchesCompany) && !isAgencyContext) {
            val isPersonal = emailDomain in setOf(
                "gmail.com", "yahoo.com", "yahoo.co.in", "outlook.com", "hotmail.com", "zoho.com",
            )
            return if (isPersonal) {
                CompanyIdentityVerdict(
                    level = CompanyIdentityLevel.UNCERTAIN_REVIEW,
                    verifiedDomain = resultDomain,
                    websiteUrl = websiteUrl,
                    needsManualReview = true,
                    confidenceCap = 68,
                    reason = "Personal email listed on official company page ($resultDomain) — manual review required",
                )
            } else {
                // e.g. parent brand or subsidiary listed on official company page — flag for review
                CompanyIdentityVerdict(
                    level = CompanyIdentityLevel.UNCERTAIN_REVIEW,
                    verifiedDomain = resultDomain,
                    websiteUrl = websiteUrl,
                    needsManualReview = true,
                    confidenceCap = 65,
                    reason = "Email domain ($emailDomain) differs from company page ($resultDomain) — manual review required",
                )
            }
        }

        // 6. Unrelated company or aggregator result — REJECT!
        return CompanyIdentityVerdict(
            level = CompanyIdentityLevel.MISMATCH_REJECTED,
            verifiedDomain = "",
            websiteUrl = "",
            needsManualReview = false,
            confidenceCap = 0,
            reason = "Rejected mismatched domain '$emailDomain' (result URL '$resultDomain') for '$targetCompany'",
        )
    }
}

/**
 * Mandatory 10-gate pre-send eligibility checker for automated outreach queue sending.
 */
object SendApprovalGate {

    fun evaluate(input: SendGateInput): SendEligibilityResult {
        val blockers = mutableListOf<String>()

        // 1. Recipient relevance
        if (!input.isRecipientRelevant || input.contactNeedsReview) {
            blockers.add("Recipient relevance needs manual review")
        }

        // 2. Email validity
        if (input.recipientEmail.isBlank() || !input.emailSyntaxValid || !input.emailDomainValid ||
            input.emailDisposable || input.emailValidationStatus == EmailValidationStatus.INVALID ||
            ContextualEmailClassifier.isNonRecruitmentLocalPart(input.recipientEmail)
        ) {
            blockers.add("Recipient email is missing, invalid, or non-recruitment")
        }

        // 3. Independent contact approval
        if (input.contactApprovalStatus != ApprovalStatus.APPROVED) {
            blockers.add("Contact not approved (${input.contactApprovalStatus.label})")
        }

        // 4. Independent application approval
        if (input.applicationApprovalStatus != ApprovalStatus.APPROVED) {
            blockers.add("Application not approved (${input.applicationApprovalStatus.label})")
        }

        // 5. Job availability
        if (!input.jobAvailable) {
            blockers.add("Job is no longer active/available")
        }

        // 6. Duplicate application status
        if (input.isDuplicateApplication) {
            blockers.add("Duplicate application detected for this company or recipient")
        }

        // 7. Resume availability
        if (input.resumeRequired && !input.hasResumeAttached) {
            blockers.add("Default resume is missing")
        }

        // 8. Correct subject
        if (input.subject.trim().length < 5) {
            blockers.add("Email subject is missing or too short")
        }

        // 9. Correct cover letter body
        if (input.body.trim().length < 30) {
            blockers.add("Cover letter body is missing or too short")
        }

        // 10. Previous bounce / rejection history
        if (input.hasPreviousBounceOrRejection) {
            blockers.add("Previous bounce or rejection recorded for this lead/recipient")
        }

        return SendEligibilityResult(
            allowed = blockers.isEmpty(),
            blockingReasons = blockers,
        )
    }
}
