package com.example.engine

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.AiModelInfo
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
import com.example.data.AiTrainerMessage
import com.example.data.AiTrainingProfile
import com.example.data.CampaignFormState
import com.example.data.TailoredCoverLetterDraft
import com.example.data.CoverLetterGenerationState
import com.example.data.CoverLetterLength
import com.example.data.CoverLetterTone
import com.example.data.JobLead
import com.example.data.JobSourcePlatform
import com.example.data.ResumeRecord
import com.example.data.TrainerAttachment
import com.example.data.WorkspacePreferences
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
    val fullExtractedText: String = "",
)

data class TailoredEmailDraft(
    val subject: String,
    val body: String,
)

data class TrainingChatResult(
    val reply: String,
    val learnedRules: List<String>,
    val engineLabel: String,
    val apifyInstructionsUpdate: String = "",
    val knowledgeUpdate: String = "",
)

data class AiApifyRunPlan(
    val rewrittenQuery: String,
    val customPayloadJson: String,
    val rationale: String,
)

data class AiLeadEvaluation(
    val index: Int,
    val keep: Boolean,
    val score: Int,
    val reason: String,
)

data class AiMcpToolPlan(
    val toolName: String,
    val argumentsJson: String,
    val rationale: String,
)

/**
 * Unified AI orchestration service.
 * Injects the user's synced AiTrainingProfile (master instructions, tone, custom prompts,
 * knowledge base, and chat-learned rules) into every AI task—including live Apify scraping
 * (query rewriting, Actor JSON payload adaptation, post-scrape lead filtering/scoring)
 * and multimodal image/file training in AI Trainer Chat.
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
                values = listOf("LINKEDIN_POSTS", "LINKEDIN_JOBS", "NAUKRI_JOBS", "INDEED_JOBS"),
                description = "Most fitting job source platform"
            ),
        )
    )

    private val apifyPlanSchema = Schema.obj(
        properties = mapOf(
            "rewrittenQuery" to Schema.string(description = "Refined, high-signal search query or keywords tailored to the user's AI training, resume skills, and target role"),
            "customPayloadJson" to Schema.string(description = "Optional raw JSON object string of extra or overridden Apify Actor input keys (e.g. {\"maxItems\": 25}) or empty string {} if default schema is sufficient"),
            "rationale" to Schema.string(description = "Short 1-sentence summary of how trained instructions adapted this Apify run"),
        )
    )

    private val leadFilterSchema = Schema.obj(
        properties = mapOf(
            "evaluations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "index" to Schema.integer(description = "0-based index of the lead in the input batch"),
                        "keep" to Schema.boolean(description = "true if lead matches candidate profile and trained rules, false to filter out"),
                        "score" to Schema.integer(description = "Match score from 0 to 100"),
                        "reason" to Schema.string(description = "Brief 6-12 word reason for the score"),
                    )
                ),
                description = "Evaluation for every lead index in the batch"
            )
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
            "fullExtractedText" to Schema.string(description = "Clean plain-text transcript of the candidate's resume (headline, experience, projects, education, skills) if extracted from attached PDF or page images"),
        )
    )

    private val coverLetterSchema = Schema.obj(
        properties = mapOf(
            "subject" to Schema.string(description = "Crisp, high-reply email subject line under 90 characters"),
            "body" to Schema.string(description = "Concise, tailored, human-sounding outreach email body with signature"),
        )
    )

    private val coverLetterStudioSchema = Schema.obj(
        properties = mapOf(
            "subject" to Schema.string(description = "Crisp, tailored email subject line under 90 characters"),
            "body" to Schema.string(description = "Customized outreach email / cover letter body tailored to the scraped job description"),
            "matchedHighlights" to Schema.array(
                items = Schema.string(),
                description = "2 to 5 concrete matched skills, tools, or outcomes tied to the scraped job description"
            ),
            "openingHook" to Schema.string(description = "1-line summary of the tailored personalization hook"),
        )
    )

    private val trainingChatSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "Helpful conversational response to the user in the AI Training Studio"),
            "learnedRules" to Schema.array(
                items = Schema.string(),
                description = "0 to 4 concise permanent training rules, preferences, facts, or Apify rules newly taught by the user or extracted from shared images/files; empty if none were taught"
            ),
            "apifyInstructionsUpdate" to Schema.string(description = "Optional concise Apify query, Actor JSON input schema, or job-filtering instruction learned from this turn or shared Apify screenshot/file; empty string if none"),
            "knowledgeUpdate" to Schema.string(description = "Optional concise career fact, project detail, or dataset note extracted from shared files/images to save to the knowledge base; empty string if none"),
        )
    )

    private val mcpPlanSchema = Schema.obj(
        properties = mapOf(
            "toolName" to Schema.string(description = "Exact name of one of the available MCP tools to invoke"),
            "argumentsJson" to Schema.string(description = "Valid JSON object string matching that tool's inputSchema"),
            "rationale" to Schema.string(description = "Brief 1-sentence explanation of why this MCP tool and arguments were chosen"),
        )
    )

    private fun structuredConfig(schema: Schema, level: ThinkingLevel, maxTokens: Int = 4096) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = maxTokens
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
    private val primaryApifyPlanModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, structuredConfig(apifyPlanSchema, ThinkingLevel.LOW))
    }
    private val fallbackApifyPlanModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, structuredConfig(apifyPlanSchema, ThinkingLevel.MINIMAL))
    }
    private val primaryLeadFilterModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, structuredConfig(leadFilterSchema, ThinkingLevel.LOW, maxTokens = 8192))
    }
    private val fallbackLeadFilterModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, structuredConfig(leadFilterSchema, ThinkingLevel.MINIMAL, maxTokens = 8192))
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
    private val primaryCoverLetterStudioModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, structuredConfig(coverLetterStudioSchema, ThinkingLevel.LOW))
    }
    private val fallbackCoverLetterStudioModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, structuredConfig(coverLetterStudioSchema, ThinkingLevel.MINIMAL))
    }
    private val primaryTrainingChatModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, structuredConfig(trainingChatSchema, ThinkingLevel.LOW))
    }
    private val fallbackTrainingChatModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, structuredConfig(trainingChatSchema, ThinkingLevel.MINIMAL))
    }
    private val primaryMcpPlanModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, structuredConfig(mcpPlanSchema, ThinkingLevel.LOW))
    }
    private val fallbackMcpPlanModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, structuredConfig(mcpPlanSchema, ThinkingLevel.MINIMAL))
    }
    private val primaryFreeformModel by lazy {
        Firebase.ai.generativeModel(PRIMARY_MODEL, freeformConfig(ThinkingLevel.LOW))
    }
    private val fallbackFreeformModel by lazy {
        Firebase.ai.generativeModel(FALLBACK_MODEL, freeformConfig(ThinkingLevel.MINIMAL))
    }

    suspend fun testExternalProvider(profile: AiProviderProfile): Result<Pair<String, Long>> =
        multiAiClient.testProvider(profile)

    suspend fun fetchAvailableModels(
        type: AiProviderType,
        rawApiKey: String,
        rawBaseUrl: String = "",
    ): Result<List<AiModelInfo>> = multiAiClient.fetchAvailableModels(type, rawApiKey, rawBaseUrl)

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
                {"jobTitles": "...", "location": "...", "experienceLevel": "...", "scrapeLimit": 20, "source": "LINKEDIN_POSTS|LINKEDIN_JOBS|NAUKRI_JOBS|INDEED_JOBS"}
                If location is omitted, default to "India". If scrape limit is omitted, default to 20.
                If the user mentions Indeed choose INDEED_JOBS; if they mention Naukri choose NAUKRI_JOBS; if they mention LinkedIn jobs choose LINKEDIN_JOBS; otherwise default to LINKEDIN_POSTS.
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

    /**
     * Uses the user's trained AI Brain (master instructions, Apify/jobFilterPrompt, learned rules,
     * knowledge base, and resume skills) to rewrite the Apify search query and optionally adapt
     * custom Actor JSON input fields before starting an Apify run.
     */
    suspend fun buildAiApifyRunPlan(
        actorId: String,
        form: CampaignFormState,
        training: AiTrainingProfile?,
        resume: ResumeRecord?,
        selectedProvider: AiProviderProfile? = null,
    ): Result<AiApifyRunPlan> {
        return try {
            val trainingBlock = buildTrainingContextBlock(training, training?.jobFilterPrompt.orEmpty())
            val prompt = """
                You are RelayDesk's live Apify Campaign Planner. Adapt the upcoming Apify Actor run using the user's trained AI Brain and candidate profile.
                Return STRICT JSON:
                {
                  "rewrittenQuery": "Refined job search query or keywords optimized for this source and Actor (never leave blank; stay clean and relevant)",
                  "customPayloadJson": "Valid JSON object string of additional or overridden Apify Actor input keys ONLY if the user's training specifies custom Actor fields/filters (otherwise return \"{}\")",
                  "rationale": "1 short sentence explaining how trained rules adapted the query or payload"
                }

                TARGET APIFY RUN:
                - Actor ID: $actorId
                - Source Platform: ${form.source.name} (${form.source.label})
                - Job Profile / Titles: ${form.jobTitles}
                - Location: ${form.location}
                - Experience: ${form.experienceLevel}
                - Sort Preference: ${form.sortBy.label} (do not override sort_type unless trained rules require a fixed sort)
                - Time Window: ${form.postDateFilter.label}
                - Scrape Limit: ${form.scrapeLimit}

                CANDIDATE RESUME SKILLS:
                ${resume?.extractedSkills?.take(15)?.joinToString(", ").orEmpty().ifBlank { "(none)" }}

                $trainingBlock
            """.trimIndent()

            val (jsonStr, _) = executeStructuredWithRouter(
                selectedProvider = selectedProvider,
                systemPrompt = "Return valid raw JSON matching {rewrittenQuery, customPayloadJson, rationale}.",
                prompt = prompt,
                primary = primaryApifyPlanModel,
                fallback = fallbackApifyPlanModel,
            )
            val obj = JSONObject(jsonStr)
            Result.success(
                AiApifyRunPlan(
                    rewrittenQuery = obj.optString("rewrittenQuery").trim().ifBlank { form.jobTitles.trim() },
                    customPayloadJson = obj.optString("customPayloadJson").trim(),
                    rationale = obj.optString("rationale").trim(),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "buildAiApifyRunPlan failed; falling back to default Apify query", e)
            Result.failure(e)
        }
    }

    /**
     * AI post-scrape lead filtering & 0-100 match scoring using the user's trained AI Brain and resume.
     * Runs right after Apify finishes and BEFORE spending Google lookup credits.
     */
    suspend fun filterAndScoreScrapedLeads(
        leads: List<JobLead>,
        form: CampaignFormState,
        training: AiTrainingProfile?,
        resume: ResumeRecord?,
        selectedProvider: AiProviderProfile? = null,
    ): Result<Map<Int, AiLeadEvaluation>> {
        if (leads.isEmpty()) return Result.success(emptyMap())
        return try {
            val trainingBlock = buildTrainingContextBlock(training, training?.jobFilterPrompt.orEmpty())
            val batch = leads.take(45)
            val compactLeads = batch.mapIndexed { idx, l ->
                buildString {
                    append("[$idx] Title=${l.jobTitle.take(100)}")
                    if (l.companyName.isNotBlank()) append(" | Company=${l.companyName.take(60)}")
                    if (l.location.isNotBlank()) append(" | Loc=${l.location.take(50)}")
                    if (l.experience.isNotBlank()) append(" | Exp=${l.experience.take(35)}")
                    if (l.contactEmail.isNotBlank()) append(" | Email=yes")
                    if (l.contactPhone.isNotBlank()) append(" | Phone=yes")
                    if (l.jobDescription.isNotBlank()) append(" | Desc=${l.jobDescription.replace('\n', ' ').take(220)}")
                }
            }.joinToString("\n")

            val prompt = """
                Evaluate and score each scraped job lead below against the user's target filters, resume, and AI training instructions.
                Return STRICT JSON:
                {"evaluations": [{"index": 0, "keep": true, "score": 88, "reason": "Strong role & experience match"}]}
                Rules:
                - Score every index from 0 to ${batch.lastIndex} on a 0..100 scale.
                - Set keep=false for clear spam, unrelated roles, agencies/courses if user excludes them, or major experience mismatches.
                - Honor all user-trained Apify & job filter rules strictly.

                CAMPAIGN FILTERS:
                - Job Profile: ${form.jobTitles}
                - Location: ${form.location}
                - Experience: ${form.experienceLevel}
                - Sort Mode: ${form.sortBy.label}

                CANDIDATE RESUME:
                - Summary: ${resume?.candidateSummary.orEmpty().take(400)}
                - Skills: ${resume?.extractedSkills?.take(18)?.joinToString(", ").orEmpty()}

                $trainingBlock

                SCRAPED LEADS:
                $compactLeads
            """.trimIndent()

            val (jsonStr, _) = executeStructuredWithRouter(
                selectedProvider = selectedProvider,
                systemPrompt = "Return valid raw JSON with key 'evaluations' containing {index, keep, score, reason} objects.",
                prompt = prompt,
                primary = primaryLeadFilterModel,
                fallback = fallbackLeadFilterModel,
            )
            val obj = JSONObject(jsonStr)
            val arr = obj.optJSONArray("evaluations")
            val resultMap = mutableMapOf<Int, AiLeadEvaluation>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val idx = item.optInt("index", -1)
                    if (idx in batch.indices) {
                        resultMap[idx] = AiLeadEvaluation(
                            index = idx,
                            keep = item.optBoolean("keep", true),
                            score = item.optInt("score", 60).coerceIn(0, 100),
                            reason = item.optString("reason").trim().take(120),
                        )
                    }
                }
            }
            Result.success(resultMap)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "filterAndScoreScrapedLeads failed; keeping leads with heuristic fallback", e)
            Result.failure(e)
        }
    }

    suspend fun extractResumeProfile(
        fileName: String,
        rawText: String,
        selectedProvider: AiProviderProfile? = null,
        rawPdfBytes: ByteArray? = null,
        pdfPageBitmaps: List<Bitmap> = emptyList(),
    ): Result<ExtractedResumeProfile> {
        return try {
            val needsBinaryRead = rawText.trim().length < 120
            val binaryAttachments = buildList {
                if (needsBinaryRead && selectedProvider != null && selectedProvider.enabled && selectedProvider.apiKey.isNotBlank()) {
                    if (selectedProvider.typeEnum in NATIVE_PDF_PROVIDERS &&
                        rawPdfBytes != null &&
                        rawPdfBytes.size <= MAX_INLINE_PDF_BYTES
                    ) {
                        add(
                            AiBinaryAttachment(
                                fileName = fileName,
                                mimeType = "application/pdf",
                                base64Data = Base64.encodeToString(rawPdfBytes, Base64.NO_WRAP),
                            )
                        )
                    } else if (pdfPageBitmaps.isNotEmpty()) {
                        pdfPageBitmaps.take(3).forEachIndexed { idx, bmp ->
                            add(
                                AiBinaryAttachment(
                                    fileName = "${fileName}_page_${idx + 1}.jpg",
                                    mimeType = "image/jpeg",
                                    base64Data = PdfResumeExtractor.bitmapToJpegBase64(bmp, quality = 82),
                                )
                            )
                        }
                    }
                }
            }

            val bodySection = if (rawText.trim().isNotBlank()) {
                "Resume text:\n${rawText.take(12_000)}"
            } else {
                "The resume PDF/pages are attached directly to this request. Read every section directly from the attached document/images and transcribe key details cleanly into fullExtractedText."
            }

            val prompt = """
                Extract the candidate's full name, a concise 2-sentence professional summary, up to 20 concrete skills, and a clean plain-text transcript of the resume (education, experience, projects, contact/links, skills).
                Return strict JSON: {"candidateName": "...", "summary": "...", "skills": ["..."], "fullExtractedText": "..."}
                File name: $fileName
                $bodySection
            """.trimIndent()

            val (jsonStr, _) = executeStructuredWithRouter(
                selectedProvider = selectedProvider,
                systemPrompt = "Extract structured candidate metadata as valid JSON.",
                prompt = prompt,
                primary = primaryResumeModel,
                fallback = fallbackResumeModel,
                attachments = binaryAttachments,
                firebaseBitmaps = if (needsBinaryRead) pdfPageBitmaps.take(3) else emptyList(),
            )
            val obj = JSONObject(jsonStr)
            val skillsArr = obj.optJSONArray("skills")
            val skills = if (skillsArr != null) {
                (0 until skillsArr.length()).mapNotNull {
                    val item = MultiAiClient.sanitizeModelReplyText(skillsArr.optString(it))
                    item.takeIf { s -> s.isNotBlank() }
                }
            } else emptyList()

            Result.success(
                ExtractedResumeProfile(
                    candidateName = obj.optSafeString("candidateName").ifBlank { fileName.substringBeforeLast('.') },
                    summary = obj.optSafeString("summary"),
                    skills = skills.distinct().take(25),
                    fullExtractedText = obj.optSafeString("fullExtractedText").take(18_000),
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

    /**
     * Streams a tailored cover letter & outreach email directly through Firebase AI Logic
     * (`gemini-4-hydrogen` primary -> `gemini-3.5-flash-lite` fallback on transient failures)
     * grounded in the selected scraped job description, user resume, and AI training profile.
     */
    fun streamCoverLetterWithFirebaseAi(
        lead: JobLead,
        tone: CoverLetterTone,
        length: CoverLetterLength,
        customFocusPrompt: String,
        includeResumeContext: Boolean,
        includePortfolioLinks: Boolean,
        resume: ResumeRecord?,
        prefs: WorkspacePreferences,
        training: AiTrainingProfile?,
        isCustomJobDescription: Boolean = false,
        selectedProvider: AiProviderProfile? = null,
    ): Flow<CoverLetterGenerationState> = flow {
        val useExternal = selectedProvider != null && selectedProvider.enabled && selectedProvider.apiKey.isNotBlank()
        val initialEngineLabel = if (useExternal) {
            "${selectedProvider!!.label} · ${selectedProvider.effectiveModel}"
        } else {
            "Firebase AI · $PRIMARY_MODEL"
        }
        emit(CoverLetterGenerationState.Loading(initialEngineLabel))

        val trainingBlock = buildTrainingContextBlock(training, training?.outreachPrompt.orEmpty())
        val prompt = CoverLetterPromptBuilder.buildPrompt(
            lead = lead,
            tone = tone,
            length = length,
            customFocusPrompt = customFocusPrompt,
            includeResumeContext = includeResumeContext,
            includePortfolioLinks = includePortfolioLinks,
            resume = resume,
            prefs = prefs,
            trainingBlock = trainingBlock,
            trainingProfile = training,
            isCustomJobDescription = isCustomJobDescription,
        )

        if (useExternal) {
            val provider = selectedProvider!!
            try {
                val res = multiAiClient.generateText(
                    profile = provider,
                    systemPrompt = "You are an executive career writer inside RelayDesk. Return strict JSON with keys: subject, body, matchedHighlights (array of strings), openingHook.",
                    userPrompt = prompt,
                    expectJson = true,
                    maxTokens = 2000,
                )
                val rawOutput = res.getOrElse { err ->
                    emit(
                        CoverLetterGenerationState.Error(
                            message = "${provider.label} (${provider.effectiveModel}): ${err.localizedMessage ?: "Request failed."}",
                            requiresFirebaseSetup = false,
                        )
                    )
                    return@flow
                }
                val draft = if (runCatching { JSONObject(rawOutput) }.isSuccess) {
                    CoverLetterPromptBuilder.parseCoverLetterStudioJson(
                        jsonStr = rawOutput,
                        lead = lead,
                        prefs = prefs,
                        modelUsed = initialEngineLabel,
                    )
                } else {
                    val senderName = prefs.senderFullName.ifBlank { resume?.candidateName ?: "Applicant" }
                    TailoredCoverLetterDraft(
                        subject = "Application for ${lead.jobTitle.ifBlank { "Role" }} — $senderName",
                        body = rawOutput.trim(),
                        matchedHighlights = emptyList(),
                        openingHook = "",
                        modelUsed = initialEngineLabel,
                    )
                }
                emit(CoverLetterGenerationState.Success(draft))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "External cover letter generation failed on ${provider.label}", e)
                emit(
                    CoverLetterGenerationState.Error(
                        message = "${provider.label}: ${e.localizedMessage ?: "Could not draft cover letter."}",
                        requiresFirebaseSetup = false,
                    )
                )
            }
            return@flow
        }

        suspend fun streamFromModel(
            model: GenerativeModel,
            modelName: String,
            timeoutMs: Long,
            emitPreview: suspend (String) -> Unit,
        ): Pair<String, String> = withTimeout(timeoutMs) {
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val preview = CoverLetterPromptBuilder.extractLiveStreamingPreview(buffer.toString())
                    if (preview.isNotBlank()) {
                        emitPreview(preview)
                    }
                }
            }
            val full = buffer.toString()
            if (full.isBlank()) throw IllegalStateException("Firebase AI returned an empty response.")
            full to modelName
        }

        try {
            val (rawJson, usedModel) = try {
                streamFromModel(
                    model = primaryCoverLetterStudioModel,
                    modelName = "Firebase AI · $PRIMARY_MODEL",
                    timeoutMs = PRIMARY_TIMEOUT_MS,
                ) { preview ->
                    emit(CoverLetterGenerationState.Streaming("Firebase AI · $PRIMARY_MODEL", preview))
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary cover letter model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
                emit(CoverLetterGenerationState.Loading("Firebase AI · $FALLBACK_MODEL (failover)"))
                streamFromModel(
                    model = fallbackCoverLetterStudioModel,
                    modelName = "Firebase AI · $FALLBACK_MODEL",
                    timeoutMs = FALLBACK_TIMEOUT_MS,
                ) { preview ->
                    emit(CoverLetterGenerationState.Streaming("Firebase AI · $FALLBACK_MODEL", preview))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) throw e
                Log.w(TAG, "Primary cover letter model hit transient failure; falling back", e)
                emit(CoverLetterGenerationState.Loading("Firebase AI · $FALLBACK_MODEL (failover)"))
                streamFromModel(
                    model = fallbackCoverLetterStudioModel,
                    modelName = "Firebase AI · $FALLBACK_MODEL",
                    timeoutMs = FALLBACK_TIMEOUT_MS,
                ) { preview ->
                    emit(CoverLetterGenerationState.Streaming("Firebase AI · $FALLBACK_MODEL", preview))
                }
            }

            val draft = CoverLetterPromptBuilder.parseCoverLetterStudioJson(
                jsonStr = rawJson,
                lead = lead,
                prefs = prefs,
                modelUsed = usedModel,
            )
            emit(CoverLetterGenerationState.Success(draft))
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.e(TAG, "streamCoverLetterWithFirebaseAi timed out", e)
            emit(
                CoverLetterGenerationState.Error(
                    message = "Firebase AI cover letter generation timed out. Check your connection and try again.",
                    requiresFirebaseSetup = false,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "streamCoverLetterWithFirebaseAi failed", e)
            val needsSetup = CoverLetterPromptBuilder.isFirebaseSetupOrAppCheckError(e)
            val friendly = if (needsSetup) {
                "Firebase AI Logic / App Check could not authorize this request. Enable Firebase AI Logic in Firebase setup for this project and retry."
            } else {
                e.localizedMessage ?: "Firebase AI could not draft the cover letter."
            }
            emit(
                CoverLetterGenerationState.Error(
                    message = friendly,
                    requiresFirebaseSetup = needsSetup,
                )
            )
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
     * instructions, sharing Apify screenshots/images, or uploading JSON/CSV/PDF/TXT files.
     * Automatically extracts permanent rules, Apify instructions, and knowledge updates.
     */
    suspend fun sendTrainingChatMessage(
        userMessage: String,
        history: List<AiTrainerMessage>,
        training: AiTrainingProfile,
        resume: ResumeRecord?,
        prefs: WorkspacePreferences,
        selectedProvider: AiProviderProfile? = null,
        attachments: List<TrainerAttachment> = emptyList(),
        activeResumePdfBytes: ByteArray? = null,
    ): Result<TrainingChatResult> {
        if (userMessage.isBlank() && attachments.isEmpty()) {
            return Result.failure(IllegalArgumentException("Type an instruction or attach an image/file to train your AI."))
        }
        return try {
            val useExternalProvider = selectedProvider != null &&
                selectedProvider.enabled &&
                selectedProvider.apiKey.isNotBlank()
            val providerSupportsNativePdf = useExternalProvider &&
                selectedProvider!!.typeEnum in NATIVE_PDF_PROVIDERS

            // Build native binary attachments (PDFs + images + rendered PDF pages) for the selected provider.
            val binaryAttachments = mutableListOf<AiBinaryAttachment>()
            val firebaseVisionBitmaps = mutableListOf<Bitmap>()
            val nativeAttachedFileNames = mutableListOf<String>()
            val renderedPdfPageNames = mutableListOf<String>()

            attachments.forEach { att ->
                when {
                    att.isImage && att.bitmap != null -> {
                        firebaseVisionBitmaps += att.bitmap
                        if (useExternalProvider) {
                            binaryAttachments += AiBinaryAttachment(
                                fileName = att.displayName,
                                mimeType = "image/jpeg",
                                base64Data = PdfResumeExtractor.bitmapToJpegBase64(att.bitmap, quality = 82),
                            )
                        }
                    }
                    !att.isImage && att.rawBytes != null -> {
                        val isPdfFile = att.mimeType.contains("pdf", ignoreCase = true) ||
                            att.displayName.endsWith(".pdf", ignoreCase = true)
                        if (isPdfFile) {
                            if (providerSupportsNativePdf && att.rawBytes.size <= MAX_INLINE_PDF_BYTES) {
                                binaryAttachments += AiBinaryAttachment(
                                    fileName = att.displayName,
                                    mimeType = "application/pdf",
                                    base64Data = Base64.encodeToString(att.rawBytes, Base64.NO_WRAP),
                                )
                                nativeAttachedFileNames += att.displayName
                            } else if (att.pdfPreviewBitmaps.isNotEmpty()) {
                                att.pdfPreviewBitmaps.take(3).forEachIndexed { idx, bmp ->
                                    firebaseVisionBitmaps += bmp
                                    if (useExternalProvider) {
                                        binaryAttachments += AiBinaryAttachment(
                                            fileName = "${att.displayName}_page_${idx + 1}.jpg",
                                            mimeType = "image/jpeg",
                                            base64Data = PdfResumeExtractor.bitmapToJpegBase64(bmp, quality = 82),
                                        )
                                    }
                                }
                                renderedPdfPageNames += att.displayName
                            }
                        }
                    }
                }
            }

            // If user already uploaded a resume PDF whose local text wasn't extractable (custom fonts/scanned),
            // automatically attach the vault PDF natively when using Gemini/Anthropic so the AI can read it!
            val attachedVaultPdfDirectly = if (
                providerSupportsNativePdf &&
                resume != null &&
                resume.extractedText.trim().length < 120 &&
                activeResumePdfBytes != null &&
                activeResumePdfBytes.size <= MAX_INLINE_PDF_BYTES &&
                nativeAttachedFileNames.none { it.equals(resume.fileName, ignoreCase = true) }
            ) {
                binaryAttachments += AiBinaryAttachment(
                    fileName = resume.fileName,
                    mimeType = "application/pdf",
                    base64Data = Base64.encodeToString(activeResumePdfBytes, Base64.NO_WRAP),
                )
                true
            } else {
                false
            }

            val trainingBlock = buildTrainingContextBlock(training, "")
            val historySnippet = history.takeLast(8).joinToString("\n") { m ->
                val who = if (m.fromUser) "USER" else "AI"
                "$who: ${m.text.take(600)}"
            }
            val fileContextBlock = buildString {
                val textAttachments = attachments.filter { !it.isImage && it.extractedText.isNotBlank() }
                if (textAttachments.isNotEmpty()) {
                    appendLine("SHARED FILES / DOCUMENTS ATTACHED BY USER:")
                    textAttachments.forEach { file ->
                        appendLine("--- File: ${file.displayName} (${file.mimeType}) ---")
                        appendLine(file.extractedText.take(14_000))
                        appendLine("--- End File ---")
                    }
                }
                if (nativeAttachedFileNames.isNotEmpty()) {
                    appendLine("NATIVE PDF DOCUMENTS ATTACHED DIRECTLY TO THIS REQUEST (${nativeAttachedFileNames.joinToString(", ")}):")
                    appendLine("Read the full attached PDF document(s) natively with all sections, experience, skills, and formatting.")
                }
                if (renderedPdfPageNames.isNotEmpty()) {
                    appendLine("PDF PAGES RENDERED AS HIGH-RES IMAGES FOR VISUAL READING (${renderedPdfPageNames.joinToString(", ")}):")
                    appendLine("Read every visible line, heading, skill, and detail directly from the attached PDF page image(s).")
                }
                val imageAttachments = attachments.filter { it.isImage && it.bitmap != null }
                if (imageAttachments.isNotEmpty()) {
                    appendLine("SHARED IMAGES ATTACHED (${imageAttachments.size}): ${imageAttachments.joinToString(", ") { it.displayName }}")
                    appendLine("Inspect the attached image(s) carefully—if they show Apify Actor input schemas, JSON configs, scraped job results, Naukri/Indeed filters, or resume screenshots, extract actionable rules and Apify instructions.")
                }
                if (attachedVaultPdfDirectly && resume != null) {
                    appendLine("ACTIVE VAULT RESUME PDF ATTACHED NATIVELY: ${resume.fileName}")
                }
            }.trim()

            val effectiveUserMessage = userMessage.trim().ifBlank {
                "Analyze the attached image(s)/file(s) and extract any Apify Actor input schema rules, lead filtering rules, or career/resume facts to train my RelayDesk AI."
            }

            val prompt = """
                You are RelayDesk's personal AI Coach, Apify Trainer & Career Brain. The user trains you here by writing naturally or sharing images/screenshots and files (Apify Actor JSON schemas, scraped datasets, CSVs, PDFs, TXT, DOCX, job specs, resumes).

                Return STRICT JSON:
                {
                  "reply": "Your clear, helpful, conversational reply. Confirm what you read from their text, images, or PDF/document files and how you'll apply it to Apify scraping, lead scoring, and outreach.",
                  "learnedRules": ["0 to 4 concise permanent training rules (max 180 chars each). Return [] if none."],
                  "apifyInstructionsUpdate": "Concise Apify query rewriting, custom Actor JSON keys, or job-filtering instruction learned from this turn/image/file (or empty string \"\" if none).",
                  "knowledgeUpdate": "Concise career fact, resume summary/skills, project detail, or structured note extracted from attached files/images to store in knowledge base (or empty string \"\" if none)."
                }

                CURRENT AI BRAIN & TRAINED MEMORY:
                $trainingBlock

                CURRENT APIFY / JOB FILTER PROMPT:
                ${training.jobFilterPrompt.ifBlank { "(none yet)" }}

                ACTIVE RESUME & PROFILE:
                - Candidate: ${prefs.senderFullName.ifBlank { resume?.candidateName ?: "Not set yet" }}
                - Email / Phone: ${prefs.senderEmail} / ${prefs.senderPhone}
                - Links: Portfolio=${prefs.senderPortfolioUrl}, LinkedIn=${prefs.senderLinkedinUrl}, GitHub=${prefs.senderGithubUrl}
                - Active PDF Resume: ${resume?.fileName ?: "None uploaded yet"}
                - Resume Summary: ${resume?.candidateSummary.orEmpty()}
                - Resume Skills: ${resume?.extractedSkills?.joinToString(", ").orEmpty()}
                - Resume Excerpt: ${resume?.extractedText?.take(2500).orEmpty()}

                $fileContextBlock

                RECENT TRAINING CHAT:
                ${historySnippet.ifBlank { "(Start of training session)" }}

                LATEST USER MESSAGE:
                $effectiveUserMessage
            """.trimIndent()

            val (jsonStr, engineLabel) = executeStructuredWithRouter(
                selectedProvider = selectedProvider,
                systemPrompt = "You are a personal AI & Apify trainer inside RelayDesk. Return strict JSON with 'reply', 'learnedRules', 'apifyInstructionsUpdate', and 'knowledgeUpdate'.",
                prompt = prompt,
                primary = primaryTrainingChatModel,
                fallback = fallbackTrainingChatModel,
                allowPlainTextFallback = true,
                attachments = binaryAttachments,
                firebaseBitmaps = if (!useExternalProvider) firebaseVisionBitmaps.take(4) else emptyList(),
            )

            val obj = JSONObject(jsonStr)
            val replyText = obj.optSafeString("reply").ifBlank { "Got it — I've noted your guidance." }
            val arr = obj.optJSONArray("learnedRules")
            val rules = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val rule = MultiAiClient.sanitizeModelReplyText(arr.optString(i))
                        if (rule.length >= 4) add(rule.take(260))
                    }
                }
            }.distinct().take(4)

            Result.success(
                TrainingChatResult(
                    reply = replyText,
                    learnedRules = rules,
                    engineLabel = engineLabel,
                    apifyInstructionsUpdate = obj.optSafeString("apifyInstructionsUpdate").take(1200),
                    knowledgeUpdate = obj.optSafeString("knowledgeUpdate").take(1500),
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
     * Picks the best Apify MCP tool and constructs a valid JSON arguments payload from plain English.
     */
    suspend fun planMcpToolCall(
        goal: String,
        tools: List<McpToolInfo>,
        form: CampaignFormState,
        training: AiTrainingProfile?,
        resume: ResumeRecord?,
        selectedProvider: AiProviderProfile? = null,
    ): Result<AiMcpToolPlan> {
        if (goal.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter what you want the Apify MCP agent to do."))
        }
        if (tools.isEmpty()) {
            return Result.failure(IllegalStateException("Connect to Apify MCP first so tools are loaded."))
        }
        return try {
            val trainingBlock = buildTrainingContextBlock(training, training?.jobFilterPrompt.orEmpty())
            val toolsCatalog = tools.take(25).joinToString("\n\n") { t ->
                "TOOL: ${t.name}\nDESC: ${t.description.take(240)}\nSCHEMA: ${t.inputSchemaJson.take(900)}"
            }
            val prompt = """
                You are RelayDesk's Apify MCP Tool Agent. Choose the SINGLE best MCP tool from the catalog below and build valid JSON arguments matching its inputSchema to fulfill the user's goal.
                Return STRICT JSON:
                {
                  "toolName": "exact tool name from catalog",
                  "argumentsJson": "{\"key\": \"value\"}",
                  "rationale": "1 short sentence explaining your choice"
                }

                USER GOAL:
                ${goal.trim()}

                ACTIVE CAMPAIGN DEFAULTS:
                - Titles: ${form.jobTitles}
                - Location: ${form.location}
                - Experience: ${form.experienceLevel}
                - Scrape Limit: ${form.scrapeLimit}

                CANDIDATE SKILLS:
                ${resume?.extractedSkills?.take(12)?.joinToString(", ").orEmpty().ifBlank { "(none)" }}

                $trainingBlock

                AVAILABLE APIFY MCP TOOLS:
                $toolsCatalog
            """.trimIndent()

            val (jsonStr, _) = executeStructuredWithRouter(
                selectedProvider = selectedProvider,
                systemPrompt = "Return valid raw JSON matching {toolName, argumentsJson, rationale}.",
                prompt = prompt,
                primary = primaryMcpPlanModel,
                fallback = fallbackMcpPlanModel,
            )
            val obj = JSONObject(jsonStr)
            val chosenTool = obj.optString("toolName").trim()
                .takeIf { candidate -> tools.any { it.name == candidate } }
                ?: tools.first().name
            val rawArgs = obj.optString("argumentsJson").trim().ifBlank { "{}" }
            val normalizedArgs = runCatching { JSONObject(rawArgs).toString(2) }.getOrDefault("{}")

            Result.success(
                AiMcpToolPlan(
                    toolName = chosenTool,
                    argumentsJson = normalizedArgs,
                    rationale = obj.optString("rationale").trim(),
                )
            )
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("AI MCP planner timed out. Try picking a tool manually or retrying."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "planMcpToolCall failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Could not plan Apify MCP tool call."))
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
                return extRes.map { text ->
                    text to "${selectedProvider.label} (${selectedProvider.effectiveModel})"
                }.recoverCatching { err ->
                    throw Exception("${selectedProvider.label} (${selectedProvider.effectiveModel}): ${err.localizedMessage ?: "AI request failed."}")
                }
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
            if (training != null) {
                if (training.writingTone.isNotBlank()) {
                    appendLine("Preferred Tone: ${training.writingTone}")
                }
                if (training.masterInstructions.isNotBlank()) {
                    appendLine("Master Instructions:\n${training.masterInstructions.take(3500)}")
                }
            }
            if (taskOverride.isNotBlank()) {
                appendLine("Task-Specific Custom Prompt:\n${taskOverride.take(1500)}")
            }
            if (training != null) {
                if (training.avoidPhrases.isNotBlank()) {
                    appendLine("Strictly Avoid / Never Say:\n${training.avoidPhrases.take(800)}")
                }
                if (training.trainedRules.isNotEmpty()) {
                    appendLine("Learned Training Rules:")
                    training.trainedRules.take(30).forEach { r -> appendLine("- $r") }
                }
                if (training.knowledgeBaseText.isNotBlank()) {
                    appendLine("Extra Career Knowledge, Projects & Portfolio Context:\n${training.knowledgeBaseText.take(4500)}")
                }
            }
            appendLine("=== END AI TRAINING BRAIN ===")
        }.trim()
    }

    private fun JSONObject.optSafeString(key: String): String {
        if (isNull(key)) return ""
        return MultiAiClient.sanitizeModelReplyText(optString(key, ""))
    }

    private suspend fun executeStructuredWithRouter(
        selectedProvider: AiProviderProfile?,
        systemPrompt: String,
        prompt: String,
        primary: GenerativeModel,
        fallback: GenerativeModel,
        allowPlainTextFallback: Boolean = false,
        attachments: List<AiBinaryAttachment> = emptyList(),
        firebaseBitmaps: List<Bitmap> = emptyList(),
    ): Pair<String, String> {
        if (selectedProvider != null && selectedProvider.enabled && selectedProvider.apiKey.isNotBlank()) {
            val engineTag = "${selectedProvider.label} (${selectedProvider.effectiveModel})"
            val ext = multiAiClient.generateText(
                profile = selectedProvider,
                systemPrompt = systemPrompt,
                userPrompt = prompt,
                expectJson = true,
                maxTokens = 2048,
                attachments = attachments,
            )
            val candidate = ext.getOrElse { err ->
                throw Exception("$engineTag: ${err.localizedMessage ?: "Request failed."}")
            }
            if (runCatching { JSONObject(candidate) }.isSuccess) {
                return candidate to engineTag
            }
            if (allowPlainTextFallback && candidate.isNotBlank()) {
                val wrapped = JSONObject()
                    .put("reply", candidate.trim())
                    .put("learnedRules", org.json.JSONArray())
                    .put("apifyInstructionsUpdate", "")
                    .put("knowledgeUpdate", "")
                    .toString()
                return wrapped to engineTag
            }
            throw IllegalStateException("$engineTag returned a non-JSON reply. Switch to another live model in Settings → AI Studio.")
        }
        if (firebaseBitmaps.isNotEmpty()) {
            val multimodalContent = content {
                text(prompt)
                firebaseBitmaps.forEach { bmp -> image(bmp) }
            }
            val raw = streamMultimodalStructuredJson(primary, fallback, multimodalContent)
            return raw to "Firebase AI Vision ($PRIMARY_MODEL)"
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

    private suspend fun streamMultimodalStructuredJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        input: Content,
    ): String {
        val raw = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }
        if (raw.isBlank()) throw IllegalStateException("AI vision model returned an empty response.")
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
        const val MAX_INLINE_PDF_BYTES = 6 * 1024 * 1024
        val NATIVE_PDF_PROVIDERS = setOf(AiProviderType.GEMINI_API, AiProviderType.ANTHROPIC)
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
