package com.example.engine

import android.util.Log
import com.example.data.AiProviderProfile
import com.example.data.AiTrainerMessage
import com.example.data.AiTrainingProfile
import com.example.data.JobLead
import com.example.data.JobSourcePlatform
import com.example.data.ResumeRecord
import com.example.data.WorkspacePreferences
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class ParsedCampaignPrompt(
    val jobTitles: String,
    val location: String,
    val experienceLevel: String,
    val scrapeLimit: Int,
    val source: JobSourcePlatform,
)

data class ExtractedResumeProfile(
    val candidateName: String,
    val summary: String,
    val skills: List<String>,
)

data class TailoredEmailDraft(
    val subject: String,
    val body: String,
)

data class TrainingChatResult(
    val reply: String,
    val learnedRules: List<String>,
    val engineLabel: String,
)

/**
 * Unified AI orchestration service.
 * Injects the user's synced AiTrainingProfile (master instructions, tone, custom prompts,
 * knowledge base, and chat-learned rules) into every AI task.
 * Routes to user-configured external AI providers with automatic failover to built-in Firebase AI Logic.
 */
class RelayDeskAiService(
    private val multiAiClient: MultiAiClient = MultiAiClient(),
) {

    private val campaignPromptSchema = Schema.obj(
        properties = mapOf(
            "jobTitles" to Schema.string(description = "Comma-separated job titles extracted from the user request"),
            "location" to Schema.string(description = "City, region, country, or Remote"),
            "experienceLevel" to Schema.string(description = "Experience range such as 1-2 years, Fresher, 3-5 years"),
            "scrapeLimit" to Schema.integer(description = "Number of jobs requested between 5 and 100"),
            "source" to Schema.enumeration(
                values = listOf("LINKEDIN_POSTS", "LINKEDIN_JOBS", "NAUKRI_JOBS"),
                description = "Most fitting job source platform"
            ),
        )
    )

    private val resumeProfileSchema = Schema.obj(
        properties = mapOf(
            "candidateName" to Schema.string(description = "Candidate full name"),
            "summary" to Schema.string(description = "Concise 2-sentence candidate positioning summary"),
            "skills" to Schema.array(
                items = Schema.string(),
                description = "Top 8 to 20 technical, design, or domain skills found in the resume"
            ),
        )
    )

    private val coverLetterSchema = Schema.obj(
        properties = mapOf(
            "subject" to Schema.string(description = "Crisp, high-reply email subject line under 90 characters"),
            "body" to Schema.string(description = "Concise, tailored, human-sounding outreach email body with signature"),
        )
    )

    private val trainingChatSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "Helpful conversational response to the user in the AI Training Studio"),
            "learnedRules" to Schema.array(
                items = Schema.string(),
                description = "0 to 4 concise permanent training rules, preferences, facts, or instructions newly taught by the user in this message; empty if none were taught"
            ),
        )
    )

    private fun structuredConfig(schema: Schema, level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun freeformConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryCampaignModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, structuredConfig(campaignPromptSchema, ThinkingLevel.LOW))
    }
    private val fallbackCampaignModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, structuredConfig(campaignPromptSchema, ThinkingLevel.MINIMAL))
    }
    private val primaryResumeModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, structuredConfig(resumeProfileSchema, ThinkingLevel.LOW))
    }
    private val fallbackResumeModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, structuredConfig(resumeProfileSchema, ThinkingLevel.MINIMAL))
    }
    private val primaryDraftModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, structuredConfig(coverLetterSchema, ThinkingLevel.LOW))
    }
    private val fallbackDraftModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, structuredConfig(coverLetterSchema, ThinkingLevel.MINIMAL))
    }
    private val primaryTrainingChatModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, structuredConfig(trainingChatSchema, ThinkingLevel.LOW))
    }
    private val fallbackTrainingChatModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, structuredConfig(trainingChatSchema, ThinkingLevel.MINIMAL))
    }
    private val primaryFreeformModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, freeformConfig(ThinkingLevel.LOW))
    }
    private val fallbackFreeformModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, freeformConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun testExternalProvider(profile: AiProviderProfile): Result<Pair<String, Long>> =
        multiAiClient.testProvider(profile)

    suspend fun parseQuickPrompt(
        naturalLanguagePrompt: String,
        selectedProvider: AiProviderProfile? = null,
        training: AiTrainingProfile? = null,
    ): Result<ParsedCampaignPrompt> {
        if (naturalLanguagePrompt.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a prompt like \"Find 20 UI/UX Designer jobs in India for 1-2 years experience\"."))
        }
        return try {
            val trainingHint = buildTrainingContextBlock(training, training?.jobFilterPrompt.orEmpty())
            val prompt = """
                Parse this job search request into strict JSON with keys:
                {"jobTitles": "...", "location": "...", "experienceLevel": "...", "scrapeLimit": 20, "source": "LINKEDIN_POSTS|LINKEDIN_JOBS|NAUKRI_JOBS"}
                If location is omitted, default to "India". If scrape limit is omitted, default to 20.
                If the user mentions Naukri choose NAUKRI_JOBS; if they mention LinkedIn jobs choose LINKEDIN_JOBS; otherwise default to LINKEDIN_POSTS.
                $trainingHint
                Request: $naturalLanguagePrompt
            """.trimIndent()

            val (jsonStr, _) = executeStructuredWithRouter(
                selectedProvider = selectedProvider,
                systemPrompt = "Return valid raw JSON matching the requested schema.",
                prompt = prompt,
                primary = primaryCampaignModel,
                fallback = fallbackCampaignModel,
            )
            val obj = JSONObject(jsonStr)
            Result.success(
                ParsedCampaignPrompt(
                    jobTitles = obj.optString("jobTitles").ifBlank { "Product Designer" },
                    location = obj.optString("location").ifBlank { "India" },
                    experienceLevel = obj.optString("experienceLevel").ifBlank { "1-2 years" },
                    scrapeLimit = obj.optInt("scrapeLimit", 20).coerceIn(5, 100),
                    source = JobSourcePlatform.fromRaw(obj.optString("source")),
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "parseQuickPrompt timed out", e)
            Result.failure(Exception("AI prompt parsing timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "parseQuickPrompt failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Could not parse campaign prompt."))
        }
    }

    suspend fun extractResumeProfile(
        fileName: String,
        rawText: String,
        selectedProvider: AiProviderProfile? = null,
    ): Result<ExtractedResumeProfile> {
        return try {
            val prompt = """
                Extract the candidate's full name, a concise 2-sentence professional summary, and up to 20 concrete skills from this resume.
                Return strict JSON: {"candidateName": "...", "summary": "...", "skills": ["..."]}
                File name: $fileName
                Resume content:
                ${rawText.take(12_000)}
            """.trimIndent()

            val (jsonStr, _) = executeStructuredWithRouter(
                selectedProvider = selectedProvider,
                systemPrompt = "Extract structured candidate metadata as valid JSON.",
                prompt = prompt,
                primary = primaryResumeModel,
                fallback = fallbackResumeModel,
            )
            val obj = JSONObject(jsonStr)
            val skillsArr = obj.optJSONArray("skills")
            val skills = if (skillsArr != null) {
                (0 until skillsArr.length()).mapNotNull { skillsArr.optString(it).takeIf { s -> s.isNotBlank() } }
            } else emptyList()

            Result.success(
                ExtractedResumeProfile(
                    candidateName = obj.optString("candidateName").ifBlank { fileName.substringBeforeLast('.') },
                    summary = obj.optString("summary"),
                    skills = skills.distinct().take(25),
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "extractResumeProfile timed out", e)
            Result.failure(Exception("Resume analysis timed out. You can still attach and use the PDF."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "extractResumeProfile failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Failed to analyze resume with AI."))
        }
    }

    suspend fun generateTailoredOutreach(
        lead: JobLead,
        resume: ResumeRecord?,
        prefs: WorkspacePreferences,
        selectedProvider: AiProviderProfile? = null,
        training: AiTrainingProfile? = null,
    ): Result<TailoredEmailDraft> {
        return try {
            val trainingBlock = buildTrainingContextBlock(training, training?.outreachPrompt.orEmpty())
            val prompt = """
                Write a crisp, high-conversion, human-sounding job application email (110-165 words unless the user's training specifies otherwise) for this opportunity.
                Return strict JSON: {"subject": "...", "body": "..."}
                Avoid clichés like "I hope this email finds you well" or "I am writing to express my interest".
                Highlight 2-3 specific overlapping skills between the candidate and the job.
                Mention that the resume PDF is attached. Include any provided portfolio/LinkedIn/GitHub links naturally and end with the candidate's signature.
                STRICTLY follow all user training instructions, tone, forbidden phrases, and knowledge base facts below.

                $trainingBlock

                TARGET JOB:
                - Role: ${lead.jobTitle}
                - Company: ${lead.companyName.ifBlank { "the team" }}
                - Location: ${lead.location}
                - Contact Name: ${lead.contactName.ifBlank { "Hiring Team" }}
                - Detected Skills: ${lead.detectedSkills.joinToString(", ")}
                - Description Snippet: ${lead.jobDescription.take(2500)}

                CANDIDATE PROFILE:
                - Name: ${prefs.senderFullName.ifBlank { resume?.candidateName ?: "Applicant" }}
                - Email: ${prefs.senderEmail}
                - Phone: ${prefs.senderPhone}
                ${if (prefs.includeSocialLinks) "- Portfolio: ${prefs.senderPortfolioUrl}\n                - LinkedIn: ${prefs.senderLinkedinUrl}\n                - GitHub: ${prefs.senderGithubUrl}" else "- Links: Omit portfolio/social links for this concise email."}
                - Signature: ${prefs.senderSignature}
                - Resume Summary: ${resume?.candidateSummary.orEmpty()}
                - Resume Skills: ${resume?.extractedSkills?.joinToString(", ").orEmpty()}
                - Resume Excerpt: ${resume?.extractedText?.take(2200).orEmpty()}
            """.trimIndent()

            val (jsonStr, _) = executeStructuredWithRouter(
                selectedProvider = selectedProvider,
                systemPrompt = "You are a sharp career outreach strategist. Strictly follow the user's AI training instructions. Return valid JSON with subject and body keys.",
                prompt = prompt,
                primary = primaryDraftModel,
                fallback = fallbackDraftModel,
            )
            val obj = JSONObject(jsonStr)
            Result.success(
                TailoredEmailDraft(
                    subject = obj.optString("subject").ifBlank { "Application for ${lead.jobTitle} — ${prefs.senderFullName}" },
                    body = obj.optString("body"),
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "generateTailoredOutreach timed out", e)
            Result.failure(Exception("Cover letter generation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "generateTailoredOutreach failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Failed to draft tailored outreach email."))
        }
    }

    suspend fun generateMailAssistantDraft(
        recipient: String,
        subject: String,
        incomingContext: String,
        instruction: String,
        resume: ResumeRecord?,
        prefs: WorkspacePreferences,
        selectedProvider: AiProviderProfile? = null,
        training: AiTrainingProfile? = null,
    ): Result<TailoredEmailDraft> {
        return try {
            val trainingBlock = buildTrainingContextBlock(training, training?.mailReplyPrompt.orEmpty())
            val prompt = """
                You are an executive email writing assistant for job applications and recruiter conversations.
                Write a crisp, warm, professional email (80-160 words unless user training specifies otherwise) following the user's instruction.
                Return strict JSON: {"subject": "...", "body": "..."}
                Avoid robotic clichés. End with the sender's signature if provided.
                STRICTLY follow the user's AI training instructions, tone, forbidden phrases, and knowledge base facts below.

                $trainingBlock

                USER INSTRUCTION: ${instruction.ifBlank { "Write a clear, professional reply or outreach email." }}
                RECIPIENT: ${recipient.ifBlank { "Hiring Team" }}
                CURRENT SUBJECT: ${subject.ifBlank { "(New thread)" }}
                INCOMING MESSAGE CONTEXT:
                ${incomingContext.take(2500).ifBlank { "(New outgoing email — no prior thread)" }}

                SENDER PROFILE:
                - Name: ${prefs.senderFullName.ifBlank { resume?.candidateName ?: "Applicant" }}
                - Email: ${prefs.senderEmail}
                - Phone: ${prefs.senderPhone}
                ${if (prefs.includeSocialLinks) "- Portfolio: ${prefs.senderPortfolioUrl}\n                - LinkedIn: ${prefs.senderLinkedinUrl}\n                - GitHub: ${prefs.senderGithubUrl}" else ""}
                - Signature: ${prefs.senderSignature}
                - Resume Skills: ${resume?.extractedSkills?.joinToString(", ").orEmpty()}
            """.trimIndent()

            val (jsonStr, _) = executeStructuredWithRouter(
                selectedProvider = selectedProvider,
                systemPrompt = "Follow the user's AI training instructions strictly. Return valid JSON with subject and body keys.",
                prompt = prompt,
                primary = primaryDraftModel,
                fallback = fallbackDraftModel,
            )
            val obj = JSONObject(jsonStr)
            Result.success(
                TailoredEmailDraft(
                    subject = obj.optString("subject").ifBlank { subject.ifBlank { "Following up" } },
                    body = obj.optString("body"),
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "generateMailAssistantDraft timed out", e)
            Result.failure(Exception("AI mail assistant timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "generateMailAssistantDraft failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Could not generate AI email draft."))
        }
    }

    /**
     * Interactive AI Trainer Chat: lets the user train their RelayDesk AI naturally by writing
     * instructions, preferences, career facts, or testing sample drafts.
     * Automatically extracts any new permanent training rules into `learnedRules`.
     */
    suspend fun sendTrainingChatMessage(
        userMessage: String,
        history: List<AiTrainerMessage>,
        training: AiTrainingProfile,
        resume: ResumeRecord?,
        prefs: WorkspacePreferences,
        selectedProvider: AiProviderProfile? = null,
    ): Result<TrainingChatResult> {
        if (userMessage.isBlank()) {
            return Result.failure(IllegalArgumentException("Type an instruction, rule, or test prompt to train your AI."))
        }
        return try {
            val trainingBlock = buildTrainingContextBlock(training, "")
            val historySnippet = history.takeLast(8).joinToString("\n") { m ->
                val who = if (m.fromUser) "USER" else "AI"
                "$who: ${m.text.take(600)}"
            }
            val prompt = """
                You are RelayDesk's personal AI Coach & Trainer. The user trains you here by writing naturally—giving you rules, tone preferences, bio/project facts, salary/availability preferences, email style rules, or asking you to test-draft an email/pitch using everything you've learned.

                Return STRICT JSON:
                {
                  "reply": "Your clear, helpful, conversational reply. If the user taught you new rules, briefly confirm what you learned and how you'll apply it. If they asked for a test email, pitch, or resume critique, deliver it immediately using all trained instructions + resume context.",
                  "learnedRules": ["Concise, standalone rule or fact to remember permanently (max 180 chars each). Return [] ONLY if the user did not teach any new persistent preference, rule, or career fact."]
                }

                CURRENT AI BRAIN & TRAINED MEMORY:
                $trainingBlock

                ACTIVE RESUME & PROFILE:
                - Candidate: ${prefs.senderFullName.ifBlank { resume?.candidateName ?: "Not set yet" }}
                - Email / Phone: ${prefs.senderEmail} / ${prefs.senderPhone}
                - Links: Portfolio=${prefs.senderPortfolioUrl}, LinkedIn=${prefs.senderLinkedinUrl}, GitHub=${prefs.senderGithubUrl}
                - Active PDF Resume: ${resume?.fileName ?: "None uploaded yet"}
                - Resume Summary: ${resume?.candidateSummary.orEmpty()}
                - Resume Skills: ${resume?.extractedSkills?.joinToString(", ").orEmpty()}
                - Resume Excerpt: ${resume?.extractedText?.take(2500).orEmpty()}

                RECENT TRAINING CHAT:
                ${historySnippet.ifBlank { "(Start of training session)" }}

                LATEST USER MESSAGE:
                ${userMessage.trim()}
            """.trimIndent()

            val (jsonStr, engineLabel) = executeStructuredWithRouter(
                selectedProvider = selectedProvider,
                systemPrompt = "You are a personal AI trainer inside RelayDesk. Return strict JSON with 'reply' (string) and 'learnedRules' (array of strings).",
                prompt = prompt,
                primary = primaryTrainingChatModel,
                fallback = fallbackTrainingChatModel,
            )

            val obj = JSONObject(jsonStr)
            val replyText = obj.optString("reply").ifBlank { "Got it — I've noted your guidance." }
            val arr = obj.optJSONArray("learnedRules")
            val rules = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val rule = arr.optString(i).trim()
                        if (rule.length >= 4) add(rule.take(260))
                    }
                }
            }.distinct().take(4)

            Result.success(
                TrainingChatResult(
                    reply = replyText,
                    learnedRules = rules,
                    engineLabel = engineLabel,
                )
            )
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("AI Trainer timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "sendTrainingChatMessage failed", e)
            Result.failure(Exception(e.localizedMessage ?: "AI Trainer could not respond."))
        }
    }

    /**
     * Multi-purpose AI Studio Playground & Company Research task runner.
     */
    suspend fun runCustomAiTask(
        taskPrompt: String,
        roleContext: String,
        selectedProvider: AiProviderProfile?,
        resume: ResumeRecord?,
        prefs: WorkspacePreferences,
        training: AiTrainingProfile? = null,
    ): Result<Pair<String, String>> {
        if (taskPrompt.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a prompt or question for your AI engine."))
        }
        return try {
            val trainingBlock = buildTrainingContextBlock(training, "")
            val fullPrompt = buildString {
                if (roleContext.isNotBlank()) appendLine("TASK MODE: $roleContext")
                if (trainingBlock.isNotBlank()) appendLine(trainingBlock)
                if (prefs.senderFullName.isNotBlank() || resume != null) {
                    appendLine("CANDIDATE CONTEXT: ${prefs.senderFullName.ifBlank { resume?.candidateName.orEmpty() }} | Skills: ${resume?.extractedSkills?.take(12)?.joinToString(", ").orEmpty()}")
                }
                appendLine()
                appendLine(taskPrompt.trim())
            }

            if (selectedProvider != null && selectedProvider.enabled && selectedProvider.apiKey.isNotBlank()) {
                val extRes = multiAiClient.generateText(
                    profile = selectedProvider,
                    systemPrompt = "You are a concise, practical career, outreach, and research copilot inside RelayDesk.",
                    userPrompt = fullPrompt,
                    expectJson = false,
                    maxTokens = 1600,
                )
                if (extRes.isSuccess) {
                    return Result.success(
                        extRes.getOrThrow() to "${selectedProvider.label} (${selectedProvider.effectiveModel})"
                    )
                }
                Log.w(TAG, "Custom AI task failed on ${selectedProvider.label}; falling back to Firebase AI Logic", extRes.exceptionOrNull())
            }

            val firebaseText = streamStructuredJson(primaryFreeformModel, fallbackFreeformModel, fullPrompt)
            Result.success(firebaseText to "Built-in Firebase AI Logic ($PRIMARY_MODEL)")
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("AI request timed out. Try a faster model or shorter prompt."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "AI task failed."))
        }
    }

    private fun buildTrainingContextBlock(training: AiTrainingProfile?, taskOverride: String): String {
        if (training == null && taskOverride.isBlank()) return ""
        return buildString {
            appendLine("=== USER AI TRAINING BRAIN ===")
            if (!training?.writingTone.isNullOrBlank()) {
                appendLine("Preferred Tone: ${training?.writingTone}")
            }
            if (!training?.masterInstructions.isNullOrBlank()) {
                appendLine("Master Instructions:\n${training?.masterInstructions?.take(3500)}")
            }
            if (taskOverride.isNotBlank()) {
                appendLine("Task-Specific Custom Prompt:\n${taskOverride.take(1500)}")
            }
            if (!training?.avoidPhrases.isNullOrBlank()) {
                appendLine("Strictly Avoid / Never Say:\n${training?.avoidPhrases?.take(800)}")
            }
            if (!training?.trainedRules.isNullOrEmpty()) {
                appendLine("Learned Training Rules:")
                training?.trainedRules?.take(30)?.forEach { r -> appendLine("- $r") }
            }
            if (!training?.knowledgeBaseText.isNullOrBlank()) {
                appendLine("Extra Career Knowledge, Projects & Portfolio Context:\n${training?.knowledgeBaseText?.take(4500)}")
            }
            appendLine("=== END AI TRAINING BRAIN ===")
        }.trim()
    }

    private suspend fun executeStructuredWithRouter(
        selectedProvider: AiProviderProfile?,
        systemPrompt: String,
        prompt: String,
        primary: GenerativeModel,
        fallback: GenerativeModel,
    ): Pair<String, String> {
        if (selectedProvider != null && selectedProvider.enabled && selectedProvider.apiKey.isNotBlank()) {
            val ext = multiAiClient.generateText(
                profile = selectedProvider,
                systemPrompt = systemPrompt,
                userPrompt = prompt,
                expectJson = true,
                maxTokens = 2000,
            )
            if (ext.isSuccess) {
                val candidate = ext.getOrThrow()
                if (runCatching { JSONObject(candidate) }.isSuccess) {
                    return candidate to "${selectedProvider.label} (${selectedProvider.effectiveModel})"
                }
                Log.w(TAG, "External provider ${selectedProvider.label} returned non-JSON; falling back to Firebase AI Logic")
            } else {
                Log.w(TAG, "External provider ${selectedProvider.label} failed; falling back to Firebase AI Logic", ext.exceptionOrNull())
            }
        }
        val raw = streamStructuredJson(primary, fallback, prompt)
        return raw to "Firebase AI Logic ($PRIMARY_MODEL)"
    }

    private suspend fun streamStructuredJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String,
    ): String {
        val raw = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }
        if (raw.isBlank()) throw IllegalStateException("AI model returned an empty response.")
        return raw
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private companion object {
        const val TAG = "RelayDeskAiService"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
