package com.example.data

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class JobSourcePlatform(val label: String, val badgeLabel: String) {
    LINKEDIN_POSTS("LinkedIn Posts", "LI Posts"),
    LINKEDIN_JOBS("LinkedIn Jobs", "LI Jobs"),
    NAUKRI_JOBS("Naukri Jobs", "Naukri"),
    INDEED_JOBS("Indeed Jobs", "Indeed"),
    DIRECT_LOOKUP("Direct Lookup", "Direct");

    companion object {
        fun fromRaw(raw: String?): JobSourcePlatform =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LINKEDIN_POSTS
    }
}

enum class EmailDiscoverySource(val label: String) {
    TEXT("via Job Post"),
    EXTERNAL_JOB_PAGE("via Job Page"),
    CAREERS_PAGE("via Careers Page"),
    WEBSITE("via Website"),
    CACHE("via Cache"),
    GOOGLE("via Search"),
    HUNTER("via Hunter.io"),
    MANUAL("Manual"),
    NONE("No Email");

    companion object {
        fun fromRaw(raw: String?): EmailDiscoverySource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class LeadStatus(val label: String) {
    READY("Ready"),
    CAREER_PAGE("Career Page"),
    FILTERED("Filtered"),
    NO_EMAIL("No Email"),
    DUPLICATE("Duplicate"),
    SENT("Sent"),
    SKIPPED("Skipped"),
    REPLIED("Replied"),
    BOUNCED("Bounced"),
    APPLIED_MANUAL("Applied"),
    INTERVIEWING("Interviewing"),
    OFFER("Offer"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): LeadStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NO_EMAIL
    }
}

enum class KanbanStage(
    val title: String,
    val subtitle: String,
    val defaultStatus: LeadStatus,
) {
    PROSPECTS("Prospects", "Ready & Saved", LeadStatus.READY),
    APPLIED("Applied", "Sent & Manual", LeadStatus.APPLIED_MANUAL),
    INTERVIEWING("Interviewing", "Replies & Rounds", LeadStatus.INTERVIEWING),
    OFFER("Offer", "Offers Received", LeadStatus.OFFER),
    CLOSED("Closed", "Rejected & Skipped", LeadStatus.REJECTED);

    companion object {
        fun fromLeadStatus(status: LeadStatus): KanbanStage = when (status) {
            LeadStatus.READY,
            LeadStatus.CAREER_PAGE,
            LeadStatus.NO_EMAIL -> PROSPECTS
            LeadStatus.SENT,
            LeadStatus.APPLIED_MANUAL -> APPLIED
            LeadStatus.REPLIED,
            LeadStatus.INTERVIEWING -> INTERVIEWING
            LeadStatus.OFFER -> OFFER
            LeadStatus.REJECTED,
            LeadStatus.SKIPPED,
            LeadStatus.BOUNCED,
            LeadStatus.FILTERED,
            LeadStatus.DUPLICATE -> CLOSED
        }
    }
}

enum class SortOption(val label: String) {
    TOP_MATCH("Top Matched"),
    DATE("Latest"),
    BOTH("Latest + Top Matched");

    companion object {
        fun fromRaw(raw: String?): SortOption =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TOP_MATCH
    }
}

enum class LinkedInPostDateFilter(val label: String, val apifyValue: String?) {
    PAST_24H("Past 24h", "past-24h"),
    PAST_WEEK("Past Week", "past-week"),
    PAST_MONTH("Past Month", "past-month"),
    ANY("Any Time", null);
}

enum class ZohoRegion(val code: String, val label: String) {
    IN("in", ".in (India)"),
    COM("com", ".com (US/Global)"),
    EU("eu", ".eu (Europe)"),
    COM_AU("com.au", ".com.au (Australia)"),
    JP("jp", ".jp (Japan)"),
    CA("ca", ".ca (Canada)"),
    SA("sa", ".sa (Saudi Arabia)");

    val accountsBaseUrl: String get() = "https://accounts.zoho.$code"
    val mailApiBaseUrl: String get() = "https://mail.zoho.$code/api"
    val defaultSmtpHost: String get() = "smtp.zoho.$code"
    val defaultImapHost: String get() = "imap.zoho.$code"

    companion object {
        fun fromCode(code: String?): ZohoRegion =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: IN
    }
}

enum class ZohoAuthMode(val label: String) {
    OAUTH("Server OAuth2"),
    SMTP_IMAP("SMTP / IMAP");

