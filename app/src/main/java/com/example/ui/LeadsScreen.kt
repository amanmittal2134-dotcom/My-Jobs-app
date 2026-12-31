package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CampaignFormState
import com.example.data.EmailDiscoverySource
import com.example.data.JobLead
import com.example.data.JobSourcePlatform
import com.example.data.KanbanStage
import com.example.data.LeadStatus
import com.example.data.OutreachQueueState
import com.example.data.ResumeRecord
import com.example.data.SortOption
import com.example.engine.ApifyNormalizer
import com.example.engine.DiscoveryLeadFilter
import com.example.engine.DiscoveryProgressStats
import com.example.engine.EmailDiscoveryMode
import com.example.engine.EmailValidationStatus
import com.example.engine.SalaryAnalyticsEngine
import com.example.security.NetworkSecurityValidator
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RelayCard
import com.example.ui.theme.RelayTonalButton
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

private enum class ExperienceBandFilter(val label: String) {
    ALL("Any Exp"),
    FRESHER("Fresher / 0-1 yr"),
    MID("1-3 yrs"),
    SENIOR("3+ yrs"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeadsScreen(
    leads: List<JobLead>,
    defaultResume: ResumeRecord?,
    queueState: OutreachQueueState,
    cooldownMinutes: Int,
    campaignForm: CampaignFormState,
    isBusy: Boolean,
    isAiBusy: Boolean,
    discoveryProgress: DiscoveryProgressStats = DiscoveryProgressStats(),
    isDiscoveryRunning: Boolean = false,
    pendingResumeCount: Int = 0,
    onToggleQueuePause: () -> Unit,
    onLaunchBoardScrape: (JobSourcePlatform) -> Unit,
    onDirectCompanyLookup: (String, String) -> Unit,
    onFindMissingEmails: (Boolean, Boolean, Boolean, Set<String>?) -> Unit = { _, _, _, _ -> },
    onCancelDiscovery: () -> Unit = {},
    onResumeDiscovery: () -> Unit = {},
    onRetrySingleLead: (JobLead) -> Unit = {},
    onApproveContact: (String) -> Unit = {},
    onRejectContact: (String) -> Unit = {},
    onApproveApplication: (String) -> Unit = {},
    onRejectApplication: (String) -> Unit = {},
    onReprocessDataset: () -> Unit = {},
    onUpdateDiscoveryMode: (EmailDiscoveryMode) -> Unit = {},
    onUpdateManualContact: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onLoadLatestRun: () -> Unit,
    onClearLeads: () -> Unit,
    onUpdateCompanyName: (String, String) -> Unit,
    onSkipLead: (String) -> Unit,
    onToggleManualApplied: (JobLead) -> Unit,
    onMoveLeadStage: (JobLead, KanbanStage, String?) -> Unit,
    onUpdateLeadStageNotes: (String, String) -> Unit,
    onDraftTailoredEmail: (JobLead, (String, String) -> Unit) -> Unit,
    onOpenCoverLetterStudio: (JobLead) -> Unit = {},
    onSendLeadEmail: (JobLead, String, String, String, Boolean, (Boolean) -> Unit) -> Unit,
    onNotifyMessage: (Boolean, String) -> Unit = { _, _ -> },
    requestedSection: Int? = null,
    sectionRequestVersion: Int = 0,
    onJumpToScraper: () -> Unit = {},
) {
    val context = LocalContext.current
    val tokens = LocalDesignTokens.current
    // 0 = Auto-Send Mails, 1 = Phone Numbers, 2 = Links & Forms, 3 = All, 4 = Kanban Board, 5 = Salary Chart
    var selectedSection by remember { mutableIntStateOf(0) }
    LaunchedEffect(sectionRequestVersion) {
        if (sectionRequestVersion > 0 && requestedSection != null) {
            selectedSection = requestedSection
        }
    }
    var searchQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(SortOption.TOP_MATCH) }
    var experienceFilter by remember { mutableStateOf(ExperienceBandFilter.ALL) }
    var platformFilter by remember { mutableStateOf<JobSourcePlatform?>(null) }
    var statusFilter by remember { mutableStateOf<LeadStatus?>(null) }
    var discoveryFilter by remember { mutableStateOf(DiscoveryLeadFilter.ALL) }

    var showFiltersAndTools by remember { mutableStateOf(false) }
    var showDirectLookupDialog by remember { mutableStateOf(false) }
    var showFindMissingDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var inspectingLead by remember { mutableStateOf<JobLead?>(null) }
    var sendingLead by remember { mutableStateOf<JobLead?>(null) }
    var emailSourceLead by remember { mutableStateOf<JobLead?>(null) }
    var editingContactLead by remember { mutableStateOf<JobLead?>(null) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedLeadIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val readyLeads = remember(leads) {
        leads.filter { it.statusEnum == LeadStatus.READY && it.contactEmail.isNotBlank() }
    }
    val phoneLeads = remember(leads) {
        leads.filter { it.contactPhone.isNotBlank() }
    }
    val linkLeads = remember(leads) {
        leads.filter { it.bestExternalLink.isNotBlank() }
    }
    val missingEmailCount = remember(leads) {
        leads.count { !it.manualContactEdited && it.contactEmail.isBlank() && it.statusEnum in setOf(LeadStatus.NO_EMAIL, LeadStatus.CAREER_PAGE) }
    }
    val failedDiscoveryCount = remember(leads) {
        leads.count { it.discoveryFailed && it.contactEmail.isBlank() }
    }
    val salaryLeadsCount = remember(leads) {
        leads.count { SalaryAnalyticsEngine.parseOfferedSalary(it) != null }
    }

    val visibleLeads = remember(
        leads,
        readyLeads,
        phoneLeads,
        linkLeads,
        selectedSection,
        searchQuery,
        sortOption,
        experienceFilter,
        platformFilter,
        statusFilter,
        discoveryFilter,
    ) {
        val base = when {
            discoveryFilter != DiscoveryLeadFilter.ALL && selectedSection in 0..3 -> leads
            selectedSection == 0 -> readyLeads
            selectedSection == 1 -> phoneLeads
            selectedSection == 2 -> linkLeads
            else -> if (statusFilter != null) leads.filter { it.statusEnum == statusFilter } else leads
        }
        val q = searchQuery.trim().lowercase()
        val filtered = base.filter { lead ->
            val matchesQuery = q.isBlank() ||
                q in lead.jobTitle.lowercase() ||
                q in lead.companyName.lowercase() ||
                q in lead.contactEmail.lowercase() ||
                q in lead.contactPhone.lowercase() ||
                q in lead.location.lowercase() ||
                q in lead.bestExternalLink.lowercase()
            val matchesPlatform = platformFilter == null || lead.platformEnum == platformFilter
            val matchesExp = matchesExperienceBand(lead, experienceFilter)
            val matchesDiscovery = when (discoveryFilter) {
                DiscoveryLeadFilter.ALL -> true
                DiscoveryLeadFilter.WITH_EMAILS -> lead.contactEmail.isNotBlank()
                DiscoveryLeadFilter.WITHOUT_EMAILS -> lead.contactEmail.isBlank()
                DiscoveryLeadFilter.DIRECT_RECRUITMENT -> lead.contactEmail.isNotBlank() &&
                    (lead.emailSourceEnum == EmailDiscoverySource.TEXT || lead.emailSourceEnum == EmailDiscoverySource.EXTERNAL_JOB_PAGE || lead.emailConfidenceScore >= 90)
                DiscoveryLeadFilter.VERIFIED_EMAILS -> lead.validationStatusEnum == EmailValidationStatus.VERIFIED_BY_PROVIDER
                DiscoveryLeadFilter.CAREERS_PAGE -> lead.careerUrl.isNotBlank() || lead.companyWebsite.isNotBlank()
                DiscoveryLeadFilter.READY_TO_APPLY -> lead.contactEmail.isNotBlank() || lead.bestExternalLink.isNotBlank()
                DiscoveryLeadFilter.DISCOVERY_FAILED -> lead.discoveryFailed
            }
            matchesQuery && matchesPlatform && matchesExp && matchesDiscovery
        }
        when (sortOption) {
            SortOption.TOP_MATCH, SortOption.BOTH -> filtered.sortedWith(
                compareByDescending<JobLead> { it.aiMatchScore }
                    .thenByDescending { it.emailConfidenceScore }
                    .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
            )
            SortOption.DATE -> filtered.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
    }

    fun openSafeUrl(url: String) {
        if (NetworkSecurityValidator.isSafeBrowserUrl(url)) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())))
            }
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun dialPhoneNumber(phone: String) {
        val sanitized = phone.filter { it.isDigit() || it == '+' }
        if (sanitized.length >= 7) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$sanitized")))
            }
        }
    }

    val activeFilterCount = (if (experienceFilter != ExperienceBandFilter.ALL) 1 else 0) +
        (if (platformFilter != null) 1 else 0) +
        (if (statusFilter != null) 1 else 0) +
        (if (discoveryFilter != DiscoveryLeadFilter.ALL) 1 else 0) +
        (if (sortOption != SortOption.TOP_MATCH) 1 else 0)

    Column(modifier = Modifier.fillMaxSize()) {
        // Primary Section Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val sectionTabs = listOf(
                Triple("Auto-Send Mails (${readyLeads.size})", Icons.Default.Email, 0),
                Triple("Kanban (${leads.size})", Icons.Default.ViewWeek, 4),
                Triple("Salaries ($salaryLeadsCount)", Icons.Default.BarChart, 5),
                Triple("Phone Numbers (${phoneLeads.size})", Icons.Default.Phone, 1),
                Triple("Links & Forms (${linkLeads.size})", Icons.Default.Link, 2),
                Triple("All (${leads.size})", Icons.Default.WorkOutline, 3),
            )
            sectionTabs.forEach { (label, icon, idx) ->
                FilterChip(
                    selected = selectedSection == idx,
                    onClick = { selectedSection = idx },
                    shape = tokens.chipShape,
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("leads_tab_$idx"),
                )
            }
        }

        // Clean Search + Collapsible Filters & Tools toggle (keeps top area calm and spacious)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search roles, companies, emails...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("leads_search_input"),
            )
            FilterChip(
                selected = showFiltersAndTools || activeFilterCount > 0,
                onClick = { showFiltersAndTools = !showFiltersAndTools },
                shape = tokens.chipShape,
                label = {
                    Text(
                        if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Tools",
                        maxLines = 1,
                    )
                },
                modifier = Modifier.testTag("leads_toggle_filters_chip"),
            )
        }

        // Collapsible Filters & Utility Actions
        AnimatedVisibility(visible = showFiltersAndTools) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(SortOption.TOP_MATCH, SortOption.DATE).forEach { opt ->
                        FilterChip(
                            selected = sortOption == opt,
                            onClick = { sortOption = opt },
                            shape = tokens.chipShape,
                            label = { Text(opt.label) },
                            modifier = Modifier.testTag("leads_sort_${opt.name.lowercase()}"),
                        )
                    }
                    ExperienceBandFilter.entries.forEach { exp ->
                        FilterChip(
                            selected = experienceFilter == exp,
                            onClick = { experienceFilter = exp },
                            shape = tokens.chipShape,
                            label = { Text(exp.label) },
                            modifier = Modifier.testTag("leads_exp_${exp.name.lowercase()}"),
                        )
                    }
                    FilterChip(
                        selected = platformFilter == null,
                        onClick = { platformFilter = null },
                        shape = tokens.chipShape,
                        label = { Text("All Boards") },
                    )
                    listOf(
                        JobSourcePlatform.NAUKRI_JOBS,
                        JobSourcePlatform.INDEED_JOBS,
                        JobSourcePlatform.LINKEDIN_JOBS,
                        JobSourcePlatform.LINKEDIN_POSTS,
                    ).forEach { platform ->
                        FilterChip(
                            selected = platformFilter == platform,
                            onClick = { platformFilter = if (platformFilter == platform) null else platform },
                            shape = tokens.chipShape,
                            label = { Text(platform.badgeLabel) },
                        )
                    }
                }

                // Phase 9: 7 Recruitment Email Discovery Filters
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DiscoveryLeadFilter.entries.forEach { df ->
                        FilterChip(
                            selected = discoveryFilter == df,
                            onClick = { discoveryFilter = if (discoveryFilter == df) DiscoveryLeadFilter.ALL else df },
                            shape = tokens.chipShape,
                            label = { Text(df.label, maxLines = 1) },
                            modifier = Modifier.testTag("leads_discovery_filter_${df.name.lowercase()}"),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AssistChip(
                        onClick = { showFindMissingDialog = true },
                        enabled = !isBusy && !isDiscoveryRunning,
                        label = {
                            Text(
                                if (selectedLeadIds.isNotEmpty()) "Find Emails (${selectedLeadIds.size})"
                                else "Find Missing Emails ($missingEmailCount)"
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.FindInPage, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("find_missing_emails_chip"),
                    )
                    AssistChip(
                        onClick = {
                            multiSelectMode = !multiSelectMode
                            if (!multiSelectMode) selectedLeadIds = emptySet()
                        },
                        label = { Text(if (multiSelectMode) "Done Selecting (${selectedLeadIds.size})" else "Select Leads") },
                        leadingIcon = { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("toggle_multiselect_chip"),
                    )
                    AssistChip(
                        onClick = { showDirectLookupDialog = true },
                        enabled = !isBusy,
                        label = { Text("Direct Lookup") },
                        leadingIcon = { Icon(Icons.Default.TravelExplore, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("direct_company_lookup_chip"),
                    )
                    AssistChip(
                        onClick = onLoadLatestRun,
                        enabled = !isBusy,
                        label = { Text("Load Latest Run") },
                        leadingIcon = { Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("load_latest_run_chip"),
                    )
                    if (leads.isNotEmpty()) {
                        AssistChip(
                            onClick = { showClearConfirm = true },
                            enabled = !isBusy,
                            label = { Text("Clear Leads") },
                            leadingIcon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("clear_leads_chip"),
                        )
                    }
                }

                if (selectedSection == 3) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text("Any Status") },
                        )
                        LeadStatus.entries.forEach { st ->
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) null else st },
                                label = { Text(st.label) },
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Kanban Board vs Salary Analytics vs List Body
        if (selectedSection == 4) {
            LeadsKanbanBoard(
                leads = visibleLeads,
                allWorkspaceLeads = leads,
                onInspectLead = { inspectingLead = it },
                onMoveStage = onMoveLeadStage,
                onSaveNotes = onUpdateLeadStageNotes,
                onSendNow = { sendingLead = it },
                onOpenCoverLetterStudio = onOpenCoverLetterStudio,
                onOpenUrl = ::openSafeUrl,
                onDialPhone = ::dialPhoneNumber,
                onNotifyMessage = onNotifyMessage,
            )
        } else if (selectedSection == 5) {
            SalaryAnalyticsPanel(
                leads = visibleLeads,
                onInspectLead = { inspectingLead = it },
                onJumpToScraper = onJumpToScraper,
            )
        } else {
            // Scrollable Section Body with generous whitespace
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Live Multi-Stage Discovery Telemetry & Cancel/Resume Banner
                if (isDiscoveryRunning || discoveryProgress.totalScraped > 0 || pendingResumeCount > 0) {
                    item(key = "live_discovery_progress_banner") {
                        LiveDiscoveryProgressCard(
                            stats = discoveryProgress,
                            isRunning = isDiscoveryRunning,
                            pendingResumeCount = pendingResumeCount,
                            onCancel = onCancelDiscovery,
                            onResume = onResumeDiscovery,
                        )
                    }
                }

                // Section 0 Header: Auto-Send Mails Queue Controller
                if (selectedSection == 0) {
                    item(key = "auto_send_queue_header") {
                        AutoSendQueueBannerCard(
                            queueState = queueState,
                            readyCount = readyLeads.size,
                            cooldownMinutes = cooldownMinutes,
                            onTogglePauseResume = onToggleQueuePause,
                        )
                    }
                }

                // Section 2 Header: Direct Naukri & Indeed Job Links + One-Tap Scrape Card
                if (selectedSection == 2) {
                    item(key = "naukri_indeed_direct_links") {
                        NaukriIndeedLinksCard(
                            form = campaignForm,
                            activeSort = sortOption,
                            isBusy = isBusy,
                            onOpenUrl = ::openSafeUrl,
                            onCopyUrl = ::copyToClipboard,
                            onScrapeBoard = onLaunchBoardScrape,
                        )
                    }
                }

                if (visibleLeads.isEmpty()) {
                    item(key = "empty_section_state") {
                        EmptyStateCard(
                            icon = when (selectedSection) {
                                0 -> Icons.Default.Email
                                1 -> Icons.Default.Phone
                                2 -> Icons.Default.Link
                                else -> Icons.Default.WorkOutline
                            },
                            title = when (selectedSection) {
                                0 -> "No leads ready to auto-send yet"
                                1 -> "No recruiter phone numbers scraped yet"
                                2 -> "No external forms, forums, or career links yet"
                                else -> "No scraped leads match these filters"
                            },
                            subtitle = when (selectedSection) {
                                0 -> "Launch a Naukri, Indeed, or LinkedIn campaign to collect recruiter emails and start auto-sending."
                                1 -> "Phone and WhatsApp numbers found inside job posts & descriptions appear here automatically for 1-tap calling."
                                2 -> "Use the live Naukri & Indeed links above or scrape jobs to gather Google Forms, forums, and company career links."
                                else -> "Adjust your Job Profile, Experience, or Board filters, or run a fresh scrape."
                            },
                        )
                    }
                } else {
                    items(
                        items = visibleLeads,
                        key = { it.id.ifBlank { "${it.jobTitle}_${it.companyName}_${it.contactPhone}" } },
                        contentType = { "lead_card" },
                    ) { lead ->
                        val isSelected = lead.id in selectedLeadIds
                        LeadCard(
                            lead = lead,
                            sectionIndex = selectedSection,
                            multiSelectMode = multiSelectMode,
                            isSelected = isSelected,
                            onToggleSelect = {
                                selectedLeadIds = if (isSelected) selectedLeadIds - lead.id else selectedLeadIds + lead.id
                            },
                            onInspect = { inspectingLead = lead },
                            onSendNow = { sendingLead = lead },
                            onOpenCoverLetter = { onOpenCoverLetterStudio(lead) },
                            onSkip = { onSkipLead(lead.id) },
                            onDialPhone = { phone -> dialPhoneNumber(phone) },
                            onCopyText = { label, value ->
                                copyToClipboard(label, value)
                                onNotifyMessage(true, "Copied $label")
                            },
                            onOpenExternalUrl = { url -> openSafeUrl(url) },
                            onToggleManualApplied = { onToggleManualApplied(lead) },
                            onSaveInlineCompany = { comp -> onUpdateCompanyName(lead.id, comp) },
                            onRetryDiscovery = { onRetrySingleLead(lead) },
                            onViewEmailSource = { emailSourceLead = lead },
                        )
                    }
                }
            }
        }
    }

    // Direct Company Google Lookup Modal
    if (showDirectLookupDialog) {
        DirectCompanyLookupDialog(
            onDismiss = { showDirectLookupDialog = false },
            onSubmit = { companies, role ->
                showDirectLookupDialog = false
                onDirectCompanyLookup(companies, role)
            }
        )
    }

    // Clear Leads Confirmation
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear all scraped leads?") },
            text = { Text("This deletes ${leads.size} leads from your workspace. Your cached company contacts remain saved for 0-credit reuse.") },
            confirmButton = {
                Button(onClick = {
                    showClearConfirm = false
                    onClearLeads()
                }) { Text("Clear All") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }

    // Job Detail Preview Bottom Sheet
    inspectingLead?.let { activeLead ->
        val liveLead = leads.firstOrNull { it.id == activeLead.id } ?: activeLead
        ModalBottomSheet(onDismissRequest = { inspectingLead = null }) {
            LeadDetailSheetContent(
                lead = liveLead,
                onOpenUrl = ::openSafeUrl,
                onDialPhone = ::dialPhoneNumber,
                onMoveStage = { targetStage ->
                    onMoveLeadStage(liveLead, targetStage, null)
                },
                onOpenCoverLetter = {
                    inspectingLead = null
                    onOpenCoverLetterStudio(liveLead)
                },
                onPrepareSend = {
                    inspectingLead = null
                    sendingLead = liveLead
                },
                onViewSource = { emailSourceLead = liveLead },
                onEditContact = { editingContactLead = liveLead },
                onRetryDiscovery = {
                    inspectingLead = null
                    onRetrySingleLead(liveLead)
                },
                onApproveContact = { onApproveContact(liveLead.id) },
                onRejectContact = { onRejectContact(liveLead.id) },
                onApproveApplication = { onApproveApplication(liveLead.id) },
                onRejectApplication = { onRejectApplication(liveLead.id) },
            )
        }
    }

    // Send Now / AI Email Draft & Edit Modal
    sendingLead?.let { lead ->
        SendLeadEmailModal(
            lead = lead,
            defaultResume = defaultResume,
            isAiBusy = isAiBusy,
            onDismiss = { sendingLead = null },
            onDraftWithAi = { callback -> onDraftTailoredEmail(lead, callback) },
            onOpenFullStudio = {
                sendingLead = null
                onOpenCoverLetterStudio(lead)
            },
            onSend = { to, subject, body, attach ->
                onSendLeadEmail(lead, to, subject, body, attach) { ok ->
                    if (ok) sendingLead = null
                }
            }
        )
    }

    // Phase 8: Find Missing Emails Dialog
    if (showFindMissingDialog) {
        FindMissingEmailsDialog(
            currentMode = campaignForm.discoveryMode,
            missingCount = missingEmailCount,
            failedCount = failedDiscoveryCount,
            selectedCount = selectedLeadIds.size,
            pendingResumeCount = pendingResumeCount,
            onDismiss = { showFindMissingDialog = false },
            onSelectMode = onUpdateDiscoveryMode,
            onRunMissing = { retryFailed, refreshExpired, forceRefresh, onlySelected ->
                val targetIds = if (onlySelected) selectedLeadIds else null
                onFindMissingEmails(retryFailed, refreshExpired, forceRefresh, targetIds)
                if (onlySelected) {
                    multiSelectMode = false
                    selectedLeadIds = emptySet()
                }
            },
            onReprocessDataset = onReprocessDataset,
            onResume = onResumeDiscovery,
        )
    }

    // Phase 9: View Email Source Details Dialog
    emailSourceLead?.let { srcLead ->
        EmailSourceInfoDialog(
            lead = srcLead,
            onDismiss = { emailSourceLead = null },
            onOpenUrl = ::openSafeUrl,
            onCopy = { label, value ->
                copyToClipboard(label, value)
                onNotifyMessage(true, "Copied $label")
            },
            onRetryDiscovery = { onRetrySingleLead(srcLead) },
        )
    }

    // Manual Contact Editor (Protected from automated overwrites)
    editingContactLead?.let { editLead ->
        EditManualContactDialog(
            lead = editLead,
            onDismiss = { editingContactLead = null },
            onSave = { email, company, website ->
                onUpdateManualContact(editLead.id, email, company, website)
            },
        )
    }
}

private fun matchesExperienceBand(lead: JobLead, band: ExperienceBandFilter): Boolean {
    if (band == ExperienceBandFilter.ALL) return true
    val text = "${lead.experience} ${lead.jobTitle}".lowercase()
    val years = Regex("""(\d+)""").find(lead.experience)?.groupValues?.getOrNull(1)?.toIntOrNull()
    return when (band) {
        ExperienceBandFilter.ALL -> true
        ExperienceBandFilter.FRESHER -> "fresher" in text || "intern" in text || "entry" in text || (years != null && years <= 1)
        ExperienceBandFilter.MID -> (years != null && years in 1..3) || "1-2" in text || "1-3" in text || "2-3" in text
        ExperienceBandFilter.SENIOR -> (years != null && years >= 3) || "senior" in text || "lead" in text || "staff" in text
    }
}

@Composable
private fun AutoSendQueueBannerCard(
    queueState: OutreachQueueState,
    readyCount: Int,
    cooldownMinutes: Int,
    onTogglePauseResume: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val minutes = queueState.remainingCooldownSeconds / 60
    val seconds = queueState.remainingCooldownSeconds % 60
    val formattedTimer = "%02d:%02d".format(minutes, seconds)

    RelayCard(
        highlighted = queueState.active && !queueState.paused,
        verticalSpacing = 8.dp,
        modifier = Modifier.testTag("leads_auto_send_banner"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = "Auto-send queue",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text(
                        text = "Auto-Send Mails Queue (${cooldownMinutes}m spacing)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (queueState.active) {
                            if (queueState.paused) "Paused · $readyCount ready" else "Next mail in $formattedTimer · ${queueState.nextLeadCompany}"
                        } else {
                            "$readyCount ready leads · AI tailors + attaches PDF resume"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            RelayTonalButton(
                onClick = onTogglePauseResume,
                modifier = Modifier.testTag("leads_queue_toggle_button"),
            ) {
                Icon(
                    imageVector = if (queueState.active && !queueState.paused) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    when {
                        !queueState.active -> "Auto-Send"
                        queueState.paused -> "Resume"
                        else -> "Pause"
                    }
                )
            }
        }
        if (queueState.remainingCooldownSeconds > 0) {
            val totalSecs = (cooldownMinutes * 60).coerceAtLeast(1)
            val progress = 1f - (queueState.remainingCooldownSeconds.toFloat() / totalSecs.toFloat())
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(tokens.chipShape),
            )
        }
    }
}

@Composable
private fun NaukriIndeedLinksCard(
    form: CampaignFormState,
    activeSort: SortOption,
    isBusy: Boolean,
    onOpenUrl: (String) -> Unit,
    onCopyUrl: (String, String) -> Unit,
    onScrapeBoard: (JobSourcePlatform) -> Unit,
) {
    val profile = form.jobTitles.ifBlank { "UI/UX Designer" }
    val location = form.location.ifBlank { "India" }
    val experience = form.experienceLevel.ifBlank { "1-2 years" }
    val naukriUrl = remember(profile, location, experience, activeSort) {
        ApifyNormalizer.buildNaukriSearchUrl(profile, location, experience, activeSort)
    }
    val indeedUrl = remember(profile, location, activeSort) {
        ApifyNormalizer.buildIndeedSearchUrl(profile, location, activeSort)
    }

    RelayCard(
        verticalSpacing = 10.dp,
        modifier = Modifier.testTag("naukri_indeed_links_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Live Naukri & Indeed Job Links",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "$profile · $location · $experience · ${activeSort.label} · ${form.scrapeLimit} scrape cap",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Naukri Row
        DirectBoardLinkRow(
            boardName = "Naukri Jobs",
            url = naukriUrl,
            isBusy = isBusy,
            openTag = "open_naukri_link_button",
            scrapeTag = "scrape_naukri_button",
            onOpen = { onOpenUrl(naukriUrl) },
            onCopy = { onCopyUrl("Naukri Jobs URL", naukriUrl) },
            onScrape = { onScrapeBoard(JobSourcePlatform.NAUKRI_JOBS) },
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Indeed Row
        DirectBoardLinkRow(
            boardName = "Indeed Jobs",
            url = indeedUrl,
            isBusy = isBusy,
            openTag = "open_indeed_link_button",
            scrapeTag = "scrape_indeed_button",
            onOpen = { onOpenUrl(indeedUrl) },
            onCopy = { onCopyUrl("Indeed Jobs URL", indeedUrl) },
            onScrape = { onScrapeBoard(JobSourcePlatform.INDEED_JOBS) },
        )
    }
}

@Composable
private fun DirectBoardLinkRow(
    boardName: String,
    url: String,
    isBusy: Boolean,
    openTag: String,
    scrapeTag: String,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onScrape: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(boardName, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy $boardName link", modifier = Modifier.size(18.dp))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onOpen,
                modifier = Modifier
                    .weight(1f)
                    .testTag(openTag),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text("Open Link", maxLines = 1)
            }
            FilledTonalButton(
                onClick = onScrape,
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .testTag(scrapeTag),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(if (isBusy) "Scraping..." else "Scrape $boardName", maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeadCard(
    lead: JobLead,
    sectionIndex: Int,
    multiSelectMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onInspect: () -> Unit,
    onSendNow: () -> Unit,
    onOpenCoverLetter: () -> Unit,
    onSkip: () -> Unit,
    onDialPhone: (String) -> Unit,
    onCopyText: (String, String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onToggleManualApplied: () -> Unit,
    onSaveInlineCompany: (String) -> Unit,
    onRetryDiscovery: () -> Unit = {},
    onViewEmailSource: () -> Unit = {},
) {
    val tokens = LocalDesignTokens.current
    var editingCompany by remember(lead.id) { mutableStateOf(false) }
    var inlineCompany by remember(lead.id, lead.companyName) { mutableStateOf(lead.companyName) }
    val bestLink = lead.bestExternalLink
    val linkKind = remember(bestLink) { if (bestLink.isNotBlank()) ApifyNormalizer.classifyLinkKind(bestLink) else "" }

    Surface(
        onClick = onInspect,
        shape = tokens.cardShape,
        color = if (tokens.useTonalCards) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
        border = if (tokens.cardBorderWidth > 0.dp) {
            BorderStroke(tokens.cardBorderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.cardBorderAlpha))
        } else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lead_card_${lead.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top badge row: Source Platform + AI Match Score + Link Kind / Email Discovery + Status
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BadgePill(
                    text = lead.platformEnum.badgeLabel,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (lead.aiMatchScore > 0) {
                    val scoreColor = when {
                        lead.aiMatchScore >= 75 -> SemanticSuccess
                        lead.aiMatchScore >= 50 -> SemanticInfo
                        else -> SemanticWarning
                    }
                    BadgePill(
                        text = "${lead.aiMatchScore}% Match",
                        containerColor = scoreColor.copy(alpha = 0.14f),
                        contentColor = scoreColor,
                    )
                }
                if (sectionIndex == 2 && linkKind.isNotBlank()) {
                    BadgePill(
                        text = linkKind,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                } else if (lead.emailSourceEnum != EmailDiscoverySource.NONE) {
                    BadgePill(
                        text = lead.emailSourceEnum.label,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                val statusColor = when (lead.statusEnum) {
                    LeadStatus.READY -> MaterialTheme.colorScheme.primary
                    LeadStatus.SENT, LeadStatus.REPLIED, LeadStatus.APPLIED_MANUAL, LeadStatus.OFFER -> SemanticSuccess
                    LeadStatus.CAREER_PAGE -> SemanticInfo
                    LeadStatus.INTERVIEWING -> SemanticWarning
                    LeadStatus.BOUNCED, LeadStatus.REJECTED -> SemanticDanger
                    else -> SemanticWarning
                }
                BadgePill(
                    text = lead.statusEnum.label,
                    containerColor = statusColor.copy(alpha = 0.14f),
                    contentColor = statusColor,
                )
                val salaryBadgeText = remember(lead.id, lead.salaryText, lead.jobDescription) {
                    lead.salaryText.ifBlank { SalaryAnalyticsEngine.parseOfferedSalary(lead)?.rawDisplay.orEmpty() }
                }
                if (salaryBadgeText.isNotBlank()) {
                    BadgePill(
                        text = salaryBadgeText,
                        containerColor = SemanticSuccess.copy(alpha = 0.14f),
                        contentColor = SemanticSuccess,
                    )
                }
            }

            // Title & Company
            Text(
                text = lead.jobTitle.ifBlank { "Untitled Role" },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (editingCompany) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = inlineCompany,
                        onValueChange = { inlineCompany = it },
                        label = { Text("Company Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        onSaveInlineCompany(inlineCompany)
                        editingCompany = false
                    }) {
                        Icon(Icons.Default.Check, contentDescription = "Save company")
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = buildString {
                            append(lead.companyName.ifBlank { "Missing Company Name" })
                            if (lead.location.isNotBlank()) append(" · ${lead.location}")
                            if (lead.experience.isNotBlank()) append(" · ${lead.experience}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (lead.companyName.isBlank()) SemanticWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (lead.companyName.isBlank() || lead.contactEmail.isBlank()) {
                        IconButton(
                            onClick = { editingCompany = true },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit company name",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // Validation status + Confidence score badge
            if (lead.contactEmail.isNotBlank() || lead.discoveryFailed) {
                val valStatus = lead.validationStatusEnum
                val valColor = when (valStatus) {
                    EmailValidationStatus.VERIFIED_BY_PROVIDER -> SemanticSuccess
                    EmailValidationStatus.PUBLICLY_LISTED, EmailValidationStatus.DOMAIN_VALID -> SemanticInfo
                    EmailValidationStatus.INVALID -> SemanticDanger
                    else -> if (lead.discoveryFailed) SemanticDanger else SemanticWarning
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BadgePill(
                        text = if (lead.discoveryFailed && lead.contactEmail.isBlank()) "Discovery Failed" else valStatus.label,
                        containerColor = valColor.copy(alpha = 0.13f),
                        contentColor = valColor,
                    )
                    if (lead.emailConfidenceScore > 0) {
                        BadgePill(
                            text = "Score ${lead.emailConfidenceScore}",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (lead.manualContactEdited) {
                        BadgePill(
                            text = "Locked",
                            containerColor = SemanticWarning.copy(alpha = 0.15f),
                            contentColor = SemanticWarning,
                        )
                    }
                    if (lead.contactNeedsReview) {
                        BadgePill(
                            text = "Review",
                            containerColor = SemanticWarning.copy(alpha = 0.18f),
                            contentColor = SemanticWarning,
                        )
                    }
                    if (lead.contactApprovalEnum == com.example.engine.ApprovalStatus.APPROVED) {
                        BadgePill(
                            text = "Contact ✓",
                            containerColor = SemanticSuccess.copy(alpha = 0.14f),
                            contentColor = SemanticSuccess,
                        )
                    }
                    if (lead.applicationApprovalEnum == com.example.engine.ApprovalStatus.APPROVED) {
                        BadgePill(
                            text = "App ✓",
                            containerColor = SemanticSuccess.copy(alpha = 0.18f),
                            contentColor = SemanticSuccess,
                        )
                    }
                }
            }

            // Contact Email / Phone / External Link Highlights + Last Checked Date
            if (lead.contactEmail.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = lead.contactEmail,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onCopyText("Email", lead.contactEmail) }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy email", modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = onViewEmailSource) {
                            Icon(Icons.Default.FindInPage, contentDescription = "View email source", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            if (lead.companyWebsite.isNotBlank() || lead.lastEmailCheckedAtMs > 0L) {
                val checked = remember(lead.lastEmailCheckedAtMs) { formatCheckedDate(lead.lastEmailCheckedAtMs) }
                Text(
                    text = buildString {
                        if (lead.companyWebsite.isNotBlank()) append(lead.companyWebsite.removePrefix("https://").removePrefix("http://"))
                        if (lead.companyWebsite.isNotBlank() && checked.isNotBlank()) append(" · ")
                        if (checked.isNotBlank()) append("Checked $checked")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (multiSelectMode) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
                    Text(
                        text = if (isSelected) "Selected for batch discovery" else "Select for discovery",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (lead.contactEmail.isBlank() && sectionIndex != 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onRetryDiscovery,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("find_email_button_${lead.id}"),
                    ) {
                        Icon(Icons.Default.FindInPage, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (lead.discoveryFailed) "Retry Discovery" else "Find Email", maxLines = 1)
                    }
                    if (lead.careerUrl.isNotBlank()) {
                        TextButton(onClick = { onOpenExternalUrl(lead.careerUrl) }) {
                            Text("Open Careers", maxLines = 1)
                        }
                    }
                }
            }
            if (lead.contactPhone.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Default.Phone, contentDescription = null, tint = SemanticSuccess, modifier = Modifier.size(15.dp))
                    Text(
                        text = lead.contactPhone,
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                        color = SemanticSuccess,
                    )
                }
            }
            if (sectionIndex == 2 && bestLink.isNotBlank()) {
                Text(
                    text = bestLink,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (lead.detectedSkills.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    lead.detectedSkills.take(4).forEach { skill ->
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Text(
                                text = skill,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            // Section-Specific Action Buttons
            when {
                sectionIndex == 1 && lead.contactPhone.isNotBlank() -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onDialPhone(lead.contactPhone) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("call_phone_button_${lead.id}"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Call / Dial")
                        }
                        FilledTonalButton(
                            onClick = { onCopyText("Recruiter Phone", lead.contactPhone) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy")
                        }
                    }
                }
                sectionIndex == 2 && bestLink.isNotBlank() -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onOpenExternalUrl(bestLink) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open $linkKind", maxLines = 1)
                        }
                        IconButton(onClick = { onCopyText(linkKind, bestLink) }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy link", modifier = Modifier.size(18.dp))
                        }
                        val applied = lead.statusEnum == LeadStatus.APPLIED_MANUAL
                        FilledTonalButton(
                            onClick = onToggleManualApplied,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = if (applied) Icons.Default.Check else Icons.Default.Language,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (applied) "Applied" else "Mark")
                        }
                    }
                }
                lead.contactEmail.isNotBlank() && lead.statusEnum == LeadStatus.READY -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Button(
                            onClick = onSendNow,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("send_now_button_${lead.id}"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Send", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onOpenCoverLetter,
                            modifier = Modifier.testTag("lead_ai_cover_${lead.id}"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("AI Cover", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onSkip,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text("Skip")
                        }
                    }
                }
                bestLink.isNotBlank() -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onOpenExternalUrl(bestLink) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Open $linkKind", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onOpenCoverLetter,
                            modifier = Modifier.testTag("lead_ai_cover_${lead.id}"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("AI Cover", maxLines = 1)
                        }
                        if (lead.contactPhone.isNotBlank()) {
                            FilledTonalButton(
                                onClick = { onDialPhone(lead.contactPhone) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onOpenCoverLetter,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lead_ai_cover_${lead.id}"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Draft AI Cover Letter")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectCompanyLookupDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String) -> Unit,
) {
    var companiesText by remember { mutableStateOf("") }
    var targetRole by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Direct Company Google Lookup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste one or more company names (one per line or comma-separated). RelayDesk checks your local cache first (0 credits), then runs 1 targeted snippet query per missing company.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = targetRole,
                    onValueChange = { targetRole = it },
                    label = { Text("Target Role") },
                    placeholder = { Text("UI/UX Designer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = companiesText,
                    onValueChange = { companiesText = it },
                    label = { Text("Company Names") },
                    placeholder = { Text("Razorpay\nCRED\nSwiggy") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_lookup_companies_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(companiesText, targetRole) },
                enabled = companiesText.isNotBlank(),
                modifier = Modifier.testTag("direct_lookup_submit_button"),
            ) {
                Text("Find Contacts")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeadDetailSheetContent(
    lead: JobLead,
    onOpenUrl: (String) -> Unit,
    onDialPhone: (String) -> Unit,
    onMoveStage: (KanbanStage) -> Unit,
    onOpenCoverLetter: () -> Unit,
    onPrepareSend: () -> Unit,
    onViewSource: () -> Unit = {},
    onEditContact: () -> Unit = {},
    onRetryDiscovery: () -> Unit = {},
    onApproveContact: () -> Unit = {},
    onRejectContact: () -> Unit = {},
    onApproveApplication: () -> Unit = {},
    onRejectApplication: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = lead.jobTitle, style = MaterialTheme.typography.headlineSmall)
        Text(
            text = buildString {
                append(lead.companyName.ifBlank { "Company TBD" })
                append(" · ")
                append(lead.location.ifBlank { "Location not listed" })
                if (lead.experience.isNotBlank()) append(" · ${lead.experience}")
                val sal = lead.salaryText.ifBlank { SalaryAnalyticsEngine.parseOfferedSalary(lead)?.rawDisplay.orEmpty() }
                if (sal.isNotBlank()) append(" · $sal")
                if (lead.aiMatchScore > 0) append(" · ${lead.aiMatchScore}% AI Match")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("Application Stage", style = MaterialTheme.typography.labelMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            KanbanStage.entries.forEach { stage ->
                FilterChip(
                    selected = lead.kanbanStage == stage,
                    onClick = { onMoveStage(stage) },
                    label = { Text(stage.title) },
                )
            }
        }
        if (lead.stageNotes.isNotBlank()) {
            Text(
                text = "Notes: ${lead.stageNotes}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val humanHistory = remember(lead.id, lead.stageHistory, lead.stageNotes, lead.status) {
            com.example.engine.KanbanCsvExporter.formatHumanHistory(lead)
        }
        if (humanHistory.isNotBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Application History", style = MaterialTheme.typography.labelMedium)
                Text(
                    text = humanHistory.replace(" ; ", "\n• ").let { "• $it" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (lead.contactEmail.isNotBlank()) {
            Text(
                text = "Email: ${lead.contactName.ifBlank { "HR / Recruiter" }} <${lead.contactEmail}> (${lead.emailSourceEnum.label} · ${lead.validationStatusEnum.label}" +
                    (if (lead.emailConfidenceScore > 0) " · Score ${lead.emailConfidenceScore}" else "") + ")",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (lead.companyWebsite.isNotBlank()) {
            Text(
                text = "Website: ${lead.companyWebsite}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (lead.lastEmailCheckedAtMs > 0L) {
            Text(
                text = "Last checked: ${formatCheckedDate(lead.lastEmailCheckedAtMs)}" +
                    if (lead.discoveryFailureReason.isNotBlank()) " · ${lead.discoveryFailureReason}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (lead.contactEmail.isNotBlank()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BadgePill(
                    text = "Contact: ${lead.contactApprovalEnum.label}",
                    containerColor = when (lead.contactApprovalEnum) {
                        com.example.engine.ApprovalStatus.APPROVED -> SemanticSuccess.copy(alpha = 0.15f)
                        com.example.engine.ApprovalStatus.REJECTED -> SemanticDanger.copy(alpha = 0.15f)
                        com.example.engine.ApprovalStatus.NEEDS_REVIEW -> SemanticWarning.copy(alpha = 0.18f)
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = when (lead.contactApprovalEnum) {
                        com.example.engine.ApprovalStatus.APPROVED -> SemanticSuccess
                        com.example.engine.ApprovalStatus.REJECTED -> SemanticDanger
                        com.example.engine.ApprovalStatus.NEEDS_REVIEW -> SemanticWarning
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                BadgePill(
                    text = "Application: ${lead.applicationApprovalEnum.label}",
                    containerColor = when (lead.applicationApprovalEnum) {
                        com.example.engine.ApprovalStatus.APPROVED -> SemanticSuccess.copy(alpha = 0.15f)
                        com.example.engine.ApprovalStatus.REJECTED -> SemanticDanger.copy(alpha = 0.15f)
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = when (lead.applicationApprovalEnum) {
                        com.example.engine.ApprovalStatus.APPROVED -> SemanticSuccess
                        com.example.engine.ApprovalStatus.REJECTED -> SemanticDanger
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (lead.contactNeedsReview && lead.contactReviewReason.isNotBlank()) {
                Text(
                    text = "Review reason: ${lead.contactReviewReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticWarning,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilledTonalButton(
                    onClick = onApproveContact,
                    modifier = Modifier.testTag("approve_contact_button"),
                ) {
                    Text(
                        if (lead.contactApprovalEnum == com.example.engine.ApprovalStatus.APPROVED) "Contact Approved" else "Approve Contact",
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = onRejectContact,
                    modifier = Modifier.testTag("reject_contact_button"),
                ) {
                    Text("Reject Contact", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onApproveApplication,
                    enabled = lead.contactApprovalEnum == com.example.engine.ApprovalStatus.APPROVED,
                    modifier = Modifier.testTag("approve_application_button"),
                ) {
                    Text(
                        if (lead.applicationApprovalEnum == com.example.engine.ApprovalStatus.APPROVED) "App Approved" else "Approve App",
                        maxLines = 1,
                    )
                }
                if (lead.applicationApprovalEnum == com.example.engine.ApprovalStatus.APPROVED) {
                    OutlinedButton(onClick = onRejectApplication) {
                        Text("Revoke App", maxLines = 1)
                    }
                }
            }
        }
        if (lead.contactPhone.isNotBlank()) {
            Text(
                text = "Phone: ${lead.contactPhone}",
                style = MaterialTheme.typography.titleSmall,
                color = SemanticSuccess,
            )
        }
        if (lead.bestExternalLink.isNotBlank()) {
            Text(
                text = "${ApifyNormalizer.classifyLinkKind(lead.bestExternalLink)}: ${lead.bestExternalLink}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        HorizontalDivider()
        Text(
            text = lead.jobDescription.ifBlank { "No full description captured for this item." },
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = onOpenCoverLetter,
                modifier = Modifier.testTag("lead_detail_cover_letter_button"),
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("AI Cover Letter", maxLines = 1)
            }
            OutlinedButton(onClick = onViewSource) {
                Text("View Source", maxLines = 1)
            }
            OutlinedButton(onClick = onEditContact) {
                Text("Edit Contact", maxLines = 1)
            }
            OutlinedButton(onClick = onRetryDiscovery) {
                Text(if (lead.discoveryFailed) "Retry Discovery" else "Find Email", maxLines = 1)
            }
            if (lead.careerUrl.isNotBlank()) {
                OutlinedButton(onClick = { onOpenUrl(lead.careerUrl) }) {
                    Text("Careers Page", maxLines = 1)
                }
            }
            if (lead.bestExternalLink.isNotBlank()) {
                OutlinedButton(
                    onClick = { onOpenUrl(lead.bestExternalLink) },
                ) {
                    Text("Apply on Website", maxLines = 1)
                }
            }
            if (lead.contactPhone.isNotBlank()) {
                FilledTonalButton(
                    onClick = { onDialPhone(lead.contactPhone) },
                ) {
                    Text("Call", maxLines = 1)
                }
            }
            if (lead.contactEmail.isNotBlank()) {
                Button(
                    onClick = onPrepareSend,
                ) {
                    Text("Compose Email", maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SendLeadEmailModal(
    lead: JobLead,
    defaultResume: ResumeRecord?,
    isAiBusy: Boolean,
    onDismiss: () -> Unit,
    onDraftWithAi: ((String, String) -> Unit) -> Unit,
    onOpenFullStudio: () -> Unit,
    onSend: (String, String, String, Boolean) -> Unit,
) {
    var toEmail by remember { mutableStateOf(lead.contactEmail) }
    var subject by remember {
        mutableStateOf(
            lead.draftSubject.ifBlank { "Application for ${lead.jobTitle}" }
        )
    }
    var body by remember {
        mutableStateOf(
            lead.draftBody.ifBlank {
                "Hi ${lead.contactName.ifBlank { "Hiring Team" }},\n\nI saw your opening for ${lead.jobTitle} at ${lead.companyName.ifBlank { "your team" }} and would love to apply. My resume is attached for your review.\n\nBest regards,"
            }
        )
    }
    var attachResume by remember { mutableStateOf(defaultResume != null) }
    var isSending by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Send Application", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = onOpenFullStudio,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("send_modal_open_studio_button"),
                ) {
                    Text("Studio", style = MaterialTheme.typography.labelMedium)
                }
                FilledTonalButton(
                    onClick = {
                        onDraftWithAi { genSubj, genBody ->
                            subject = genSubj
                            body = genBody
                        }
                    },
                    enabled = !isAiBusy,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("send_modal_ai_tailor_button"),
                ) {
                    if (isAiBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("AI Tailor", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = toEmail,
                    onValueChange = { toEmail = it },
                    label = { Text("Recipient Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Cover Letter / Email Body") },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Checkbox(
                        checked = attachResume && defaultResume != null,
                        onCheckedChange = { attachResume = it },
                        enabled = defaultResume != null,
                    )
                    Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = defaultResume?.fileName ?: "No default PDF resume uploaded in Vault",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    isSending = true
                    onSend(toEmail, subject, body, attachResume)
                },
                enabled = !isSending && toEmail.isNotBlank() && subject.isNotBlank(),
                modifier = Modifier.testTag("confirm_send_email_button"),
            ) {
                Text(if (isSending) "Sending..." else "Send via Zoho")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun BadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    val tokens = LocalDesignTokens.current
    Surface(
        shape = tokens.chipShape,
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}
