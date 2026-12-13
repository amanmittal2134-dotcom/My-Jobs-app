package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
import com.example.data.AiTaskType
import com.example.data.AiTrainerMessage
import com.example.data.AiTrainingProfile
import com.example.data.ApifyAccount
import com.example.data.BUILT_IN_FIREBASE_AI_ID
import com.example.data.CampaignFormState
import com.example.data.CampaignRun
import com.example.data.CompanyContactCache
import com.example.data.CreditUsageSummary
import com.example.data.EmailDiscoverySource
import com.example.data.ExtraApiKeys
import com.example.data.FirebaseHealthStatus
import com.example.data.JobLead
import com.example.data.JobSourcePlatform
import com.example.data.LeadStatus
import com.example.data.LocalMailDraft
import com.example.data.MailFolder
import com.example.data.MailMessage
import com.example.data.OutreachQueueState
import com.example.data.RelayDeskRepository
import com.example.data.ResumeRecord
import com.example.data.SortOption
import com.example.data.TrainerAttachment
import com.example.data.WorkspacePreferences
import com.example.data.ZohoAuthMode
import com.example.data.ZohoCredentials
import com.example.data.ZohoRegion
import com.example.data.toFriendlyMessage
import com.example.engine.ApifyMcpClient
import com.example.engine.ApifyNormalizer
import com.example.engine.ApifyService
import com.example.engine.ContactDiscoveryEngine
import com.example.engine.McpToolInfo
import com.example.engine.PdfResumeExtractor
import com.example.engine.RelayDeskAiService
import com.example.engine.ZohoMailService
import com.example.security.LocalSecretBundle
import com.example.security.LocalSecretStore
import com.example.security.VaultCrypto
import com.example.security.VaultEnvelope
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.UUID

sealed interface BannerMessage {
    data class Info(val text: String) : BannerMessage
    data class Success(val text: String) : BannerMessage
    data class Error(val text: String) : BannerMessage
}

