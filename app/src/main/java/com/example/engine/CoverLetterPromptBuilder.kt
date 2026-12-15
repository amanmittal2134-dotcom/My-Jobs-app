package com.example.engine

import com.example.data.AiTrainingProfile
import com.example.data.CoverLetterLength
import com.example.data.CoverLetterTone
import com.example.data.JobLead
import com.example.data.JobSourcePlatform
import com.example.data.ResumeRecord
import com.example.data.TailoredCoverLetterDraft
import com.example.data.WorkspacePreferences

/**
 * Pure Kotlin prompt builder & structured JSON parser for the Firebase AI Cover Letter Studio.
 */
object CoverLetterPromptBuilder {

    fun buildCustomJobLead(
        jobTitle: String,
        companyName: String,
        contactName: String = "",
        location: String = "",
        recipientEmail: String = "",
        jobDescription: String,
        draftSubject: String = "",
        draftBody: String = "",
    ): JobLead {
        val cleanTitle = jobTitle.trim().ifBlank {
            inferRoleTitleFromDescription(jobDescription)
        }
        val cleanCompany = companyName.trim()
        val cleanDesc = jobDescription.trim()
        val detectedSkills = extractDetectedSkillsFromDescription("$cleanTitle\n$cleanDesc")
        val salaryText = ApifyNormalizer.extractSalaryText(cleanDesc)
        return JobLead(
            id = "",
            jobTitle = cleanTitle,
            companyName = cleanCompany,
            normalizedCompany = cleanCompany.lowercase(),
            location = location.trim(),
            contactName = contactName.trim(),
            contactEmail = recipientEmail.trim(),
            detectedSkills = detectedSkills,
            jobDescription = cleanDesc,
            salaryText = salaryText,
            sourcePlatform = JobSourcePlatform.LINKEDIN_JOBS.name,
            draftSubject = draftSubject,
            draftBody = draftBody,
        )
    }

    fun extractDetectedSkillsFromDescription(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val catalog = listOf(
            "Kotlin", "Jetpack Compose", "Android", "Coroutines", "Flow", "Material 3",
            "Firebase", "Firestore", "Java", "Swift", "iOS", "React Native", "Flutter",
            "React", "TypeScript", "JavaScript", "Next.js", "Node.js", "Python", "Go",
            "Figma", "UI/UX", "Design Systems", "Prototyping", "Wireframing", "User Research",
            "REST API", "GraphQL", "SQL", "Room", "Hilt", "Dagger", "CI/CD", "Git",
            "AWS", "GCP", "Docker", "Kubernetes", "Product Management", "Analytics",
        )
        val lower = text.lowercase()
        return catalog.filter { skill ->
            val token = skill.lowercase()
            if (token.length <= 3) {
                Regex("""\b${Regex.escape(token)}\b""").containsMatchIn(lower)
            } else {
                token in lower
            }
        }.take(10)
    }

    private fun inferRoleTitleFromDescription(jobDescription: String): String {
        val firstMeaningfulLine = jobDescription.lineSequence()
            .map { it.trim().trimStart('-', '*', '•', '#').trim() }
            .firstOrNull { it.length in 4..72 }
            .orEmpty()
        return firstMeaningfulLine.ifBlank { "Target Role" }
    }

