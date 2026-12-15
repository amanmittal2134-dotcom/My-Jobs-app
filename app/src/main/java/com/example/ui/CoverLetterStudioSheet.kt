package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.AiProviderProfile
import com.example.data.BUILT_IN_FIREBASE_AI_ID
import com.example.data.CoverLetterGenerationState
import com.example.data.CoverLetterLength
import com.example.data.CoverLetterSourceMode
import com.example.data.CoverLetterStudioState
import com.example.data.CoverLetterTone
import com.example.data.JobLead
import com.example.data.ResumeRecord
import com.example.engine.CoverLetterPromptBuilder
import com.example.ui.theme.FrostedGlassTile
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.LocalGlassSpec
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RelayCard
import com.example.ui.theme.RelayPrimaryButton
import com.example.ui.theme.RelaySectionLabel
import com.example.ui.theme.RelayTonalButton
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CoverLetterStudioSheet(
    state: CoverLetterStudioState,
    leads: List<JobLead>,
    defaultResume: ResumeRecord?,
    zohoConnected: Boolean,
    onDismiss: () -> Unit,
    onSelectSourceMode: (CoverLetterSourceMode) -> Unit,
    onSelectLead: (JobLead) -> Unit,
    onUpdateCustomJob: (
        jobTitle: String?,
        companyName: String?,
        contactName: String?,
        location: String?,
        jobDescription: String?,
    ) -> Unit,
    onCopyLeadToCustomJd: (JobLead) -> Unit,
    onUpdateConfig: (
        tone: CoverLetterTone?,
        length: CoverLetterLength?,
        customFocusPrompt: String?,
        includeResumeContext: Boolean?,
        includePortfolioLinks: Boolean?,
        attachResumePdf: Boolean?,
    ) -> Unit,
    onUpdateDraftText: (recipientEmail: String?, subject: String?, body: String?) -> Unit,
    onGenerateWithFirebaseAi: () -> Unit,
    onSaveDraftToLead: () -> Unit,
    onOpenInMailComposer: (toEmail: String, subject: String, body: String, attachResume: Boolean) -> Unit,
    onSendViaZoho: () -> Unit,
    onJumpToScraper: () -> Unit,
    onNotifyCopied: (String) -> Unit,
    aiProviders: List<AiProviderProfile> = emptyList(),
    onSelectEngine: (String) -> Unit = {},
) {
    if (!state.isOpen) return

    val context = LocalContext.current
    val tokens = LocalDesignTokens.current
    val glassSpec = LocalGlassSpec.current
    val isDark = LocalIsDarkTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showFullJd by remember(state.selectedLeadId) { mutableStateOf(false) }

    val orderedLeads = remember(leads, state.selectedLeadId) {
        leads.sortedWith(
            compareByDescending<JobLead> { it.id == state.selectedLeadId }
                .thenByDescending { it.jobDescription.isNotBlank() }
                .thenByDescending { it.aiMatchScore }
        ).take(25)
    }
    val selectedLead = remember(leads, state.selectedLeadId) {
        leads.firstOrNull { it.id == state.selectedLeadId } ?: orderedLeads.firstOrNull()
    }
    val customDetectedSkills = remember(state.customJobTitle, state.customJobDescription) {
        CoverLetterPromptBuilder.extractDetectedSkillsFromDescription(
            "${state.customJobTitle}\n${state.customJobDescription}"
        )
    }

    val genState = state.generationState
    val isGenerating = genState is CoverLetterGenerationState.Loading ||
        genState is CoverLetterGenerationState.Streaming
    val wordCount = remember(state.draftBody) {
        state.draftBody.trim().split(Regex("""\s+""")).count { it.isNotBlank() }
    }
    val hasTargetJobContext = if (state.sourceMode == CoverLetterSourceMode.CUSTOM_JD) {
        state.customJobDescription.isNotBlank() || state.customJobTitle.isNotBlank()
    } else {
        selectedLead != null
    }
    val sheetContainerColor = if (tokens.isLiquidGlass || glassSpec.enabled) {
        if (isDark) Color(0xFF0A1424).copy(alpha = 0.94f) else Color(0xFFF2F7FE).copy(alpha = 0.96f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    val enabledAiProviders = remember(aiProviders) {
        aiProviders.filter { it.enabled && it.apiKey.isNotBlank() }
    }
    val activeEngineChipLabel = remember(state.selectedEngineId, enabledAiProviders, state.modelUsed) {
        if (state.modelUsed.isNotBlank()) {
            state.modelUsed
        } else if (state.selectedEngineId != BUILT_IN_FIREBASE_AI_ID) {
            enabledAiProviders.firstOrNull { it.id == state.selectedEngineId }
                ?.let { "${it.label} · ${it.effectiveModel}" }
                ?: "Firebase GenAI · gemini-4-hydrogen"
        } else {
            "Firebase GenAI · gemini-4-hydrogen"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetContainerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("cover_letter_studio_sheet"),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "AI Cover Letter Studio",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    FrostedGlassTile(
                        shape = tokens.chipShape,
                        tintColor = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = activeEngineChipLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("cover_letter_close_button"),
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close Cover Letter Studio",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // AI Engine Switcher — Firebase AI Logic is always primary & first
            if (enabledAiProviders.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.selectedEngineId == BUILT_IN_FIREBASE_AI_ID,
                        onClick = { onSelectEngine(BUILT_IN_FIREBASE_AI_ID) },
                        leadingIcon = if (state.selectedEngineId == BUILT_IN_FIREBASE_AI_ID) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                        } else {
                            { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp)) }
                        },
                        label = { Text("Firebase AI Logic") },
                        modifier = Modifier.testTag("cover_letter_engine_firebase"),
                    )
                    enabledAiProviders.forEach { provider ->
                        val selected = state.selectedEngineId == provider.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectEngine(provider.id) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                            } else null,
                            label = { Text("${provider.label} · ${provider.effectiveModel}", maxLines = 1) },
                            modifier = Modifier.testTag("cover_letter_engine_${provider.id}"),
                        )
                    }
                }
            }

            // 2. Job Description Source Switcher (Scraped Lead vs Paste Job Description)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RelaySectionLabel(
                    title = "1. Target Job Description",
                    trailing = {
                        if (leads.isNotEmpty()) {
                            Text(
                                text = "${leads.size} leads available",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.sourceMode == CoverLetterSourceMode.SCRAPED_LEAD,
                        onClick = { onSelectSourceMode(CoverLetterSourceMode.SCRAPED_LEAD) },
                        shape = tokens.chipShape,
                        leadingIcon = if (state.sourceMode == CoverLetterSourceMode.SCRAPED_LEAD) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else {
                            { Icon(Icons.Default.WorkOutline, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        },
                        label = { Text(CoverLetterSourceMode.SCRAPED_LEAD.label, maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cover_letter_mode_scraped"),
                    )
                    FilterChip(
                        selected = state.sourceMode == CoverLetterSourceMode.CUSTOM_JD,
                        onClick = { onSelectSourceMode(CoverLetterSourceMode.CUSTOM_JD) },
                        shape = tokens.chipShape,
                        leadingIcon = if (state.sourceMode == CoverLetterSourceMode.CUSTOM_JD) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else {
                            { Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        },
                        label = { Text(CoverLetterSourceMode.CUSTOM_JD.label, maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cover_letter_mode_custom"),
                    )
                }

                if (state.sourceMode == CoverLetterSourceMode.SCRAPED_LEAD) {
                    if (selectedLead == null) {
                        RelayCard(verticalSpacing = 10.dp) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkOutline,
                                    contentDescription = null,
                                    tint = SemanticWarning,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "No scraped job leads yet",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Paste any job description directly with Firebase GenAI, or scrape LinkedIn, Naukri & Indeed leads.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RelayPrimaryButton(
                                    onClick = { onSelectSourceMode(CoverLetterSourceMode.CUSTOM_JD) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cover_letter_switch_to_custom_button"),
                                ) {
                                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Paste JD", maxLines = 1)
                                }
                                RelayTonalButton(
                                    onClick = {
                                        onDismiss()
                                        onJumpToScraper()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cover_letter_go_scrape_button"),
                                ) {
                                    Text("Open Scraper", maxLines = 1)
                                }
                            }
                        }
                    } else {
                        if (orderedLeads.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                orderedLeads.forEach { lead ->
                                    val isSelected = lead.id == selectedLead.id
                                    val chipLabel = buildString {
                                        append(lead.jobTitle.ifBlank { "Open Role" }.take(24))
                                        if (lead.companyName.isNotBlank()) {
                                            append(" · ")
                                            append(lead.companyName.take(16))
                                        }
                                    }
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onSelectLead(lead) },
                                        shape = tokens.chipShape,
                                        leadingIcon = if (isSelected) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        label = { Text(chipLabel, maxLines = 1) },
                                        modifier = Modifier.testTag("cover_letter_lead_chip_${lead.id}"),
                                    )
                                }
                            }
                        }

                        RelayCard(
                            highlighted = true,
                            verticalSpacing = 8.dp,
                            modifier = Modifier.testTag("cover_letter_selected_jd_card"),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = selectedLead.jobTitle.ifBlank { "Untitled Role" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = buildString {
                                            append(selectedLead.companyName.ifBlank { "Company TBD" })
                                            if (selectedLead.location.isNotBlank()) append(" · ${selectedLead.location}")
                                            if (selectedLead.experience.isNotBlank()) append(" · ${selectedLead.experience}")
                                            if (selectedLead.salaryText.isNotBlank()) append(" · ${selectedLead.salaryText}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (selectedLead.aiMatchScore > 0) {
                                    BadgePill(
                                        text = "${selectedLead.aiMatchScore}% Match",
                                        containerColor = SemanticSuccess.copy(alpha = 0.15f),
                                        contentColor = SemanticSuccess,
                                    )
                                }
                            }

                            if (selectedLead.detectedSkills.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    selectedLead.detectedSkills.take(8).forEach { skill ->
                                        FrostedGlassTile(shape = tokens.chipShape) {
                                            Text(
                                                text = skill,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            val jdText = selectedLead.jobDescription.trim()
                            if (jdText.isNotBlank()) {
                                Text(
                                    text = jdText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = if (showFullJd) 40 else 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else {
                                Text(
                                    text = "No long description captured on this lead — AI will tailor using role title, company, location & skills, or you can paste the full JD.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SemanticWarning,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (jdText.isNotBlank()) {
                                    TextButton(
                                        onClick = { showFullJd = !showFullJd },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("cover_letter_toggle_jd_button"),
                                    ) {
                                        Icon(
                                            imageVector = if (showFullJd) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (showFullJd) "Collapse JD" else "View full JD")
                                    }
                                } else {
                                    Spacer(Modifier.width(1.dp))
                                }

                                TextButton(
                                    onClick = { onCopyLeadToCustomJd(selectedLead) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("cover_letter_edit_jd_button"),
                                ) {
                                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Edit / Paste Full JD")
                                }
                            }
                        }
                    }
                } else {
                    // Custom / Pasted Job Description Mode
                    RelayCard(
                        highlighted = true,
                        verticalSpacing = 10.dp,
                        modifier = Modifier.testTag("cover_letter_custom_jd_card"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Paste Any Job Description",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Tailor an application directly from LinkedIn, career pages, or recruiter messages.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                    if (clipText.isNotBlank()) {
                                        onUpdateCustomJob(null, null, null, null, clipText)
                                        onNotifyCopied("Pasted job description from clipboard.")
                                    } else {
                                        onNotifyCopied("Clipboard is empty — copy a job description first.")
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("cover_letter_paste_jd_button"),
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Paste")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = state.customJobTitle,
                                onValueChange = { onUpdateCustomJob(it, null, null, null, null) },
                                label = { Text("Role / Job Title") },
                                placeholder = { Text("e.g. Android Engineer") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cover_letter_custom_title_input"),
                            )
                            OutlinedTextField(
                                value = state.customCompanyName,
                                onValueChange = { onUpdateCustomJob(null, it, null, null, null) },
                                label = { Text("Company") },
                                placeholder = { Text("e.g. CRED") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cover_letter_custom_company_input"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = state.customContactName,
                                onValueChange = { onUpdateCustomJob(null, null, it, null, null) },
                                label = { Text("Recruiter Name (opt.)") },
                                placeholder = { Text("Hiring Team") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cover_letter_custom_contact_input"),
                            )
                            OutlinedTextField(
                                value = state.customLocation,
                                onValueChange = { onUpdateCustomJob(null, null, null, it, null) },
                                label = { Text("Location (opt.)") },
                                placeholder = { Text("Remote / Bengaluru") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cover_letter_custom_location_input"),
                            )
                        }

                        OutlinedTextField(
                            value = state.customJobDescription,
                            onValueChange = { onUpdateCustomJob(null, null, null, null, it) },
                            label = { Text("Job Description *") },
                            placeholder = { Text("Paste responsibilities, required stack, qualifications, or recruiter post text here...") },
                            minLines = 4,
                            maxLines = 10,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cover_letter_custom_jd_input"),
                        )

                        if (customDetectedSkills.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                customDetectedSkills.take(8).forEach { skill ->
                                    FrostedGlassTile(
                                        shape = tokens.chipShape,
                                        tintColor = MaterialTheme.colorScheme.primary,
                                    ) {
                                        Text(
                                            text = skill,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Customization Controls
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RelaySectionLabel(title = "2. Customize Outreach Tone & Length")

                RelayCard(verticalSpacing = 10.dp) {
                    Text("Tone", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CoverLetterTone.entries.forEach { tone ->
                            FilterChip(
                                selected = state.tone == tone,
                                onClick = { onUpdateConfig(tone, null, null, null, null, null) },
                                shape = tokens.chipShape,
                                label = { Text(tone.label) },
                                modifier = Modifier.testTag("cover_tone_${tone.name.lowercase()}"),
                            )
                        }
                    }

                    Text("Format & Length", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CoverLetterLength.entries.forEach { len ->
                            FilterChip(
                                selected = state.length == len,
                                onClick = { onUpdateConfig(null, len, null, null, null, null) },
                                shape = tokens.chipShape,
                                label = { Text("${len.label} (${len.wordRange})") },
                                modifier = Modifier.testTag("cover_length_${len.name.lowercase()}"),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.customFocusPrompt,
                        onValueChange = { onUpdateConfig(null, null, it, null, null, null) },
                        label = { Text("Custom focus or angle (optional)") },
                        placeholder = { Text("e.g. Highlight Jetpack Compose architecture & immediate joining availability") },
                        minLines = 1,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cover_letter_custom_focus_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Use Primary Resume Context", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = defaultResume?.fileName ?: "No PDF resume uploaded yet",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.includeResumeContext && defaultResume != null,
                            enabled = defaultResume != null,
                            onCheckedChange = { onUpdateConfig(null, null, null, it, null, null) },
                            modifier = Modifier.testTag("cover_letter_resume_context_switch"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Include Portfolio / LinkedIn / GitHub Links",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = state.includePortfolioLinks,
                            onCheckedChange = { onUpdateConfig(null, null, null, null, it, null) },
                            modifier = Modifier.testTag("cover_letter_links_switch"),
                        )
                    }
                }
            }

            // 4. Primary Generate Trigger & Streaming / Error Feedback
            RelayPrimaryButton(
                onClick = onGenerateWithFirebaseAi,
                enabled = !isGenerating && hasTargetJobContext,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cover_letter_generate_button"),
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Drafting with Firebase GenAI…")
                } else {
                    Icon(
                        imageVector = if (state.draftBody.isBlank()) Icons.Default.AutoAwesome else Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (state.draftBody.isBlank()) {
                            "Draft Tailored Cover Letter with Firebase AI"
                        } else {
                            "Regenerate with Firebase AI"
                        }
                    )
                }
            }

            AnimatedVisibility(visible = genState is CoverLetterGenerationState.Loading || genState is CoverLetterGenerationState.Streaming) {
                FrostedGlassTile(
                    shape = tokens.cardShape,
                    tintColor = MaterialTheme.colorScheme.primary,
                    highlighted = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cover_letter_streaming_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            val label = when (genState) {
                                is CoverLetterGenerationState.Loading -> "Connecting to ${genState.modelName}…"
                                is CoverLetterGenerationState.Streaming -> "Streaming from ${genState.modelName}…"
                                else -> "Generating…"
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (genState is CoverLetterGenerationState.Streaming && genState.partialPreview.isNotBlank()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                            Text(
                                text = genState.partialPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = genState is CoverLetterGenerationState.Error) {
                val err = genState as? CoverLetterGenerationState.Error
                if (err != null) {
                    FrostedGlassTile(
                        shape = tokens.cardShape,
                        tintColor = SemanticDanger,
                        highlighted = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cover_letter_error_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = "Firebase AI error",
                                    tint = SemanticDanger,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (err.requiresFirebaseSetup) "Firebase AI Setup Required" else "Generation Failed",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SemanticDanger,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = err.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            OutlinedButton(
                                onClick = onGenerateWithFirebaseAi,
                                enabled = hasTargetJobContext,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
                            }
                        }
                    }
                }
            }

            // 5. Tailored Output Editor & Highlights
            if (state.matchedHighlights.isNotEmpty() || state.openingHook.isNotBlank()) {
                RelayCard(
                    verticalSpacing = 8.dp,
                    modifier = Modifier.testTag("cover_letter_highlights_card"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = SemanticSuccess,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Matched to Job Description",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (state.openingHook.isNotBlank()) {
                        FrostedGlassTile(
                            shape = tokens.innerTileShape,
                            tintColor = SemanticInfo,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Hook: ${state.openingHook}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SemanticInfo,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        state.matchedHighlights.forEach { bullet ->
                            FrostedGlassTile(
                                shape = tokens.chipShape,
                                tintColor = SemanticSuccess,
                            ) {
                                Text(
                                    text = bullet,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RelaySectionLabel(
                    title = "3. Review, Edit & Send",
                    trailing = {
                        if (wordCount > 0) {
                            Text(
                                text = "$wordCount words",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )

                RelayCard(verticalSpacing = 10.dp) {
                    OutlinedTextField(
                        value = state.recipientEmail,
                        onValueChange = { onUpdateDraftText(it, null, null) },
                        label = { Text("Recruiter Email (optional for copy/manual apply)") },
                        placeholder = { Text("hr@company.com") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cover_letter_recipient_input"),
                    )

                    OutlinedTextField(
                        value = state.draftSubject,
                        onValueChange = { onUpdateDraftText(null, it, null) },
                        label = { Text("Email Subject") },
                        placeholder = { Text("Tailored subject line") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cover_letter_subject_input"),
                    )

                    OutlinedTextField(
                        value = state.draftBody,
                        onValueChange = { onUpdateDraftText(null, null, it) },
                        label = { Text("Customized Outreach Email / Cover Letter") },
                        placeholder = { Text("Tap 'Draft Tailored Cover Letter with Firebase AI' above to generate...") },
                        minLines = 7,
                        maxLines = 16,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cover_letter_body_input"),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Checkbox(
                            checked = state.attachResumePdf && defaultResume != null,
                            onCheckedChange = { onUpdateConfig(null, null, null, null, null, it) },
                            enabled = defaultResume != null,
                        )
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            text = defaultResume?.fileName ?: "No default PDF resume uploaded in Vault",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val fullText = buildString {
                                    if (state.draftSubject.isNotBlank()) {
                                        appendLine("Subject: ${state.draftSubject}")
                                        appendLine()
                                    }
                                    append(state.draftBody)
                                }.trim()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("AI Cover Letter", fullText))
                                onNotifyCopied("Copied subject & cover letter to clipboard.")
                            },
                            enabled = state.draftBody.isNotBlank() || state.draftSubject.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("cover_letter_copy_button"),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Copy", maxLines = 1)
                        }

                        val canSaveDraft = !state.isSavingDraft &&
                            (state.draftBody.isNotBlank() || state.draftSubject.isNotBlank()) &&
                            (state.sourceMode == CoverLetterSourceMode.CUSTOM_JD || state.selectedLeadId.isNotBlank())

                        RelayTonalButton(
                            onClick = onSaveDraftToLead,
                            enabled = canSaveDraft,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("cover_letter_save_draft_button"),
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            val saveLabel = when {
                                state.isSavingDraft -> "Saving…"
                                state.sourceMode == CoverLetterSourceMode.CUSTOM_JD -> "Save to Leads"
                                else -> "Save Draft"
                            }
                            Text(saveLabel, maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                onOpenInMailComposer(
                                    state.recipientEmail,
                                    state.draftSubject,
                                    state.draftBody,
                                    state.attachResumePdf && defaultResume != null,
                                )
                            },
                            enabled = state.draftBody.isNotBlank() || state.draftSubject.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("cover_letter_open_mail_button"),
                        ) {
                            Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Open in Mail", maxLines = 1)
                        }

                        RelayPrimaryButton(
                            onClick = onSendViaZoho,
                            enabled = !state.isSendingEmail &&
                                zohoConnected &&
                                state.recipientEmail.isNotBlank() &&
                                state.draftSubject.isNotBlank() &&
                                state.draftBody.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("cover_letter_send_zoho_button"),
                        ) {
                            if (state.isSendingEmail) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(5.dp))
                                Text("Sending…", maxLines = 1)
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Send Zoho", maxLines = 1)
                            }
                        }
                    }

                    if (!zohoConnected) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = SemanticWarning,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Connect Zoho Mail in Settings to send directly, or copy / open in Mail.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SemanticWarning,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}
