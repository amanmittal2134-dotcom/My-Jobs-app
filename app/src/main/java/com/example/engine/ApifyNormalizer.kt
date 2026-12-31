package com.example.engine

import java.net.URI

object ApifyNormalizer {

    private val EMAIL_REGEX = Regex(
        """[a-zA-Z0-9._%+\-]+@[a-zA-Z0-9.\-]+\.[a-zA-Z]{2,}""",
        RegexOption.IGNORE_CASE
    )

    private val URL_REGEX = Regex(
        """https?://[^\s"'<>)\]]+""",
        RegexOption.IGNORE_CASE
    )

    private val HR_PREFIXES = listOf(
        "careers@", "career@", "hr@", "jobs@", "job@", "talent@", "recruit@",
        "recruiting@", "recruitment@", "hiring@", "people@", "apply@", "internships@",
        "work@", "join@", "team@", "opportunities@", "resumes@"
    )

    private val IGNORED_EMAIL_DOMAINS = setOf(
        "example.com", "sentry.io", "wixpress.com", "schema.org", "w3.org",
        "linkedin.com", "naukri.com", "apify.com", "google.com", "gstatic.com"
    )

    private val IGNORED_EMAIL_PREFIXES = listOf(
        "noreply@", "no-reply@", "donotreply@", "mailer-daemon@", "postmaster@",
        "support@", "billing@", "privacy@", "abuse@", "legal@", "press@"
    )

    private val CAREER_URL_CUES = listOf(
        "greenhouse.io", "lever.co", "ashbyhq.com", "myworkdayjobs.com", "workday.com",
        "bamboohr.com", "smartrecruiters.com", "icims.com", "jobvite.com", "breezy.hr",
        "wellfound.com", "angel.co", "keka.com", "darwinbox.in", "freshteam.com",
        "recruitee.com", "workable.com", "/careers", "/career", "/jobs", "/join-us",
        "/open-roles", "/openings", "careers."
    )

    private val FORM_OR_FORUM_URL_CUES = listOf(
        "docs.google.com/forms", "forms.gle", "typeform.com", "tally.so", "airtable.com",
        "jotform.com", "notion.site", "lu.ma", "reddit.com", "discord.gg", "discord.com",
        "t.me/", "telegram.me", "chat.whatsapp.com", "wa.me/", "slack.com", "forum",
        "community.", "naukri.com/job-listings", "indeed.com/viewjob", "in.indeed.com/viewjob"
    )

    private val PHONE_REGEX = Regex(
        """(?<!\d)(?:\+?\d{1,3}[\s.\-]?)?(?:\(?\d{2,4}\)?[\s.\-]?)?\d{3,5}[\s.\-]?\d{4,6}(?!\d)"""
    )

    private val KNOWN_SKILLS = listOf(
        "Figma", "UI/UX", "UX Research", "Wireframing", "Prototyping", "Design Systems",
        "Adobe XD", "Sketch", "Product Design", "Interaction Design", "User Flows",
        "Kotlin", "Jetpack Compose", "Android", "Java", "Swift", "iOS", "Flutter",
        "React", "React Native", "Next.js", "TypeScript", "JavaScript", "Node.js",
        "Python", "Django", "FastAPI", "Go", "Rust", "SQL", "PostgreSQL", "MongoDB",
        "Firebase", "AWS", "Docker", "Kubernetes", "GraphQL", "REST API", "Git",
        "Tailwind", "HTML", "CSS", "Machine Learning", "AI", "Data Analysis", "Product Management"
    )

    /**
     * Strips Bearer prefix, token=, surrounding quotes, and whitespace from pasted Apify tokens.
     */
    fun cleanToken(raw: String): String {
        var cleaned = raw.trim()
        cleaned = cleaned.replace(Regex("""^Bearer\s+""", RegexOption.IGNORE_CASE), "")
        cleaned = cleaned.replace(Regex("""^token\s*=\s*""", RegexOption.IGNORE_CASE), "")
        cleaned = cleaned.trim('"', '\'', '`', ' ', '\n', '\r', '\t')
        cleaned = cleaned.replace(Regex("""\s+"""), "")
        return cleaned
    }