    fun buildPrompt(
        lead: JobLead,
        tone: CoverLetterTone,
        length: CoverLetterLength,
        customFocusPrompt: String,
        includeResumeContext: Boolean,
        includePortfolioLinks: Boolean,
        resume: ResumeRecord?,
        prefs: WorkspacePreferences,
        trainingBlock: String,
        trainingProfile: AiTrainingProfile? = null,
        isCustomJobDescription: Boolean = false,
    ): String {
        val candidateName = prefs.senderFullName.ifBlank { resume?.candidateName.orEmpty() }.ifBlank { "Applicant" }
        val companyLabel = lead.companyName.ifBlank { "the hiring team" }
        val jobDesc = lead.jobDescription.trim().take(5000)
        val skillsText = lead.detectedSkills.joinToString(", ").ifBlank { "(infer key requirements from job description)" }

        val linksBlock = if (includePortfolioLinks && prefs.includeSocialLinks) {
            buildString {
                if (prefs.senderPortfolioUrl.isNotBlank()) appendLine("- Portfolio: ${prefs.senderPortfolioUrl}")
                if (prefs.senderLinkedinUrl.isNotBlank()) appendLine("- LinkedIn: ${prefs.senderLinkedinUrl}")
                if (prefs.senderGithubUrl.isNotBlank()) appendLine("- GitHub: ${prefs.senderGithubUrl}")
            }.trim().ifBlank { "- Links: none saved" }
        } else {
            "- Links: omit portfolio and social links for this draft"
        }

        val resumeBlock = if (includeResumeContext && resume != null) {
            buildString {
                appendLine("- Resume File: ${resume.fileName}")
                if (resume.candidateSummary.isNotBlank()) appendLine("- Candidate Summary: ${resume.candidateSummary.take(600)}")
                if (resume.extractedSkills.isNotEmpty()) appendLine("- Candidate Skills: ${resume.extractedSkills.joinToString(", ")}")
                if (resume.extractedText.isNotBlank()) appendLine("- Resume Excerpt:\n${resume.extractedText.take(2800)}")
            }.trim()
        } else {
            "- Resume Context: disabled for this draft (rely on candidate profile & training notes)"
        }

        val customAngle = customFocusPrompt.trim()
        val signatureHint = prefs.senderSignature.ifBlank { "Best regards,\n$candidateName" }
        val sourceHeader = if (isCustomJobDescription) {
            "TARGET JOB DESCRIPTION (PASTED BY CANDIDATE)"
        } else {
            "SELECTED SCRAPED JOB"
        }

        return """
            You are RelayDesk's Firebase AI Career Outreach & Cover Letter Strategist.
            Draft a customized outreach email / cover letter tailored directly to the JOB DESCRIPTION below.

            Return STRICT JSON matching:
            {
              "subject": "Crisp, specific, high-reply email subject line under 90 characters",
              "body": "Customized outreach email / cover letter body (${length.wordRange}) tailored directly to the job description",
              "matchedHighlights": ["2 to 5 concise bullets showing exact skills, tools, or outcomes matched between the candidate and this job description"],
              "openingHook": "1-line summary of the tailored personalization angle used"
            }

            STYLE & FORMAT CONSTRAINTS:
            - Tone: ${tone.label} — ${tone.guidance}
            - Target Length: ${length.label} (${length.wordRange})
            - Avoid generic clichés like "I hope this email finds you well", "I am writing to express my interest", or "To whom it may concern".
            - Anchor the opening line and at least 2 concrete proof points directly to details, responsibilities, tools, or outcomes from the job description.
            - If a resume PDF is included/mentioned, naturally note that the resume is attached.
            - End cleanly with the candidate's signature.
            ${if (customAngle.isNotBlank()) "- USER CUSTOM ANGLE / FOCUS INSTRUCTION: $customAngle" else ""}
            ${if (trainingProfile != null && trainingProfile.avoidPhrases.isNotBlank()) "- FORBIDDEN PHRASES: ${trainingProfile.avoidPhrases.take(600)}" else ""}

            ${trainingBlock.ifBlank { "" }}

            $sourceHeader:
            - Source: ${if (isCustomJobDescription) "Custom Pasted Job Description" else lead.platformEnum.label}
            - Job Title: ${lead.jobTitle.ifBlank { "Open Role" }}
            - Company: $companyLabel
            - Location: ${lead.location.ifBlank { "Not specified" }}
            - Experience: ${lead.experience.ifBlank { "Not specified" }}
            ${if (lead.salaryText.isNotBlank()) "- Salary / Compensation: ${lead.salaryText}" else ""}
            - Contact Name: ${lead.contactName.ifBlank { "Hiring Team" }}
            - Contact Email: ${lead.contactEmail.ifBlank { "Not listed (application outreach)" }}
            ${if (lead.bestExternalLink.isNotBlank()) "- Posting / Apply Link: ${lead.bestExternalLink}" else ""}
            - Detected Job Skills: $skillsText
            - Job Description:
            ${jobDesc.ifBlank { "No full description text captured; tailor using role title, company, location, and detected skills." }}

            CANDIDATE PROFILE:
            - Full Name: $candidateName
            - Email: ${prefs.senderEmail}
            - Phone: ${prefs.senderPhone}
            $linksBlock
            - Preferred Signature:
            $signatureHint
            $resumeBlock
        """.trimIndent()
    }