class RelayDeskViewModel(
    private val appContext: Context,
    private val repository: RelayDeskRepository,
    private val secretStore: LocalSecretStore,
    private val apifyService: ApifyService,
    private val contactDiscovery: ContactDiscoveryEngine,
    private val zohoMailService: ZohoMailService,
    private val aiService: RelayDeskAiService,
    private val currentUserId: String,
    private val mcpClient: ApifyMcpClient = ApifyMcpClient(),
) : ViewModel() {

    // --- SYNCED FIRESTORE STREAMS (Two-tier error unwrapping) ---

    val preferences: StateFlow<WorkspacePreferences> = repository.observePreferences(currentUserId)
        .catch { error ->
            unwrapOrRethrow(error, "preferences")
            emit(WorkspacePreferences(userId = currentUserId))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = WorkspacePreferences(userId = currentUserId),
        )

    val leads: StateFlow<List<JobLead>> = repository.observeLeads(currentUserId)
        .catch { error ->
            unwrapOrRethrow(error, "leads")
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    val companyCache: StateFlow<List<CompanyContactCache>> = repository.observeCompanyCache(currentUserId)
        .catch { error ->
            unwrapOrRethrow(error, "company_cache")
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    val resumes: StateFlow<List<ResumeRecord>> = repository.observeResumes(currentUserId)
        .catch { error ->
            unwrapOrRethrow(error, "resumes")
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    val campaigns: StateFlow<List<CampaignRun>> = repository.observeCampaigns(currentUserId)
        .catch { error ->
            unwrapOrRethrow(error, "campaigns")
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    val cloudVaultMeta = repository.observeVault(currentUserId)
        .catch { error ->
            unwrapOrRethrow(error, "vault")
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null,
        )

    val aiTrainingProfile: StateFlow<AiTrainingProfile> = repository.observeAiTrainingProfile(currentUserId)
        .catch { error ->
            unwrapOrRethrow(error, "ai_training")
            emit(AiTrainingProfile(userId = currentUserId))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AiTrainingProfile(userId = currentUserId),
        )

    // --- LOCAL KEYSTORE ENCRYPTED SECRETS ---

    val secretBundle: StateFlow<LocalSecretBundle> = secretStore.observeBundle()
        .catch { emit(LocalSecretBundle()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = LocalSecretBundle(),
        )

    // --- UI WORKSPACE STATES ---

    private val _campaignForm = MutableStateFlow(CampaignFormState())
    val campaignForm: StateFlow<CampaignFormState> = _campaignForm.asStateFlow()

    private val _isCampaignRunning = MutableStateFlow(false)
    val isCampaignRunning: StateFlow<Boolean> = _isCampaignRunning.asStateFlow()

    private val _campaignProgressLabel = MutableStateFlow("")
    val campaignProgressLabel: StateFlow<String> = _campaignProgressLabel.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _lastCreditSummary = MutableStateFlow<CreditUsageSummary?>(null)
    val lastCreditSummary: StateFlow<CreditUsageSummary?> = _lastCreditSummary.asStateFlow()

    private val _queueState = MutableStateFlow(OutreachQueueState())
    val queueState: StateFlow<OutreachQueueState> = _queueState.asStateFlow()

    private val _inboxMessages = MutableStateFlow<List<MailMessage>>(emptyList())
    val inboxMessages: StateFlow<List<MailMessage>> = _inboxMessages.asStateFlow()

    private val _sentMessages = MutableStateFlow<List<MailMessage>>(emptyList())
    val sentMessages: StateFlow<List<MailMessage>> = _sentMessages.asStateFlow()

    private val _starredMessageIds = MutableStateFlow<Set<String>>(emptySet())
    val starredMessageIds: StateFlow<Set<String>> = _starredMessageIds.asStateFlow()

    private val _localDrafts = MutableStateFlow<List<LocalMailDraft>>(emptyList())
    val localDrafts: StateFlow<List<LocalMailDraft>> = _localDrafts.asStateFlow()

    private val _activeMailFolder = MutableStateFlow(MailFolder.INBOX)
    val activeMailFolder: StateFlow<MailFolder> = _activeMailFolder.asStateFlow()

    private val _isMailLoading = MutableStateFlow(false)
    val isMailLoading: StateFlow<Boolean> = _isMailLoading.asStateFlow()

    private val _mailError = MutableStateFlow<String?>(null)
    val mailError: StateFlow<String?> = _mailError.asStateFlow()

    private val _banner = MutableStateFlow<BannerMessage?>(null)
    val banner: StateFlow<BannerMessage?> = _banner.asStateFlow()

    private val _testingApifyId = MutableStateFlow<String?>(null)
    val testingApifyId: StateFlow<String?> = _testingApifyId.asStateFlow()

    private val _isZohoTesting = MutableStateFlow(false)
    val isZohoTesting: StateFlow<Boolean> = _isZohoTesting.asStateFlow()

    private val _isVaultBusy = MutableStateFlow(false)
    val isVaultBusy: StateFlow<Boolean> = _isVaultBusy.asStateFlow()

    private val _isExtraKeyTesting = MutableStateFlow(false)
    val isExtraKeyTesting: StateFlow<Boolean> = _isExtraKeyTesting.asStateFlow()

    private val _firebaseHealth = MutableStateFlow<FirebaseHealthStatus?>(null)
    val firebaseHealth: StateFlow<FirebaseHealthStatus?> = _firebaseHealth.asStateFlow()

    private val _isFirebaseTesting = MutableStateFlow(false)
    val isFirebaseTesting: StateFlow<Boolean> = _isFirebaseTesting.asStateFlow()

    private val _testingAiProviderId = MutableStateFlow<String?>(null)
    val testingAiProviderId: StateFlow<String?> = _testingAiProviderId.asStateFlow()

    private val _playgroundOutput = MutableStateFlow("")
    val playgroundOutput: StateFlow<String> = _playgroundOutput.asStateFlow()

    private val _playgroundProviderUsed = MutableStateFlow("")
    val playgroundProviderUsed: StateFlow<String> = _playgroundProviderUsed.asStateFlow()

    private val _trainerMessages = MutableStateFlow<List<AiTrainerMessage>>(
        listOf(
            AiTrainerMessage(
                id = "welcome_trainer",
                fromUser = false,
                text = "Welcome to your RelayDesk AI & Apify Trainer! Teach me by writing naturally or sharing images/screenshots & files (Apify Actor JSON schemas, CSVs, PDFs, job specs). Anything you teach is saved to your AI Brain and actively rewrites Apify queries, adapts Actor JSON payloads, filters/scores scraped leads, and writes tailored emails.",
                engineLabel = "RelayDesk AI Brain",
            )
        )
    )
    val trainerMessages: StateFlow<List<AiTrainerMessage>> = _trainerMessages.asStateFlow()

    private val _pendingTrainerAttachments = MutableStateFlow<List<TrainerAttachment>>(emptyList())
    val pendingTrainerAttachments: StateFlow<List<TrainerAttachment>> = _pendingTrainerAttachments.asStateFlow()

    // --- APIFY MCP (MODEL CONTEXT PROTOCOL) STATES ---

    private val _mcpEndpointUrl = MutableStateFlow(ApifyMcpClient.DEFAULT_MCP_ENDPOINT)
    val mcpEndpointUrl: StateFlow<String> = _mcpEndpointUrl.asStateFlow()

    private val _mcpToolsFilter = MutableStateFlow("")
    val mcpToolsFilter: StateFlow<String> = _mcpToolsFilter.asStateFlow()

    private val _mcpSessionId = MutableStateFlow<String?>(null)
    val mcpSessionId: StateFlow<String?> = _mcpSessionId.asStateFlow()

    private val _mcpAccountLabel = MutableStateFlow("")
    val mcpAccountLabel: StateFlow<String> = _mcpAccountLabel.asStateFlow()

    private val _mcpTools = MutableStateFlow<List<McpToolInfo>>(emptyList())
    val mcpTools: StateFlow<List<McpToolInfo>> = _mcpTools.asStateFlow()

    private val _isMcpBusy = MutableStateFlow(false)
    val isMcpBusy: StateFlow<Boolean> = _isMcpBusy.asStateFlow()

    private val _mcpOutput = MutableStateFlow("")
    val mcpOutput: StateFlow<String> = _mcpOutput.asStateFlow()

    private val _mcpLastToolName = MutableStateFlow("")
    val mcpLastToolName: StateFlow<String> = _mcpLastToolName.asStateFlow()

    private var queueJob: Job? = null

    init {
        testFirebaseConnection(silent = true)
    }

    fun testFirebaseConnection(silent: Boolean = false) {
        viewModelScope.launch {
            _isFirebaseTesting.value = true
            val dbId = appContext.getString(R.string.firestore_database_id)
            repository.testFirebaseConnection(dbId)
                .onSuccess { health ->
                    _firebaseHealth.value = health
                    if (!silent) {
                        postSuccess("Firebase connected (${health.projectId}) · ${health.latencyMs}ms round-trip.")
                    }
                }
                .onFailure { err ->
                    val msg = err.toFriendlyMessage("Firebase connection check failed.")
                    _firebaseHealth.value = FirebaseHealthStatus(
                        connected = false,
                        databaseId = dbId,
                        checkedAtMs = System.currentTimeMillis(),
                        errorMessage = msg,
                    )
                    if (!silent) postError(msg)
                }
            _isFirebaseTesting.value = false
        }
    }

    private suspend fun resolveProviderForTask(task: AiTaskType): AiProviderProfile? {
        val bundle = secretStore.getBundle()
        val assignedId = bundle.aiTaskRouting[task.name] ?: BUILT_IN_FIREBASE_AI_ID
        if (assignedId == BUILT_IN_FIREBASE_AI_ID) return null
        return bundle.aiProviders.firstOrNull { it.id == assignedId && it.enabled && it.apiKey.isNotBlank() }
    }

    fun dismissBanner() {
        _banner.value = null
    }

    private fun postSuccess(msg: String) {
        _banner.value = BannerMessage.Success(msg)
    }

    private fun postInfo(msg: String) {
        _banner.value = BannerMessage.Info(msg)
    }

    private fun postError(msg: String) {
        _banner.value = BannerMessage.Error(msg)
    }

    // --- PREFERENCES & APPEARANCE ---

    fun updatePreferences(transform: (WorkspacePreferences) -> WorkspacePreferences) {
        viewModelScope.launch {
            val updated = transform(preferences.value)
            _campaignForm.update { form ->
                form.copy(
                    sortBy = SortOption.fromRaw(updated.defaultSortOrder),
                    scrapeLimit = updated.defaultScrapeLimit.coerceIn(1, 200),
                    maxGoogleLookups = updated.defaultGoogleCap.coerceIn(0, 200),
                    maxEmailsCap = updated.defaultEmailsCap.coerceIn(0, 500),
                )
            }
            repository.savePreferences(updated).onFailure { err ->
                postError(err.toFriendlyMessage("Could not save workspace settings."))
            }
        }
    }

    fun updateActorIds(
        linkedinPosts: String,
        linkedinJobs: String,
        naukriJobs: String,
        indeedJobs: String,
        googleSearch: String,
    ) {
        val normPosts = ApifyNormalizer.normalizeActorId(linkedinPosts)
        val normJobs = ApifyNormalizer.normalizeActorId(linkedinJobs)
        val normNaukri = ApifyNormalizer.normalizeActorId(naukriJobs)
        val normIndeed = ApifyNormalizer.normalizeActorId(indeedJobs)
        val normGoogle = ApifyNormalizer.normalizeActorId(googleSearch)
        viewModelScope.launch {
            val updated = preferences.value.copy(
                linkedinPostsActorId = normPosts,
                linkedinJobsActorId = normJobs,
                naukriJobsActorId = normNaukri,
                indeedJobsActorId = normIndeed,
                googleSearchActorId = normGoogle,
            )
            repository.savePreferences(updated).onSuccess {
                postSuccess("Saved & normalized Apify Actor IDs (LinkedIn, Naukri, Indeed & Google).")
            }.onFailure { err ->
                postError(err.toFriendlyMessage("Failed to save Actor IDs."))
            }
        }
    }

    // --- CAMPAIGN LAUNCHER & AI QUICK PROMPT ---

    fun updateCampaignForm(transform: (CampaignFormState) -> CampaignFormState) {
        _campaignForm.update(transform)
    }

    fun launchQuickBoardScrape(source: JobSourcePlatform) {
        _campaignForm.update { form ->
            form.copy(
                source = source,
                jobTitles = form.jobTitles.ifBlank { "UI/UX Designer" },
            )
        }
        launchCampaign()
    }

    fun autoFillCampaignFromPrompt() {
        val prompt = _campaignForm.value.quickPrompt.trim()
        if (prompt.isBlank()) {
            postError("Type a quick prompt first, e.g. \"Find 20 UI/UX Designer jobs on Indeed or Naukri in India for 1-2 years experience\".")
            return
        }
        viewModelScope.launch {
            _isAiBusy.value = true
            val provider = resolveProviderForTask(AiTaskType.PROMPT_PARSER)
            aiService.parseQuickPrompt(prompt, selectedProvider = provider, training = aiTrainingProfile.value)
                .onSuccess { parsed ->
                    _campaignForm.update {
                        it.copy(
                            source = parsed.source,
                            jobTitles = parsed.jobTitles,
                            location = parsed.location,
                            experienceLevel = parsed.experienceLevel,
                            scrapeLimit = parsed.scrapeLimit,
                            sortBy = SortOption.TOP_MATCH,
                        )
                    }
                    postSuccess("Auto-filled campaign fields from prompt.")
                }
                .onFailure { err ->
                    postError(err.toFriendlyMessage("Could not parse quick prompt."))
                }
            _isAiBusy.value = false
        }
    }

    fun launchCampaign() {
        val form = _campaignForm.value
        if (form.jobTitles.isBlank()) {
            postError("Enter at least one Job Profile / Title before launching.")
            return
        }
        val accounts = secretBundle.value.apifyAccounts
        if (accounts.isEmpty()) {
            postError("Add an Apify account in Connections & Settings first.")
            return
        }
        val prefs = preferences.value
        val actorId = when (form.source) {
            JobSourcePlatform.LINKEDIN_POSTS -> prefs.linkedinPostsActorId
            JobSourcePlatform.LINKEDIN_JOBS -> prefs.linkedinJobsActorId
            JobSourcePlatform.NAUKRI_JOBS -> prefs.naukriJobsActorId
            JobSourcePlatform.INDEED_JOBS -> prefs.indeedJobsActorId
            JobSourcePlatform.DIRECT_LOOKUP -> prefs.googleSearchActorId
        }

        viewModelScope.launch {
            _isCampaignRunning.value = true
            try {
                val training = aiTrainingProfile.value
                val defaultResume = getDefaultResume()
                val hasTrainingGuidance = training.masterInstructions.isNotBlank() ||
                    training.jobFilterPrompt.isNotBlank() ||
                    training.trainedRules.isNotEmpty() ||
                    training.knowledgeBaseText.isNotBlank() ||
                    defaultResume != null

                // 1. LIVE AI QUERY REWRITING & CUSTOM ACTOR JSON PAYLOAD ADAPTATION
                var aiRewrittenQuery: String? = null
                var aiCustomPayload: JSONObject? = null
                var aiPlanNote = ""
                if (hasTrainingGuidance) {
                    _campaignProgressLabel.value = "Applying trained AI Brain to ${form.source.label} query & Actor JSON..."
                    val plannerProvider = resolveProviderForTask(AiTaskType.PROMPT_PARSER)
                    aiService.buildAiApifyRunPlan(
                        actorId = actorId,
                        form = form,
                        training = training,
                        resume = defaultResume,
                        selectedProvider = plannerProvider,
                    ).onSuccess { plan ->
                        if (plan.rewrittenQuery.isNotBlank()) aiRewrittenQuery = plan.rewrittenQuery
                        val trimmedPayload = plan.customPayloadJson.trim()
                        if (trimmedPayload.startsWith("{") && trimmedPayload.length > 2) {
                            aiCustomPayload = runCatching { JSONObject(trimmedPayload) }.getOrNull()
                        }
                        if (plan.rationale.isNotBlank()) aiPlanNote = "AI adapted: ${plan.rationale}"
                    }
                }

                // 2. RUN APIFY ACTOR WITH AUTOMATIC CREDIT FAILOVER
                _campaignProgressLabel.value = "Scraping ${form.scrapeLimit} ${form.source.label} via Apify..."
                val runResult = apifyService.runCampaignActorWithFailover(
                    accounts = accounts,
                    rawActorId = actorId,
                    form = form,
                    aiRewrittenQuery = aiRewrittenQuery,
                    customPayloadOverride = aiCustomPayload,
                    onAccountOutOfCredits = { accId -> markApifyAccountOutOfCredits(accId) },
                    onActiveAccountSwitched = { accId -> setActiveApifyAccount(accId) },
                ).getOrElse { err ->
                    postError(err.toFriendlyMessage("Scraper run failed."))
                    return@launch
                }

                val parsedLeads = runResult.items.take(form.scrapeLimit).map { item ->
                    contactDiscovery.parseRawApifyItem(item, form.source, runResult.runId)
                }

                // 3. AI POST-SCRAPE LEAD FILTERING & MATCH SCORING (BEFORE GOOGLE CREDITS)
                var aiFilteredCount = 0
                val scoredLeads = if (parsedLeads.isNotEmpty() && hasTrainingGuidance) {
                    _campaignProgressLabel.value = "AI scoring & filtering ${parsedLeads.size} scraped leads against your trained rules..."
                    val filterProvider = resolveProviderForTask(AiTaskType.PROMPT_PARSER)
                    val evals = aiService.filterAndScoreScrapedLeads(
                        leads = parsedLeads,
                        form = form,
                        training = training,
                        resume = defaultResume,
                        selectedProvider = filterProvider,
                    ).getOrDefault(emptyMap())

                    val mapped = parsedLeads.mapIndexed { idx, lead ->
                        val ev = evals[idx]
                        if (ev != null) {
                            val rejected = !ev.keep || (prefs.strictRelevanceFilter && ev.score < 35)
                            if (rejected) aiFilteredCount++
                            lead.copy(
                                aiMatchScore = ev.score,
                                status = if (rejected) LeadStatus.FILTERED.name else lead.status,
                            )
                        } else {
                            lead
                        }
                    }
                    if (form.sortBy == SortOption.TOP_MATCH || form.sortBy == SortOption.BOTH) {
                        mapped.sortedByDescending { it.aiMatchScore }
                    } else {
                        mapped
                    }
                } else {
                    parsedLeads
                }

                val leadsToEnrich = scoredLeads.filter { it.statusEnum != LeadStatus.FILTERED }
                val aiRejectedLeads = scoredLeads.filter { it.statusEnum == LeadStatus.FILTERED }

                _campaignProgressLabel.value = "Extracting emails, phones, forms & links (${leadsToEnrich.size} kept, $aiFilteredCount AI-filtered)..."
                val latestBundle = secretStore.getBundle()
                val enriched = contactDiscovery.enrichLeadsCreditEfficiently(
                    rawLeads = leadsToEnrich,
                    existingLeads = leads.value,
                    existingCache = companyCache.value,
                    targetTitles = form.jobTitles,
                    targetExperience = form.experienceLevel,
                    maxGoogleLookups = form.maxGoogleLookups,
                    apifyAccounts = latestBundle.apifyAccounts,
                    googleActorId = prefs.googleSearchActorId,
                    sourceLabel = form.source.label,
                    applyRelevanceFilter = prefs.strictRelevanceFilter,
                    extraApiKeys = latestBundle.extraApiKeys,
                    strictDuplicateGuard = prefs.strictDuplicateGuard,
                    onAccountOutOfCredits = { accId -> markApifyAccountOutOfCredits(accId) },
                    onActiveAccountSwitched = { accId -> setActiveApifyAccount(accId) },
                )

                val allFinalLeads = enriched.leads + aiRejectedLeads
                _campaignProgressLabel.value = "Saving ${allFinalLeads.size} leads (emails, phones & links)..."
                allFinalLeads.forEach { lead -> repository.addLead(lead) }
                enriched.updatedCaches.forEach { c ->
                    repository.upsertCompanyCache(
                        companyName = c.companyName,
                        normalizedCompany = c.normalizedCompany,
                        contactEmail = c.contactEmail,
                        careerUrl = c.careerUrl,
                        emailSource = EmailDiscoverySource.fromRaw(c.emailSource),
                    )
                }

                val combinedNote = listOfNotNull(
                    runResult.failoverNotes.joinToString(" · ").takeIf { it.isNotBlank() },
                    aiPlanNote.takeIf { it.isNotBlank() },
                    if (aiFilteredCount > 0) "$aiFilteredCount filtered by trained AI" else null,
                    enriched.creditSummary.note.takeIf { it.isNotBlank() },
                ).joinToString(" · ")

                val summary = enriched.creditSummary.copy(
                    jobsScraped = parsedLeads.size,
                    note = combinedNote,
                )
                _lastCreditSummary.value = summary
                repository.saveCampaignRun(
                    CampaignRun(
                        userId = currentUserId,
                        sourcePlatform = form.source.name,
                        jobTitles = form.jobTitles,
                        location = form.location,
                        experienceLevel = form.experienceLevel,
                        sortBy = form.sortBy.name,
                        scrapeLimit = form.scrapeLimit,
                        maxGoogleLookups = form.maxGoogleLookups,
                        maxEmailsCap = form.maxEmailsCap,
                        autoSendEnabled = form.autoSendEnabled,
                        jobsScraped = summary.jobsScraped,
                        emailsFoundFree = summary.emailsFoundFree,
                        googleLookupsUsed = summary.googleLookupsUsed,
                        careerPagesFound = summary.careerPagesFound,
                        status = "COMPLETED",
                        summaryNote = combinedNote,
                    )
                )

                val readyCount = allFinalLeads.count { it.statusEnum == LeadStatus.READY }
                val phoneCount = allFinalLeads.count { it.contactPhone.isNotBlank() }
                val linkCount = allFinalLeads.count { it.bestExternalLink.isNotBlank() }
                postSuccess(
                    "Scraped ${summary.jobsScraped} ${form.source.badgeLabel} · $readyCount ready emails · $phoneCount phones · $linkCount links"
                )

                if (form.autoSendEnabled && readyCount > 0) {
                    startCooldownQueue(maxEmailsCap = form.maxEmailsCap)
                }
            } finally {
                _isCampaignRunning.value = false
                _campaignProgressLabel.value = ""
            }
        }
    }

    fun loadLatestApifyRun(source: JobSourcePlatform = _campaignForm.value.source) {
        val accounts = secretBundle.value.apifyAccounts
        val prefs = preferences.value
        val actorId = when (source) {
            JobSourcePlatform.LINKEDIN_POSTS -> prefs.linkedinPostsActorId
            JobSourcePlatform.LINKEDIN_JOBS -> prefs.linkedinJobsActorId
            JobSourcePlatform.NAUKRI_JOBS -> prefs.naukriJobsActorId
            JobSourcePlatform.INDEED_JOBS -> prefs.indeedJobsActorId
            JobSourcePlatform.DIRECT_LOOKUP -> prefs.googleSearchActorId
        }
        viewModelScope.launch {
            _isCampaignRunning.value = true
            _campaignProgressLabel.value = "Loading latest ${source.label} Apify run..."
            try {
                val res = apifyService.loadLatestActorRun(accounts, actorId).getOrElse { err ->
                    postError(err.toFriendlyMessage("Could not load latest Apify run."))
                    return@launch
                }
                val rawLeads = res.items.take(40).map {
                    contactDiscovery.parseRawApifyItem(it, source, res.runId)
                }
                val enriched = contactDiscovery.enrichLeadsCreditEfficiently(
                    rawLeads = rawLeads,
                    existingLeads = leads.value,
                    existingCache = companyCache.value,
                    targetTitles = "",
                    targetExperience = "",
                    maxGoogleLookups = 0, // 0 extra Google credits when loading previous dataset
                    apifyAccounts = accounts,
                    googleActorId = prefs.googleSearchActorId,
                    sourceLabel = "${source.label} (Latest Run)",
                    applyRelevanceFilter = false,
                    onAccountOutOfCredits = { markApifyAccountOutOfCredits(it) },
                    onActiveAccountSwitched = { setActiveApifyAccount(it) },
                )
                enriched.leads.forEach { repository.addLead(it) }
                _lastCreditSummary.value = enriched.creditSummary
                postSuccess("Loaded ${enriched.leads.size} leads from latest Apify run (0 Google credits spent).")
            } finally {
                _isCampaignRunning.value = false
                _campaignProgressLabel.value = ""
            }
        }
    }

    // --- DIRECT COMPANY GOOGLE LOOKUP & FIND MISSING EMAILS ---

    fun runDirectCompanyLookup(rawCompaniesText: String, targetRole: String) {
        val companies = rawCompaniesText.split("\n", ",", ";")
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinctBy { ApifyNormalizer.normalizeCompanyName(it) }
        if (companies.isEmpty()) {
            postError("Paste at least one company name to search.")
            return
        }
        val role = targetRole.trim().ifBlank { _campaignForm.value.jobTitles.ifBlank { "Open Role" } }

        viewModelScope.launch {
            _isCampaignRunning.value = true
            _campaignProgressLabel.value = "Looking up ${companies.size} companies (cache-first, capped)..."
            try {
                val rawLeads = companies.map { company ->
                    JobLead(
                        jobTitle = role,
                        companyName = company,
                        normalizedCompany = ApifyNormalizer.normalizeCompanyName(company),
                        location = _campaignForm.value.location,
                        sourcePlatform = JobSourcePlatform.DIRECT_LOOKUP.name,
                        emailSource = EmailDiscoverySource.NONE.name,
                        status = LeadStatus.NO_EMAIL.name,
                    )
                }
                val latestBundle = secretStore.getBundle()
                val enriched = contactDiscovery.enrichLeadsCreditEfficiently(
                    rawLeads = rawLeads,
                    existingLeads = leads.value,
                    existingCache = companyCache.value,
                    targetTitles = "",
                    targetExperience = "",
                    maxGoogleLookups = _campaignForm.value.maxGoogleLookups.coerceAtLeast(companies.size).coerceAtMost(30),
                    apifyAccounts = latestBundle.apifyAccounts,
                    googleActorId = preferences.value.googleSearchActorId,
                    sourceLabel = "Direct Lookup",
                    applyRelevanceFilter = false,
                    extraApiKeys = latestBundle.extraApiKeys,
                    strictDuplicateGuard = preferences.value.strictDuplicateGuard,
                    onAccountOutOfCredits = { markApifyAccountOutOfCredits(it) },
                    onActiveAccountSwitched = { setActiveApifyAccount(it) },
                )
                enriched.leads.forEach { repository.addLead(it) }
                enriched.updatedCaches.forEach { c ->
                    repository.upsertCompanyCache(
                        companyName = c.companyName,
                        normalizedCompany = c.normalizedCompany,
                        contactEmail = c.contactEmail,
                        careerUrl = c.careerUrl,
                        emailSource = EmailDiscoverySource.fromRaw(c.emailSource),
                    )
                }
                _lastCreditSummary.value = enriched.creditSummary
                val found = enriched.leads.count { it.contactEmail.isNotBlank() }
                val careers = enriched.leads.count { it.contactEmail.isBlank() && it.careerUrl.isNotBlank() }
                postSuccess("Direct Lookup done: $found emails, $careers career pages (${enriched.creditSummary.googleLookupsUsed} Google lookups).")
            } finally {
                _isCampaignRunning.value = false
                _campaignProgressLabel.value = ""
            }
        }
    }

    fun findMissingEmailsForExistingLeads() {
        val missing = leads.value.filter {
            it.contactEmail.isBlank() &&
                it.companyName.isNotBlank() &&
                it.statusEnum in setOf(LeadStatus.NO_EMAIL, LeadStatus.CAREER_PAGE)
        }
        if (missing.isEmpty()) {
            postInfo("No leads with company names are missing emails. Add a company name inline on any lead first.")
            return
        }
        viewModelScope.launch {
            _isCampaignRunning.value = true
            _campaignProgressLabel.value = "Finding missing emails for ${missing.size} leads..."
            try {
                val latestBundle = secretStore.getBundle()
                val enriched = contactDiscovery.enrichLeadsCreditEfficiently(
                    rawLeads = missing,
                    existingLeads = leads.value,
                    existingCache = companyCache.value,
                    targetTitles = "",
                    targetExperience = "",
                    maxGoogleLookups = _campaignForm.value.maxGoogleLookups,
                    apifyAccounts = latestBundle.apifyAccounts,
                    googleActorId = preferences.value.googleSearchActorId,
                    sourceLabel = "Missing Email Finder",
                    applyRelevanceFilter = false,
                    extraApiKeys = latestBundle.extraApiKeys,
                    strictDuplicateGuard = preferences.value.strictDuplicateGuard,
                    onAccountOutOfCredits = { markApifyAccountOutOfCredits(it) },
                    onActiveAccountSwitched = { setActiveApifyAccount(it) },
                )
                var updatedCount = 0
                enriched.leads.forEach { lead ->
                    if (lead.id.isNotBlank() && (lead.contactEmail.isNotBlank() || lead.careerUrl.isNotBlank())) {
                        val fields = mutableMapOf<String, Any>(
                            "contactEmail" to lead.contactEmail,
                            "careerUrl" to lead.careerUrl,
                            "emailSource" to lead.emailSource,
                            "status" to lead.status,
                        )
                        repository.updateLeadFields(lead.id, fields)
                        updatedCount++
                    }
                }
                enriched.updatedCaches.forEach { c ->
                    repository.upsertCompanyCache(
                        companyName = c.companyName,
                        normalizedCompany = c.normalizedCompany,
                        contactEmail = c.contactEmail,
                        careerUrl = c.careerUrl,
                        emailSource = EmailDiscoverySource.fromRaw(c.emailSource),
                    )
                }
                _lastCreditSummary.value = enriched.creditSummary
                postSuccess("Updated $updatedCount leads · ${enriched.creditSummary.googleLookupsUsed}/${enriched.creditSummary.googleLookupCap} Google lookups used.")
            } finally {
                _isCampaignRunning.value = false
                _campaignProgressLabel.value = ""
            }
        }
    }

    fun updateLeadCompanyName(leadId: String, newCompany: String) {
        val clean = newCompany.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            repository.updateLeadFields(
                leadId,
                mapOf(
                    "companyName" to clean.take(200),
                    "normalizedCompany" to ApifyNormalizer.normalizeCompanyName(clean).take(200),
                )
            ).onSuccess {
                postSuccess("Updated company name to $clean.")
            }.onFailure { err ->
                postError(err.toFriendlyMessage("Could not update company name."))
            }
        }
    }

    fun skipLead(leadId: String) {
        viewModelScope.launch {
            repository.updateLeadFields(leadId, mapOf("status" to LeadStatus.SKIPPED.name))
                .onFailure { postError(it.toFriendlyMessage("Could not skip lead.")) }
        }
    }

    fun toggleManualApplied(lead: JobLead) {
        val next = if (lead.statusEnum == LeadStatus.APPLIED_MANUAL) LeadStatus.CAREER_PAGE else LeadStatus.APPLIED_MANUAL
        viewModelScope.launch {
            repository.updateLeadFields(lead.id, mapOf("status" to next.name))
                .onSuccess {
                    if (next == LeadStatus.APPLIED_MANUAL && lead.normalizedCompany.isNotBlank()) {
                        repository.upsertCompanyCache(
                            companyName = lead.companyName,
                            normalizedCompany = lead.normalizedCompany,
                            contactEmail = lead.contactEmail,
                            careerUrl = lead.careerUrl,
                            emailSource = lead.emailSourceEnum,
                            incrementEmailed = true,
                        )
                    }
                }
                .onFailure { postError(it.toFriendlyMessage("Could not update application status.")) }
        }
    }

    fun clearAllLeads() {
        viewModelScope.launch {
            repository.clearAllLeads()
                .onSuccess { count -> postSuccess("Cleared $count leads.") }
                .onFailure { postError(it.toFriendlyMessage("Could not clear leads.")) }
        }
    }

    // --- AI TAILORED OUTREACH DRAFTING & SENDING ---

    fun draftTailoredEmail(lead: JobLead, onResult: (String, String) -> Unit) {
        viewModelScope.launch {
            _isAiBusy.value = true
            val primaryResume = getDefaultResume()
            val provider = resolveProviderForTask(AiTaskType.OUTREACH_WRITER)
            aiService.generateTailoredOutreach(
                lead = lead,
                resume = primaryResume,
                prefs = preferences.value,
                selectedProvider = provider,
                training = aiTrainingProfile.value,
            )
                .onSuccess { draft ->
                    if (lead.id.isNotBlank()) {
                        repository.updateLeadFields(
                            lead.id,
                            mapOf("draftSubject" to draft.subject, "draftBody" to draft.body)
                        )
                    }
                    onResult(draft.subject, draft.body)
                }
                .onFailure { err ->
                    postError(err.toFriendlyMessage("Could not generate tailored email."))
                }
            _isAiBusy.value = false
        }
    }

    fun sendLeadEmailNow(
        lead: JobLead,
        toEmail: String,
        subject: String,
        body: String,
        attachDefaultResume: Boolean = true,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val res = performSendForLead(lead, toEmail, subject, body, attachDefaultResume)
            res.onSuccess {
                postSuccess("Sent application to ${lead.companyName.ifBlank { toEmail }}.")
                onComplete(true)
            }.onFailure { err ->
                postError(err.toFriendlyMessage("Failed to send email via Zoho Mail."))
                onComplete(false)
            }
        }
    }

    private suspend fun performSendForLead(
        lead: JobLead,
        toEmail: String,
        subject: String,
        body: String,
        attachDefaultResume: Boolean,
    ): Result<String> {
        val creds = secretStore.getBundle().zohoCredentials
        if (!creds.isReadyToSend) {
            return Result.failure(IllegalStateException("Connect Zoho Mail (OAuth2 or SMTP/IMAP) in Settings before sending."))
        }
        val resume = if (attachDefaultResume) getDefaultResume() else null
        val pdfBytes = resume?.let { PdfResumeExtractor.getResumeBytes(appContext, it.fileName, it.pdfBase64) }

        val sendResult = zohoMailService.sendEmail(
            creds = creds,
            toEmail = toEmail,
            subject = subject,
            bodyText = body,
            attachmentFileName = resume?.fileName,
            attachmentPdfBytes = pdfBytes,
            onCredentialsUpdated = { updated -> saveZohoCredentials(updated) },
        )

        return sendResult.onSuccess { msgId ->
            if (lead.id.isNotBlank()) {
                repository.updateLeadFields(
                    lead.id,
                    mapOf(
                        "contactEmail" to toEmail.trim(),
                        "draftSubject" to subject.take(300),
                        "draftBody" to body.take(15_000),
                        "sentMessageId" to msgId.take(300),
                        "status" to LeadStatus.SENT.name,
                    )
                )
            }
            if (lead.normalizedCompany.isNotBlank()) {
                repository.upsertCompanyCache(
                    companyName = lead.companyName,
                    normalizedCompany = lead.normalizedCompany,
                    contactEmail = toEmail.trim(),
                    careerUrl = lead.careerUrl,
                    emailSource = lead.emailSourceEnum,
                    incrementEmailed = true,
                )
            }
        }
    }

    // --- 5-MINUTE COOLDOWN AUTO-SENDER QUEUE ---

    fun toggleQueuePauseResume() {
        val state = _queueState.value
        if (!state.active) {
            val ready = leads.value.filter { it.statusEnum == LeadStatus.READY && it.contactEmail.isNotBlank() }
            if (ready.isEmpty()) {
                postInfo("No leads in Ready to Email queue yet.")
                return
            }
            startCooldownQueue(_campaignForm.value.maxEmailsCap)
        } else {
            _queueState.update {
                val nowPaused = !it.paused
                it.copy(
                    paused = nowPaused,
                    lastActionMessage = if (nowPaused) "Queue paused by user." else "Queue resumed — enforcing ${preferences.value.cooldownMinutes}-minute cooldown."
                )
            }
        }
    }

    fun startCooldownQueue(maxEmailsCap: Int = _campaignForm.value.maxEmailsCap) {
        queueJob?.cancel()
        queueJob = viewModelScope.launch {
            var sentInBatch = 0
            val cooldownSeconds = (preferences.value.cooldownMinutes.coerceAtLeast(1)) * 60

            _queueState.update {
                it.copy(
                    active = true,
                    paused = false,
                    lastActionMessage = "Auto-Sender active (${preferences.value.cooldownMinutes}-min spacing).",
                )
            }

            while (sentInBatch < maxEmailsCap) {
                while (_queueState.value.paused) {
                    delay(1_000L)
                }

                val readyList = leads.value.filter {
                    it.statusEnum == LeadStatus.READY && it.contactEmail.isNotBlank()
                }
                if (readyList.isEmpty()) {
                    _queueState.update {
                        it.copy(
                            active = false,
                            queuedCount = 0,
                            remainingCooldownSeconds = 0,
                            nextLeadTitle = "",
                            nextLeadCompany = "",
                            lastActionMessage = "Queue finished — $sentInBatch applications sent.",
                        )
                    }
                    return@launch
                }

                val nextLead = readyList.first()
                _queueState.update {
                    it.copy(
                        queuedCount = readyList.size,
                        nextLeadTitle = nextLead.jobTitle,
                        nextLeadCompany = nextLead.companyName,
                        lastActionMessage = "Drafting & sending to ${nextLead.companyName.ifBlank { nextLead.contactEmail }}...",
                    )
                }

                // Draft tailored cover letter if not drafted yet
                var subject = nextLead.draftSubject
                var body = nextLead.draftBody
                if (subject.isBlank() || body.isBlank()) {
                    val provider = resolveProviderForTask(AiTaskType.OUTREACH_WRITER)
                    val draft = aiService.generateTailoredOutreach(
                        lead = nextLead,
                        resume = getDefaultResume(),
                        prefs = preferences.value,
                        selectedProvider = provider,
                        training = aiTrainingProfile.value,
                    ).getOrNull()
                    if (draft != null) {
                        subject = draft.subject
                        body = draft.body
                    } else {
                        val senderName = preferences.value.senderFullName.ifBlank { "Applicant" }
                        subject = "Application for ${nextLead.jobTitle} — $senderName"
                        body = "Hi ${nextLead.contactName.ifBlank { "Hiring Team" }},\n\nI am applying for the ${nextLead.jobTitle} role at ${nextLead.companyName}. My resume is attached for your review.\n\n${preferences.value.senderSignature.ifBlank { "Best regards,\n$senderName" }}"
                    }
                }

                val sendRes = performSendForLead(nextLead, nextLead.contactEmail, subject, body, attachDefaultResume = true)
                if (sendRes.isFailure) {
                    val msg = sendRes.exceptionOrNull()?.toFriendlyMessage("Auto-send stopped.") ?: "Auto-send failed."
                    _queueState.update {
                        it.copy(active = false, paused = false, remainingCooldownSeconds = 0, lastActionMessage = msg)
                    }
                    postError(msg)
                    return@launch
                }

                sentInBatch++
                if (sentInBatch >= maxEmailsCap) break

                // Enforce strict 5-minute cooldown countdown between automated emails
                for (sec in cooldownSeconds downTo 1) {
                    while (_queueState.value.paused) {
                        delay(1_000L)
                    }
                    val remainingReady = leads.value.count { it.statusEnum == LeadStatus.READY && it.contactEmail.isNotBlank() }
                    if (remainingReady == 0) break
                    _queueState.update {
                        it.copy(
                            queuedCount = remainingReady,
                            remainingCooldownSeconds = sec,
                            lastActionMessage = "Cooldown active — protecting sender reputation.",
                        )
                    }
                    delay(1_000L)
                }
                _queueState.update { it.copy(remainingCooldownSeconds = 0) }
            }

            _queueState.update {
                it.copy(
                    active = false,
                    remainingCooldownSeconds = 0,
                    lastActionMessage = "Reached batch cap ($sentInBatch/$maxEmailsCap sent).",
                )
            }
        }
    }

    // --- LIVE ZOHO MAIL (FULL MAIL CLIENT: INBOX, SENT, STARRED, DRAFTS, CC/BCC, AI REPLY) ---

    fun selectMailFolder(folder: MailFolder) {
        _activeMailFolder.value = folder
    }

    fun refreshAllMail() {
        viewModelScope.launch {
            _isMailLoading.value = true
            _mailError.value = null
            val creds = secretStore.getBundle().zohoCredentials
            val starred = _starredMessageIds.value

            val inboxRes = zohoMailService.fetchMessages(
                creds = creds,
                sentFolder = false,
                onCredentialsUpdated = { saveZohoCredentials(it) },
            )
            inboxRes.onSuccess { msgs ->
                _inboxMessages.value = msgs.map { it.copy(starred = it.messageId in starred) }
            }.onFailure { err ->
                _mailError.value = err.toFriendlyMessage("Could not load Zoho Inbox.")
            }

            val sentRes = zohoMailService.fetchMessages(
                creds = secretStore.getBundle().zohoCredentials,
                sentFolder = true,
                onCredentialsUpdated = { saveZohoCredentials(it) },
            )
            sentRes.onSuccess { msgs ->
                _sentMessages.value = msgs.map { it.copy(starred = it.messageId in starred) }
            }.onFailure { err ->
                if (_mailError.value == null) {
                    _mailError.value = err.toFriendlyMessage("Could not load Zoho Sent mail.")
                }
            }

            _isMailLoading.value = false
        }
    }

    fun refreshMailbox(sentFolder: Boolean) {
        viewModelScope.launch {
            _isMailLoading.value = true
            _mailError.value = null
            val creds = secretStore.getBundle().zohoCredentials
            val starred = _starredMessageIds.value
            zohoMailService.fetchMessages(
                creds = creds,
                sentFolder = sentFolder,
                onCredentialsUpdated = { saveZohoCredentials(it) },
            ).onSuccess { msgs ->
                val mapped = msgs.map { it.copy(starred = it.messageId in starred) }
                if (sentFolder) _sentMessages.value = mapped else _inboxMessages.value = mapped
            }.onFailure { err ->
                _mailError.value = err.toFriendlyMessage("Could not load Zoho mailbox.")
            }
            _isMailLoading.value = false
        }
    }

    fun toggleStarMessage(messageId: String) {
        val nextStarred = _starredMessageIds.value.toMutableSet().apply {
            if (contains(messageId)) remove(messageId) else add(messageId)
        }
        _starredMessageIds.value = nextStarred
        _inboxMessages.update { list -> list.map { if (it.messageId == messageId) it.copy(starred = messageId in nextStarred) else it } }
        _sentMessages.update { list -> list.map { if (it.messageId == messageId) it.copy(starred = messageId in nextStarred) else it } }
    }

    fun toggleReadStatus(message: MailMessage) {
        val markAsRead = message.unread
        applyLocalReadStatus(message.messageId, unread = !markAsRead)
        viewModelScope.launch {
            val creds = secretStore.getBundle().zohoCredentials
            zohoMailService.markMessageReadStatus(creds, message, markAsRead) { saveZohoCredentials(it) }
                .onFailure {
                    // Revert if Zoho API rejected update
                    applyLocalReadStatus(message.messageId, unread = message.unread)
                }
        }
    }

    fun markMessageRead(message: MailMessage) {
        if (!message.unread) return
        applyLocalReadStatus(message.messageId, unread = false)
        viewModelScope.launch {
            val creds = secretStore.getBundle().zohoCredentials
            zohoMailService.markMessageReadStatus(creds, message, markAsRead = true) { saveZohoCredentials(it) }
        }
    }

    private fun applyLocalReadStatus(messageId: String, unread: Boolean) {
        _inboxMessages.update { list -> list.map { if (it.messageId == messageId) it.copy(unread = unread) else it } }
        _sentMessages.update { list -> list.map { if (it.messageId == messageId) it.copy(unread = unread) else it } }
    }

    fun deleteMailMessage(message: MailMessage, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val creds = secretStore.getBundle().zohoCredentials
            zohoMailService.deleteMessage(creds, message) { saveZohoCredentials(it) }
                .onSuccess {
                    _inboxMessages.update { list -> list.filterNot { it.messageId == message.messageId } }
                    _sentMessages.update { list -> list.filterNot { it.messageId == message.messageId } }
                    postInfo("Deleted message.")
                    onDeleted()
                }
                .onFailure { err ->
                    postError(err.toFriendlyMessage("Could not delete email."))
                }
        }
    }

    fun saveLocalDraft(draft: LocalMailDraft) {
        val id = draft.id.ifBlank { "draft_${UUID.randomUUID().toString().replace("-", "").take(10)}" }
        val updatedDraft = draft.copy(id = id, updatedAtMs = System.currentTimeMillis())
        _localDrafts.update { list ->
            listOf(updatedDraft) + list.filterNot { it.id == id }
        }
        postInfo("Saved draft.")
    }

    fun deleteLocalDraft(draftId: String) {
        _localDrafts.update { list -> list.filterNot { it.id == draftId } }
    }

    fun generateAiMailAssist(
        recipient: String,
        subject: String,
        incomingContext: String,
        instruction: String,
        onResult: (String, String) -> Unit,
    ) {
        viewModelScope.launch {
            _isAiBusy.value = true
            val provider = resolveProviderForTask(AiTaskType.MAIL_ASSISTANT)
            aiService.generateMailAssistantDraft(
                recipient = recipient,
                subject = subject,
                incomingContext = incomingContext,
                instruction = instruction,
                resume = getDefaultResume(),
                prefs = preferences.value,
                selectedProvider = provider,
                training = aiTrainingProfile.value,
            ).onSuccess { draft ->
                onResult(draft.subject, draft.body)
                postSuccess("AI drafted your email.")
            }.onFailure { err ->
                postError(err.toFriendlyMessage("AI email assistant failed."))
            }
            _isAiBusy.value = false
        }
    }

    fun syncRepliesAndBounces() {
        viewModelScope.launch {
            _isMailLoading.value = true
            _mailError.value = null
            val creds = secretStore.getBundle().zohoCredentials
            val starred = _starredMessageIds.value
            val res = zohoMailService.fetchMessages(
                creds = creds,
                sentFolder = false,
                onCredentialsUpdated = { saveZohoCredentials(it) },
            )
            res.onSuccess { msgs ->
                _inboxMessages.value = msgs.map { it.copy(starred = it.messageId in starred) }
                val matches = zohoMailService.detectRepliesAndBounces(msgs, leads.value)
                matches.forEach { m ->
                    repository.updateLeadFields(m.leadId, mapOf("status" to m.newStatus.name))
                }
                if (matches.isEmpty()) {
                    postInfo("Synced ${msgs.size} inbox threads — no new recruiter replies or bounces matched.")
                } else {
                    val replies = matches.count { it.newStatus == LeadStatus.REPLIED }
                    val bounces = matches.count { it.newStatus == LeadStatus.BOUNCED }
                    postSuccess("Synced replies: $replies recruiter replies, $bounces bounces updated.")
                }
            }.onFailure { err ->
                val msg = err.toFriendlyMessage("Reply sync failed.")
                _mailError.value = msg
                postError(msg)
            }
            _isMailLoading.value = false
        }
    }

    fun loadEmailBody(message: MailMessage, onLoaded: (String) -> Unit) {
        viewModelScope.launch {
            val creds = secretStore.getBundle().zohoCredentials
            zohoMailService.fetchMessageBody(creds, message) { saveZohoCredentials(it) }
                .onSuccess { onLoaded(it) }
                .onFailure { onLoaded(message.snippet.ifBlank { "Unable to load message body." }) }
        }
    }

    fun sendFullEmail(
        toEmail: String,
        ccEmail: String,
        bccEmail: String,
        subject: String,
        body: String,
        attachDefaultResume: Boolean,
        draftIdToRemove: String? = null,
        onComplete: (Boolean) -> Unit,
    ) {
        viewModelScope.launch {
            val creds = secretStore.getBundle().zohoCredentials
            val resume = if (attachDefaultResume) getDefaultResume() else null
            val pdfBytes = resume?.let { PdfResumeExtractor.getResumeBytes(appContext, it.fileName, it.pdfBase64) }
            zohoMailService.sendEmail(
                creds = creds,
                toEmail = toEmail,
                ccEmail = ccEmail,
                bccEmail = bccEmail,
                subject = subject,
                bodyText = body,
                attachmentFileName = resume?.fileName,
                attachmentPdfBytes = pdfBytes,
                onCredentialsUpdated = { saveZohoCredentials(it) },
            ).onSuccess {
                if (!draftIdToRemove.isNullOrBlank()) {
                    deleteLocalDraft(draftIdToRemove)
                }
                postSuccess("Email sent via Zoho Mail.")
                refreshMailbox(sentFolder = true)
                onComplete(true)
            }.onFailure { err ->
                postError(err.toFriendlyMessage("Failed to send email."))
                onComplete(false)
            }
        }
    }

    // --- MULTI-ACCOUNT APIFY POOL ---

    fun addApifyAccount(label: String, rawToken: String) {
        val cleaned = ApifyNormalizer.cleanToken(rawToken)
        if (cleaned.isBlank()) {
            postError("Paste a valid Apify API token.")
            return
        }
        viewModelScope.launch {
            val newId = "apify_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            var createdLabel = label.trim()
            secretStore.updateBundle { bundle ->
                val isFirst = bundle.apifyAccounts.isEmpty()
                val finalLabel = createdLabel.ifBlank { "Apify Account ${bundle.apifyAccounts.size + 1}" }
                createdLabel = finalLabel
                val account = ApifyAccount(
                    id = newId,
                    label = finalLabel,
                    token = cleaned,
                    active = isFirst,
                    outOfCredits = false,
                )
                bundle.copy(apifyAccounts = bundle.apifyAccounts + account)
            }
            postSuccess("Saved $createdLabel (encrypted permanently on device). Verifying credits...")
            testApifyAccount(newId)
        }
    }

    fun testApifyAccount(accountId: String) {
        viewModelScope.launch {
            _testingApifyId.value = accountId
            val target = secretStore.getBundle().apifyAccounts.firstOrNull { it.id == accountId } ?: run {
                _testingApifyId.value = null
                return@launch
            }
            val result = apifyService.testAccount(target.token)
            secretStore.updateBundle { current ->
                val updatedList = current.apifyAccounts.map { acc ->
                    if (acc.id == accountId) {
                        acc.copy(
                            outOfCredits = result.outOfCredits,
                            verifiedUsername = result.username.ifBlank { acc.verifiedUsername },
                            planName = result.planName.ifBlank { acc.planName },
                            remainingCreditsText = result.remainingCreditsText.ifBlank { result.message },
                        )
                    } else acc
                }
                current.copy(apifyAccounts = updatedList)
            }
            if (result.success) postSuccess(result.message) else postError(result.message)
            _testingApifyId.value = null
        }
    }

    fun setActiveApifyAccount(accountId: String) {
        viewModelScope.launch {
            secretStore.updateBundle { bundle ->
                val updated = bundle.apifyAccounts.map {
                    it.copy(
                        active = it.id == accountId,
                        outOfCredits = if (it.id == accountId) false else it.outOfCredits,
                    )
                }
                bundle.copy(apifyAccounts = updated)
            }
        }
    }

    private suspend fun markApifyAccountOutOfCredits(accountId: String) {
        secretStore.updateBundle { bundle ->
            val updated = bundle.apifyAccounts.map {
                if (it.id == accountId) it.copy(outOfCredits = true, active = false) else it
            }
            bundle.copy(apifyAccounts = updated)
        }
    }

    fun removeApifyAccount(accountId: String) {
        viewModelScope.launch {
            secretStore.updateBundle { bundle ->
                val remaining = bundle.apifyAccounts.filterNot { it.id == accountId }
                val fixed = if (remaining.isNotEmpty() && remaining.none { it.active }) {
                    remaining.mapIndexed { idx, acc -> acc.copy(active = idx == 0) }
                } else remaining
                bundle.copy(apifyAccounts = fixed)
            }
            postInfo("Removed Apify account.")
        }
    }

    // --- ZOHO MAIL CREDENTIALS & OAUTH ---

    fun buildZohoAuthorizeUrl(
        region: ZohoRegion,
        clientId: String,
        redirectUri: String = ZohoMailService.DEFAULT_SERVER_REDIRECT_URI,
    ): String = zohoMailService.buildOAuthAuthorizeUrl(region, clientId, redirectUri)

    fun saveZohoOAuthConfig(
        region: ZohoRegion,
        clientId: String,
        clientSecret: String,
        redirectUri: String,
    ) {
        viewModelScope.launch {
            val current = secretStore.getBundle().zohoCredentials
            val cleanClientId = ZohoMailService.cleanCredential(clientId)
            val cleanSecret = ZohoMailService.cleanCredential(clientSecret).ifBlank { current.clientSecret }
            val cleanRedirect = ZohoMailService.cleanCredential(redirectUri)
            val updated = current.copy(
                region = region.code,
                authMode = ZohoAuthMode.OAUTH.name,
                clientId = cleanClientId,
                clientSecret = cleanSecret,
                redirectUri = cleanRedirect,
            )
            saveZohoCredentials(updated)
            repository.savePreferences(
                preferences.value.copy(
                    zohoRegion = region.code,
                    zohoClientId = cleanClientId,
                    zohoAuthMode = ZohoAuthMode.OAUTH.name,
                )
            )
            postSuccess("Saved Zoho OAuth configuration (${region.label}).")
        }
    }

    fun exchangeZohoAuthCode(
        rawCodeOrUrl: String,
        overrideRegion: ZohoRegion? = null,
        overrideClientId: String? = null,
        overrideClientSecret: String? = null,
        overrideRedirectUri: String? = null,
    ) {
        val cleanInput = rawCodeOrUrl.trim()
        if (cleanInput.isBlank()) {
            postError("Paste the redirected Zoho URL or grant code first.")
            return
        }
        viewModelScope.launch {
            _isZohoTesting.value = true
            val current = secretStore.getBundle().zohoCredentials
            val effectiveRegion = overrideRegion ?: current.regionEnum
            val effectiveClientId = overrideClientId
                ?.let { ZohoMailService.cleanCredential(it) }
                ?.ifBlank { current.clientId }
                ?: current.clientId
            val effectiveClientSecret = overrideClientSecret
                ?.let { ZohoMailService.cleanCredential(it) }
                ?.ifBlank { current.clientSecret }
                ?: current.clientSecret
            val effectiveRedirectUri = overrideRedirectUri
                ?.let { ZohoMailService.cleanCredential(it) }
                ?: current.redirectUri

            if (effectiveClientId.isBlank() || effectiveClientSecret.isBlank()) {
                postError("Enter both Zoho Client ID and Client Secret before exchanging the code.")
                _isZohoTesting.value = false
                return@launch
            }

            // Persist any form edits immediately before exchanging so credentials stay in sync
            val staged = current.copy(
                region = effectiveRegion.code,
                authMode = ZohoAuthMode.OAUTH.name,
                clientId = effectiveClientId,
                clientSecret = effectiveClientSecret,
                redirectUri = effectiveRedirectUri,
            )
            saveZohoCredentials(staged)

            zohoMailService.exchangeAuthorizationCode(
                region = effectiveRegion,
                clientId = effectiveClientId,
                clientSecret = effectiveClientSecret,
                redirectUri = effectiveRedirectUri,
                rawCodeOrCallbackUrl = cleanInput,
            ).onSuccess { tokens ->
                val updated = staged.copy(
                    region = tokens.resolvedRegion.code,
                    redirectUri = tokens.resolvedRedirectUri,
                    accessToken = tokens.accessToken,
                    refreshToken = tokens.refreshToken.ifBlank { staged.refreshToken },
                    tokenExpiresAtEpochMs = tokens.expiresAtMs,
                    zohoAccountId = tokens.accountId,
                    accountEmail = tokens.accountEmail.ifBlank { staged.accountEmail },
                    connected = true,
                )
                saveZohoCredentials(updated)
                repository.savePreferences(
                    preferences.value.copy(
                        zohoRegion = tokens.resolvedRegion.code,
                        zohoClientId = effectiveClientId,
                        zohoAccountEmail = updated.accountEmail,
                        zohoAuthMode = ZohoAuthMode.OAUTH.name,
                    )
                )
                postSuccess("Zoho Mail connected (${updated.accountEmail} · .${tokens.resolvedRegion.code})!")
            }.onFailure { err ->
                postError(err.toFriendlyMessage("Zoho OAuth exchange failed."))
            }
            _isZohoTesting.value = false
        }
    }

    fun saveZohoSmtpImapConfig(
        region: ZohoRegion,
        email: String,
        appPassword: String,
        smtpHost: String,
        smtpPort: Int,
        imapHost: String,
        imapPort: Int,
    ) {
        viewModelScope.launch {
            val current = secretStore.getBundle().zohoCredentials
            val updated = current.copy(
                region = region.code,
                authMode = ZohoAuthMode.SMTP_IMAP.name,
                accountEmail = email.trim(),
                appPassword = appPassword.trim().ifBlank { current.appPassword },
                smtpHost = smtpHost.trim().ifBlank { region.defaultSmtpHost },
                smtpPort = smtpPort.coerceIn(1, 65535),
                imapHost = imapHost.trim().ifBlank { region.defaultImapHost },
                imapPort = imapPort.coerceIn(1, 65535),
                connected = email.isNotBlank() && (appPassword.isNotBlank() || current.appPassword.isNotBlank()),
            )
            saveZohoCredentials(updated)
            repository.savePreferences(
                preferences.value.copy(
                    zohoRegion = region.code,
                    zohoAccountEmail = email.trim(),
                    zohoAuthMode = ZohoAuthMode.SMTP_IMAP.name,
                )
            )
            postSuccess("Saved Zoho SMTP/IMAP credentials (encrypted locally).")
        }
    }

    fun testZohoConnection() {
        viewModelScope.launch {
            _isZohoTesting.value = true
            val creds = secretStore.getBundle().zohoCredentials
            zohoMailService.testConnection(creds) { saveZohoCredentials(it) }
                .onSuccess { msg -> postSuccess(msg) }
                .onFailure { err -> postError(err.toFriendlyMessage("Zoho connection test failed.")) }
            _isZohoTesting.value = false
        }
    }

    fun disconnectZoho() {
        viewModelScope.launch {
            val current = secretStore.getBundle().zohoCredentials
            saveZohoCredentials(
                current.copy(accessToken = "", refreshToken = "", connected = false)
            )
            _inboxMessages.value = emptyList()
            _sentMessages.value = emptyList()
            postInfo("Disconnected Zoho Mail session.")
        }
    }

    fun purgeZohoCredentials() {
        viewModelScope.launch {
            secretStore.purgeZohoCredentials()
            repository.savePreferences(
                preferences.value.copy(zohoClientId = "", zohoAccountEmail = "")
            )
            _inboxMessages.value = emptyList()
            _sentMessages.value = emptyList()
            postInfo("Purged all stored Zoho Mail tokens and credentials.")
        }
    }

    private suspend fun saveZohoCredentials(updated: ZohoCredentials) {
        secretStore.updateBundle { current ->
            current.copy(zohoCredentials = updated)
        }
    }

    // --- EXTRA API KEYS HUB (ENCRYPTED IN ANDROID KEYSTORE + CLOUD VAULT) ---

    fun saveExtraApiKeys(updated: ExtraApiKeys) {
        viewModelScope.launch {
            val cleaned = ExtraApiKeys(
                serperApiKey = ApifyNormalizer.cleanToken(updated.serperApiKey),
                googleCseApiKey = ApifyNormalizer.cleanToken(updated.googleCseApiKey),
                googleCseCx = updated.googleCseCx.trim(),
                hunterApiKey = ApifyNormalizer.cleanToken(updated.hunterApiKey),
                webhookUrl = updated.webhookUrl.trim(),
                webhookSecret = ApifyNormalizer.cleanToken(updated.webhookSecret),
            )
            secretStore.updateBundle { current ->
                current.copy(extraApiKeys = cleaned)
            }
            postSuccess("Encrypted & saved ${cleaned.configuredCount} integration keys locally.")
        }
    }

    fun clearExtraApiKeys() {
        viewModelScope.launch {
            secretStore.updateBundle { current ->
                current.copy(extraApiKeys = ExtraApiKeys())
            }
            postInfo("Cleared optional search, enrichment, and webhook API keys.")
        }
    }

    fun testSerperApiKey(rawKey: String) {
        viewModelScope.launch {
            _isExtraKeyTesting.value = true
            val keyToTest = ApifyNormalizer.cleanToken(rawKey).ifBlank { secretStore.getBundle().extraApiKeys.serperApiKey }
            contactDiscovery.testSerperApiKey(keyToTest)
                .onSuccess { postSuccess(it) }
                .onFailure { postError(it.toFriendlyMessage("Serper.dev test failed.")) }
            _isExtraKeyTesting.value = false
        }
    }

    fun testWebhookEndpoint(url: String, secret: String) {
        viewModelScope.launch {
            _isExtraKeyTesting.value = true
            val bundleKeys = secretStore.getBundle().extraApiKeys
            val targetUrl = url.trim().ifBlank { bundleKeys.webhookUrl }
            val targetSecret = ApifyNormalizer.cleanToken(secret).ifBlank { bundleKeys.webhookSecret }
            contactDiscovery.testWebhook(targetUrl, targetSecret)
                .onSuccess { postSuccess(it) }
                .onFailure { postError(it.toFriendlyMessage("Webhook ping failed.")) }
            _isExtraKeyTesting.value = false
        }
    }

    // --- RESUME VAULT ---

    fun importResumePdf(uri: Uri) {
        viewModelScope.launch {
            _isAiBusy.value = true
            val loaded = PdfResumeExtractor.readFromUri(appContext, uri).getOrElse { err ->
                postError(err.toFriendlyMessage("Could not read PDF file."))
                _isAiBusy.value = false
                return@launch
            }

            var candidateName = preferences.value.senderFullName.ifBlank { loaded.fileName.substringBeforeLast('.') }
            var summary = ""
            var skills = ApifyNormalizer.extractSkills(loaded.extractedText)

            if (loaded.extractedText.length > 40) {
                val provider = resolveProviderForTask(AiTaskType.RESUME_ANALYZER)
                aiService.extractResumeProfile(loaded.fileName, loaded.extractedText, selectedProvider = provider)
                    .onSuccess { profile ->
                        if (profile.candidateName.isNotBlank()) candidateName = profile.candidateName
                        summary = profile.summary
                        if (profile.skills.isNotEmpty()) skills = profile.skills
                    }
            }

            val isFirst = resumes.value.isEmpty()
            val record = ResumeRecord(
                userId = currentUserId,
                fileName = loaded.fileName,
                sizeBytes = loaded.bytes.size.toLong(),
                candidateName = candidateName,
                candidateSummary = summary,
                extractedSkills = skills,
                extractedText = loaded.extractedText,
                primaryResume = isFirst,
                pdfBase64 = loaded.base64ForCloud,
            )

            repository.addResume(record).onSuccess { newId ->
                if (isFirst) {
                    repository.savePreferences(preferences.value.copy(defaultResumeId = newId))
                }
                postSuccess("Uploaded ${loaded.fileName} (${skills.size} skills extracted).")
            }.onFailure { err ->
                postError(err.toFriendlyMessage("Failed to save resume."))
            }
            _isAiBusy.value = false
        }
    }

    fun selectPrimaryResume(resumeId: String) {
        viewModelScope.launch {
            repository.setPrimaryResume(resumeId, resumes.value).onSuccess {
                repository.savePreferences(preferences.value.copy(defaultResumeId = resumeId))
                postSuccess("Updated default outreach resume.")
            }.onFailure { err ->
                postError(err.toFriendlyMessage("Could not set default resume."))
            }
        }
    }

    fun deleteResume(resumeId: String) {
        viewModelScope.launch {
            repository.deleteResume(resumeId)
                .onSuccess { postInfo("Deleted resume from vault.") }
                .onFailure { postError(it.toFriendlyMessage("Could not delete resume.")) }
        }
    }

    fun getDefaultResume(): ResumeRecord? {
        val list = resumes.value
        val prefId = preferences.value.defaultResumeId
        return list.firstOrNull { it.id == prefId }
            ?: list.firstOrNull { it.primaryResume }
            ?: list.firstOrNull()
    }

    // --- CROSS-DEVICE ENCRYPTED VAULT (PBKDF2-SHA256 + AES-256-GCM) ---

    fun backupVaultToCloud(passphrase: String) {
        if (passphrase.length < 6) {
            postError("Use a Sync Passphrase of at least 6 characters.")
            return
        }
        viewModelScope.launch {
            _isVaultBusy.value = true
            try {
                val bundle = secretStore.getBundle()
                val plaintext = secretStore.exportPlaintextJson(bundle)
                val envelope = VaultCrypto.encrypt(plaintext, passphrase)
                val keyCount = bundle.apifyAccounts.size +
                    bundle.aiProviders.size +
                    (if (bundle.zohoCredentials.isReadyToSend || bundle.zohoCredentials.clientSecret.isNotBlank()) 1 else 0) +
                    bundle.extraApiKeys.configuredCount
                repository.saveEncryptedVault(envelope, keyCount)
                    .onSuccess { postSuccess("Encrypted & backed up $keyCount credentials (Apify, AI Studio, Zoho) with PBKDF2-SHA256 + AES-256-GCM.") }
                    .onFailure { err -> postError(err.toFriendlyMessage("Vault backup failed.")) }
            } catch (e: Exception) {
                postError(e.toFriendlyMessage("Encryption failed."))
            } finally {
                _isVaultBusy.value = false
            }
        }
    }

    fun restoreVaultFromCloud(passphrase: String) {
        if (passphrase.isBlank()) {
            postError("Enter your Sync Passphrase to decrypt your vault.")
            return
        }
        viewModelScope.launch {
            _isVaultBusy.value = true
            try {
                val cloudVault = repository.fetchEncryptedVault().getOrElse { err ->
                    postError(err.toFriendlyMessage("Could not download encrypted vault."))
                    return@launch
                }
                if (cloudVault == null || cloudVault.ciphertextB64.isBlank()) {
                    postInfo("No encrypted vault backup found in Firestore yet.")
                    return@launch
                }
                val envelope = VaultEnvelope(
                    version = cloudVault.version,
                    iterations = cloudVault.iterations,
                    saltB64 = cloudVault.saltB64,
                    ivB64 = cloudVault.ivB64,
                    ciphertextB64 = cloudVault.ciphertextB64,
                )
                val plaintext = try {
                    VaultCrypto.decrypt(envelope, passphrase)
                } catch (_: Exception) {
                    postError("Incorrect Sync Passphrase or corrupted vault blob.")
                    return@launch
                }
                val restored = secretStore.importPlaintextJson(plaintext)
                secretStore.saveBundle(restored)
                postSuccess("Restored ${restored.aiProviders.size} AI providers, ${restored.apifyAccounts.size} Apify accounts & Zoho keys!")
            } finally {
                _isVaultBusy.value = false
            }
        }
    }

    // --- MULTI-AI PROVIDER STUDIO & TASK ROUTER ---

    fun addAiProvider(
        label: String,
        providerType: AiProviderType,
        rawApiKey: String,
        modelName: String,
        baseUrl: String,
        systemPersona: String,
    ) {
        val cleanedKey = ApifyNormalizer.cleanToken(rawApiKey)
        if (cleanedKey.isBlank()) {
            postError("Paste a valid API key for ${providerType.label}.")
            return
        }
        viewModelScope.launch {
            val newId = "ai_${UUID.randomUUID().toString().replace("-", "").take(10)}"
            var createdLabel = label.trim()
            secretStore.updateBundle { bundle ->
                val finalLabel = createdLabel.ifBlank { "${providerType.label} #${bundle.aiProviders.size + 1}" }
                createdLabel = finalLabel
                val profile = AiProviderProfile(
                    id = newId,
                    label = finalLabel,
                    providerType = providerType.name,
                    apiKey = cleanedKey,
                    modelName = modelName.trim().ifBlank { providerType.defaultModel },
                    baseUrl = baseUrl.trim().ifBlank { providerType.defaultBaseUrl },
                    systemPersona = systemPersona.trim(),
                    enabled = true,
                )
                bundle.copy(aiProviders = bundle.aiProviders + profile)
            }
            postSuccess("Encrypted & saved $createdLabel. Testing live connection...")
            testAiProvider(newId)
        }
    }

    fun toggleAiProviderEnabled(providerId: String, enabled: Boolean) {
        viewModelScope.launch {
            secretStore.updateBundle { bundle ->
                val updated = bundle.aiProviders.map {
                    if (it.id == providerId) it.copy(enabled = enabled) else it
                }
                bundle.copy(aiProviders = updated)
            }
        }
    }

    fun testAiProvider(providerId: String) {
        viewModelScope.launch {
            _testingAiProviderId.value = providerId
            val target = secretStore.getBundle().aiProviders.firstOrNull { it.id == providerId } ?: run {
                _testingAiProviderId.value = null
                return@launch
            }
            aiService.testExternalProvider(target)
                .onSuccess { (reply, latencyMs) ->
                    secretStore.updateBundle { latest ->
                        val updated = latest.aiProviders.map { p ->
                            if (p.id == providerId) {
                                p.copy(
                                    lastVerifiedText = "Verified (${latencyMs}ms): $reply",
                                    lastLatencyMs = latencyMs,
                                )
                            } else p
                        }
                        latest.copy(aiProviders = updated)
                    }
                    postSuccess("${target.label} verified in ${latencyMs}ms!")
                }
                .onFailure { err ->
                    val msg = err.toFriendlyMessage("Verification failed.")
                    secretStore.updateBundle { latest ->
                        val updated = latest.aiProviders.map { p ->
                            if (p.id == providerId) p.copy(lastVerifiedText = "Error: $msg") else p
                        }
                        latest.copy(aiProviders = updated)
                    }
                    postError("${target.label}: $msg")
                }
            _testingAiProviderId.value = null
        }
    }

    fun removeAiProvider(providerId: String) {
        viewModelScope.launch {
            secretStore.updateBundle { bundle ->
                val remaining = bundle.aiProviders.filterNot { it.id == providerId }
                val cleanedRouting = bundle.aiTaskRouting.filterValues { it != providerId }
                bundle.copy(aiProviders = remaining, aiTaskRouting = cleanedRouting)
            }
            postInfo("Removed AI provider and reset any routes using it to Built-in Firebase AI.")
        }
    }

    fun assignAiTaskRoute(task: AiTaskType, providerId: String) {
        viewModelScope.launch {
            var resolvedEngineName = "Built-in Firebase AI Logic"
            secretStore.updateBundle { bundle ->
                val updatedRouting = bundle.aiTaskRouting.toMutableMap().apply {
                    this[task.name] = providerId
                }
                if (providerId != BUILT_IN_FIREBASE_AI_ID) {
                    resolvedEngineName = bundle.aiProviders.firstOrNull { it.id == providerId }?.label ?: "Selected AI"
                }
                bundle.copy(aiTaskRouting = updatedRouting)
            }
            postSuccess("${task.label} -> $resolvedEngineName")
        }
    }

    fun runAiPlaygroundTask(
        taskPrompt: String,
        roleContext: String,
        providerIdOverride: String? = null,
    ) {
        viewModelScope.launch {
            _isAiBusy.value = true
            val bundle = secretStore.getBundle()
            val effectiveProvider = when {
                providerIdOverride == BUILT_IN_FIREBASE_AI_ID -> null
                !providerIdOverride.isNullOrBlank() ->
                    bundle.aiProviders.firstOrNull { it.id == providerIdOverride && it.enabled }
                else -> resolveProviderForTask(AiTaskType.PLAYGROUND_RESEARCH)
            }
            aiService.runCustomAiTask(
                taskPrompt = taskPrompt,
                roleContext = roleContext,
                selectedProvider = effectiveProvider,
                resume = getDefaultResume(),
                prefs = preferences.value,
                training = aiTrainingProfile.value,
            ).onSuccess { (text, engineLabel) ->
                _playgroundOutput.value = text
                _playgroundProviderUsed.value = engineLabel
            }.onFailure { err ->
                postError(err.toFriendlyMessage("AI Studio task failed."))
            }
            _isAiBusy.value = false
        }
    }

    // --- AI TRAINER CHAT, MASTER INSTRUCTIONS & LEARNED MEMORY ---

    fun updateAiTrainingProfile(
        showSuccessToast: Boolean = true,
        transform: (AiTrainingProfile) -> AiTrainingProfile,
    ) {
        viewModelScope.launch {
            val updated = transform(aiTrainingProfile.value)
            repository.saveAiTrainingProfile(updated)
                .onSuccess {
                    if (showSuccessToast) postSuccess("Saved & synced AI Brain to Firestore.")
                }
                .onFailure { err ->
                    postError(err.toFriendlyMessage("Could not save AI training profile."))
                }
        }
    }

    fun addManualTrainedRule(rule: String) {
        val clean = rule.trim()
        if (clean.isBlank()) return
        updateAiTrainingProfile(showSuccessToast = true) { current ->
            val next = (listOf(clean.take(260)) + current.trainedRules).distinct().take(60)
            current.copy(trainedRules = next)
        }
    }

    fun removeTrainedRule(rule: String) {
        updateAiTrainingProfile(showSuccessToast = false) { current ->
            current.copy(trainedRules = current.trainedRules.filterNot { it == rule })
        }
        postInfo("Removed rule from AI memory.")
    }

    fun clearTrainerChat() {
        _trainerMessages.value = listOf(
            AiTrainerMessage(
                id = "welcome_${System.currentTimeMillis()}",
                fromUser = false,
                text = "Started a fresh training chat. Your saved Instructions, Resume, and ${aiTrainingProfile.value.trainedRules.size} learned rules are still active!",
                engineLabel = "RelayDesk AI Brain",
            )
        )
    }

    fun attachTrainerMedia(uri: Uri, isImage: Boolean) {
        if (_pendingTrainerAttachments.value.size >= 4) {
            postInfo("Attach up to 4 images or files per training message.")
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val mime = appContext.contentResolver.getType(uri).orEmpty().ifBlank {
                        if (isImage) "image/jpeg" else "application/octet-stream"
                    }
                    val displayName = PdfResumeExtractor.resolveDisplayName(appContext, uri)
                        .orEmpty()
                        .ifBlank { if (isImage) "screenshot.jpg" else "apify_data.txt" }
                    val rawBytes = readUriBoundedBytes(uri, MAX_TRAINER_ATTACHMENT_BYTES)
                        ?: throw IllegalArgumentException("Could not open selected file.")

                    val treatAsImage = isImage || mime.startsWith("image/", ignoreCase = true)
                    if (treatAsImage) {
                        val bmp = decodeScaledBitmap(rawBytes, maxDim = 1280)
                            ?: throw IllegalArgumentException("Unsupported image format.")
                        TrainerAttachment(
                            id = "att_${UUID.randomUUID().toString().replace("-", "").take(8)}",
                            displayName = displayName,
                            mimeType = mime,
                            isImage = true,
                            bitmap = bmp,
                            sizeBytes = rawBytes.size.toLong(),
                        )
                    } else {
                        val isPdf = mime.contains("pdf", ignoreCase = true) ||
                            displayName.endsWith(".pdf", ignoreCase = true) ||
                            (rawBytes.size >= 5 && String(rawBytes, 0, 5, Charsets.US_ASCII) == "%PDF-")
                        val extracted = if (isPdf) {
                            PdfResumeExtractor.extractReadableTextFromPdf(rawBytes)
                        } else {
                            String(rawBytes, Charsets.UTF_8)
                                .replace('\u0000', ' ')
                                .trim()
                                .take(18_000)
                        }
                        if (extracted.isBlank()) {
                            throw IllegalArgumentException("No readable text or JSON found inside $displayName.")
                        }
                        TrainerAttachment(
                            id = "att_${UUID.randomUUID().toString().replace("-", "").take(8)}",
                            displayName = displayName,
                            mimeType = mime,
                            isImage = false,
                            extractedText = extracted,
                            sizeBytes = rawBytes.size.toLong(),
                        )
                    }
                }
            }
            result.onSuccess { attachment ->
                _pendingTrainerAttachments.update { it + attachment }
                postInfo("Attached ${attachment.displayName} for AI training.")
            }.onFailure { err ->
                postError(err.toFriendlyMessage("Could not attach file."))
            }
        }
    }

    fun removePendingTrainerAttachment(attachmentId: String) {
        _pendingTrainerAttachments.update { list -> list.filterNot { it.id == attachmentId } }
    }

    private fun readUriBoundedBytes(uri: Uri, maxBytes: Int): ByteArray? {
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("File exceeds ${maxBytes / (1024 * 1024)} MB safety limit.")
                }
                out.write(buf, 0, read)
            }
            return out.toByteArray()
        }
        return null
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        val largest = maxOf(decoded.width, decoded.height)
        if (largest <= maxDim) return decoded
        val scale = maxDim.toFloat() / largest.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled != decoded) decoded.recycle()
        return scaled
    }

    fun sendTrainerChatMessage(
        messageText: String,
        providerIdOverride: String? = null,
    ) {
        val clean = messageText.trim()
        val attachments = _pendingTrainerAttachments.value
        if (clean.isBlank() && attachments.isEmpty()) return

        val attachmentNames = attachments.map { it.displayName }
        val userMsg = AiTrainerMessage(
            id = "usr_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            fromUser = true,
            text = clean.ifBlank { "Shared ${attachments.size} attachment(s) for AI & Apify training." },
            attachmentNames = attachmentNames,
        )
        val historyBefore = _trainerMessages.value
        _trainerMessages.value = historyBefore + userMsg
        _pendingTrainerAttachments.value = emptyList()

        viewModelScope.launch {
            _isAiBusy.value = true
            val bundle = secretStore.getBundle()
            val effectiveProvider = when {
                providerIdOverride == BUILT_IN_FIREBASE_AI_ID -> null
                !providerIdOverride.isNullOrBlank() ->
                    bundle.aiProviders.firstOrNull { it.id == providerIdOverride && it.enabled }
                else -> resolveProviderForTask(AiTaskType.PLAYGROUND_RESEARCH)
            }

            aiService.sendTrainingChatMessage(
                userMessage = clean,
                history = historyBefore,
                training = aiTrainingProfile.value,
                resume = getDefaultResume(),
                prefs = preferences.value,
                selectedProvider = effectiveProvider,
                attachments = attachments,
            ).onSuccess { result ->
                val aiMsg = AiTrainerMessage(
                    id = "ai_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    fromUser = false,
                    text = result.reply,
                    engineLabel = result.engineLabel,
                    learnedRules = result.learnedRules,
                )
                _trainerMessages.update { it + aiMsg }

                val hasUpdates = result.learnedRules.isNotEmpty() ||
                    result.apifyInstructionsUpdate.isNotBlank() ||
                    result.knowledgeUpdate.isNotBlank()
                if (hasUpdates) {
                    val current = aiTrainingProfile.value
                    val mergedRules = (result.learnedRules + current.trainedRules).distinct().take(60)
                    val mergedApifyPrompt = if (result.apifyInstructionsUpdate.isNotBlank()) {
                        listOf(current.jobFilterPrompt.trim(), result.apifyInstructionsUpdate.trim())
                            .filter { it.isNotBlank() }
                            .distinct()
                            .joinToString("\n\n")
                            .take(4000)
                    } else current.jobFilterPrompt
                    val mergedKnowledge = if (result.knowledgeUpdate.isNotBlank()) {
                        listOf(current.knowledgeBaseText.trim(), result.knowledgeUpdate.trim())
                            .filter { it.isNotBlank() }
                            .distinct()
                            .joinToString("\n\n")
                            .take(15_000)
                    } else current.knowledgeBaseText

                    repository.saveAiTrainingProfile(
                        current.copy(
                            trainedRules = mergedRules,
                            jobFilterPrompt = mergedApifyPrompt,
                            knowledgeBaseText = mergedKnowledge,
                        )
                    )
                    if (result.apifyInstructionsUpdate.isNotBlank()) {
                        postSuccess("Updated live Apify AI instructions & synced your AI Brain.")
                    }
                }
            }.onFailure { err ->
                val msg = err.toFriendlyMessage("AI Trainer could not respond.")
                postError(msg)
                _trainerMessages.update {
                    it + AiTrainerMessage(
                        id = "err_${UUID.randomUUID().toString().replace("-", "").take(8)}",
                        fromUser = false,
                        text = "Couldn't complete that turn: $msg",
                        engineLabel = "Error",
                    )
                }
            }
            _isAiBusy.value = false
        }
    }

    // --- APIFY MCP ACTIONS ---

    fun connectApifyMcp(
        endpointUrl: String = _mcpEndpointUrl.value,
        toolsFilter: String = _mcpToolsFilter.value,
    ) {
        val cleanEndpoint = endpointUrl.trim().ifBlank { ApifyMcpClient.DEFAULT_MCP_ENDPOINT }
        val cleanTools = toolsFilter.trim()
        _mcpEndpointUrl.value = cleanEndpoint
        _mcpToolsFilter.value = cleanTools

        viewModelScope.launch {
            _isMcpBusy.value = true
            val accounts = secretBundle.value.apifyAccounts
            mcpClient.connectAndListTools(
                accounts = accounts,
                rawEndpointUrl = cleanEndpoint,
                toolsFilter = cleanTools,
                onAccountOutOfCredits = { accId -> markApifyAccountOutOfCredits(accId) },
                onActiveAccountSwitched = { accId -> setActiveApifyAccount(accId) },
            ).onSuccess { conn ->
                _mcpSessionId.value = conn.sessionId
                _mcpTools.value = conn.tools
                _mcpAccountLabel.value = conn.accountLabel
                postSuccess("Apify MCP connected (${conn.accountLabel}) · ${conn.tools.size} tools ready.")
            }.onFailure { err ->
                postError(err.toFriendlyMessage("Could not connect to Apify MCP."))
            }
            _isMcpBusy.value = false
        }
    }

    fun runApifyMcpTool(toolName: String, argumentsJsonText: String) {
        val cleanTool = toolName.trim()
        if (cleanTool.isBlank()) {
            postError("Select an Apify MCP tool first.")
            return
        }
        val argsJson = runCatching {
            val raw = argumentsJsonText.trim().ifBlank { "{}" }
            JSONObject(raw)
        }.getOrElse {
            postError("Tool arguments must be valid JSON (e.g. {\"search\": \"linkedin scraper\"}).")
            return
        }

        viewModelScope.launch {
            _isMcpBusy.value = true
            val accounts = secretBundle.value.apifyAccounts
            mcpClient.callTool(
                accounts = accounts,
                rawEndpointUrl = _mcpEndpointUrl.value,
                toolsFilter = _mcpToolsFilter.value,
                sessionId = _mcpSessionId.value,
                toolName = cleanTool,
                arguments = argsJson,
                onAccountOutOfCredits = { accId -> markApifyAccountOutOfCredits(accId) },
                onActiveAccountSwitched = { accId -> setActiveApifyAccount(accId) },
            ).onSuccess { result ->
                _mcpLastToolName.value = result.toolName
                _mcpOutput.value = result.outputText
                if (!result.updatedSessionId.isNullOrBlank()) {
                    _mcpSessionId.value = result.updatedSessionId
                }
                if (result.accountLabel.isNotBlank()) {
                    _mcpAccountLabel.value = result.accountLabel
                }
                if (result.isError) {
                    postError("MCP tool ${result.toolName} reported an error.")
                } else {
                    postSuccess("Ran ${result.toolName} via Apify MCP.")
                }
            }.onFailure { err ->
                postError(err.toFriendlyMessage("Apify MCP tool call failed."))
            }
            _isMcpBusy.value = false
        }
    }

    fun askAiToRunApifyMcp(
        goal: String,
        providerIdOverride: String? = null,
    ) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isBlank()) {
            postError("Enter a goal for the AI MCP Agent (e.g. \"Find LinkedIn jobs scraper actors\").")
            return
        }

        viewModelScope.launch {
            _isMcpBusy.value = true
            _isAiBusy.value = true
            try {
                val accounts = secretBundle.value.apifyAccounts
                var availableTools = _mcpTools.value
                if (availableTools.isEmpty()) {
                    val conn = mcpClient.connectAndListTools(
                        accounts = accounts,
                        rawEndpointUrl = _mcpEndpointUrl.value,
                        toolsFilter = _mcpToolsFilter.value,
                        onAccountOutOfCredits = { accId -> markApifyAccountOutOfCredits(accId) },
                        onActiveAccountSwitched = { accId -> setActiveApifyAccount(accId) },
                    ).getOrElse { err ->
                        postError(err.toFriendlyMessage("Could not connect to Apify MCP."))
                        return@launch
                    }
                    _mcpSessionId.value = conn.sessionId
                    _mcpTools.value = conn.tools
                    _mcpAccountLabel.value = conn.accountLabel
                    availableTools = conn.tools
                }

                val bundle = secretStore.getBundle()
                val effectiveProvider = when {
                    providerIdOverride == BUILT_IN_FIREBASE_AI_ID -> null
                    !providerIdOverride.isNullOrBlank() ->
                        bundle.aiProviders.firstOrNull { it.id == providerIdOverride && it.enabled }
                    else -> resolveProviderForTask(AiTaskType.PLAYGROUND_RESEARCH)
                }

                val plan = aiService.planMcpToolCall(
                    goal = cleanGoal,
                    tools = availableTools,
                    form = _campaignForm.value,
                    training = aiTrainingProfile.value,
                    resume = getDefaultResume(),
                    selectedProvider = effectiveProvider,
                ).getOrElse { err ->
                    postError(err.toFriendlyMessage("AI could not plan an MCP tool call."))
                    return@launch
                }

                val argsObj = runCatching { JSONObject(plan.argumentsJson) }.getOrDefault(JSONObject())
                val callResult = mcpClient.callTool(
                    accounts = accounts,
                    rawEndpointUrl = _mcpEndpointUrl.value,
                    toolsFilter = _mcpToolsFilter.value,
                    sessionId = _mcpSessionId.value,
                    toolName = plan.toolName,
                    arguments = argsObj,
                    onAccountOutOfCredits = { accId -> markApifyAccountOutOfCredits(accId) },
                    onActiveAccountSwitched = { accId -> setActiveApifyAccount(accId) },
                ).getOrElse { err ->
                    postError(err.toFriendlyMessage("AI planned ${plan.toolName}, but MCP call failed."))
                    return@launch
                }

                _mcpLastToolName.value = callResult.toolName
                val header = buildString {
                    appendLine("AI Plan: ${plan.toolName}")
                    if (plan.rationale.isNotBlank()) appendLine("Why: ${plan.rationale}")
                    appendLine("Args: ${argsObj.toString()}")
                    appendLine("--- MCP Output ---")
                    append(callResult.outputText)
                }
                _mcpOutput.value = header
                if (!callResult.updatedSessionId.isNullOrBlank()) {
                    _mcpSessionId.value = callResult.updatedSessionId
                }
                postSuccess("AI executed ${callResult.toolName} via Apify MCP.")
            } finally {
                _isAiBusy.value = false
                _isMcpBusy.value = false
            }
        }
    }

    fun clearMcpOutput() {
        _mcpOutput.value = ""
        _mcpLastToolName.value = ""
    }

    fun importMcpOutputAsLeads() {
        val raw = _mcpOutput.value
        val items = mcpClient.extractStructuredItems(raw)
        if (items.isEmpty()) {
            postInfo("No structured job/post items found in the latest MCP output to import.")
            return
        }
        viewModelScope.launch {
            var imported = 0
            val existingUrls = leads.value.mapNotNull { it.jobUrl.trim().takeIf { u -> u.isNotBlank() } }.toSet()
            val runTag = "mcp_${System.currentTimeMillis().toString().takeLast(6)}"
            items.take(50).forEach { json ->
                val lead = contactDiscovery.parseRawApifyItem(
                    item = json,
                    source = _campaignForm.value.source,
                    apifyRunId = runTag,
                )
                val isDupUrl = lead.jobUrl.isNotBlank() && lead.jobUrl.trim() in existingUrls
                if (!isDupUrl && (lead.jobTitle.isNotBlank() || lead.companyName.isNotBlank())) {
                    repository.addLead(lead)
                    imported++
                }
            }
            if (imported > 0) {
                postSuccess("Imported $imported leads from Apify MCP output into your Leads tab!")
            } else {
                postInfo("Matched items were already in your Leads tab or lacked role/company fields.")
            }
        }
    }

    // --- METRIC HELPERS ---

    fun countSentToday(allLeads: List<JobLead>): Int {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfDayMs = cal.timeInMillis
        return allLeads.count { lead ->
            lead.statusEnum in setOf(LeadStatus.SENT, LeadStatus.REPLIED, LeadStatus.APPLIED_MANUAL) &&
                (lead.updatedAt?.toDate()?.time ?: 0L) >= startOfDayMs
        }
    }

    private fun unwrapOrRethrow(error: Throwable, streamName: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Stream error on $streamName", firestoreError ?: error)
    }

    override fun onCleared() {
        super.onCleared()
        queueJob?.cancel()
    }

    private companion object {
        const val TAG = "RelayDeskVM"
        const val STOP_TIMEOUT_MS = 5_000L
        const val MAX_TRAINER_ATTACHMENT_BYTES = 15 * 1024 * 1024
    }
}