    /**
     * Accepts full apify.com or console.apify.com Actor URLs as well as username/actor-name or username~actor-name.
     */
    fun normalizeActorId(raw: String): String {
        val trimmed = raw.trim().trim('"', '\'', ' ')
        if (trimmed.isBlank()) return ""

        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return try {
                val uri = URI(trimmed)
                val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
                when {
                    // https://console.apify.com/actors/<actorId>/...
                    segments.size >= 2 && segments[0].equals("actors", ignoreCase = true) ->
                        segments[1].replace("/", "~")
                    // https://apify.com/<username>/<actor-name>
                    segments.size >= 2 ->
                        "${segments[0]}~${segments[1]}"
                    segments.size == 1 ->
                        segments[0]
                    else -> trimmed
                }
            } catch (_: Exception) {
                trimmed
            }
        }
        return trimmed.replace("/", "~")
    }

    fun normalizeCompanyName(raw: String): String {
        return raw.lowercase()
            .replace(Regex("""\b(pvt|private|ltd|limited|inc|incorporated|llc|llp|corp|corporation|co|technologies|technology|solutions|services|india|global|labs|studio|studios|systems|software)\b"""), "")
            .replace(Regex("""[^a-z0-9]"""), "")
            .trim()
    }

    private val OBFUSCATED_AT_REGEX = Regex(
        """(?i)(?<=[a-z0-9._%+\-])\s*(?:\[\s*at\s*\]|\(\s*at\s*\)|\{\s*at\s*\}|<\s*at\s*>)\s*(?=[a-z0-9.\-])"""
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

    private val POST_COMPANY_PATTERNS = listOf(
        Regex("""\b([A-Z][A-Za-z0-9&.\-]{1,28}(?:\s+[A-Z][A-Za-z0-9&.\-]{1,20}){0,2})\s+(?i:is\s+(?:actively\s+|currently\s+)?hiring)\b"""),
        Regex("""\b(?i:hiring|opening|role|opportunity|position)\s+(?i:at|with|for)\s+([A-Z][A-Za-z0-9&.\-]{1,28}(?:\s+[A-Z][A-Za-z0-9&.\-]{1,20}){0,2})\b"""),
        Regex("""\b(?i:join\s+(?:our\s+team\s+at\s+|the\s+team\s+at\s+)?)([A-Z][A-Za-z0-9&.\-]{1,28}(?:\s+[A-Z][A-Za-z0-9&.\-]{1,20}){0,2})\b"""),
    )

    private val NON_COMPANY_TOKENS = setOf(
        "we", "i", "our", "team", "india", "remote", "hiring", "urgent", "urgently",
        "alert", "looking", "linkedin", "naukri", "indeed", "ui", "ux", "designer",
        "developer", "engineer", "intern", "internship", "fresher", "senior", "junior",
        "product", "android", "flutter", "react", "someone", "anyone", "you", "us",
    )

    /**
     * Normalizes common recruiter email obfuscations (`[at]`, `(at)`, `[dot]`, `%40`, `&#64;`, spaced `@`)
     * so regex extraction recovers direct emails from LinkedIn posts, comments, and HTML bodies.
     */
    fun normalizeForEmailExtraction(text: String): String {
        if (text.isBlank()) return ""
        var s = text
            .replace("%40", "@", ignoreCase = true)
            .replace("%2e", ".", ignoreCase = true)
            .replace("&#64;", "@")
            .replace("&#x40;", "@", ignoreCase = true)
            .replace("&commat;", "@", ignoreCase = true)
            .replace("&#46;", ".")
            .replace("&#x2e;", ".", ignoreCase = true)
            .replace("&period;", ".", ignoreCase = true)
            .replace("mailto:", " ", ignoreCase = true)
        s = OBFUSCATED_DOT_REGEX.replace(s, ".")
        s = OBFUSCATED_AT_REGEX.replace(s, "@")
        s = OBFUSCATED_WORD_AT_DOT_REGEX.replace(s) { m ->
            val domainTail = m.groupValues[3].replace(Regex("""(?i)\s+dot\s+"""), ".")
            "${m.groupValues[1]}@${m.groupValues[2]}.$domainTail"
        }
        s = SPACED_AT_REGEX.replace(s, "@")
        return s
    }

    /**
     * Extracts the best HR/careers/recruiter email from raw text (0 credits),
     * including obfuscated LinkedIn-post formats and mailto links.
     */
    fun extractBestEmail(text: String): String {
        if (text.isBlank()) return ""
        val normalized = normalizeForEmailExtraction(text)
        val candidates = EMAIL_REGEX.findAll(normalized)
            .map { it.value.trim().trimEnd('.', ',', ';', ':', ')', ']', '>', '"', '\'').lowercase() }
            .distinct()
            .filter { email ->
                val domain = email.substringAfter('@', "")
                val local = email.substringBefore('@', "")
                local.isNotBlank() &&
                    domain.isNotBlank() &&
                    '.' in domain &&
                    domain !in IGNORED_EMAIL_DOMAINS &&
                    !domain.endsWith(".png") &&
                    !domain.endsWith(".jpg") &&
                    !domain.endsWith(".jpeg") &&
                    !domain.endsWith(".webp") &&
                    !domain.endsWith(".gif") &&
                    !domain.endsWith(".svg") &&
                    !domain.endsWith(".js") &&
                    !domain.endsWith(".css") &&
                    IGNORED_EMAIL_PREFIXES.none { email.startsWith(it) }
            }
            .toList()

        if (candidates.isEmpty()) return ""
        return candidates.firstOrNull { email ->
            HR_PREFIXES.any { email.startsWith(it) }
        } ?: candidates.first()
    }

    /**
     * Best-effort company extraction from free-form LinkedIn hiring posts when structured company fields are blank,
     * enabling Google snippet lookup fallback for missing recruiter emails.
     */
    fun extractCompanyFromPostText(text: String): String {
        if (text.isBlank()) return ""
        val snippet = text.take(600)
        for (pattern in POST_COMPANY_PATTERNS) {
            val raw = pattern.find(snippet)?.groupValues?.getOrNull(1)?.trim()
                ?.trimEnd('.', ',', ';', ':', '!', '-')
                ?: continue
            val firstWord = raw.substringBefore(' ').lowercase()
            if (raw.length in 2..38 && firstWord !in NON_COMPANY_TOKENS) {
                return raw
            }
        }
        return ""
    }

    /**
     * Extracts the best recruiter / WhatsApp / HR contact phone number from raw job text (0 credits).
     * Rejects year ranges (2024-2026), salary figures, and short IDs.
     */
    fun extractBestPhoneNumber(text: String): String {
        if (text.isBlank()) return ""
        // Strip URLs first so numeric IDs inside URLs are never mistaken for phone numbers
        val withoutUrls = URL_REGEX.replace(text, " ")
        val candidates = PHONE_REGEX.findAll(withoutUrls)
            .map { it.value.trim() }
            .filter { raw ->
                val digits = raw.filter { it.isDigit() }
                if (digits.length !in 10..15) return@filter false
                // Reject repeated single digits (e.g. 0000000000)
                if (digits.toSet().size <= 2) return@filter false
                // Reject 10-digit numbers starting with 0-5 unless they have an explicit '+' country code
                val hasPlus = raw.startsWith("+")
                val looksLikeIndianMobile = digits.length == 10 && digits[0] in '6'..'9'
                val looksLikeIndianWithCode = digits.length == 12 && digits.startsWith("91") && digits[2] in '6'..'9'
                hasPlus || looksLikeIndianMobile || looksLikeIndianWithCode || raw.contains('(') || raw.contains('-')
            }
            .distinct()
            .toList()

        val rawBest = candidates.firstOrNull { it.startsWith("+") } ?: candidates.firstOrNull() ?: return ""
        val digitsOnly = rawBest.filter { it.isDigit() }
        return when {
            rawBest.startsWith("+") -> "+$digitsOnly"
            digitsOnly.length == 10 && digitsOnly[0] in '6'..'9' -> "+91 $digitsOnly"
            digitsOnly.length == 12 && digitsOnly.startsWith("91") -> "+91 ${digitsOnly.drop(2)}"
            else -> rawBest.take(24)
        }
    }

    private val SALARY_SNIPPET_PATTERNS = listOf(
        // INR LPA / Lakhs / Lacs / L.P.A.
        Regex(
            """(?:₹|INR|Rs\.?)?\s*\d{1,3}(?:\.\d{1,2})?\s*(?:[-–to]{1,4}\s*(?:₹|INR|Rs\.?)?\s*\d{1,3}(?:\.\d{1,2})?)?\s*(?:LPA|L\.P\.A\.?|Lakhs?(?:\s*P\.?A\.?)?|Lacs?(?:\s*P\.?A\.?)?|Lac(?:\s*P\.?A\.?)?)\b""",
            RegexOption.IGNORE_CASE,
        ),
        // USD / EUR / GBP k-notation or full numbers (e.g. $90k - $120k, $90,000 - $130,000 / yr or / hr)
        Regex(
            """(?:[$£€]|USD|EUR|GBP)\s*\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?\s*[kK]?(?:\s*(?:[-–to]{1,4})\s*(?:[$£€]|USD|EUR|GBP)?\s*\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?\s*[kK]?)?(?:\s*(?:/|\bper\b)?\s*(?:yr|year|annum|pa|p\.a\.|mo|month|hr|hour)\b)?""",
            RegexOption.IGNORE_CASE,
        ),
        // INR numeric with currency prefix (e.g. ₹60,000 - ₹90,000 / month, ₹12,00,000 p.a., ₹40k/mo)
        Regex(
            """(?:₹|INR|Rs\.?)\s*\d[\d,]*(?:\.\d{1,2})?\s*[kK]?(?:\s*(?:[-–to]{1,4})\s*(?:₹|INR|Rs\.?)?\s*\d[\d,]*(?:\.\d{1,2})?\s*[kK]?)?(?:\s*(?:/|\bper\b)?\s*(?:yr|year|annum|pa|p\.a\.|mo|month|pm|p\.m\.)\b)?""",
            RegexOption.IGNORE_CASE,
        ),
        // Monthly k-notation (e.g. 50k - 80k / month)
        Regex(
            """\b\d{2,3}\s*[kK]\s*(?:[-–to]{1,4}\s*\d{2,3}\s*[kK]\s*)?(?:/|\bper\b)\s*(?:mo|month|yr|year|annum)\b""",
            RegexOption.IGNORE_CASE,
        ),
    )

    /**
     * Extracts the clearest compensation / salary range snippet from scraped job text (0 credits).
     */
    fun extractSalaryText(text: String): String {
        if (text.isBlank()) return ""
        val cleaned = URL_REGEX.replace(text, " ")
            .replace(Regex("""\s+"""), " ")
        for (pattern in SALARY_SNIPPET_PATTERNS) {
            val match = pattern.find(cleaned)?.value?.trim()?.trim(',', ';', '.', '|')
            if (!match.isNullOrBlank() && !match.equals("not disclosed", ignoreCase = true)) {
                val digits = match.filter { it.isDigit() }
                if (digits.isNotEmpty() && !(digits.length == 4 && digits.toIntOrNull() in 1990..2035)) {
                    return match.take(90)
                }
            }
        }
        return ""
    }

    /**
     * Extracts a direct career/ATS application page URL from raw text (0 credits).
     */
    fun extractCareerUrl(text: String, fallbackUrl: String = ""): String {
        val urls = URL_REGEX.findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ')', ']') }
            .distinct()
            .toList()

        val matched = urls.firstOrNull { url ->
            val lower = url.lowercase()
            CAREER_URL_CUES.any { cue -> cue in lower }
        }
        if (!matched.isNullOrBlank()) return matched

        val fbLower = fallbackUrl.lowercase()
        if (fallbackUrl.isNotBlank() && CAREER_URL_CUES.any { it in fbLower }) {
            return fallbackUrl
        }
        return ""
    }

    /**
     * Extracts application forms (Google Forms, Typeform, Tally), community/forum links (Reddit, Discord, Telegram, WhatsApp),
     * career websites, or direct Naukri/Indeed apply URLs.
     */
    fun extractApplicationOrForumUrl(text: String, fallbackUrl: String = ""): String {
        val urls = URL_REGEX.findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ')', ']') }
            .distinct()
            .toList()

        // 1. Prefer direct application forms & forums first
        val formOrForum = urls.firstOrNull { url ->
            val lower = url.lowercase()
            FORM_OR_FORUM_URL_CUES.any { cue -> cue in lower }
        }
        if (!formOrForum.isNullOrBlank()) return formOrForum

        // 2. Next prefer company career / ATS pages
        val career = extractCareerUrl(text, fallbackUrl)
        if (career.isNotBlank()) return career

        // 3. Fallback to any valid job posting URL (e.g. Naukri / Indeed / company link)
        return fallbackUrl.trim().ifBlank { urls.firstOrNull().orEmpty() }
    }

    fun classifyLinkKind(url: String): String {
        val lower = url.lowercase()
        return when {
            "docs.google.com/forms" in lower || "forms.gle" in lower || "typeform" in lower || "tally.so" in lower || "airtable.com" in lower || "jotform" in lower -> "Apply Form"
            "reddit.com" in lower || "discord" in lower || "t.me/" in lower || "telegram" in lower || "whatsapp.com" in lower || "wa.me/" in lower || "forum" in lower || "community." in lower -> "Forum / Group"
            "naukri.com" in lower -> "Naukri Job"
            "indeed.com" in lower -> "Indeed Job"
            CAREER_URL_CUES.any { it in lower } -> "Career Website"
            else -> "Job Link"
        }
    }

    private val BROAD_COUNTRIES = setOf(
        "india", "usa", "us", "united states", "uk", "united kingdom", "canada", "australia", "remote", "anywhere"
    )

    private val INDIAN_LOCATION_CUES = setOf(
        "india", "uttar pradesh", "meerut", "noida", "greater noida", "ghaziabad",
        "delhi", "new delhi", "delhi ncr", "ncr", "gurgaon", "gurugram", "faridabad",
        "bengaluru", "bangalore", "mumbai", "navi mumbai", "thane", "pune", "hyderabad",
        "chennai", "kolkata", "ahmedabad", "jaipur", "lucknow", "kanpur", "agra",
        "varanasi", "prayagraj", "allahabad", "bareilly", "moradabad", "aligarh",
        "chandigarh", "mohali", "indore", "bhopal", "surat", "vadodara", "nagpur",
        "kochi", "coimbatore", "thiruvananthapuram", "bhubaneswar", "patna", "ranchi",
        "dehradun", "haridwar", "maharashtra", "karnataka", "tamil nadu", "telangana",
        "haryana", "gujarat", "rajasthan", "west bengal", "madhya pradesh", "punjab",
        "kerala", "bihar", "odisha", "uttarakhand", "assam"
    )

    /**
     * Splits multi-part locations (e.g. "India, Meerut, Uttar Pradesh") into clean unique tokens.
     */
    fun parseLocationHierarchy(rawLocation: String): List<String> {
        val parts = rawLocation.split(",", "/", "|", ";", "·")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        parts.forEach { part ->
            if (seen.add(part.lowercase())) {
                result.add(part)
            }
        }
        return result
    }

    /**
     * Picks the most specific city/state first when combined with a country like "India, Meerut, Uttar Pradesh".
     */
    fun primarySearchLocation(rawLocation: String): String {
        val parts = parseLocationHierarchy(rawLocation)
        if (parts.isEmpty()) return "India"
        val specific = parts.filterNot { it.lowercase() in BROAD_COUNTRIES }
        return if (specific.isNotEmpty()) {
            specific.take(2).joinToString(", ")
        } else {
            parts.first()
        }
    }

    fun isIndianLocation(rawLocation: String): Boolean {
        val lower = rawLocation.lowercase()
        return INDIAN_LOCATION_CUES.any { cue -> cue in lower }
    }

    /**
     * Builds a real, ready-to-open or Apify-ready Naukri.com search URL from the user's filters.
     * Prioritizes specific city/state (e.g. Meerut from "India, Meerut, Uttar Pradesh").
     */
    fun buildNaukriSearchUrl(
        jobProfile: String,
        location: String,
        experience: String,
        sortBy: com.example.data.SortOption,
        page: Int = 1,
    ): String {
        val roleSlug = jobProfile.trim().ifBlank { "software-engineer" }
            .substringBefore(",")
            .lowercase()
            .replace(Regex("""[^a-z0-9]+"""), "-")
            .trim('-')
            .ifBlank { "jobs" }
        val parts = parseLocationHierarchy(location)
        val specificLoc = parts.firstOrNull { it.lowercase() !in BROAD_COUNTRIES } ?: parts.firstOrNull().orEmpty()
        val locSlug = specificLoc
            .lowercase()
            .replace(Regex("""[^a-z0-9]+"""), "-")
            .trim('-')
        val path = if (locSlug.isNotBlank() && locSlug != "remote") {
            "$roleSlug-jobs-in-$locSlug"
        } else {
            "$roleSlug-jobs"
        }
        val minExp = Regex("""(\d+)""").find(experience)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val params = mutableListOf<String>()
        if (minExp != null) params.add("experience=$minExp")
        if (sortBy == com.example.data.SortOption.DATE) params.add("sort=date")
        if (page > 1) params.add("pageNo=$page")
        val query = if (params.isNotEmpty()) "?${params.joinToString("&")}" else ""
        return "https://www.naukri.com/$path$query"
    }

    /**
     * Builds a real, ready-to-open or Apify-ready Indeed search URL from the user's filters.
     */
    fun buildIndeedSearchUrl(
        jobProfile: String,
        location: String,
        sortBy: com.example.data.SortOption,
        startOffset: Int = 0,
    ): String {
        val role = java.net.URLEncoder.encode(jobProfile.trim().ifBlank { "Software Engineer" }, "UTF-8")
        val formattedLoc = primarySearchLocation(location)
        val encodedLoc = java.net.URLEncoder.encode(formattedLoc, "UTF-8")
        val host = if (isIndianLocation(location)) {
            "https://in.indeed.com"
        } else {
            "https://www.indeed.com"
        }
        val sortParam = if (sortBy == com.example.data.SortOption.DATE) "&sort=date" else ""
        val startParam = if (startOffset > 0) "&start=$startOffset" else ""
        return "$host/jobs?q=$role&l=$encodedLoc$sortParam$startParam"
    }

    /**
     * Builds a real LinkedIn Jobs search URL honoring Location, Role, Sort (DD=Latest, R=Relevance), and pagination offset.
     */
    fun buildLinkedInJobsSearchUrl(
        jobProfile: String,
        location: String,
        sortBy: com.example.data.SortOption,
        startOffset: Int = 0,
    ): String {
        val role = java.net.URLEncoder.encode(jobProfile.trim().ifBlank { "UI/UX Designer" }, "UTF-8")
        val formattedLoc = primarySearchLocation(location)
        val encodedLoc = java.net.URLEncoder.encode(formattedLoc, "UTF-8")
        val sortCode = if (sortBy == com.example.data.SortOption.DATE) "DD" else "R"
        val startParam = if (startOffset > 0) "&start=$startOffset" else ""
        return "https://www.linkedin.com/jobs/search/?keywords=$role&location=$encodedLoc&sortBy=$sortCode$startParam"
    }

    fun extractSkills(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val lower = text.lowercase()
        return KNOWN_SKILLS.filter { skill ->
            val s = skill.lowercase()
            if (s.length <= 2) {
                Regex("""\b${Regex.escape(s)}\b""").containsMatchIn(lower)
            } else {
                s in lower
            }
        }.take(12)
    }

    /**
     * Pre-filters obviously off-role or senior-mismatched items BEFORE spending Google lookup credits.
     */
    fun isRelevantForCampaign(
        jobTitle: String,
        description: String,
        experienceText: String,
        targetTitles: String,
        targetExperience: String,
    ): Boolean {
        val combined = "$jobTitle $description".lowercase()
        val rawTokens = targetTitles.split(",", "/", "|", " ")
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 && it !in setOf("and", "or", "for", "the", "job", "jobs", "in", "role", "hiring", "open", "openings") }
            .toMutableList()

        if ("ui" in rawTokens || "ux" in rawTokens || "ui/ux" in targetTitles.lowercase()) {
            rawTokens.addAll(listOf("designer", "design", "figma", "product design", "user experience"))
        }

        if (rawTokens.isNotEmpty()) {
            val anyKeywordMatches = rawTokens.any { kw -> kw in combined }
            if (!anyKeywordMatches) return false
        }

        // Check gross experience mismatch (e.g., asking for 8+ years when user targets 1-2 years)
        val userMaxYears = Regex("""(\d+)""").findAll(targetExperience)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .maxOrNull()
        val jobMinYears = Regex("""(\d+)\s*(\+|\-|to)?\s*(\d+)?\s*(yrs|years|yr)""", RegexOption.IGNORE_CASE)
            .find("$experienceText $jobTitle")
            ?.groupValues?.getOrNull(1)?.toIntOrNull()

        if (userMaxYears != null && jobMinYears != null && jobMinYears > userMaxYears + 3) {
            return false
        }
        return true
    }

    /**
     * Clean, high-recall Location-first LinkedIn Posts keyword query built specifically for Apify
     * (`apimaestro/linkedin-posts-search-scraper-no-cookies`), matching the manual LinkedIn workflow:
     * Location first (e.g. "India") + Post Search ("UI/UX Jobs") without restrictive boolean gates
     * like `"resume"` or `"1-2 years"` that cause LinkedIn to return 0 results.
     */
    fun buildApifyPostSearchQuery(
        jobTitles: String,
        location: String,
    ): String {
        val locTokens = parseLocationHierarchy(location)
        val primaryLoc = locTokens
            .sortedBy { if (it.lowercase() in BROAD_COUNTRIES) 1 else 0 }
            .firstOrNull()
            ?.replace("\"", "")
            ?.trim()
            .orEmpty()

        val roles = jobTitles.split(",", "|", ";")
            .map { it.trim().replace("\"", "") }
            .filter { it.isNotBlank() }
            .distinct()

        val rolePart = when {
            roles.isEmpty() -> "UI/UX Jobs"
            roles.size == 1 -> roles.first()
            else -> roles.take(3).joinToString(" OR ")
        }

        val lowerRole = rolePart.lowercase()
        val alreadyIndicatesJobsOrHiring = listOf("job", "jobs", "hiring", "opening", "openings", "intern", "vacancy", "career")
            .any { it in lowerRole }

        return listOfNotNull(
            primaryLoc.takeIf { it.isNotBlank() && it.lowercase() !in lowerRole },
            rolePart,
            if (!alreadyIndicatesJobsOrHiring) "hiring" else null,
        ).joinToString(" ").trim()
    }

    /**
     * Expands hiring queries for LinkedIn Posts with multi-role and multi-location boolean OR groups
     * (e.g. "India, Meerut, Uttar Pradesh" -> ("Meerut" OR "Uttar Pradesh" OR "India")) so posts
     * mentioning any matching city, state, or country are surfaced reliably.
     */
    fun buildExpandedLinkedInPostsQuery(jobTitles: String, location: String, experience: String): String {
        val roles = jobTitles.split(",", "|", ";")
            .map { it.trim().replace("\"", "") }
            .filter { it.isNotBlank() }
            .distinct()
        val roleClause = when {
            roles.isEmpty() -> "\"Hiring\""
            roles.size == 1 -> "\"${roles.first()}\""
            else -> roles.joinToString(" OR ", prefix = "(", postfix = ")") { "\"$it\"" }
        }

        val locTokens = parseLocationHierarchy(location)
            .sortedBy { if (it.lowercase() in BROAD_COUNTRIES) 1 else 0 }
        val locClause = when {
            locTokens.isEmpty() -> ""
            locTokens.size == 1 -> "\"${locTokens.first()}\""
            else -> locTokens.joinToString(" OR ", prefix = "(", postfix = ")") { "\"${it.replace("\"", "")}\"" }
        }

        val exp = experience.trim().replace("\"", "")
        val parts = mutableListOf(
            roleClause,
            "(\"hiring\" OR \"looking for\" OR \"open role\")",
            "(\"resume\" OR \"portfolio\" OR \"CV\" OR \"email\" OR \"@\")",
        )
        if (locClause.isNotBlank()) parts.add(locClause)
        if (exp.isNotBlank()) parts.add("\"$exp\"")
        return parts.joinToString(" ")
    }

    /**
     * Builds a direct LinkedIn Content Search URL sorted by Latest ("date_posted") or Top Matched ("relevance").
     */
    fun buildLinkedInPostsSearchUrl(
        jobTitles: String,
        location: String,
        experience: String,
        sortBy: com.example.data.SortOption,
    ): String {
        val q = buildApifyPostSearchQuery(jobTitles, location)
        val encoded = java.net.URLEncoder.encode(q, "UTF-8")
        val sortParam = if (sortBy == com.example.data.SortOption.DATE) "%22date_posted%22" else "%22relevance%22"
        return "https://www.linkedin.com/search/results/content/?keywords=$encoded&sortBy=$sortParam"
    }

    /**
     * Single lightweight Google snippet query per unique missing company.
     */
    fun buildCompanyGoogleQuery(companyName: String): String {
        val clean = companyName.trim().replace("\"", "")
        return "\"$clean\" (\"careers@\" OR \"hr@\" OR \"jobs@\" OR \"careers\")"
    }

    /**
     * Phase 3: Generates high-intent LinkedIn post hiring queries dynamically from role, location, and experience,
     * covering hiring announcements, remote/freelance/internship posts, and direct email/portfolio calls-to-action.
     */
    fun buildTargetedLinkedInPostQueries(
        jobTitles: String,
        location: String,
        experience: String = "",
        includeRemoteFreelanceIntern: Boolean = true,
        maxQueries: Int = 5,
    ): List<String> {
        val roles = jobTitles.split(",", "|", ";")
            .map { it.trim().replace("\"", "") }
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty { listOf("UI/UX Designer") }
        val primaryRole = roles.first()
        val secondaryRole = roles.getOrNull(1) ?: primaryRole
        val primaryLoc = primarySearchLocation(location).replace("\"", "").trim()
        val locSuffix = if (primaryLoc.isNotBlank() && primaryLoc.lowercase() !in primaryRole.lowercase()) " $primaryLoc" else ""
        val expClean = experience.trim().replace("\"", "")
        val expSuffix = if (expClean.isNotBlank() && expClean.lowercase() != "any") " \"$expClean\"" else ""

        val queries = linkedSetOf(
            "\"$primaryRole\" \"send your resume\"$locSuffix",
            "\"$primaryRole\" \"share your portfolio\"$locSuffix",
            "\"$primaryRole\" \"apply at\"$locSuffix",
            "\"$primaryRole\" \"send your CV\"$locSuffix",
            "\"$primaryRole\" \"hiring\" \"@\"$locSuffix",
            "\"$secondaryRole\" \"email your resume\"$locSuffix",
            "\"$primaryRole\" \"immediate hiring\"$locSuffix",
            "\"$primaryRole\" \"drop your portfolio\"$locSuffix",
        )
        if (expSuffix.isNotBlank()) {
            queries.add("\"$primaryRole\" \"hiring\"$expSuffix$locSuffix")
        }
        if (includeRemoteFreelanceIntern) {
            queries.add("\"$primaryRole\" (\"remote\" OR \"freelance\" OR \"internship\") \"send your resume\"")
        }
        return queries.take(maxQueries.coerceIn(1, 10))
    }

    /**
     * Phase 4 Step 6: Targeted search engine queries for discovering public recruitment emails & careers pages.
     * When [verifiedDomain] is known, prioritizes `site:companydomain.com` queries for precision.
     */
    fun buildCompanyEnrichmentQueries(
        companyName: String,
        verifiedDomain: String = "",
        maxQueries: Int = 2,
    ): List<String> {
        val clean = companyName.trim().replace("\"", "")
        if (clean.isBlank()) return emptyList()
        val domain = verifiedDomain.trim().lowercase().removePrefix("www.")
        val list = mutableListOf<String>()
        if (domain.isNotBlank() && '.' in domain) {
            list.add("site:$domain (\"careers\" OR \"jobs\" OR \"careers@\" OR \"hr@\")")
            list.add("site:$domain (\"send your CV\" OR \"send your resume\" OR \"recruitment@\" OR \"apply via email\")")
        }
        list.add("\"$clean\" (\"careers@\" OR \"hr@\" OR \"recruitment@\" OR \"jobs@\" OR \"send your resume\")")
        list.add("\"$clean\" (\"apply via email\" OR \"hiring@\" OR \"talent@\" OR \"send your CV\")")
        return list.distinct().take(maxQueries.coerceIn(1, 4))
    }
}