    fun parseCoverLetterStudioJson(
        jsonStr: String,
        lead: JobLead,
        prefs: WorkspacePreferences,
        modelUsed: String,
    ): TailoredCoverLetterDraft {
        val normalized = jsonStr.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val jsonStart = normalized.indexOf('{')
        val trimmed = if (jsonStart >= 0) normalized.substring(jsonStart) else normalized
        require(trimmed.startsWith("{")) { "Firebase AI response did not return a JSON object." }

        val fallbackSubject = buildString {
            append("Application for ${lead.jobTitle.ifBlank { "Open Role" }}")
            if (lead.companyName.isNotBlank()) append(" at ${lead.companyName}")
            if (prefs.senderFullName.isNotBlank()) append(" — ${prefs.senderFullName}")
        }
        val subject = extractJsonStringField(trimmed, "subject").trim().ifBlank { fallbackSubject }
        val body = extractJsonStringField(trimmed, "body").trim()
        if (body.isBlank()) {
            throw IllegalStateException("Firebase AI returned an empty cover letter body.")
        }
        val highlights = extractJsonStringArrayField(trimmed, "matchedHighlights")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(5)
            .map { it.take(180) }
        val openingHook = extractJsonStringField(trimmed, "openingHook").trim().take(200)
        return TailoredCoverLetterDraft(
            subject = subject,
            body = body,
            matchedHighlights = highlights,
            openingHook = openingHook,
            modelUsed = modelUsed,
            generatedAtMs = System.currentTimeMillis(),
        )
    }

    /**
     * Extracts readable subject/body prose from a partial JSON stream so the user sees live
     * streaming writing without raw JSON syntax clutter.
     */
    fun extractLiveStreamingPreview(partialJson: String): String {
        if (partialJson.isBlank()) return ""
        val subjectPartial = extractJsonStringField(partialJson, "subject")
        val bodyPartial = extractJsonStringField(partialJson, "body")
        return buildString {
            if (subjectPartial.isNotBlank()) {
                appendLine("Subject: $subjectPartial")
                appendLine()
            }
            if (bodyPartial.isNotBlank()) {
                append(bodyPartial)
            }
        }.trim()
    }

    private fun extractJsonStringField(json: String, fieldName: String): String {
        val valueStart = findFieldValueStart(json, fieldName) ?: return ""
        if (valueStart >= json.length || json[valueStart] != '"') return ""
        return readJsonStringLiteral(json, valueStart).first
    }

    private fun extractJsonStringArrayField(json: String, fieldName: String): List<String> {
        val valueStart = findFieldValueStart(json, fieldName) ?: return emptyList()
        if (valueStart >= json.length || json[valueStart] != '[') return emptyList()
        val items = mutableListOf<String>()
        var i = valueStart + 1
        while (i < json.length) {
            while (i < json.length && (json[i].isWhitespace() || json[i] == ',')) i++
            if (i >= json.length || json[i] == ']') break
            if (json[i] == '"') {
                val (value, nextIdx) = readJsonStringLiteral(json, i)
                items.add(value)
                i = nextIdx
            } else {
                i++
            }
        }
        return items
    }

    private fun findFieldValueStart(json: String, fieldName: String): Int? {
        val marker = "\"$fieldName\""
        var searchFrom = 0
        while (searchFrom < json.length) {
            val keyIdx = json.indexOf(marker, startIndex = searchFrom)
            if (keyIdx < 0) return null
            var i = keyIdx + marker.length
            while (i < json.length && json[i].isWhitespace()) i++
            if (i < json.length && json[i] == ':') {
                i++
                while (i < json.length && json[i].isWhitespace()) i++
                return i
            }
            searchFrom = keyIdx + marker.length
        }
        return null
    }

    private fun readJsonStringLiteral(json: String, openingQuoteIdx: Int): Pair<String, Int> {
        var i = openingQuoteIdx + 1
        val sb = StringBuilder()
        var escaping = false
        while (i < json.length) {
            val ch = json[i]
            if (escaping) {
                when (ch) {
                    'n' -> sb.append('\n')
                    'r' -> {}
                    't' -> sb.append('\t')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'u' -> {
                        if (i + 4 < json.length) {
                            val hex = json.substring(i + 1, i + 5)
                            val code = hex.toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 4
                            }
                        }
                    }
                    else -> sb.append(ch)
                }
                escaping = false
            } else {
                if (ch == '\\') {
                    escaping = true
                } else if (ch == '"') {
                    return sb.toString() to (i + 1)
                } else {
                    sb.append(ch)
                }
            }
            i++
        }
        return sb.toString() to i
    }

    fun isFirebaseSetupOrAppCheckError(error: Throwable): Boolean {
        val msg = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return "app check" in msg ||
            "appcheck" in msg ||
            "firebase ai" in msg && "not enabled" in msg ||
            "firebaseailogic" in msg && "403" in msg ||
            "attestation" in msg ||
            Regex("""\b403\b""").containsMatchIn(msg) ||
            "permission_denied" in msg
    }
}
