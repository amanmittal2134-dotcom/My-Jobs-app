package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiTrainingProfile
import com.example.data.ResumeRecord
import com.example.data.WorkspacePreferences
import com.example.ui.theme.RelayCard
import com.example.ui.theme.RelayPrimaryButton

private val WRITING_TONE_PRESETS = listOf(
    "Crisp & Human",
    "Startup Direct",
    "Warm & Friendly",
    "Executive Concise",
    "Portfolio-First",
    "Technical Deep-Dive",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainerInstructionsTab(
    profile: AiTrainingProfile,
    onSaveProfile: ((AiTrainingProfile) -> AiTrainingProfile) -> Unit,
    onAddManualRule: (String) -> Unit,
    onRemoveRule: (String) -> Unit,
) {
    var writingTone by remember(profile.writingTone) { mutableStateOf(profile.writingTone.ifBlank { "Crisp & Human" }) }
    var masterInstructions by remember(profile.masterInstructions) { mutableStateOf(profile.masterInstructions) }
    var avoidPhrases by remember(profile.avoidPhrases) { mutableStateOf(profile.avoidPhrases) }
    var outreachPrompt by remember(profile.outreachPrompt) { mutableStateOf(profile.outreachPrompt) }
    var mailReplyPrompt by remember(profile.mailReplyPrompt) { mutableStateOf(profile.mailReplyPrompt) }
    var jobFilterPrompt by remember(profile.jobFilterPrompt) { mutableStateOf(profile.jobFilterPrompt) }
    var newRuleDraft by remember { mutableStateOf("") }

    LaunchedEffect(profile) {
        writingTone = profile.writingTone.ifBlank { "Crisp & Human" }
        masterInstructions = profile.masterInstructions
        avoidPhrases = profile.avoidPhrases
        outreachPrompt = profile.outreachPrompt
        mailReplyPrompt = profile.mailReplyPrompt
        jobFilterPrompt = profile.jobFilterPrompt
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Tone & Master Instructions Card
        item(key = "master_instructions_card") {
            RelayCard(verticalSpacing = 12.dp) {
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
                        Column {
                            Text(
                                text = "Master AI Instructions",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Applied automatically to every cover letter, reply, campaign parser, and AI chat.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text(
                        text = "Writing Tone Preset",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        WRITING_TONE_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = writingTone.equals(preset, ignoreCase = true),
                                onClick = { writingTone = preset },
                                label = { Text(preset, style = MaterialTheme.typography.labelMedium) },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = masterInstructions,
                        onValueChange = { masterInstructions = it },
                        label = { Text("Core System Instructions") },
                        placeholder = {
                            Text("e.g. Write like a confident product designer, keep outreach under 110 words, highlight Figma systems + shipped apps, and always end with a light 10-minute chat CTA.")
                        },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("master_instructions_input"),
                    )

                    OutlinedTextField(
                        value = avoidPhrases,
                        onValueChange = { avoidPhrases = it },
                        label = { Text("Never Say / Avoid Phrases") },
                        placeholder = { Text("e.g. I hope this email finds you well, passionate rockstar, esteemed organization") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("avoid_phrases_input"),
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Task-Specific Prompt Overrides (Optional)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )

                    OutlinedTextField(
                        value = outreachPrompt,
                        onValueChange = { outreachPrompt = it },
                        label = { Text("Cover Letters & Cold Outreach Prompt") },
                        placeholder = { Text("Extra instructions when drafting job application emails in Leads") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = mailReplyPrompt,
                        onValueChange = { mailReplyPrompt = it },
                        label = { Text("Mail Smart Replies Prompt") },
                        placeholder = { Text("How to respond to recruiter interview invites, salary questions, or follow-ups") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = jobFilterPrompt,
                        onValueChange = { jobFilterPrompt = it },
                        label = { Text("Job Targeting & Campaign Prompt") },
                        placeholder = { Text("Preferred industries, roles, remote/location rules when auto-filling campaigns") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    RelayPrimaryButton(
                        onClick = {
                            onSaveProfile { current ->
                                current.copy(
                                    writingTone = writingTone.trim().ifBlank { "Crisp & Human" },
                                    masterInstructions = masterInstructions.trim(),
                                    avoidPhrases = avoidPhrases.trim(),
                                    outreachPrompt = outreachPrompt.trim(),
                                    mailReplyPrompt = mailReplyPrompt.trim(),
                                    jobFilterPrompt = jobFilterPrompt.trim(),
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_ai_instructions_button"),
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save & Sync AI Instructions")
                    }
            }
        }

        // 2. Learned Memory & Manual Rules Card
        item(key = "learned_rules_card") {
            RelayCard(verticalSpacing = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Rule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Trained Memory & Rules (${profile.trainedRules.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Text(
                        text = "Rules learned automatically from your Train Chat appear here. You can also add or remove rules manually anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = newRuleDraft,
                            onValueChange = { newRuleDraft = it },
                            label = { Text("Add a rule manually") },
                            placeholder = { Text("e.g. Mention my 3 shipped Android apps") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_manual_rule_input"),
                        )
                        FilledTonalButton(
                            onClick = {
                                val clean = newRuleDraft.trim()
                                if (clean.isNotBlank()) {
                                    onAddManualRule(clean)
                                    newRuleDraft = ""
                                }
                            },
                            enabled = newRuleDraft.isNotBlank(),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("add_manual_rule_button"),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add rule", modifier = Modifier.size(18.dp))
                        }
                    }

                    if (profile.trainedRules.isEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "No trained rules yet. Write preferences in Train Chat or add one above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            profile.trainedRules.forEach { rule ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = rule,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(onClick = { onRemoveRule(rule) }) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Delete rule",
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainerResumeAndKnowledgeTab(
    profile: AiTrainingProfile,
    preferences: WorkspacePreferences,
    resumes: List<ResumeRecord>,
    isAiBusy: Boolean,
    onImportResumePdf: (Uri) -> Unit,
    onSelectPrimaryResume: (String) -> Unit,
    onDeleteResume: (String) -> Unit,
    onSaveKnowledgeBase: (String) -> Unit,
    onUpdatePreferences: ((WorkspacePreferences) -> WorkspacePreferences) -> Unit,
) {
    // Zero-permission SAF PDF picker (Google Play Policy compliant)
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) onImportResumePdf(uri)
    }

    var knowledgeText by remember(profile.knowledgeBaseText) { mutableStateOf(profile.knowledgeBaseText) }
    var fullName by remember(preferences.senderFullName) { mutableStateOf(preferences.senderFullName) }
    var senderEmail by remember(preferences.senderEmail) { mutableStateOf(preferences.senderEmail) }
    var phone by remember(preferences.senderPhone) { mutableStateOf(preferences.senderPhone) }
    var portfolio by remember(preferences.senderPortfolioUrl) { mutableStateOf(preferences.senderPortfolioUrl) }
    var linkedin by remember(preferences.senderLinkedinUrl) { mutableStateOf(preferences.senderLinkedinUrl) }
    var github by remember(preferences.senderGithubUrl) { mutableStateOf(preferences.senderGithubUrl) }
    var signature by remember(preferences.senderSignature) { mutableStateOf(preferences.senderSignature) }

    LaunchedEffect(profile.knowledgeBaseText) {
        knowledgeText = profile.knowledgeBaseText
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. PDF Resume Vault Card
        item(key = "trainer_resume_vault") {
            RelayCard(verticalSpacing = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column {
                                Text(
                                    text = "PDF Resume Vault",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "AI automatically reads your primary PDF resume & attaches it to emails.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            pdfPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/plain",
                                    "text/markdown",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                )
                            )
                        },
                        enabled = !isAiBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("trainer_upload_resume_button"),
                    ) {
                        if (isAiBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Analyzing Resume with AI…")
                        } else {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Upload Resume (PDF / TXT / DOCX)")
                        }
                    }

                    if (resumes.isEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "No PDF resume uploaded yet. Tap Upload PDF Resume above so RelayDesk AI can extract your skills and attach your resume to applications.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            resumes.forEach { resume ->
                                val isPrimary = resume.id == preferences.defaultResumeId || resume.primaryResume
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = if (isPrimary) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isPrimary) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            RadioButton(
                                                selected = isPrimary,
                                                onClick = { onSelectPrimaryResume(resume.id) },
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = resume.fileName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = "${(resume.sizeBytes / 1024).coerceAtLeast(1)} KB" +
                                                        if (isPrimary) " · Active Primary" else "",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(onClick = { onDeleteResume(resume.id) }) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = "Delete resume",
                                                    tint = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }

                                        if (resume.candidateSummary.isNotBlank()) {
                                            Text(
                                                text = resume.candidateSummary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }

                                        if (resume.extractedSkills.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                resume.extractedSkills.take(12).forEach { skill ->
                                                    AssistChip(
                                                        onClick = {},
                                                        label = {
                                                            Text(skill, style = MaterialTheme.typography.labelSmall)
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
            }
        }

        // 2. Knowledge Base, Projects & Achievements Card
        item(key = "trainer_knowledge_base") {
            RelayCard(verticalSpacing = 12.dp) {
                    Text(
                        text = "Knowledge Base, Projects & Facts",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Paste extra resume details, project case studies, metrics, notice period, CTC expectations, or anything you want the AI to know about you.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = knowledgeText,
                        onValueChange = { knowledgeText = it },
                        label = { Text("Personal Knowledge Base & Experience Notes") },
                        placeholder = {
                            Text("• Project 1: Redesigned checkout flow -> +24% conversion\n• Notice period: Immediate\n• Location preference: Bengaluru / Gurgaon / Remote\n• Salary expectation: ...")
                        },
                        minLines = 6,
                        maxLines = 14,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("trainer_knowledge_base_input"),
                    )
                    RelayPrimaryButton(
                        onClick = { onSaveKnowledgeBase(knowledgeText.trim()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_knowledge_base_button"),
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save & Sync Knowledge Base")
                    }
            }
        }

        // 3. Sender Identity & Portfolio Links Card
        item(key = "trainer_sender_profile") {
            RelayCard(verticalSpacing = 10.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Sender Profile & Portfolio Links",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = "Injected into your AI-written emails and signature.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Full Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = senderEmail,
                            onValueChange = { senderEmail = it },
                            label = { Text("Reply Email") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Phone") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = portfolio,
                        onValueChange = { portfolio = it },
                        label = { Text("Portfolio URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = linkedin,
                            onValueChange = { linkedin = it },
                            label = { Text("LinkedIn URL") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = github,
                            onValueChange = { github = it },
                            label = { Text("GitHub / Behance") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = signature,
                        onValueChange = { signature = it },
                        label = { Text("Email Sign-off / Signature") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    FilledTonalButton(
                        onClick = {
                            onUpdatePreferences { current ->
                                current.copy(
                                    senderFullName = fullName.trim(),
                                    senderEmail = senderEmail.trim(),
                                    senderPhone = phone.trim(),
                                    senderPortfolioUrl = portfolio.trim(),
                                    senderLinkedinUrl = linkedin.trim(),
                                    senderGithubUrl = github.trim(),
                                    senderSignature = signature.trim(),
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("trainer_save_profile_button"),
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Profile & Links")
                    }
            }
        }
    }
}
