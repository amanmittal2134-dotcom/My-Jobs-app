package com.example.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.EmailDiscoverySource
import com.example.data.JobLead
import com.example.data.LeadStatus
import com.example.data.ResumeRecord
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeadsScreen(
    leads: List<JobLead>,
    defaultResume: ResumeRecord?,
    isBusy: Boolean,
    isAiBusy: Boolean,
    onDirectCompanyLookup: (String, String) -> Unit,
    onFindMissingEmails: () -> Unit,
    onLoadLatestRun: () -> Unit,
    onClearLeads: () -> Unit,
    onUpdateCompanyName: (String, String) -> Unit,
    onSkipLead: (String) -> Unit,
    onToggleManualApplied: (JobLead) -> Unit,
    onDraftTailoredEmail: (JobLead, (String, String) -> Unit) -> Unit,
    onSendLeadEmail: (JobLead, String, String, String, Boolean, (Boolean) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Ready, 1 = Careers, 2 = All
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<LeadStatus?>(null) }

    var showDirectLookupDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var inspectingLead by remember { mutableStateOf<JobLead?>(null) }
    var sendingLead by remember { mutableStateOf<JobLead?>(null) }

    val readyLeads = remember(leads) {
        leads.filter { it.statusEnum == LeadStatus.READY && it.contactEmail.isNotBlank() }
    }
    val careerLeads = remember(leads) {
        leads.filter {
            (it.statusEnum == LeadStatus.CAREER_PAGE || it.statusEnum == LeadStatus.APPLIED_MANUAL) &&
                it.careerUrl.isNotBlank()
        }
    }

    val visibleLeads = remember(leads, selectedSection, searchQuery, statusFilter) {
        val base = when (selectedSection) {
            0 -> readyLeads
            1 -> careerLeads
            else -> if (statusFilter != null) leads.filter { it.statusEnum == statusFilter } else leads
        }
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) base else base.filter {
            q in it.jobTitle.lowercase() ||
                q in it.companyName.lowercase() ||
                q in it.contactEmail.lowercase() ||
                q in it.location.lowercase()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Section Segmented Tabs
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            val labels = listOf(
                "Ready (${readyLeads.size})",
                "Careers (${careerLeads.size})",
                "All (${leads.size})",
            )
            labels.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedSection == idx,
                    onClick = { selectedSection = idx },
                    shape = SegmentedButtonDefaults.itemShape(idx, labels.size),
                    modifier = Modifier.testTag("leads_tab_$idx"),
                ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Search input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search role, company, email, location...") },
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
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("leads_search_input"),
        )

        // Action Chips Row (Direct Company Lookup, Find Missing Emails, Load Latest Run, Clear Leads)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AssistChip(
                onClick = { showDirectLookupDialog = true },
                enabled = !isBusy,
                label = { Text("Direct Company Lookup") },
                leadingIcon = { Icon(Icons.Default.TravelExplore, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("direct_company_lookup_chip"),
            )
            AssistChip(
                onClick = onFindMissingEmails,
                enabled = !isBusy,
                label = { Text("Find Missing Emails") },
                leadingIcon = { Icon(Icons.Default.FindInPage, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("find_missing_emails_chip"),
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

        // Status filter chips on All Scraped tab
        if (selectedSection == 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("All") },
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

        if (visibleLeads.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.WorkOutline,
                title = when (selectedSection) {
                    0 -> "No leads ready to email yet"
                    1 -> "No career pages discovered yet"
                    else -> "No scraped leads match this filter"
                },
                subtitle = "Launch a campaign from Overview, load your latest Apify run, or use Direct Company Lookup above.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(visibleLeads, key = { it.id.ifBlank { "${it.jobTitle}_${it.companyName}" } }) { lead ->
                    LeadCard(
                        lead = lead,
                        isCareerTab = selectedSection == 1,
                        onInspect = { inspectingLead = lead },
                        onSendNow = { sendingLead = lead },
                        onSkip = { onSkipLead(lead.id) },
                        onOpenCareerPage = { url ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        onToggleManualApplied = { onToggleManualApplied(lead) },
                        onSaveInlineCompany = { comp -> onUpdateCompanyName(lead.id, comp) },
                    )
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
    inspectingLead?.let { lead ->
        ModalBottomSheet(onDismissRequest = { inspectingLead = null }) {
            LeadDetailSheetContent(
                lead = lead,
                onOpenUrl = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                },
                onPrepareSend = {
                    inspectingLead = null
                    sendingLead = lead
                },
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
            onSend = { to, subject, body, attach ->
                onSendLeadEmail(lead, to, subject, body, attach) { ok ->
                    if (ok) sendingLead = null
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeadCard(
    lead: JobLead,
    isCareerTab: Boolean,
    onInspect: () -> Unit,
    onSendNow: () -> Unit,
    onSkip: () -> Unit,
    onOpenCareerPage: (String) -> Unit,
    onToggleManualApplied: () -> Unit,
    onSaveInlineCompany: (String) -> Unit,
) {
    val tokens = LocalDesignTokens.current
    var editingCompany by remember(lead.id) { mutableStateOf(false) }
    var inlineCompany by remember(lead.id, lead.companyName) { mutableStateOf(lead.companyName) }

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
            // Top badge row: Source Platform + Email Discovery Method + Status
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                BadgePill(
                    text = lead.platformEnum.badgeLabel,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                if (lead.emailSourceEnum != EmailDiscoverySource.NONE) {
                    BadgePill(
                        text = lead.emailSourceEnum.label,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                val statusColor = when (lead.statusEnum) {
                    LeadStatus.READY -> MaterialTheme.colorScheme.primary
                    LeadStatus.SENT, LeadStatus.REPLIED, LeadStatus.APPLIED_MANUAL -> SemanticSuccess
                    LeadStatus.CAREER_PAGE -> SemanticInfo
                    LeadStatus.BOUNCED -> SemanticDanger
                    else -> SemanticWarning
                }
                BadgePill(
                    text = lead.statusEnum.label,
                    containerColor = statusColor.copy(alpha = 0.14f),
                    contentColor = statusColor,
                )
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

            if (lead.contactEmail.isNotBlank()) {
                Text(
                    text = lead.contactEmail,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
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

            // Action Buttons Row
            if (isCareerTab || (lead.contactEmail.isBlank() && lead.careerUrl.isNotBlank())) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { onOpenCareerPage(lead.careerUrl) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Career Page", maxLines = 1)
                    }
                    val applied = lead.statusEnum == LeadStatus.APPLIED_MANUAL
                    FilledTonalButton(
                        onClick = onToggleManualApplied,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = if (applied) Icons.Default.Check else Icons.Default.Language,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (applied) "Applied" else "Mark Applied")
                    }
                }
            } else if (lead.contactEmail.isNotBlank() && lead.statusEnum == LeadStatus.READY) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onSendNow,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("send_now_button_${lead.id}"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Send Now")
                    }
                    OutlinedButton(
                        onClick = onSkip,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text("Skip")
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

@Composable
private fun LeadDetailSheetContent(
    lead: JobLead,
    onOpenUrl: (String) -> Unit,
    onPrepareSend: () -> Unit,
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
            text = "${lead.companyName.ifBlank { "Company TBD" }} · ${lead.location.ifBlank { "Location not listed" }}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (lead.contactEmail.isNotBlank()) {
            Text(
                text = "Contact: ${lead.contactName.ifBlank { "HR / Recruiter" }} <${lead.contactEmail}> (${lead.emailSourceEnum.label})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        HorizontalDivider()
        Text(
            text = lead.jobDescription.ifBlank { "No full description captured for this item." },
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (lead.jobUrl.isNotBlank()) {
                OutlinedButton(
                    onClick = { onOpenUrl(lead.jobUrl) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Open Posting")
                }
            }
            if (lead.contactEmail.isNotBlank()) {
                Button(
                    onClick = onPrepareSend,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Draft & Send")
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
                Text("Send Application", style = MaterialTheme.typography.titleLarge)
                FilledTonalButton(
                    onClick = {
                        onDraftWithAi { genSubj, genBody ->
                            subject = genSubj
                            body = genBody
                        }
                    },
                    enabled = !isAiBusy,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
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
            .fillMaxSize()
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
