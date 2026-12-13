package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.ReplyAll
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.JobLead
import com.example.data.LocalMailDraft
import com.example.data.MailMessage
import com.example.data.ResumeRecord
import com.example.data.ZohoCredentials
import com.example.engine.EmailContentSanitizer
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class ComposeEmailRequest(
    val draftId: String? = null,
    val to: String = "",
    val cc: String = "",
    val bcc: String = "",
    val subject: String = "",
    val body: String = "",
    val incomingContext: String = "",
    val attachResume: Boolean = true,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullMailReaderPane(
    message: MailMessage,
    bodyText: String,
    isLoadingBody: Boolean,
    matchedLead: JobLead?,
    isAiBusy: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleUnread: () -> Unit,
    onDelete: () -> Unit,
    onReply: (ComposeEmailRequest) -> Unit,
    onAiSmartReply: (String) -> Unit,
) {
    if (showBackButton) {
        BackHandler(onBack = onBack)
    }

    var expandHeaders by remember(message.messageId) { mutableStateOf(false) }
    var showDeleteConfirm by remember(message.messageId) { mutableStateOf(false) }

    val primaryAddress = if (message.folderType == "SENT") message.toAddress else message.fromAddress
    val cleanFromAddress = remember(message.fromAddress) { EmailContentSanitizer.cleanAddressField(message.fromAddress) }
    val cleanToAddress = remember(message.toAddress) { EmailContentSanitizer.cleanAddressField(message.toAddress) }
    val cleanCcAddress = remember(message.ccAddress) { EmailContentSanitizer.cleanAddressField(message.ccAddress) }
    val cleanSubject = remember(message.subject) {
        EmailContentSanitizer.decodeHtmlEntities(message.subject).trim().ifBlank { "(No Subject)" }
    }
    val displayName = remember(primaryAddress) { senderDisplayName(primaryAddress) }
    val cleanReplyEmail = remember(primaryAddress) { extractRawEmail(primaryAddress) }
    val displayBodyText = remember(bodyText, message.snippet) {
        EmailContentSanitizer.cleanHtmlToReadableText(bodyText.ifBlank { message.snippet })
    }
    val fullTimestamp = remember(message.receivedTimeMs) {
        if (message.receivedTimeMs > 0L) {
            SimpleDateFormat("EEE, MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(message.receivedTimeMs))
        } else "Timestamp unavailable"
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("mail_reader_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to mail list")
                        }
                    }
                },
                title = {
                    Text(
                        text = if (message.folderType == "SENT") "Sent Message" else "Message",
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                actions = {
                    IconButton(onClick = onToggleStar, modifier = Modifier.testTag("mail_reader_star")) {
                        Icon(
                            imageVector = if (message.starred) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = if (message.starred) "Remove star" else "Star email",
                            tint = if (message.starred) SemanticWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onToggleUnread, modifier = Modifier.testTag("mail_reader_unread")) {
                        Icon(
                            imageVector = if (message.unread) Icons.Default.MarkEmailRead else Icons.Default.MarkEmailUnread,
                            contentDescription = if (message.unread) "Mark as read" else "Mark as unread",
                        )
                    }
                    IconButton(onClick = { showDeleteConfirm = true }, modifier = Modifier.testTag("mail_reader_delete")) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete message",
                            tint = SemanticDanger,
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            onReply(
                                ComposeEmailRequest(
                                    to = cleanReplyEmail,
                                    subject = if (cleanSubject.startsWith("Re:", true)) cleanSubject else "Re: $cleanSubject",
                                    incomingContext = displayBodyText,
                                    attachResume = true,
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mail_reader_reply_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reply")
                    }
                    if (cleanCcAddress.isNotBlank()) {
                        FilledTonalButton(
                            onClick = {
                                onReply(
                                    ComposeEmailRequest(
                                        to = cleanReplyEmail,
                                        cc = cleanCcAddress,
                                        subject = if (cleanSubject.startsWith("Re:", true)) cleanSubject else "Re: $cleanSubject",
                                        incomingContext = displayBodyText,
                                        attachResume = true,
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ReplyAll, contentDescription = "Reply all", modifier = Modifier.size(18.dp))
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onReply(
                                ComposeEmailRequest(
                                    to = "",
                                    subject = if (cleanSubject.startsWith("Fwd:", true)) cleanSubject else "Fwd: $cleanSubject",
                                    body = "\n\n---------- Forwarded message ----------\nFrom: ${cleanFromAddress.ifBlank { message.fromAddress }}\nSubject: $cleanSubject\n\n$displayBodyText",
                                    incomingContext = displayBodyText,
                                    attachResume = false,
                                )
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fwd")
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // SUBJECT & FOLDER BADGE
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = cleanSubject,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                BadgePill(
                    text = if (message.folderType == "SENT") "Sent" else "Inbox",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            // MATCHED RECRUITER / JOB LEAD BANNER
            if (matchedLead != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = SemanticSuccess.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, SemanticSuccess.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Default.WorkOutline,
                            contentDescription = null,
                            tint = SemanticSuccess,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Linked Job Lead · ${matchedLead.companyName.ifBlank { "Company" }}",
                                style = MaterialTheme.typography.labelLarge,
                                color = SemanticSuccess,
                            )
                            Text(
                                text = "${matchedLead.jobTitle} (${matchedLead.statusEnum.label})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // SENDER HEADER CARD
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MailSenderAvatar(address = primaryAddress, sizeDp = 42)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatRelativeMailDate(message.receivedTimeMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { expandHeaders = !expandHeaders }) {
                            Icon(
                                imageVector = if (expandHeaders) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Toggle message details",
                            )
                        }
                    }

                    AnimatedVisibility(visible = expandHeaders) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            HorizontalDivider()
                            Spacer(Modifier.height(2.dp))
                            if (cleanFromAddress.isNotBlank()) {
                                Text("From: $cleanFromAddress", style = MaterialTheme.typography.bodySmall)
                            }
                            if (cleanToAddress.isNotBlank()) {
                                Text("To: $cleanToAddress", style = MaterialTheme.typography.bodySmall)
                            }
                            if (cleanCcAddress.isNotBlank()) {
                                Text("Cc: $cleanCcAddress", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                text = "Date: $fullTimestamp",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // ATTACHMENT INDICATOR
            if (message.hasAttachment) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Default.AttachFile,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "This email includes file attachment(s) in Zoho Mail.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            // EMAIL BODY CARD
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.padding(16.dp)) {
                    if (isLoadingBody) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Fetching full email body from Zoho...", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        SelectionContainer {
                            Text(
                                text = displayBodyText.ifBlank { "(This email contains no readable plain text — open in Zoho Mail to view rich formatting.)" },
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // AI SMART REPLY QUICK CHIPS
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isAiBusy) "Drafting AI Smart Reply..." else "AI Smart Reply",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val quickPrompts = listOf(
                            "Confirm Interview" to "Enthusiastically confirm interest and propose flexible interview times.",
                            "Share Portfolio & Resume" to "Reply warmly, highlight top skills, and share my portfolio and attached resume.",
                            "Polite Follow-Up" to "Send a concise, polite follow-up checking on next steps for this role.",
                            "Ask Role Details" to "Thank them and ask politely about role expectations, team, and timeline.",
                        )
                        quickPrompts.forEach { (label, prompt) ->
                            AssistChip(
                                onClick = { onAiSmartReply(prompt) },
                                enabled = !isAiBusy,
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete this email?") },
            text = { Text("This removes \"${message.subject}\" from your Zoho Mail folder.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullMailComposerScreen(
    request: ComposeEmailRequest,
    zohoCredentials: ZohoCredentials,
    defaultResume: ResumeRecord?,
    isAiBusy: Boolean,
    onClose: () -> Unit,
    onSaveDraft: (LocalMailDraft) -> Unit,
    onAiAssist: (recipient: String, subject: String, incomingContext: String, instruction: String, onResult: (String, String) -> Unit) -> Unit,
    onSend: (to: String, cc: String, bcc: String, subject: String, body: String, attachResume: Boolean, draftId: String?, onComplete: (Boolean) -> Unit) -> Unit,
) {
    BackHandler(onBack = onClose)

    var to by remember(request) { mutableStateOf(request.to) }
    var cc by remember(request) { mutableStateOf(request.cc) }
    var bcc by remember(request) { mutableStateOf(request.bcc) }
    var showCcBcc by remember(request) { mutableStateOf(request.cc.isNotBlank() || request.bcc.isNotBlank()) }
    var subject by remember(request) { mutableStateOf(request.subject) }
    var body by remember(request) { mutableStateOf(request.body) }
    var attachResume by remember(request, defaultResume) { mutableStateOf(request.attachResume && defaultResume != null) }
    var showAiPanel by remember { mutableStateOf(false) }
    var aiInstruction by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                navigationIcon = {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("composer_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close composer")
                    }
                },
                title = { Text("Compose", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(
                        onClick = {
                            onSaveDraft(
                                LocalMailDraft(
                                    id = request.draftId.orEmpty(),
                                    toAddress = to.trim(),
                                    ccAddress = cc.trim(),
                                    bccAddress = bcc.trim(),
                                    subject = subject.trim(),
                                    bodyText = body,
                                    attachResume = attachResume,
                                )
                            )
                            onClose()
                        },
                        modifier = Modifier.testTag("composer_save_draft_button"),
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save draft")
                    }
                    IconButton(
                        onClick = { showAiPanel = !showAiPanel },
                        modifier = Modifier.testTag("composer_ai_toggle_button"),
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = "AI email assistant",
                            tint = if (showAiPanel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = {
                            isSending = true
                            onSend(to, cc, bcc, subject, body, attachResume, request.draftId) { ok ->
                                isSending = false
                                if (ok) onClose()
                            }
                        },
                        enabled = !isSending && to.isNotBlank() && subject.isNotBlank() && zohoCredentials.isReadyToSend,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("compose_send_button"),
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Send")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // FROM ACCOUNT BADGE
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("From", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = zohoCredentials.accountEmail.ifBlank { "Zoho Mail not connected yet" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    BadgePill(
                        text = if (zohoCredentials.isReadyToSend) "Zoho .${zohoCredentials.regionEnum.code}" else "Draft Only",
                        containerColor = if (zohoCredentials.isReadyToSend) SemanticSuccess.copy(alpha = 0.14f) else SemanticWarning.copy(alpha = 0.16f),
                        contentColor = if (zohoCredentials.isReadyToSend) SemanticSuccess else SemanticWarning,
                    )
                }
            }

            // TO + CC/BCC EXPANDER
            OutlinedTextField(
                value = to,
                onValueChange = { to = it },
                label = { Text("To") },
                placeholder = { Text("careers@company.com") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { showCcBcc = !showCcBcc }) {
                        Icon(
                            imageVector = if (showCcBcc) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle CC and BCC",
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("composer_to_input"),
            )

            AnimatedVisibility(visible = showCcBcc) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = cc,
                        onValueChange = { cc = it },
                        label = { Text("Cc") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = bcc,
                        onValueChange = { bcc = it },
                        label = { Text("Bcc") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text("Subject") },
                placeholder = { Text("Application for Product Designer — Portfolio & Resume") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("composer_subject_input"),
            )

            // EXPANDABLE AI WRITE / POLISH PANEL
            AnimatedVisibility(visible = showAiPanel) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text("Gemini AI Email Assistant", style = MaterialTheme.typography.titleSmall)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(
                                "Job Application" to "Write a tailored job application highlighting my strongest skills and attached resume.",
                                "Follow-Up" to "Write a brief, polite follow-up checking in on my application status.",
                                "Polish Draft" to "Rewrite and polish my current draft to be sharper, warmer, and more concise:\n$body",
                            ).forEach { (chipLabel, prompt) ->
                                AssistChip(
                                    onClick = {
                                        onAiAssist(to, subject, request.incomingContext, prompt) { genSubj, genBody ->
                                            if (subject.isBlank()) subject = genSubj
                                            body = genBody
                                        }
                                    },
                                    enabled = !isAiBusy,
                                    label = { Text(chipLabel) },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = aiInstruction,
                                onValueChange = { aiInstruction = it },
                                placeholder = { Text("e.g., Ask for a 15-min intro call next Tuesday") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                onClick = {
                                    onAiAssist(to, subject, request.incomingContext, aiInstruction) { genSubj, genBody ->
                                        if (subject.isBlank()) subject = genSubj
                                        body = genBody
                                    }
                                },
                                enabled = !isAiBusy && aiInstruction.isNotBlank(),
                            ) {
                                if (isAiBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Write")
                                }
                            }
                        }
                    }
                }
            }

            // FULL EMAIL BODY EDITOR
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text("Message Body") },
                placeholder = { Text("Write your email or tap the ✨ icon above to draft with AI...") },
                minLines = 10,
                maxLines = 22,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("composer_body_input"),
            )

            // RESUME PDF ATTACHMENT CARD
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Default.AttachFile,
                        contentDescription = null,
                        tint = if (attachResume && defaultResume != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = defaultResume?.fileName ?: "No Resume PDF in Vault",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = defaultResume?.let { "${it.sizeBytes / 1024} KB · Auto-attach default resume" }
                                ?: "Upload a PDF resume in Settings → Resume & Profile",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = attachResume && defaultResume != null,
                        onCheckedChange = { attachResume = it },
                        enabled = defaultResume != null,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MailSenderAvatar(
    address: String,
    sizeDp: Int = 40,
    highlightUnread: Boolean = false,
) {
    val bg = remember(address) { avatarTintColor(address) }
    val initials = remember(address) { senderInitials(address) }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(if (highlightUnread) bg else bg.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
        )
    }
}

internal fun senderDisplayName(rawAddress: String): String =
    EmailContentSanitizer.senderDisplayName(rawAddress)

internal fun extractRawEmail(rawAddress: String): String =
    EmailContentSanitizer.extractRawEmail(rawAddress)

internal fun senderInitials(rawAddress: String): String =
    EmailContentSanitizer.senderInitials(rawAddress)

private val AVATAR_PALETTE = listOf(
    Color(0xFF4F46E5),
    Color(0xFF059669),
    Color(0xFF2563EB),
    Color(0xFFD97706),
    Color(0xFFE11D48),
    Color(0xFF7C3AED),
    Color(0xFF0D9488),
    Color(0xFFEA580C),
    Color(0xFF0891B2),
)

internal fun avatarTintColor(seed: String): Color {
    val idx = abs(seed.lowercase().hashCode()) % AVATAR_PALETTE.size
    return AVATAR_PALETTE[idx]
}

internal fun formatRelativeMailDate(timeMs: Long): String {
    if (timeMs <= 0L) return ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timeMs }
    return when {
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) ->
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timeMs))
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) ->
            SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timeMs))
        else ->
            SimpleDateFormat("MMM d, yy", Locale.getDefault()).format(Date(timeMs))
    }
}
