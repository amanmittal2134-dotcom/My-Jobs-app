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

    /**
     * Extracts the best HR/careers/recruiter email from raw text (0 credits).
     */
    fun extractBestEmail(text: String): String {
        if (text.isBlank()) return ""
        val candidates = EMAIL_REGEX.findAll(text)
            .map { it.value.trim().trimEnd('.', ',', ';', ':', ')').lowercase() }
            .distinct()
            .filter { email ->
                val domain = email.substringAfter('@', "")
                domain.isNotBlank() &&
                    domain !in IGNORED_EMAIL_DOMAINS &&
                    !domain.endsWith(".png") &&
                    !domain.endsWith(".jpg") &&
                    !domain.endsWith(".svg") &&
                    IGNORED_EMAIL_PREFIXES.none { email.startsWith(it) }
            }
            .toList()

        if (candidates.isEmpty()) return ""
        return candidates.firstOrNull { email ->
            HR_PREFIXES.any { email.startsWith(it) }
        } ?: candidates.first()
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
        val targetKeywords = targetTitles.split(",", "/", "|", " ")
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 && it !in setOf("and", "or", "for", "the", "job", "jobs", "in", "role") }

        if (targetKeywords.isNotEmpty()) {
            val anyKeywordMatches = targetKeywords.any { kw -> kw in combined }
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
     * Expands hiring queries for LinkedIn Posts to surface posts with portfolio/resume/email cues.
     */
    fun buildExpandedLinkedInPostsQuery(jobTitles: String, location: String, experience: String): String {
        val role = jobTitles.trim().ifBlank { "Hiring" }
        val loc = location.trim()
        val exp = experience.trim()
        val parts = mutableListOf(
            "\"$role\"",
            "(\"hiring\" OR \"looking for\" OR \"open role\")",
            "(\"resume\" OR \"portfolio\" OR \"CV\" OR \"email\" OR \"@\")"
        )
        if (loc.isNotBlank()) parts.add("\"$loc\"")
        if (exp.isNotBlank()) parts.add("\"$exp\"")
        return parts.joinToString(" ")
    }

    /**
     * Single lightweight Google snippet query per unique missing company.
     */
    fun buildCompanyGoogleQuery(companyName: String): String {
        val clean = companyName.trim().replace("\"", "")
        return "\"$clean\" (\"careers@\" OR \"hr@\" OR \"jobs@\" OR \"careers\")"
    }
}
