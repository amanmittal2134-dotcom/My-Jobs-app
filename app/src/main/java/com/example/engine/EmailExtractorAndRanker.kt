package com.example.engine

import java.net.URI
import kotlin.math.pow

/**
 * Pure-Kotlin advanced recruitment email extractor, quality ranker, validator,
 * company-domain verifier, robots.txt parser, and retry backoff helper.
 * Kept free of android.* and org.json.* so it runs directly inside JVM unit tests.
 */
object EmailExtractorAndRanker {
    private val HTML_BREAK_REGEX = Regex("""(?i)<br\s*/?>|</p>|</div>|</li>|</tr>""")
    private val WORD_DOT_REGEX = Regex("""(?i)\s+dot\s+""")
    private val HEX_ID_REGEX = Regex("""^[0-9a-f]{24,}$""")
    private val DIMENSION_REGEX = Regex("""^\d+x\d+$""")
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]""")
    private val TOKEN_SEPARATOR_REGEX = Regex("""[^a-z0-9]+""")

    private val EMAIL_REGEX = Regex(
        """[a-zA-Z0-9._%+\-]+@[a-zA-Z0-9.\-]+\.[a-zA-Z]{2,24}""",
        RegexOption.IGNORE_CASE,
    )

    private val STRICT_EMAIL_REGEX = Regex(
        """^[a-zA-Z0-9](?:[a-zA-Z0-9._%+\-]{0,62}[a-zA-Z0-9])?@(?:[a-zA-Z0-9](?:[a-zA-Z0-9\-]{0,61}[a-zA-Z0-9])?\.)+[a-zA-Z]{2,24}$"""
    )

    private val MAILTO_HREF_REGEX = Regex(
        """(?i)mailto:\s*([^"'<>\s?&#]+(?:\?[^"'<>\s]+)?)"""
    )

    private val HTML_SCRIPT_STYLE_REGEX = Regex(
        """(?is)<(script|style|noscript)[^>]*>.*?</\1>"""
    )

    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val URL_REGEX = Regex("""https?://[^\s"'<>)\]]+""", RegexOption.IGNORE_CASE)
    private val HREF_REGEX = Regex("""(?i)href\s*=\s*["']([^"'#]+)["']""")

    private val OBFUSCATED_AT_REGEX = Regex(
        """(?i)(?<=[a-z0-9._%+\-])\s*(?:\[\s*at\s*\]|\(\s*at\s*\)|\{\s*at\s*\}|<\s*at\s*>|\s+at\s+the\s+rate\s+(?:of\s+)?)\s*(?=[a-z0-9.\-])"""
    )

    private val OBFUSCATED_DOT_REGEX = Regex(
        """(?i)(?<=[a-z0-9\-])\s*(?:\[\s*dot\s*\]|\(\s*dot\s*\)|\{\s*dot\s*\}|<\s*dot\s*>)\s*(?=[a-z]{2,})"""
    )

    private val OBFUSCATED_WORD_AT_DOT_REGEX = Regex(
        """(?i)\b([a-z0-9._%+\-]+)\s+at\s+([a-z0-9\-]+)\s+dot\s+([a-z]{2,}(?:\s+dot\s+[a-z]{2,})?)\b"""
    )

    private val SPACED_AT_REGEX = Regex(
        """(?i)(?<=[a-z0-9._%+\-])\s*@\s*(?=[a-z0-9\-]+\.[a-z]{2,})"""
    )

    val HIGH_PRIORITY_RECRUITMENT_PREFIXES = listOf(
        "hr@", "careers@", "career@", "jobs@", "job@", "recruitment@", "recruiting@",
        "recruit@", "hiring@", "talent@", "apply@", "people@", "joinus@", "join@",
        "resumes@", "resume@", "cv@", "opportunities@", "internships@", "work@",
        "team@", "hrd@", "hrteam@", "talentacquisition@", "ta@",
    )

    val GENERAL_CONTACT_PREFIXES = listOf(
        "info@", "contact@", "hello@", "office@", "admin@", "enquiries@", "inquiry@", "connect@",
    )

    val REJECTED_LOCAL_PREFIXES = listOf(
        "noreply", "no-reply", "no_reply", "donotreply", "do-not-reply",
        "privacy", "abuse", "billing", "invoice", "invoices", "finance", "accounts",
        "legal", "webmaster", "mailer-daemon", "postmaster", "bounce", "unsubscribe",
        "notifications", "notification", "newsletter", "security", "dpo", "gdpr",
        "compliance", "press", "media", "investor", "investors", "pr", "support",
        "help", "helpdesk", "customercare", "service", "feedback",
        "marketing", "sales", "ads", "advertising", "sponsor", "partnerships",
        "tracking", "track", "analytics", "telemetry", "events", "webinar",
        "example", "test", "yourname", "username", "name", "email", "user",
        "john.doe", "jane.doe", "someone", "abc", "xyz",
    )

    val REJECTED_DOMAINS = setOf(
        "example.com", "example.org", "example.net", "test.com", "domain.com",
        "company.com", "yourdomain.com", "yourcompany.com", "email.com",
        "sentry.io", "sentry-next.wixpress.com", "wixpress.com", "wix.com",
        "schema.org", "w3.org", "cloudflare.com", "amazonaws.com",
        "linkedin.com", "naukri.com", "indeed.com", "glassdoor.com",
        "monster.com", "shine.com", "foundit.in", "timesjobs.com",
        "apify.com", "google.com", "gstatic.com", "googleapis.com",
        "googletagmanager.com", "facebook.com", "instagram.com", "twitter.com",
        "x.com", "youtube.com", "github.com", "medium.com", "substack.com",
        "apple.com", "microsoft.com", "adobe.com", "figma.com", "canva.com",
        "greenhouse.io", "lever.co", "ashbyhq.com", "myworkdayjobs.com",
        "workday.com", "bamboohr.com", "smartrecruiters.com", "icims.com",
        "jobvite.com", "workable.com", "recruitee.com", "breezy.hr",
    )

    val DISPOSABLE_DOMAINS = setOf(
        "mailinator.com", "guerrillamail.com", "guerrillamail.net", "10minutemail.com",
        "tempmail.com", "temp-mail.org", "yopmail.com", "throwawaymail.com",
        "getnada.com", "sharklasers.com", "trashmail.com", "fakeinbox.com",
        "dispostable.com", "maildrop.cc", "mohmal.com", "tempail.com",
    )

    private val NON_COMPANY_HOST_SUFFIXES = setOf(
        "linkedin.com", "lnkd.in", "naukri.com", "indeed.com", "glassdoor.com",
        "wellfound.com", "angel.co", "instahyre.com", "cutshort.io", "internshala.com",
        "monster.com", "foundit.in", "shine.com", "greenhouse.io", "lever.co",
        "ashbyhq.com", "myworkdayjobs.com", "workday.com", "bamboohr.com",
        "smartrecruiters.com", "icims.com", "jobvite.com", "workable.com",
        "recruitee.com", "breezy.hr", "keka.com", "darwinbox.in", "freshteam.com",
        "google.com", "docs.google.com", "forms.gle", "typeform.com", "tally.so",
        "notion.site", "notion.so", "airtable.com", "jotform.com", "facebook.com",
        "instagram.com", "twitter.com", "x.com", "youtube.com", "reddit.com",
        "wikipedia.org", "crunchbase.com", "ambitionbox.com", "ziprecruiter.com",
        "simplyhired.com", "apify.com", "bit.ly", "tinyurl.com", "t.co",
    )

    private val INVALID_FILE_EXTENSIONS = listOf(
        ".png", ".jpg", ".jpeg", ".webp", ".gif", ".svg", ".ico", ".bmp",
        ".js", ".mjs", ".css", ".map", ".json", ".xml", ".woff", ".woff2",
        ".ttf", ".eot", ".mp4", ".mp3", ".pdf", ".zip", ".wasm",
    )

    val DEFAULT_CAREERS_PATHS = listOf(
        "/careers",
        "/jobs",
        "/career",
        "/join-us",
        "/work-with-us",
        "/contact",
        "/contact-us",
        "/we-are-hiring",
    )

    private val CAREERS_LINK_CUES = listOf(
        "career", "careers", "jobs", "join-us", "joinus", "work-with-us",
        "hiring", "openings", "open-roles", "opportunities", "contact", "apply", "talent",
    )

    private val PERSONAL_MAIL_DOMAINS = setOf(
        "gmail.com", "yahoo.com", "yahoo.co.in", "outlook.com", "hotmail.com",
        "icloud.com", "live.com", "proton.me", "protonmail.com", "zohomail.com", "zoho.com",
    )

    // Structured fields explicitly containing recruitment/job email addresses
    val EXPLICIT_EMAIL_FIELDS = listOf(
        "contactEmail", "contact_email", "applicationEmail", "application_email",
        "recruiterEmail", "recruiter_email", "jobPosterEmail", "job_poster_email",
        "posterEmail", "hrEmail", "hr_email", "applyEmail", "apply_email", "email",
    )

    // Content fields checked simultaneously for emails (never stopping on the first populated field)
    val ALL_DESCRIPTION_FIELDS = listOf(
        "description", "descriptionText", "descriptionHtml", "descriptionHTML",
        "htmlDescription", "jobDescription", "jobDescriptionText", "jobDescriptionHtml",
        "job_description", "text", "content", "postText", "post_text", "postContent",
        "commentary", "caption", "message", "summary", "fullText", "body",
        "applyUrl", "externalApplyLink", "applicationInstructions", "howToApply",
    )

    /**
     * Decodes URL encoding (%40, %2E), HTML entities (&#64;, &#x40;, &commat;), mailto:,
     * strips script/style/tags safely, and de-obfuscates common recruiter email patterns.
     */
    fun normalizeContentForExtraction(raw: String): String {
        if (raw.isBlank()) return ""
        var s = raw
            .replace(HTML_SCRIPT_STYLE_REGEX, " ")
            // Preserve mailto targets before stripping HTML tags
            .let { text ->
                MAILTO_HREF_REGEX.replace(text) { m ->
                    val target = m.groupValues[1].substringBefore('?')
                    " mailto:${decodeEntitiesAndUrl(target)} "
                }
            }
            .replace(HTML_BREAK_REGEX, "\n")
            .replace(HTML_TAG_REGEX, " ")
        s = decodeEntitiesAndUrl(s)
        s = s.replace("mailto:", " ", ignoreCase = true)
        s = OBFUSCATED_DOT_REGEX.replace(s, ".")
        s = OBFUSCATED_AT_REGEX.replace(s, "@")
        s = OBFUSCATED_WORD_AT_DOT_REGEX.replace(s) { m ->
            val domainTail = m.groupValues[3].replace(WORD_DOT_REGEX, ".")
            "${m.groupValues[1]}@${m.groupValues[2]}.$domainTail"
        }
        s = SPACED_AT_REGEX.replace(s, "@")
        return s
    }

    private fun decodeEntitiesAndUrl(input: String): String {
        var s = input
            .replace("%40", "@", ignoreCase = true)
            .replace("%2e", ".", ignoreCase = true)
            .replace("%2b", "+", ignoreCase = true)
            .replace("%2d", "-", ignoreCase = true)
            .replace("%5f", "_", ignoreCase = true)
            .replace("%20", " ")
            .replace("&#64;", "@")
            .replace("&#x40;", "@", ignoreCase = true)
            .replace("&#064;", "@")
            .replace("&commat;", "@", ignoreCase = true)
            .replace("&#46;", ".")
            .replace("&#x2e;", ".", ignoreCase = true)
            .replace("&#046;", ".")
            .replace("&period;", ".", ignoreCase = true)
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
        // Decode double-encoded %2540 or %252E once
        if ("%2540" in s.lowercase() || "%252e" in s.lowercase()) {
            s = s.replace("%2540", "@", ignoreCase = true).replace("%252e", ".", ignoreCase = true)
        }
        return s
    }

    /**
     * Extracts all valid, deduplicated email addresses from text, HTML, mailto links, URL-encoding,
     * HTML entities, and obfuscations.
     */
    fun extractAllValidEmails(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return extractFromNormalized(raw, normalizeContentForExtraction(raw))
    }

    private fun extractFromNormalized(raw: String, normalized: String): List<String> {
        // Preserve mailto priority and validate each distinct address once.
        val candidates = linkedSetOf<String>()
        MAILTO_HREF_REGEX.findAll(raw).forEach { match ->
            val target = decodeEntitiesAndUrl(match.groupValues[1].substringBefore('?'))
            candidates.add(sanitizeCandidateEmail(target))
        }
        EMAIL_REGEX.findAll(normalized).forEach { match ->
            candidates.add(sanitizeCandidateEmail(match.value))
        }
        return candidates.filter { candidate ->
            val validation = validateEmailSyntaxAndDomain(candidate)
            validation.syntaxValid && validation.domainValid && !validation.disposable
        }
    }

    fun sanitizeCandidateEmail(raw: String): String {
        return raw.trim()
            .trim('<', '>', '"', '\'', '(', ')', '[', ']', '{', '}', ',', ';', ':', '!', '?', '.', '/', '\\')
            .lowercase()
    }

    fun isDisposableDomain(domain: String): Boolean {
        val d = domain.lowercase().removePrefix("www.")
        return d in DISPOSABLE_DOMAINS || DISPOSABLE_DOMAINS.any { d.endsWith(".$it") }
    }

    /**
     * Performs strict syntax, domain, asset-extension, tracking/placeholder, platform, and disposable validation.
     * Never returns [EmailValidationStatus.VERIFIED_BY_PROVIDER] from syntax alone.
     */
    fun validateEmailSyntaxAndDomain(
        rawEmail: String,
        hasMxRecord: Boolean? = null,
        verifiedByProvider: Boolean = false,
        isPubliclyListed: Boolean = true,
    ): EmailValidationResult {
        val email = sanitizeCandidateEmail(rawEmail)
        if (email.isBlank()) {
            return EmailValidationResult(
                email = "",
                syntaxValid = false,
                domainValid = false,
                disposable = false,
                rejectedReason = "Empty email",
                status = EmailValidationStatus.NO_EMAIL_FOUND,
            )
        }
        val syntaxOk = STRICT_EMAIL_REGEX.matches(email) && ".." !in email && email.length <= 254
        if (!syntaxOk) {
            return EmailValidationResult(
                email = email,
                syntaxValid = false,
                domainValid = false,
                disposable = false,
                rejectedReason = "Invalid email syntax",
                status = EmailValidationStatus.INVALID,
            )
        }
        val local = email.substringBefore('@')
        val domain = email.substringAfter('@')

        if (INVALID_FILE_EXTENSIONS.any { domain.endsWith(it) || email.endsWith(it) }) {
            return EmailValidationResult(email, true, false, false, "Image or asset filename", status = EmailValidationStatus.INVALID)
        }
        if (REJECTED_DOMAINS.any { domain == it || domain.endsWith(".$it") }) {
            return EmailValidationResult(email, true, false, false, "Placeholder, tracking, or platform domain", status = EmailValidationStatus.INVALID)
        }
        if (HEX_ID_REGEX.matches(local) || DIMENSION_REGEX.matches(local)) {
            return EmailValidationResult(email, true, false, false, "Tracking or image token", status = EmailValidationStatus.INVALID)
        }
        val localPrefixBase = local.substringBefore('+').trim()
        if (REJECTED_LOCAL_PREFIXES.any { bad -> localPrefixBase == bad || localPrefixBase.startsWith("$bad.") || localPrefixBase.startsWith("$bad-") || localPrefixBase.startsWith("${bad}_") }) {
            return EmailValidationResult(email, true, false, false, "Non-recruitment address ($localPrefixBase@)", status = EmailValidationStatus.INVALID)
        }
        if (domain.startsWith("mg.") || domain.startsWith("bounce.") || domain.startsWith("email.") && domain.count { it == '.' } >= 2 && "mailchimp" in domain) {
            return EmailValidationResult(email, true, false, false, "Bulk/tracking subdomain", status = EmailValidationStatus.INVALID)
        }
        val tld = domain.substringAfterLast('.')
        val domainValid = tld.length in 2..24 && tld.all { it.isLetter() } && hasMxRecord != false
        val disposable = isDisposableDomain(domain)
        if (!domainValid || disposable) {
            return EmailValidationResult(
                email = email,
                syntaxValid = true,
                domainValid = domainValid,
                disposable = disposable,
                rejectedReason = if (disposable) "Disposable domain" else "Domain invalid or missing MX records",
                hasMxRecord = hasMxRecord,
                status = EmailValidationStatus.INVALID,
            )
        }
        val status = when {
            verifiedByProvider -> EmailValidationStatus.VERIFIED_BY_PROVIDER
            isPubliclyListed -> EmailValidationStatus.PUBLICLY_LISTED
            hasMxRecord == true -> EmailValidationStatus.DOMAIN_VALID
            else -> EmailValidationStatus.UNVERIFIED
        }
        return EmailValidationResult(
            email = email,
            syntaxValid = true,
            domainValid = true,
            disposable = false,
            hasMxRecord = hasMxRecord,
            verifiedByProvider = verifiedByProvider,
            status = status,
        )
    }

    /**
     * Scores a discovered email address using the exact priority rubric (0–100):
     * 100 explicit in original job post · 95 official job page · 90 official careers page ·
     * 85 public company HR · 80 recruiter business email · 60 general company contact · 0 invalid.
     */
    fun scoreCandidate(
        email: String,
        sourceType: String,
        sourceField: String,
        sourceUrl: String = "",
        companyName: String = "",
        verifiedDomain: String = "",
    ): RankedEmailCandidate {
        val clean = sanitizeCandidateEmail(email)
        val validation = validateEmailSyntaxAndDomain(clean)
        if (!validation.syntaxValid || !validation.domainValid || validation.disposable) {
            return RankedEmailCandidate(
                email = clean,
                score = 0,
                sourceField = sourceField,
                sourceType = sourceType,
                sourceUrl = sourceUrl,
                validationStatus = EmailValidationStatus.INVALID,
            )
        }

        val domain = clean.substringAfter('@')
        val isHrPrefix = HIGH_PRIORITY_RECRUITMENT_PREFIXES.any { clean.startsWith(it) }
        val isGeneralPrefix = GENERAL_CONTACT_PREFIXES.any { clean.startsWith(it) }
        val isPersonalDomain = domain in PERSONAL_MAIL_DOMAINS
        val matchesVerifiedDomain = verifiedDomain.isNotBlank() &&
            (domain == verifiedDomain.lowercase() || domain.endsWith(".${verifiedDomain.lowercase()}"))
        val matchesCompanyName = companyName.isNotBlank() && verifyDomainMatchesCompany(domain, companyName).matchedCompany

        val baseScore = when (sourceType.uppercase()) {
            "TEXT" -> when {
                sourceField in EXPLICIT_EMAIL_FIELDS || "contactEmail" in sourceField || "applicationEmail" in sourceField || "recruiterEmail" in sourceField || "jobPosterEmail" in sourceField -> 100
                isHrPrefix -> 100
                !isGeneralPrefix && !isPersonalDomain -> 95
                isGeneralPrefix -> 85
                else -> 80 // Direct Gmail/Outlook recruiter email explicitly listed in hiring post
            }
            "EXTERNAL_JOB_PAGE" -> when {
                isHrPrefix -> 95
                !isGeneralPrefix -> 90
                else -> 75
            }
            "CAREERS_PAGE" -> when {
                isHrPrefix -> 90
                !isGeneralPrefix -> 85
                else -> 70
            }
            "WEBSITE" -> when {
                isHrPrefix -> 85
                !isGeneralPrefix -> 75
                else -> 60
            }
            "GOOGLE", "SERPER", "GOOGLE_CSE" -> when {
                isHrPrefix && (matchesVerifiedDomain || matchesCompanyName) -> 85
                isHrPrefix -> 80
                !isGeneralPrefix && !isPersonalDomain && (matchesVerifiedDomain || matchesCompanyName) -> 80
                isGeneralPrefix -> 60
                else -> 55
            }
            "HUNTER" -> when {
                isHrPrefix -> 85
                !isGeneralPrefix -> 80
                else -> 60
            }
            "CACHE" -> when {
                isHrPrefix -> 85
                isGeneralPrefix -> 60
                else -> 80
            }
            else -> if (isHrPrefix) 85 else if (isGeneralPrefix) 60 else 50
        }

        // Subtle tie-breaking bump without breaking the 0..100 ceiling
        val bonus = (if (matchesVerifiedDomain || matchesCompanyName) 2 else 0) +
            (if (isHrPrefix) 1 else 0) -
            (if (isGeneralPrefix && sourceType != "TEXT") 2 else 0)
        val finalScore = (baseScore + bonus).coerceIn(1, 100)

        return RankedEmailCandidate(
            email = clean,
            score = finalScore,
            sourceField = sourceField,
            sourceType = sourceType,
            sourceUrl = sourceUrl,
            isExplicitRecruitment = isHrPrefix || sourceType == "TEXT" && finalScore >= 95,
            isGenericContact = isGeneralPrefix,
            validationStatus = validation.status,
        )
    }

    /**
     * Picks the single highest-ranked email from a list of candidates, breaking ties by HR prefix preference.
     */
    fun pickBestCandidate(candidates: List<RankedEmailCandidate>): RankedEmailCandidate? {
        val deduped = candidates
            .filter { it.score > 0 && it.email.isNotBlank() }
            .groupBy { it.email }
            .mapValues { (_, list) ->
                list.maxWithOrNull(
                    compareBy<RankedEmailCandidate> { it.score }
                        .thenBy { if (it.isExplicitRecruitment) 1 else 0 }
                        .thenBy { if (!it.isGenericContact) 1 else 0 }
                )!!
            }
            .values
            .toList()

        return deduped.maxWithOrNull(
            compareBy<RankedEmailCandidate> { if (!it.needsManualReview) 1 else 0 }
                .thenBy { it.score }
                .thenBy { if (HIGH_PRIORITY_RECRUITMENT_PREFIXES.any { p -> it.email.startsWith(p) }) 1 else 0 }
                .thenBy { if (!it.isGenericContact) 1 else 0 }
                .thenBy { if (it.sourceType == "TEXT") 1 else 0 }
        )
    }

    /**
     * Pure-Kotlin simultaneous Apify schema extractor supporting nested objects, arrays,
     * HTML descriptions, explicit fields, comments, and multiple actor payload conventions.
     * Used directly by ContactDiscoveryEngine AND JVM unit tests!
     */
    fun extractRankedEmailsFromMap(
        item: Map<String, Any?>,
        companyName: String = "",
        sourceUrl: String = "",
        verifiedDomain: String = "",
    ): List<RankedEmailCandidate> {
        val candidates = mutableListOf<RankedEmailCandidate>()
        val postAuthorIdentifiers = extractAuthorIdentifiers(item)

        fun addFromValue(
            raw: String,
            field: String,
            sourceType: String = "TEXT",
            isExplicitField: Boolean = false,
            commentAuthorMatchesPostAuthor: Boolean? = null,
        ) {
            if (raw.isBlank()) return
            val normalizedForContext = normalizeContentForExtraction(raw)
            extractFromNormalized(raw, normalizedForContext).forEach { email ->
                val verdict = ContextualEmailClassifier.evaluateContext(
                    email = email,
                    surroundingText = normalizedForContext,
                    sourceField = field,
                    isExplicitRecruiterField = isExplicitField,
                    commentAuthorMatchesPostAuthor = commentAuthorMatchesPostAuthor,
                )
                if (!verdict.accept) return@forEach

                val base = scoreCandidate(
                    email = email,
                    sourceType = sourceType,
                    sourceField = field,
                    sourceUrl = sourceUrl,
                    companyName = companyName,
                    verifiedDomain = verifiedDomain,
                )
                if (base.score <= 0) return@forEach
                val adjustedScore = (base.score + verdict.scoreAdjustment).coerceIn(1, 100)
                candidates.add(
                    base.copy(
                        score = adjustedScore,
                        isExplicitRecruitment = base.isExplicitRecruitment || (isExplicitField && verdict.isRecruiterContext),
                        needsManualReview = verdict.needsManualReview,
                        reviewReason = if (verdict.needsManualReview) verdict.reason else "",
                    )
                )
            }
        }

        // 1. Top-level explicit email fields
        EXPLICIT_EMAIL_FIELDS.forEach { key ->
            val v = item[key]
            if (v is String && v.isNotBlank() && !v.equals("null", ignoreCase = true)) {
                addFromValue(v, key, isExplicitField = true)
            }
        }

        // 2. Email arrays (`emails`, `contactEmails`, `contact_emails`)
        listOf("emails", "contactEmails", "contact_emails").forEach { key ->
            val list = item[key] as? List<*> ?: return@forEach
            list.take(15).forEachIndexed { idx, elem ->
                when (elem) {
                    is String -> addFromValue(elem, "$key[$idx]", isExplicitField = true)
                    is Map<*, *> -> {
                        val e = elem["email"] ?: elem["value"] ?: elem["address"]
                        if (e is String) addFromValue(e, "$key[$idx].email", isExplicitField = true)
                    }
                }
            }
        }

        // 3. Nested objects (`recruiter`, `jobPoster`, `hiringManager`, `author`, `poster`, `company`, `hiringOrganization`, `contactInfo`)
        listOf(
            "recruiter", "jobPoster", "hiringManager", "author", "poster",
            "company", "hiringOrganization", "contactInfo", "contact", "posterProfile",
        ).forEach { objKey ->
            val nested = item[objKey] as? Map<*, *> ?: return@forEach
            val explicitOwner = objKey in setOf("recruiter", "jobPoster", "hiringManager", "contactInfo", "contact")
            listOf("email", "contactEmail", "workEmail", "mail").forEach { subKey ->
                val v = nested[subKey]
                if (v is String && v.isNotBlank() && !v.equals("null", ignoreCase = true)) {
                    addFromValue(v, "$objKey.$subKey", isExplicitField = explicitOwner)
                }
            }
            listOf("headline", "bio", "about", "description", "summary").forEach { subKey ->
                val v = nested[subKey]
                if (v is String && v.isNotBlank() && !v.equals("null", ignoreCase = true)) {
                    addFromValue(v, "$objKey.$subKey", isExplicitField = false)
                }
            }
        }

        // 4. All description / HTML / post / apply fields SIMULTANEOUSLY (no early return)
        ALL_DESCRIPTION_FIELDS.forEach { key ->
            val v = item[key]
            if (v is String && v.isNotBlank() && !v.equals("null", ignoreCase = true)) {
                addFromValue(v, key, isExplicitField = false)
            }
        }

        // 5. Reshared / quoted / article content
        listOf("resharedPost", "sharedPost", "quotedPost", "article").forEach { key ->
            val nested = item[key] as? Map<*, *> ?: return@forEach
            listOf("text", "description", "content", "summary", "email").forEach { subKey ->
                val v = nested[subKey]
                if (v is String && v.isNotBlank()) addFromValue(v, "$key.$subKey", isExplicitField = false)
            }
        }

        // 6. Comments / replies — STRICT contextual filtering + author verification so job seekers are NEVER harvested
        listOf("comments", "topComments", "replies").forEach { key ->
            val arr = item[key] as? List<*> ?: return@forEach
            arr.take(20).forEachIndexed { idx, c ->
                when (c) {
                    is String -> addFromValue(
                        raw = c,
                        field = "$key[$idx]",
                        isExplicitField = false,
                        commentAuthorMatchesPostAuthor = null,
                    )
                    is Map<*, *> -> {
                        val commentAuthorIds = extractCommentAuthorIdentifiers(c)
                        val authorMatch: Boolean? = when {
                            commentAuthorIds.isEmpty() || postAuthorIdentifiers.isEmpty() -> null
                            commentAuthorIds.any { it in postAuthorIdentifiers } -> true
                            else -> false
                        }
                        listOf("text", "comment", "email", "body", "content").forEach { subKey ->
                            val v = c[subKey]
                            if (v is String && v.isNotBlank()) {
                                addFromValue(
                                    raw = v,
                                    field = "$key[$idx].$subKey",
                                    isExplicitField = false,
                                    commentAuthorMatchesPostAuthor = authorMatch,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7. Bounded recursive fallback for unusual Apify actor field names
        // Skips comments/replies & unrelated metadata branches so rejected entries cannot sneak back in.
        val deepCollected = mutableListOf<Pair<String, String>>()
        collectStringsFromMapBounded(item, "", deepCollected, depth = 0, maxDepth = 4, maxItems = 40)
        deepCollected.forEach { (path, value) ->
            addFromValue(value, path, isExplicitField = false)
        }

        // Deduplicate keeping highest score per email (and preferring non-review sources when equal)
        return candidates
            .filter { it.score > 0 }
            .groupBy { it.email }
            .mapValues { (_, list) ->
                list.maxWithOrNull(
                    compareBy<RankedEmailCandidate> { if (!it.needsManualReview) 1 else 0 }
                        .thenBy { it.score }
                        .thenBy { if (it.isExplicitRecruitment) 1 else 0 }
                )!!
            }
            .values
            .sortedWith(
                compareByDescending<RankedEmailCandidate> { if (!it.needsManualReview) 1 else 0 }
                    .thenByDescending { it.score }
                    .thenByDescending { if (it.isExplicitRecruitment) 1 else 0 }
            )
    }

    private fun extractAuthorIdentifiers(item: Map<String, Any?>): Set<String> {
        val ids = LinkedHashSet<String>()
        fun addIfValid(v: Any?) {
            val s = (v as? String)?.trim()?.lowercase().orEmpty()
            if (s.length >= 3 && s != "null" && s != "undefined") ids.add(s)
        }
        listOf("authorName", "posterName", "recruiterName", "authorProfileUrl", "authorUrl", "authorId", "authorUrn").forEach {
            addIfValid(item[it])
        }
        listOf("author", "poster", "recruiter", "jobPoster", "hiringManager").forEach { objKey ->
            val m = item[objKey] as? Map<*, *> ?: return@forEach
            listOf("name", "fullName", "username", "profileUrl", "url", "id", "urn", "publicIdentifier").forEach { k ->
                addIfValid(m[k])
            }
        }
        return ids
    }

    private fun extractCommentAuthorIdentifiers(comment: Map<*, *>): Set<String> {
        val ids = LinkedHashSet<String>()
        fun addIfValid(v: Any?) {
            val s = (v as? String)?.trim()?.lowercase().orEmpty()
            if (s.length >= 3 && s != "null" && s != "undefined") ids.add(s)
        }
        listOf("authorName", "userName", "username", "name", "authorUrl", "profileUrl", "authorId", "authorUrn").forEach {
            addIfValid(comment[it])
        }
        listOf("author", "user", "actor", "commenter").forEach { objKey ->
            val m = comment[objKey] as? Map<*, *> ?: return@forEach
            listOf("name", "fullName", "username", "profileUrl", "url", "id", "urn", "publicIdentifier").forEach { k ->
                addIfValid(m[k])
            }
        }
        return ids
    }

    private val SKIP_RECURSIVE_KEYS = setOf(
        "comments", "topcomments", "replies", "likes", "reactions", "commenters",
        "tracking", "analytics", "telemetry", "billing", "invoice", "invoices",
        "marketing", "privacy", "legal", "metadata", "debug", "raw",
    )

    private fun collectStringsFromMapBounded(
        value: Any?,
        path: String,
        out: MutableList<Pair<String, String>>,
        depth: Int,
        maxDepth: Int,
        maxItems: Int,
    ) {
        if (value == null || depth > maxDepth || out.size >= maxItems) return
        when (value) {
            is String -> {
                val lower = value.lowercase()
                if ('@' in value || "[at]" in lower || "(at)" in lower || "{at}" in lower ||
                    "%40" in lower || "&#64;" in lower || "mailto:" in lower || " at " in lower && " dot " in lower
                ) {
                    out.add(path.ifBlank { "nested" } to value)
                }
            }
            is Map<*, *> -> {
                for ((k, v) in value) {
                    if (out.size >= maxItems) break
                    val keyStr = k.toString()
                    if (keyStr.lowercase() in SKIP_RECURSIVE_KEYS) continue
                    val nextPath = if (path.isBlank()) keyStr else "$path.$keyStr"
                    if (ContextualEmailClassifier.isUnrelatedMetadataField(nextPath)) continue
                    collectStringsFromMapBounded(v, nextPath, out, depth + 1, maxDepth, maxItems)
                }
            }
            is List<*> -> {
                value.take(20).forEachIndexed { idx, elem ->
                    if (out.size >= maxItems) return@forEachIndexed
                    collectStringsFromMapBounded(elem, "$path[$idx]", out, depth + 1, maxDepth, maxItems)
                }
            }
        }
    }

    /**
     * Extracts normalized bare domain (e.g. `razorpay.com`) from any URL, rejecting job boards & social networks.
     */
    fun extractOfficialDomain(rawUrl: String): String {
        val clean = rawUrl.trim()
        if (clean.isBlank()) return ""
        val withScheme = if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) clean else "https://$clean"
        return runCatching {
            val host = URI(withScheme).host.orEmpty().lowercase().removePrefix("www.")
            if (host.isBlank() || '.' !in host) return@runCatching ""
            if (NON_COMPANY_HOST_SUFFIXES.any { host == it || host.endsWith(".$it") }) "" else host
        }.getOrDefault("")
    }

    /**
     * Verifies whether a candidate website domain plausibly belongs to [companyName].
     */
    fun verifyDomainMatchesCompany(rawUrlOrDomain: String, companyName: String): CompanyWebsiteMatch {
        val domain = extractOfficialDomain(rawUrlOrDomain)
        val normCompany = ApifyNormalizer.normalizeCompanyName(companyName)
        if (domain.isBlank()) {
            return CompanyWebsiteMatch("", "", false, 0, "Job board, social network, or invalid URL")
        }
        val websiteUrl = if (rawUrlOrDomain.startsWith("http", ignoreCase = true)) {
            runCatching {
                val u = URI(rawUrlOrDomain.trim())
                "${u.scheme ?: "https"}://${u.host}"
            }.getOrDefault("https://$domain")
        } else {
            "https://$domain"
        }

        if (normCompany.isBlank()) {
            return CompanyWebsiteMatch(websiteUrl, domain, false, 0, "Missing company name to verify against")
        }

        val sld = domain.substringBefore('.')
            .replace(NON_ALNUM_REGEX, "")
        val fullHostClean = domain
            .substringBeforeLast('.')
            .replace(NON_ALNUM_REGEX, "")

        val companyWords = companyName.lowercase()
            .replace(Regex("""\b(pvt|private|ltd|limited|inc|incorporated|llc|llp|corp|corporation|co|technologies|technology|solutions|services|india|global|labs|studio|studios|systems|software|the|and|of)\b"""), " ")
            .split(TOKEN_SEPARATOR_REGEX)
            .filter { it.length >= 3 }

        val acronym = companyName.lowercase()
            .split(TOKEN_SEPARATOR_REGEX)
            .filter { it.isNotBlank() && it !in setOf("pvt", "ltd", "inc", "llc", "the", "and", "of") }
            .joinToString("") { it.first().toString() }

        return when {
            sld == normCompany || fullHostClean == normCompany ->
                CompanyWebsiteMatch(websiteUrl, domain, true, 100, "Exact domain match")
            sld.length >= 4 && (normCompany.startsWith(sld) || sld.startsWith(normCompany)) ->
                CompanyWebsiteMatch(websiteUrl, domain, true, 90, "Strong prefix match")
            normCompany.length >= 4 && (normCompany in sld || sld in normCompany) ->
                CompanyWebsiteMatch(websiteUrl, domain, true, 82, "Domain contains company name")
            companyWords.isNotEmpty() && companyWords.all { it in fullHostClean } ->
                CompanyWebsiteMatch(websiteUrl, domain, true, 88, "All company keywords match domain")
            companyWords.any { it.length >= 5 && it in sld } ->
                CompanyWebsiteMatch(websiteUrl, domain, true, 72, "Primary brand keyword matches domain")
            acronym.length >= 3 && sld == acronym ->
                CompanyWebsiteMatch(websiteUrl, domain, true, 70, "Acronym matches domain")
            else ->
                CompanyWebsiteMatch(websiteUrl, domain, false, 15, "Domain '$domain' does not match '$companyName'")
        }
    }

    /**
     * Extracts same-domain careers / hiring / contact links from HTML content.
     */
    fun extractSameDomainCareersLinks(html: String, baseUrl: String, maxLinks: Int = 5): List<String> {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return emptyList()
        val baseHost = baseUri.host?.lowercase()?.removePrefix("www.") ?: return emptyList()
        val scheme = baseUri.scheme ?: "https"
        val links = LinkedHashSet<String>()

        HREF_REGEX.findAll(html).forEach { match ->
            val rawHref = match.groupValues[1].trim()
            if (rawHref.isBlank() || rawHref.startsWith("mailto:", true) || rawHref.startsWith("javascript:", true) || rawHref.startsWith("tel:", true)) {
                return@forEach
            }
            val resolved = runCatching {
                val u = baseUri.resolve(rawHref)
                if (u.scheme !in setOf("http", "https")) return@runCatching ""
                val h = u.host.orEmpty().lowercase().removePrefix("www.")
                if (h == baseHost || h.endsWith(".$baseHost")) {
                    "$scheme://${u.host}${u.path.orEmpty().ifBlank { "/" }}"
                } else ""
            }.getOrDefault("")
            if (resolved.isNotBlank()) {
                val lowerPath = resolved.lowercase()
                if (CAREERS_LINK_CUES.any { cue -> cue in lowerPath }) {
                    links.add(resolved)
                }
            }
        }
        return links.take(maxLinks)
    }

    /**
     * Parses a site's `robots.txt` for `User-agent: *` and returns whether [path] is permitted.
     */
    fun isPathAllowedByRobots(robotsTxt: String, path: String): Boolean {
        if (robotsTxt.isBlank()) return true
        val normalizedPath = if (path.startsWith("/")) path else "/$path"
        var inGlobalBlock = false
        var seenAgentInCurrentGroup = false
        var bestMatchLen = -1
        var bestAllowed = true

        for (rawLine in robotsTxt.lineSequence()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isBlank()) continue
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val directive = line.substring(0, colon).trim().lowercase()
            val value = line.substring(colon + 1).trim()

            when (directive) {
                "user-agent" -> {
                    if (!seenAgentInCurrentGroup) {
                        inGlobalBlock = false
                        seenAgentInCurrentGroup = true
                    }
                    if (value == "*" || "relaydesk" in value.lowercase()) {
                        inGlobalBlock = true
                    }
                }
                "disallow" -> {
                    seenAgentInCurrentGroup = false
                    if (inGlobalBlock && value.isNotBlank()) {
                        if (robotsRuleMatches(normalizedPath, value) && value.length > bestMatchLen) {
                            bestMatchLen = value.length
                            bestAllowed = false
                        }
                    }
                }
                "allow" -> {
                    seenAgentInCurrentGroup = false
                    if (inGlobalBlock && value.isNotBlank()) {
                        if (robotsRuleMatches(normalizedPath, value) && value.length >= bestMatchLen) {
                            bestMatchLen = value.length
                            bestAllowed = true
                        }
                    }
                }
                else -> seenAgentInCurrentGroup = false
            }
        }
        return bestAllowed
    }

    private fun robotsRuleMatches(path: String, pattern: String): Boolean {
        val anchoredEnd = pattern.endsWith('$')
        val cleanPattern = if (anchoredEnd) pattern.dropLast(1) else pattern
        val regexStr = buildString {
            append('^')
            cleanPattern.forEach { ch ->
                when (ch) {
                    '*' -> append(".*")
                    else -> append(Regex.escape(ch.toString()))
                }
            }
            if (anchoredEnd) append('$')
        }
        return runCatching { Regex(regexStr).containsMatchIn(path) }.getOrDefault(false)
    }

    /**
     * Exponential backoff delay helper (e.g. 500ms, 1000ms, 2000ms capped at 8000ms).
     */
    fun computeBackoffMs(attemptIndex: Int, baseDelayMs: Long = 500L, maxDelayMs: Long = 8_000L): Long {
        val safeAttempt = attemptIndex.coerceIn(0, 6)
        return (baseDelayMs * 2.0.pow(safeAttempt.toDouble())).toLong().coerceAtMost(maxDelayMs)
    }
}