    companion object {
        fun fromRaw(raw: String?): ZohoAuthMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OAUTH
    }
}

// --- FIRESTORE MODELS (Strictly @Keep, @IgnoreExtraProperties, @DocumentId, all defaults, no `is` Booleans) ---

@Keep
@IgnoreExtraProperties
data class WorkspacePreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ownerEmail: String = "amanmittal2134@gmail.com",
    val darkTheme: Boolean = false,
    val themeMode: String = "",
    val accentColor: String = "INDIGO",
    val uiStyle: String = "MATERIAL_EXPRESSIVE",
    val dynamicColor: Boolean = false,
    val surfaceStyle: String = "DEFAULT",
    val fontStyle: String = "PLUS_JAKARTA_SANS",
    val fontScale: Double = 1.0,
    val compactDensity: Boolean = false,
    val gradientMode: String = "NONE",
    val gradientPresetKey: String = "OCEAN_INDIGO",
    val gradientDirection: String = "DIAGONAL",
    val gradientApplyBackdrop: Boolean = true,
    val gradientApplyButtons: Boolean = true,
    val customGradientStop1Hex: String = "#4F46E5",
    val customGradientStop2Hex: String = "#06B6D4",
    val customGradientStop3Hex: String = "#EC4899",
    val customGradientUseTriple: Boolean = true,
    val frostedGlassWidgets: Boolean = true,
    val glassBlurIntensity: Double = 1.0,
    val dailyGoal: Int = 20,
    val cooldownMinutes: Int = 5,
    val defaultSortOrder: String = "TOP_MATCH",
    val defaultScrapeLimit: Int = 20,
    val defaultGoogleCap: Int = 10,
    val defaultEmailsCap: Int = 15,
    val autoDraftAi: Boolean = true,
    val strictDuplicateGuard: Boolean = true,
    val confirmBeforeSend: Boolean = true,
    val includeSocialLinks: Boolean = true,
    val strictRelevanceFilter: Boolean = true,
    val defaultDiscoveryMode: String = "BALANCED",
    val linkedinPostsActorId: String = "apimaestro~linkedin-posts-search-scraper-no-cookies",
    val linkedinJobsActorId: String = "curious_coder~linkedin-jobs-scraper",
    val naukriJobsActorId: String = "easyapi~naukri-jobs-scraper",
    val indeedJobsActorId: String = "misceres~indeed-scraper",
    val googleSearchActorId: String = "apify~google-search-scraper",
    val zohoRegion: String = "in",
    val zohoClientId: String = "",
    val zohoAccountEmail: String = "",
    val zohoAuthMode: String = "OAUTH",
    val senderFullName: String = "",
    val senderEmail: String = "",
    val senderPhone: String = "",
    val senderPortfolioUrl: String = "",
    val senderLinkedinUrl: String = "",
    val senderGithubUrl: String = "",
    val senderSignature: String = "",
    val defaultResumeId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class EncryptedVault(
    @DocumentId val id: String = "",
    val userId: String = "",
    val version: Int = 1,
    val iterations: Int = 210_000,
    val saltB64: String = "",
    val ivB64: String = "",
    val ciphertextB64: String = "",
    val keyCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class JobLead(
    @DocumentId val id: String = "",
    val userId: String = "",
    val jobTitle: String = "",
    val companyName: String = "",
    val normalizedCompany: String = "",
    val location: String = "",
    val experience: String = "",
    val salaryText: String = "",
    val jobUrl: String = "",
    val contactName: String = "",
    val contactEmail: String = "",
    val contactPhone: String = "",
    val careerUrl: String = "",
    val applicationLink: String = "",
    val aiMatchScore: Int = 0,
    val detectedSkills: List<String> = emptyList(),
    val jobDescription: String = "",
    val sourcePlatform: String = JobSourcePlatform.LINKEDIN_POSTS.name,
    val emailSource: String = EmailDiscoverySource.NONE.name,
    val status: String = LeadStatus.NO_EMAIL.name,
    val draftSubject: String = "",
    val draftBody: String = "",
    val sentMessageId: String = "",
    val apifyRunId: String = "",
    val stageNotes: String = "",
    val stageHistory: List<String> = emptyList(),
    // Phase 5–9 email discovery metadata (backward-compatible defaults for existing Firestore docs)
    val companyWebsite: String = "",
    val emailValidationStatus: String = "",
    val emailConfidenceScore: Int = 0,
    val emailSourceUrl: String = "",
    val lastEmailCheckedAtMs: Long = 0L,
    val discoveryFailed: Boolean = false,
    val discoveryFailureReason: String = "",
    val manualContactEdited: Boolean = false,
    // Stage 1 critical safety & approval metadata (backward-compatible defaults)
    val contactApprovalStatus: String = "PENDING",
    val applicationApprovalStatus: String = "PENDING",
    val contactNeedsReview: Boolean = false,
    val contactReviewReason: String = "",
    val previousContactEmail: String = "",
    val lastValidationCheckedAtMs: Long = 0L,
    val emailSourceField: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val platformEnum: JobSourcePlatform get() = JobSourcePlatform.fromRaw(sourcePlatform)
    val emailSourceEnum: EmailDiscoverySource get() = EmailDiscoverySource.fromRaw(emailSource)
    val statusEnum: LeadStatus get() = LeadStatus.fromRaw(status)
    val kanbanStage: KanbanStage get() = KanbanStage.fromLeadStatus(statusEnum)
    val contactApprovalEnum: com.example.engine.ApprovalStatus
        get() = com.example.engine.ApprovalStatus.fromRaw(contactApprovalStatus)
    val applicationApprovalEnum: com.example.engine.ApprovalStatus
        get() = com.example.engine.ApprovalStatus.fromRaw(applicationApprovalStatus)
    val validationStatusEnum: com.example.engine.EmailValidationStatus
        get() = when {
            emailValidationStatus.isNotBlank() -> com.example.engine.EmailValidationStatus.fromRaw(emailValidationStatus)
            contactEmail.isNotBlank() -> com.example.engine.EmailValidationStatus.PUBLICLY_LISTED
            else -> com.example.engine.EmailValidationStatus.NO_EMAIL_FOUND
        }
    val bestExternalLink: String
        get() = applicationLink.ifBlank { careerUrl.ifBlank { jobUrl.ifBlank { companyWebsite } } }
}

@Keep
@IgnoreExtraProperties
data class CompanyContactCache(
    @DocumentId val id: String = "",
    val userId: String = "",
    val companyName: String = "",
    val normalizedCompany: String = "",
    val contactEmail: String = "",
    val careerUrl: String = "",
    val emailSource: String = EmailDiscoverySource.NONE.name,
    val emailedCount: Long = 0L,
    // Phase 7 cache TTL, negative caching & validation fields
    val companyDomain: String = "",
    val emailSourceUrl: String = "",
    val confidenceScore: Int = 0,
    val validationStatus: String = "",
    val searchFailed: Boolean = false,
    val failureReason: String = "",
    val lastCheckedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val failedAttempts: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ResumeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fileName: String = "",
    val sizeBytes: Long = 0L,
    val candidateName: String = "",
    val candidateSummary: String = "",
    val extractedSkills: List<String> = emptyList(),
    val extractedText: String = "",
    val primaryResume: Boolean = false,
    val pdfBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CampaignRun(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourcePlatform: String = JobSourcePlatform.LINKEDIN_POSTS.name,
    val jobTitles: String = "",
    val location: String = "",
    val experienceLevel: String = "",
    val sortBy: String = SortOption.TOP_MATCH.name,
    val scrapeLimit: Int = 20,
    val maxGoogleLookups: Int = 10,
    val maxEmailsCap: Int = 15,
    val autoSendEnabled: Boolean = false,
    val jobsScraped: Int = 0,
    val emailsFoundFree: Int = 0,
    val googleLookupsUsed: Int = 0,
    val careerPagesFound: Int = 0,
    val status: String = "COMPLETED",
    val summaryNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AiTrainingProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val masterInstructions: String = "",
    val writingTone: String = "Crisp & Human",
    val avoidPhrases: String = "",
    val outreachPrompt: String = "",
    val mailReplyPrompt: String = "",
    val jobFilterPrompt: String = "",
    val knowledgeBaseText: String = "",
    val trainedRules: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class TrainerAttachment(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val isImage: Boolean,
    val bitmap: Bitmap? = null,
    val extractedText: String = "",
    val sizeBytes: Long = 0L,
    val rawBytes: ByteArray? = null,
    val pdfPreviewBitmaps: List<Bitmap> = emptyList(),
)

data class AiTrainerMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val engineLabel: String = "",
    val learnedRules: List<String> = emptyList(),
    val attachmentNames: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis(),
)

// --- LOCAL ENCRYPTED SECRET MODELS (Stored ONLY in Android Keystore + PBKDF2 Encrypted Vault) ---

data class ApifyAccount(
    val id: String,
    val label: String,
    val token: String,
    val active: Boolean = false,
    val outOfCredits: Boolean = false,
    val verifiedUsername: String = "",
    val planName: String = "",
    val remainingCreditsText: String = "",
)

data class ZohoCredentials(
    val region: String = "in",
    val authMode: String = "OAUTH",
    val clientId: String = "",
    val clientSecret: String = "",
    val redirectUri: String = "https://localhost/zoho-callback",
    val accessToken: String = "",
    val refreshToken: String = "",
    val tokenExpiresAtEpochMs: Long = 0L,
    val zohoAccountId: String = "",
    val accountEmail: String = "",
    val smtpHost: String = "",
    val smtpPort: Int = 465,
    val imapHost: String = "",
    val imapPort: Int = 993,
    val appPassword: String = "",
    val connected: Boolean = false,
) {
    val regionEnum: ZohoRegion get() = ZohoRegion.fromCode(region)
    val authModeEnum: ZohoAuthMode get() = ZohoAuthMode.fromRaw(authMode)
    val isReadyToSend: Boolean
        get() = when (authModeEnum) {
            ZohoAuthMode.OAUTH -> connected && (accessToken.isNotBlank() || refreshToken.isNotBlank()) && zohoAccountId.isNotBlank()
            ZohoAuthMode.SMTP_IMAP -> accountEmail.isNotBlank() && appPassword.isNotBlank()
        }
}

data class ExtraApiKeys(
    val serperApiKey: String = "",
    val googleCseApiKey: String = "",
    val googleCseCx: String = "",
    val hunterApiKey: String = "",
    val webhookUrl: String = "",
    val webhookSecret: String = "",
) {
    val configuredCount: Int
        get() = listOf(
            serperApiKey.isNotBlank(),
            googleCseApiKey.isNotBlank() && googleCseCx.isNotBlank(),
            hunterApiKey.isNotBlank(),
            webhookUrl.isNotBlank(),
        ).count { it }
}

const val BUILT_IN_FIREBASE_AI_ID = "firebase_ai_logic"

enum class ModelPricingTier(val label: String) {
    FREE("Free"),
    FREEMIUM("Free Tier"),
    PAID("Paid"),
    UNKNOWN("Check Plan");

    val isFreeFriendly: Boolean get() = this == FREE || this == FREEMIUM
}

enum class ModelFilterMode(val label: String) {
    ALL("All"),
    FREE_ONLY("Free Only"),
    PAID_ONLY("Paid"),
}

data class AiModelInfo(
    val id: String,
    val displayName: String = "",
    val pricingTier: ModelPricingTier = ModelPricingTier.UNKNOWN,
    val priceLabel: String = "",
    val contextWindow: Int = 0,
    val isLiveVerified: Boolean = true,
) {
    val isFreeEligible: Boolean get() = pricingTier.isFreeFriendly

    val contextLabel: String
        get() = when {
            contextWindow >= 1_000_000 -> "${contextWindow / 1_000_000}M ctx"
            contextWindow >= 1_000 -> "${contextWindow / 1_000}K ctx"
            else -> ""
        }
}

enum class AiProviderType(
    val label: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val freeTierNote: String,
    val suggestedModels: List<String>,
    val hasFreeTier: Boolean = false,
    val freeTierBadge: String = "",
    val apiKeyUrl: String = "",
    val setupSteps: List<String> = emptyList(),
    val supportsPublicModelCatalog: Boolean = false,
) {
    GEMINI_API(
        label = "Google Gemini API",
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        freeTierNote = "Generous free tier via Google AI Studio — no credit card required",
        suggestedModels = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash",
            "gemini-2.5-pro",
            "gemma-3-27b-it",
        ),
        hasFreeTier = true,
        freeTierBadge = "Free Tier",
        apiKeyUrl = "https://aistudio.google.com/apikey",
        setupSteps = listOf(
            "Tap 'Get API Key' below to open Google AI Studio and sign in with Google.",
            "Click 'Create API key' -> select or create a project -> copy the AIza... key.",
            "Paste the key here, tap 'Fetch Live Models', pick a Free Flash model, and Save.",
        ),
    ),
    GROQ(
        label = "Groq (Ultra-Fast)",
        defaultModel = "llama-3.3-70b-versatile",
        defaultBaseUrl = "https://api.groq.com/openai/v1/chat/completions",
        freeTierNote = "Free developer tier with ultra-fast Llama 3.3, Llama 4 & Qwen models",
        suggestedModels = listOf(
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "meta-llama/llama-4-scout-17b-16e-instruct",
            "qwen/qwen3-32b",
        ),
        hasFreeTier = true,
        freeTierBadge = "Free Tier",
        apiKeyUrl = "https://console.groq.com/keys",
        setupSteps = listOf(
            "Tap 'Get API Key' to open Groq Console and sign in with Google or GitHub.",
            "Click 'Create API Key', enter any name (e.g. RelayDesk), and copy the gsk_... key.",
            "Paste the key here, tap 'Fetch Live Models' to see active models, and Save.",
        ),
    ),
    OPENROUTER(
        label = "OpenRouter",
        defaultModel = "openrouter/free",
        defaultBaseUrl = "https://openrouter.ai/api/v1/chat/completions",
        freeTierNote = "Live catalog with dozens of 100% Free (:free) community models + paid options",
        suggestedModels = listOf(
            "openrouter/free",
            "meta-llama/llama-3.3-70b-instruct:free",
            "google/gemma-3-27b-it:free",
            "deepseek/deepseek-r1-0528:free",
        ),
        hasFreeTier = true,
        freeTierBadge = "100% Free Models",
        apiKeyUrl = "https://openrouter.ai/settings/keys",
        setupSteps = listOf(
            "Tap 'Get API Key' to sign up at OpenRouter (no credit card needed for :free models).",
            "Open Settings -> Keys -> 'Create Key' and copy your sk-or-v1-... key.",
            "Tap 'Fetch Live Models' and filter 'Free Only' to pick a live 100% Free model (or openrouter/free).",
        ),
        supportsPublicModelCatalog = true,
    ),
    CEREBRAS(
        label = "Cerebras (Fastest Free)",
        defaultModel = "llama-3.3-70b",
        defaultBaseUrl = "https://api.cerebras.ai/v1/chat/completions",
        freeTierNote = "Free 1M tokens/day developer tier at 2,000+ tokens/sec",
        suggestedModels = listOf(
            "llama-3.3-70b",
            "llama3.1-8b",
            "qwen-3-32b",
        ),
        hasFreeTier = true,
        freeTierBadge = "Free 1M/day",
        apiKeyUrl = "https://cloud.cerebras.ai/",
        setupSteps = listOf(
            "Tap 'Get API Key' to sign in to Cerebras Cloud (free developer account).",
            "Navigate to 'API Keys' in the left sidebar and click 'Generate API Key'.",
            "Paste the csk-... key here, tap 'Fetch Live Models', and Save.",
        ),
    ),
    SAMBANOVA(
        label = "SambaNova Cloud",
        defaultModel = "Meta-Llama-3.3-70B-Instruct",
        defaultBaseUrl = "https://api.sambanova.ai/v1/chat/completions",
        freeTierNote = "Free developer API tier for Llama 3.3 70B & DeepSeek models",
        suggestedModels = listOf(
            "Meta-Llama-3.3-70B-Instruct",
            "Meta-Llama-3.1-8B-Instruct",
            "DeepSeek-R1-Distill-Llama-70B",
        ),
        hasFreeTier = true,
        freeTierBadge = "Free Tier",
        apiKeyUrl = "https://cloud.sambanova.ai/apis",
        setupSteps = listOf(
            "Tap 'Get API Key' to create a free SambaNova Cloud account.",
            "Open the 'APIs' section and generate a new API key.",
            "Paste the key here, tap 'Fetch Live Models' to verify live models, and Save.",
        ),
    ),
    MISTRAL(
        label = "Mistral AI",
        defaultModel = "mistral-small-latest",
        defaultBaseUrl = "https://api.mistral.ai/v1/chat/completions",
        freeTierNote = "Free Experiment plan on La Plateforme for Mistral Small & Large",
        suggestedModels = listOf(
            "mistral-small-latest",
            "open-mistral-nemo",
            "mistral-large-latest",
        ),
        hasFreeTier = true,
        freeTierBadge = "Free Plan",
        apiKeyUrl = "https://console.mistral.ai/api-keys",
        setupSteps = listOf(
            "Tap 'Get API Key' to open Mistral La Plateforme and activate the Free Experiment plan.",
            "Go to API Keys -> 'Create new key' and copy your key.",
            "Paste it here, tap 'Fetch Live Models', pick mistral-small-latest, and Save.",
        ),
    ),
    GITHUB_MODELS(
        label = "GitHub Models",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://models.inference.ai.azure.com/chat/completions",
        freeTierNote = "Free rate-limited access to GPT-4o-mini, Llama & DeepSeek via GitHub PAT",
        suggestedModels = listOf(
            "gpt-4o-mini",
            "Meta-Llama-3.1-70B-Instruct",
            "Mistral-small",
        ),
        hasFreeTier = true,
        freeTierBadge = "Free w/ GitHub",
        apiKeyUrl = "https://github.com/settings/tokens",
        setupSteps = listOf(
            "Tap 'Get API Key' to open GitHub Personal Access Tokens.",
            "Create a Fine-Grained Token (or Classic token) with 'models: read' permission enabled.",
            "Paste your github_pat_... or ghp_... token here, tap 'Fetch Live Models', and Save.",
        ),
    ),
    HUGGINGFACE(
        label = "Hugging Face",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct",
        defaultBaseUrl = "https://router.huggingface.co/v1/chat/completions",
        freeTierNote = "Free monthly Inference Providers credits via Hugging Face Router",
        suggestedModels = listOf(
            "meta-llama/Llama-3.3-70B-Instruct",
            "Qwen/Qwen2.5-72B-Instruct",
            "deepseek-ai/DeepSeek-R1-Distill-Qwen-32B",
        ),
        hasFreeTier = true,
        freeTierBadge = "Free Credits",
        apiKeyUrl = "https://huggingface.co/settings/tokens",
        setupSteps = listOf(
            "Tap 'Get API Key' to open Hugging Face Access Tokens.",
            "Click 'Create new token' -> select 'Inference Providers' permission -> copy the hf_... token.",
            "Paste the token here, tap 'Fetch Live Models', and Save.",
        ),
    ),
    NVIDIA_NIM(
        label = "NVIDIA NIM",
        defaultModel = "meta/llama-3.3-70b-instruct",
        defaultBaseUrl = "https://integrate.api.nvidia.com/v1/chat/completions",
        freeTierNote = "Free developer prototyping credits for Llama, DeepSeek & Qwen",
        suggestedModels = listOf(
            "meta/llama-3.3-70b-instruct",
            "deepseek-ai/deepseek-r1",
            "qwen/qwen2.5-72b-instruct",
        ),
        hasFreeTier = true,
        freeTierBadge = "Free Credits",
        apiKeyUrl = "https://build.nvidia.com/explore/discover",
        setupSteps = listOf(
            "Tap 'Get API Key' to sign in at build.nvidia.com with a free NVIDIA Developer account.",
            "Open any model -> click 'Get API Key' -> 'Generate Key' and copy your nvapi-... key.",
            "Paste it here, tap 'Fetch Live Models', and Save.",
        ),
    ),
    OPENAI(
        label = "OpenAI",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1/chat/completions",
        freeTierNote = "Pay-as-you-go GPT-4o / GPT-4.1 / o3-mini models (requires billing)",
        suggestedModels = listOf("gpt-4o-mini", "gpt-4.1-mini", "gpt-4o", "o3-mini"),
        hasFreeTier = false,
        freeTierBadge = "Paid",
        apiKeyUrl = "https://platform.openai.com/api-keys",
        setupSteps = listOf(
            "Tap 'Get API Key' to open OpenAI Platform and ensure API billing credits are added.",
            "Click 'Create new secret key' and copy the sk-... key.",
            "Paste the key here, tap 'Fetch Live Models' to see models enabled on your account, and Save.",
        ),
    ),
    ANTHROPIC(
        label = "Anthropic Claude",
        defaultModel = "claude-3-5-haiku-latest",
        defaultBaseUrl = "https://api.anthropic.com/v1/messages",
        freeTierNote = "Strong natural writing for cover letters & replies (paid API credits)",
        suggestedModels = listOf("claude-3-5-haiku-latest", "claude-3-7-sonnet-latest", "claude-sonnet-4-20250514"),
        hasFreeTier = false,
        freeTierBadge = "Paid",
        apiKeyUrl = "https://console.anthropic.com/settings/keys",
        setupSteps = listOf(
            "Tap 'Get API Key' to open Anthropic Console and add API credits in Billing.",
            "Go to API Keys -> 'Create Key' and copy your sk-ant-... key.",
            "Paste the key here, tap 'Fetch Live Models', and Save.",
        ),
    ),
    DEEPSEEK(
        label = "DeepSeek",
        defaultModel = "deepseek-chat",
        defaultBaseUrl = "https://api.deepseek.com/chat/completions",
        freeTierNote = "Very low-cost reasoning and writing models (paid top-up)",
        suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
        hasFreeTier = false,
        freeTierBadge = "Low-Cost Paid",
        apiKeyUrl = "https://platform.deepseek.com/api_keys",
        setupSteps = listOf(
            "Tap 'Get API Key' to open DeepSeek Platform and add a small API balance.",
            "Click 'Create new API key' and copy your sk-... key.",
            "Paste it here, tap 'Fetch Live Models', and Save.",
        ),
    ),
    CUSTOM_OPENAI(
        label = "Custom Endpoint",
        defaultModel = "llama-3.3-70b-instruct",
        defaultBaseUrl = "https://api.together.xyz/v1/chat/completions",
        freeTierNote = "Any HTTPS OpenAI-compatible API (Together, Fireworks, xAI Grok, Perplexity)",
        suggestedModels = listOf("meta-llama/Llama-3.3-70B-Instruct-Turbo", "grok-3-mini"),
        hasFreeTier = false,
        freeTierBadge = "Custom",
        apiKeyUrl = "https://api.together.xyz/settings/api-keys",
        setupSteps = listOf(
            "Copy the HTTPS /chat/completions endpoint URL from your AI provider's API docs.",
            "Paste your API key and endpoint URL below, then tap 'Fetch Live Models'.",
            "Select an available model from the live list (or type its exact ID) and Save.",
        ),
    );

    companion object {
        fun fromRaw(raw: String?): AiProviderType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GEMINI_API
    }
}

enum class AiTaskType(
    val label: String,
    val description: String,
) {
    OUTREACH_WRITER("Cover Letters & Outreach", "Tailors job application emails in Leads"),
    MAIL_ASSISTANT("Mail Smart Replies", "Generates replies & polishes drafts in Mail"),
    PROMPT_PARSER("Campaign Prompt Parser", "Converts natural language into scraper settings"),
    RESUME_ANALYZER("Resume Skill Extractor", "Extracts skills & summary from uploaded PDFs"),
    PLAYGROUND_RESEARCH("Company & Role Research", "Multi-purpose AI assistant in AI Studio"),
}

data class AiProviderProfile(
    val id: String,
    val label: String,
    val providerType: String = AiProviderType.GEMINI_API.name,
    val apiKey: String = "",
    val modelName: String = "",
    val baseUrl: String = "",
    val systemPersona: String = "",
    val enabled: Boolean = true,
    val lastVerifiedText: String = "",
    val lastLatencyMs: Long = 0L,
) {
    val typeEnum: AiProviderType get() = AiProviderType.fromRaw(providerType)
    val effectiveModel: String get() = modelName.ifBlank { typeEnum.defaultModel }
    val effectiveBaseUrl: String get() = baseUrl.ifBlank { typeEnum.defaultBaseUrl }
}

data class FirebaseHealthStatus(
    val connected: Boolean = false,
    val projectId: String = "",
    val databaseId: String = "",
    val signedInEmail: String = "",
    val userId: String = "",
    val latencyMs: Long = 0L,
    val preferencesSynced: Boolean = false,
    val checkedAtMs: Long = 0L,
    val errorMessage: String = "",
)

// --- LIVE MAIL & CAMPAIGN UI MODELS ---

enum class MailFolder(val label: String) {
    INBOX("Inbox"),
    UNREAD("Unread"),
    STARRED("Starred"),
    RECRUITERS("Recruiters"),
    SENT("Sent"),
    DRAFTS("Drafts"),
    ALL_MAIL("All Mail"),
}

data class MailMessage(
    val messageId: String,
    val folderId: String = "",
    val folderType: String = "INBOX",
    val fromAddress: String,
    val toAddress: String,
    val ccAddress: String = "",
    val subject: String,
    val snippet: String,
    val bodyText: String = "",
    val receivedTimeMs: Long = 0L,
    val unread: Boolean = false,
    val starred: Boolean = false,
    val hasAttachment: Boolean = false,
)

data class RecruiterReplyPreview(
    val messageId: String,
    val leadId: String = "",
    val companyName: String = "",
    val jobTitle: String = "",
    val senderName: String = "",
    val senderEmail: String = "",
    val subject: String = "",
    val snippet: String = "",
    val receivedTimeMs: Long = 0L,
    val directLeadMatch: Boolean = false,
)

data class ZohoInboxLiveStatus(
    val connected: Boolean = false,
    val accountEmail: String = "",
    val isSyncing: Boolean = false,
    val autoPollingEnabled: Boolean = true,
    val lastSyncedAtMs: Long = 0L,
    val unreadInboxCount: Int = 0,
    val unreadRecruiterReplies: List<RecruiterReplyPreview> = emptyList(),
    val errorMessage: String? = null,
)

data class LocalMailDraft(
    val id: String,
    val toAddress: String = "",
    val ccAddress: String = "",
    val bccAddress: String = "",
    val subject: String = "",
    val bodyText: String = "",
    val attachResume: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class CampaignFormState(
    val quickPrompt: String = "",
    val source: JobSourcePlatform = JobSourcePlatform.LINKEDIN_POSTS,
    val jobTitles: String = "",
    val location: String = "India",
    val experienceLevel: String = "1-2 years",
    val sortBy: SortOption = SortOption.TOP_MATCH,
    val postDateFilter: LinkedInPostDateFilter = LinkedInPostDateFilter.PAST_MONTH,
    val scrapeLimit: Int = 20,
    val maxGoogleLookups: Int = 10,
    val maxEmailsCap: Int = 15,
    val autoSendEnabled: Boolean = false,
    val discoveryMode: com.example.engine.EmailDiscoveryMode = com.example.engine.EmailDiscoveryMode.BALANCED,
)

data class OutreachQueueState(
    val active: Boolean = false,
    val paused: Boolean = false,
    val remainingCooldownSeconds: Int = 0,
    val queuedCount: Int = 0,
    val nextLeadTitle: String = "",
    val nextLeadCompany: String = "",
    val lastActionMessage: String = "Idle — leads hold for review until you send or enable Auto-Send.",
)

data class CreditUsageSummary(
    val jobsScraped: Int = 0,
    val emailsFoundFree: Int = 0,
    val googleLookupsUsed: Int = 0,
    val googleLookupCap: Int = 10,
    val careerPagesFound: Int = 0,
    val sourceLabel: String = "",
    val note: String = "",
    // Phase 10 detailed live discovery breakdown
    val relevantJobs: Int = 0,
    val websiteEmailsFound: Int = 0,
    val searchEngineEmailsFound: Int = 0,
    val cachedContactsReused: Int = 0,
    val uniqueCompaniesSearched: Int = 0,
    val applicationLinksFound: Int = 0,
    val failedSearches: Int = 0,
    val discoveryModeLabel: String = "",
) {
    val totalEmailsDiscovered: Int
        get() = emailsFoundFree + websiteEmailsFound + searchEngineEmailsFound + cachedContactsReused

    val remainingBudget: Int
        get() = (googleLookupCap - googleLookupsUsed).coerceAtLeast(0)

    val successRatePercent: Int
        get() = if (relevantJobs <= 0) {
            if (jobsScraped <= 0) 0 else ((totalEmailsDiscovered * 100.0) / jobsScraped).toInt().coerceIn(0, 100)
        } else {
            ((totalEmailsDiscovered * 100.0) / relevantJobs).toInt().coerceIn(0, 100)
        }
}

// --- AI COVER LETTER GENERATOR MODELS ---

enum class CoverLetterTone(val label: String, val guidance: String) {
    CRISP_DIRECT(
        label = "Crisp & Direct",
        guidance = "Short, high-signal, zero corporate fluff; connect proof points to role needs fast."
    ),
    WARM_COLLABORATIVE(
        label = "Warm & Friendly",
        guidance = "Personable, collaborative, human voice showing genuine interest in the team."
    ),
    TECHNICAL_DEEP_DIVE(
        label = "Technical Deep-Dive",
        guidance = "Lead with concrete tools, architecture, metrics, and hands-on problem solving."
    ),
    STARTUP_BUILDER(
        label = "Startup Builder",
        guidance = "High ownership, product-minded, fast execution, comfortable wearing multiple hats."
    ),
    EXECUTIVE_POLISHED(
        label = "Polished & Formal",
        guidance = "Structured, refined business tone suited for enterprise or senior hiring managers."
    ),
}

enum class CoverLetterLength(val label: String, val wordRange: String) {
    SHORT_COLD("Short Cold Email", "85–125 words"),
    STANDARD("Tailored Outreach", "130–185 words"),
    DETAILED("Full Cover Letter", "220–300 words"),
}

data class TailoredCoverLetterDraft(
    val subject: String,
    val body: String,
    val matchedHighlights: List<String> = emptyList(),
    val openingHook: String = "",
    val modelUsed: String = "",
    val generatedAtMs: Long = System.currentTimeMillis(),
)

sealed interface CoverLetterGenerationState {
    data object Idle : CoverLetterGenerationState
    data class Loading(val modelName: String) : CoverLetterGenerationState
    data class Streaming(val modelName: String, val partialPreview: String) : CoverLetterGenerationState
    data class Success(val draft: TailoredCoverLetterDraft) : CoverLetterGenerationState
    data class Error(
        val message: String,
        val requiresFirebaseSetup: Boolean = false,
    ) : CoverLetterGenerationState
}

enum class CoverLetterSourceMode(val label: String) {
    SCRAPED_LEAD("Scraped Lead"),
    CUSTOM_JD("Paste Job Description"),
}

data class CoverLetterStudioState(
    val isOpen: Boolean = false,
    val selectedEngineId: String = BUILT_IN_FIREBASE_AI_ID,
    val sourceMode: CoverLetterSourceMode = CoverLetterSourceMode.SCRAPED_LEAD,
    val selectedLeadId: String = "",
    val customJobTitle: String = "",
    val customCompanyName: String = "",
    val customContactName: String = "",
    val customLocation: String = "",
    val customJobDescription: String = "",
    val tone: CoverLetterTone = CoverLetterTone.CRISP_DIRECT,
    val length: CoverLetterLength = CoverLetterLength.STANDARD,
    val customFocusPrompt: String = "",
    val includeResumeContext: Boolean = true,
    val includePortfolioLinks: Boolean = true,
    val attachResumePdf: Boolean = true,
    val recipientEmail: String = "",
    val draftSubject: String = "",
    val draftBody: String = "",
    val matchedHighlights: List<String> = emptyList(),
    val openingHook: String = "",
    val modelUsed: String = "",
    val generationState: CoverLetterGenerationState = CoverLetterGenerationState.Idle,
    val isSavingDraft: Boolean = false,
    val isSendingEmail: Boolean = false,
)
