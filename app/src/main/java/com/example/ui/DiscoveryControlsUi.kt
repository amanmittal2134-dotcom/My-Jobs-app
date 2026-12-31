package com.example.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.JobLead
import com.example.engine.DiscoveryProgressStats
import com.example.engine.EmailDiscoveryMode
import com.example.engine.EmailValidationStatus
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RelayCard
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatCheckedDate(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val fmt = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
    return fmt.format(Date(timestampMs))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveDiscoveryProgressCard(
    stats: DiscoveryProgressStats,
    isRunning: Boolean,
    pendingResumeCount: Int,
    onCancel: () -> Unit,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDesignTokens.current
    val hasHistory = stats.totalScraped > 0 || stats.relevantJobs > 0 || stats.totalEmailsDiscovered > 0
    if (!isRunning && !hasHistory && pendingResumeCount <= 0) return

    RelayCard(
        highlighted = isRunning,
        verticalSpacing = 8.dp,
        modifier = modifier.testTag("live_discovery_progress_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isRunning -> "Email Discovery Running · ${stats.mode.shortLabel}"
                        stats.isCancelled -> "Discovery Paused ($pendingResumeCount pending)"
                        pendingResumeCount > 0 -> "Resumable Batch ($pendingResumeCount leads)"
                        else -> "Last Discovery Run · ${stats.discoverySuccessRatePercent}% Email Rate"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stats.currentStage.ifBlank { "Ready" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isRunning) {
                OutlinedButton(
                    onClick = onCancel,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("cancel_discovery_button"),
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Cancel")
                }
            } else if (pendingResumeCount > 0) {
                FilledTonalButton(
                    onClick = onResume,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("resume_discovery_button"),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Resume")
                }
            }
        }

        if (isRunning) {
            if (stats.totalToProcess > 0) {
                LinearProgressIndicator(
                    progress = { (stats.processedCount.toFloat() / stats.totalToProcess.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(tokens.chipShape),
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(tokens.chipShape),
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BadgePill("Scraped: ${stats.totalScraped}", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
            BadgePill("Relevant: ${stats.relevantJobs}", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface)
            BadgePill("Direct: ${stats.directEmailsFound}", SemanticSuccess.copy(alpha = 0.14f), SemanticSuccess)
            BadgePill("Website: ${stats.websiteEmailsFound}", SemanticInfo.copy(alpha = 0.14f), SemanticInfo)
            BadgePill("Search: ${stats.searchEngineEmailsFound}", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
            BadgePill("Cached: ${stats.cachedContactsReused}", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
            BadgePill("Companies: ${stats.uniqueCompaniesSearched}", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
            BadgePill("Links: ${stats.applicationLinksFound}", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
            if (stats.failedSearches > 0) {
                BadgePill("Failed: ${stats.failedSearches}", SemanticDanger.copy(alpha = 0.14f), SemanticDanger)
            }
            BadgePill("Budget Left: ${stats.remainingBudget}/${stats.searchBudgetCap}", SemanticWarning.copy(alpha = 0.14f), SemanticWarning)
            BadgePill("Success: ${stats.discoverySuccessRatePercent}%", SemanticSuccess.copy(alpha = 0.18f), SemanticSuccess)
        }

        if (stats.lastError.isNotBlank()) {
            Text(
                text = stats.lastError,
                style = MaterialTheme.typography.bodySmall,
                color = SemanticWarning,
            )
        }
    }
}

@Composable
fun FindMissingEmailsDialog(
    currentMode: EmailDiscoveryMode,
    missingCount: Int,
    failedCount: Int,
    selectedCount: Int,
    pendingResumeCount: Int,
    onDismiss: () -> Unit,
    onSelectMode: (EmailDiscoveryMode) -> Unit,
    onRunMissing: (retryFailed: Boolean, refreshExpired: Boolean, forceRefresh: Boolean, onlySelected: Boolean) -> Unit,
    onReprocessDataset: () -> Unit,
    onResume: () -> Unit,
) {
    var retryFailed by remember { mutableStateOf(false) }
    var refreshExpired by remember { mutableStateOf(false) }
    var forceRefresh by remember { mutableStateOf(false) }
    var onlySelected by remember { mutableStateOf(selectedCount > 0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Find Missing Recruitment Emails") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Run multi-stage discovery across existing leads without re-scraping jobs or overwriting manual contacts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Discovery Mode", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EmailDiscoveryMode.entries.forEach { mode ->
                        FilterChip(
                            selected = currentMode == mode,
                            onClick = { onSelectMode(mode) },
                            label = { Text(mode.shortLabel) },
                        )
                    }
                }
                Text(
                    text = currentMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                HorizontalDivider()

                if (selectedCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = onlySelected, onCheckedChange = { onlySelected = it })
                        Text("Only selected leads ($selectedCount)", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = retryFailed, onCheckedChange = { retryFailed = it })
                    Text("Retry unsuccessful searches ($failedCount)", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = refreshExpired, onCheckedChange = { refreshExpired = it })
                    Text("Refresh expired contacts (30-day TTL)", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = forceRefresh, onCheckedChange = { forceRefresh = it })
                    Text("Force refresh (bypass cache & recheck source)", style = MaterialTheme.typography.bodyMedium)
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onReprocessDataset()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("reprocess_dataset_button"),
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reprocess Saved Dataset (0 credits)")
                }

                if (pendingResumeCount > 0) {
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onResume()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Resume Interrupted Batch ($pendingResumeCount)")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onRunMissing(retryFailed, refreshExpired, forceRefresh, onlySelected && selectedCount > 0)
                },
                enabled = missingCount > 0 || retryFailed || refreshExpired || forceRefresh || selectedCount > 0,
                modifier = Modifier.testTag("start_find_missing_emails_button"),
            ) {
                Icon(Icons.Default.FindInPage, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (onlySelected && selectedCount > 0) "Scan $selectedCount Selected" else "Scan Leads")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun EmailSourceInfoDialog(
    lead: JobLead,
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onCopy: (String, String) -> Unit,
    onRetryDiscovery: () -> Unit,
) {
    val checkedLabel = formatCheckedDate(lead.lastEmailCheckedAtMs)
    val validatedLabel = formatCheckedDate(lead.lastValidationCheckedAtMs)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Email Discovery Details")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(lead.jobTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Email: ${lead.contactEmail.ifBlank { "No Email Found" }}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    color = if (lead.contactEmail.isNotBlank()) MaterialTheme.colorScheme.primary else SemanticWarning,
                )
                if (lead.previousContactEmail.isNotBlank() && !lead.previousContactEmail.equals(lead.contactEmail, ignoreCase = true)) {
                    Text(
                        text = "Previous: ${lead.previousContactEmail}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "Source: ${lead.emailSourceEnum.label}" +
                        if (lead.emailSourceField.isNotBlank()) " (${lead.emailSourceField})" else "",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Contact Approval: ${lead.contactApprovalEnum.label} · App Approval: ${lead.applicationApprovalEnum.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Validation: ${lead.validationStatusEnum.label}" +
                        if (lead.manualContactEdited) " · Manually Locked" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = when (lead.validationStatusEnum) {
                        EmailValidationStatus.VERIFIED_BY_PROVIDER -> SemanticSuccess
                        EmailValidationStatus.PUBLICLY_LISTED, EmailValidationStatus.DOMAIN_VALID -> SemanticInfo
                        EmailValidationStatus.INVALID -> SemanticDanger
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                if (lead.contactNeedsReview && lead.contactReviewReason.isNotBlank()) {
                    Text(
                        text = "Review Flag: ${lead.contactReviewReason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SemanticWarning,
                    )
                }
                if (lead.emailConfidenceScore > 0) {
                    Text(
                        text = "Relevance Score: ${lead.emailConfidenceScore}/100 (relevance, not deliverability guarantee)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (lead.emailSourceUrl.isNotBlank()) {
                    Text(
                        text = "Source URL: ${lead.emailSourceUrl}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(
                        onClick = { onOpenUrl(lead.emailSourceUrl) },
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open Source URL")
                    }
                }
                if (lead.companyWebsite.isNotBlank()) {
                    Text("Company Website: ${lead.companyWebsite}", style = MaterialTheme.typography.bodySmall)
                }
                if (checkedLabel.isNotBlank()) {
                    Text("Last Checked: $checkedLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (validatedLabel.isNotBlank()) {
                    Text("Last Validated: $validatedLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (lead.discoveryFailureReason.isNotBlank()) {
                    Text("Note: ${lead.discoveryFailureReason}", style = MaterialTheme.typography.bodySmall, color = SemanticWarning)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (lead.contactEmail.isNotBlank()) {
                    TextButton(onClick = { onCopy("Recruitment Email", lead.contactEmail) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy")
                    }
                }
                Button(onClick = {
                    onDismiss()
                    onRetryDiscovery()
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Force Refresh")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun EditManualContactDialog(
    lead: JobLead,
    onDismiss: () -> Unit,
    onSave: (email: String, companyName: String, website: String) -> Unit,
) {
    var email by remember(lead.id) { mutableStateOf(lead.contactEmail) }
    var company by remember(lead.id) { mutableStateOf(lead.companyName) }
    var website by remember(lead.id) { mutableStateOf(lead.companyWebsite) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Contact Manually") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Manually edited contacts are locked so automated discovery never overwrites them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it },
                    label = { Text("Company Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Recruitment Email") },
                    placeholder = { Text("careers@company.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = website,
                    onValueChange = { website = it },
                    label = { Text("Company Website") },
                    placeholder = { Text("https://company.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(email, company, website)
                    onDismiss()
                },
                modifier = Modifier.testTag("save_manual_contact_button"),
            ) {
                Text("Save & Lock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
