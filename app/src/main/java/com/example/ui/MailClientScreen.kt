package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AllInbox
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Drafts
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.JobLead
import com.example.data.LeadStatus
import com.example.data.LocalMailDraft
import com.example.data.MailFolder
import com.example.data.MailMessage
import com.example.data.ResumeRecord
import com.example.data.ZohoCredentials
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import kotlinx.coroutines.launch

@Composable
fun MailClientScreen(
    zohoCredentials: ZohoCredentials,
    activeFolder: MailFolder,
    inboxMessages: List<MailMessage>,
    sentMessages: List<MailMessage>,
    localDrafts: List<LocalMailDraft>,
    leads: List<JobLead>,
    defaultResume: ResumeRecord?,
    isLoading: Boolean,
    isAiBusy: Boolean,
    errorMessage: String?,
    externalComposeRequest: ComposeEmailRequest?,
    onExternalComposeConsumed: () -> Unit,
    externalOpenMessageId: String? = null,
    onExternalOpenMessageConsumed: () -> Unit = {},
    onSelectFolder: (MailFolder) -> Unit,
    onRefreshAll: () -> Unit,
    onSyncReplies: () -> Unit,
    onToggleStar: (String) -> Unit,
    onToggleReadStatus: (MailMessage) -> Unit,
    onMarkMessageRead: (MailMessage) -> Unit,
    onDeleteMessage: (MailMessage, () -> Unit) -> Unit,
    onLoadBody: (MailMessage, (String) -> Unit) -> Unit,
    onSaveLocalDraft: (LocalMailDraft) -> Unit,
    onDeleteLocalDraft: (String) -> Unit,
    onAiAssist: (String, String, String, String, (String, String) -> Unit) -> Unit,
    onSendFullEmail: (String, String, String, String, String, Boolean, String?, (Boolean) -> Unit) -> Unit,
    onOpenSettingsApiKeys: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var searchQuery by remember { mutableStateOf("") }
    var filterAttachmentsOnly by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<MailMessage?>(null) }
    var loadedBody by remember { mutableStateOf("") }
    var isLoadingBody by remember { mutableStateOf(false) }
    var composeRequest by remember { mutableStateOf<ComposeEmailRequest?>(null) }

    LaunchedEffect(externalComposeRequest) {
        if (externalComposeRequest != null) {
            composeRequest = externalComposeRequest
            onExternalComposeConsumed()
        }
    }

    LaunchedEffect(zohoCredentials.isReadyToSend) {
        if (zohoCredentials.isReadyToSend && inboxMessages.isEmpty() && sentMessages.isEmpty()) {
            onRefreshAll()
        }
    }

    // Keep selectedMessage synchronized if star/unread changes
    val allCombined = remember(inboxMessages, sentMessages) {
        (inboxMessages + sentMessages)
            .distinctBy { it.messageId }
            .sortedByDescending { it.receivedTimeMs }
    }
    val syncedSelected = remember(selectedMessage, allCombined) {
        selectedMessage?.let { sel -> allCombined.firstOrNull { it.messageId == sel.messageId } ?: sel }
    }

    LaunchedEffect(externalOpenMessageId, allCombined) {
        if (!externalOpenMessageId.isNullOrBlank()) {
            val target = allCombined.firstOrNull { it.messageId == externalOpenMessageId }
            if (target != null) {
                selectedMessage = target
                loadedBody = target.bodyText.ifBlank { target.snippet }
                onMarkMessageRead(target)
                isLoadingBody = true
                onLoadBody(target) { full ->
                    loadedBody = full
                    isLoadingBody = false
                }
                onExternalOpenMessageConsumed()
            }
        }
    }

    // Match messages against scraped JobLeads for the smart "Recruiters" folder & badges
    val leadMatcher = remember(leads) {
        val byEmail = leads.filter { it.contactEmail.isNotBlank() }
            .associateBy { it.contactEmail.lowercase() }
        val byDomain = leads.filter { it.contactEmail.contains("@") }
            .mapNotNull { lead ->
                val domain = lead.contactEmail.lowercase().substringAfter("@")
                if (domain in setOf("gmail.com", "yahoo.com", "outlook.com", "hotmail.com")) null
                else domain to lead
            }.toMap()
        Pair(byEmail, byDomain)
    }

    fun matchLeadForMessage(msg: MailMessage): JobLead? {
        val (byEmail, byDomain) = leadMatcher
        val candidates = listOf(extractRawEmail(msg.fromAddress).lowercase(), extractRawEmail(msg.toAddress).lowercase())
        for (addr in candidates) {
            byEmail[addr]?.let { return it }
            val dom = addr.substringAfter("@", "")
            if (dom.isNotBlank()) byDomain[dom]?.let { return it }
        }
        return null
    }

    val recruiterMessages = remember(allCombined, leads) {
        allCombined.filter { matchLeadForMessage(it) != null }
    }
    val unreadInboxCount = remember(inboxMessages) { inboxMessages.count { it.unread } }
    val starredCount = remember(allCombined) { allCombined.count { it.starred } }
    val leadDrafts = remember(leads) {
        leads.filter { it.statusEnum == LeadStatus.READY && it.contactEmail.isNotBlank() && (it.draftBody.isNotBlank() || it.draftSubject.isNotBlank()) }
    }
    val totalDraftsCount = localDrafts.size + leadDrafts.size

    val visibleMessages = remember(activeFolder, inboxMessages, sentMessages, allCombined, recruiterMessages, searchQuery, filterAttachmentsOnly) {
        val base = when (activeFolder) {
            MailFolder.INBOX -> inboxMessages
            MailFolder.UNREAD -> allCombined.filter { it.unread }
            MailFolder.STARRED -> allCombined.filter { it.starred }
            MailFolder.RECRUITERS -> recruiterMessages
            MailFolder.SENT -> sentMessages
            MailFolder.ALL_MAIL -> allCombined
            MailFolder.DRAFTS -> emptyList()
        }
        val q = searchQuery.trim().lowercase()
        base.filter { msg ->
            val matchesAttach = !filterAttachmentsOnly || msg.hasAttachment
            val matchesSearch = q.isBlank() ||
                q in msg.subject.lowercase() ||
                q in msg.fromAddress.lowercase() ||
                q in msg.toAddress.lowercase() ||
                q in msg.snippet.lowercase()
            matchesAttach && matchesSearch
        }
    }

    // FULL-SCREEN COMPOSER OVERLAY
    composeRequest?.let { req ->
        FullMailComposerScreen(
            request = req,
            zohoCredentials = zohoCredentials,
            defaultResume = defaultResume,
            isAiBusy = isAiBusy,
            onClose = { composeRequest = null },
            onSaveDraft = onSaveLocalDraft,
            onAiAssist = onAiAssist,
            onSend = onSendFullEmail,
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isSplitScreen = maxWidth >= 840.dp

        // COMPACT PHONE: FULL-SCREEN READER OVERLAY
        if (!isSplitScreen && syncedSelected != null) {
            FullMailReaderPane(
                message = syncedSelected,
                bodyText = loadedBody,
                isLoadingBody = isLoadingBody,
                matchedLead = matchLeadForMessage(syncedSelected),
                isAiBusy = isAiBusy,
                showBackButton = true,
                onBack = { selectedMessage = null },
                onToggleStar = { onToggleStar(syncedSelected.messageId) },
                onToggleUnread = { onToggleReadStatus(syncedSelected) },
                onDelete = {
                    onDeleteMessage(syncedSelected) { selectedMessage = null }
                },
                onReply = { replyReq -> composeRequest = replyReq },
                onAiSmartReply = { instruction ->
                    val target = if (syncedSelected.folderType == "SENT") syncedSelected.toAddress else syncedSelected.fromAddress
                    val cleanTo = extractRawEmail(target)
                    val replySubj = if (syncedSelected.subject.startsWith("Re:", true)) syncedSelected.subject else "Re: ${syncedSelected.subject}"
                    val contextBody = loadedBody.ifBlank { syncedSelected.snippet }
                    onAiAssist(cleanTo, replySubj, contextBody, instruction) { genSubj, genBody ->
                        composeRequest = ComposeEmailRequest(
                            to = cleanTo,
                            subject = genSubj.ifBlank { replySubj },
                            body = genBody,
                            incomingContext = contextBody,
                            attachResume = true,
                        )
                    }
                },
            )
            return@BoxWithConstraints
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(292.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = "RelayDesk Mail",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = zohoCredentials.accountEmail.ifBlank { "Connect Zoho Mail in Settings" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                        MailFolder.entries.forEach { folder ->
                            val count = when (folder) {
                                MailFolder.INBOX -> unreadInboxCount
                                MailFolder.UNREAD -> unreadInboxCount
                                MailFolder.STARRED -> starredCount
                                MailFolder.RECRUITERS -> recruiterMessages.size
                                MailFolder.SENT -> sentMessages.size
                                MailFolder.DRAFTS -> totalDraftsCount
                                MailFolder.ALL_MAIL -> allCombined.size
                            }
                            NavigationDrawerItem(
                                label = { Text(folder.label) },
                                icon = { Icon(folderIcon(folder), contentDescription = null) },
                                badge = if (count > 0) {
                                    { Text(count.toString(), style = MaterialTheme.typography.labelMedium) }
                                } else null,
                                selected = activeFolder == folder,
                                onClick = {
                                    onSelectFolder(folder)
                                    scope.launch { drawerState.close() }
                                },
                                modifier = Modifier.testTag("mail_drawer_${folder.name.lowercase()}"),
                            )
                        }

                        Spacer(Modifier.weight(1f))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        NavigationDrawerItem(
                            label = { Text("Sync Recruiter Replies") },
                            icon = { Icon(Icons.Default.Sync, contentDescription = null) },
                            selected = false,
                            onClick = {
                                onSyncReplies()
                                scope.launch { drawerState.close() }
                            },
                        )
                        NavigationDrawerItem(
                            label = { Text("Zoho Mail API Setup") },
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                onOpenSettingsApiKeys()
                            },
                        )
                    }
                }
            }
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                // LEFT / MAIN THREAD LIST PANE
                Box(
                    modifier = Modifier
                        .weight(if (isSplitScreen) 0.44f else 1f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // FLOATING PILL SEARCH BAR (GMAIL / SPARK STYLE)
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                                .height(52.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("mail_drawer_button"),
                                ) {
                                    Icon(Icons.Default.Menu, contentDescription = "Open mail folders")
                                }
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Search in ${activeFolder.label}...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("mail_search_input"),
                                    )
                                }
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(
                                    onClick = onRefreshAll,
                                    enabled = !isLoading && zohoCredentials.isReadyToSend,
                                    modifier = Modifier.testTag("mail_refresh_button"),
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Refresh, contentDescription = "Refresh mail")
                                    }
                                }
                            }
                        }

                        // HORIZONTAL FOLDER STRIP
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 18.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MailFolder.entries.forEach { folder ->
                                val badge = when (folder) {
                                    MailFolder.INBOX -> if (unreadInboxCount > 0) " ($unreadInboxCount)" else ""
                                    MailFolder.RECRUITERS -> if (recruiterMessages.isNotEmpty()) " (${recruiterMessages.size})" else ""
                                    MailFolder.DRAFTS -> if (totalDraftsCount > 0) " ($totalDraftsCount)" else ""
                                    MailFolder.STARRED -> if (starredCount > 0) " ($starredCount)" else ""
                                    else -> ""
                                }
                                FilterChip(
                                    selected = activeFolder == folder,
                                    onClick = { onSelectFolder(folder) },
                                    label = { Text("${folder.label}$badge") },
                                    modifier = Modifier.testTag("mail_folder_${folder.name.lowercase()}"),
                                )
                            }
                        }

                        // SUB-TOOLBAR: FOLDER TITLE + ATTACHMENT FILTER + SYNC REPLIES
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = activeFolder.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (activeFolder != MailFolder.DRAFTS) {
                                    FilterChip(
                                        selected = filterAttachmentsOnly,
                                        onClick = { filterAttachmentsOnly = !filterAttachmentsOnly },
                                        leadingIcon = {
                                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(14.dp))
                                        },
                                        label = { Text("Files", style = MaterialTheme.typography.labelMedium) },
                                    )
                                }
                            }
                            if (zohoCredentials.isReadyToSend) {
                                FilledTonalButton(
                                    onClick = onSyncReplies,
                                    enabled = !isLoading,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("sync_replies_button"),
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Sync Replies", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        if (errorMessage != null) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        // CONTENT AREA: DRAFTS vs LIVE MAILBOX
                        if (activeFolder == MailFolder.DRAFTS) {
                            if (localDrafts.isEmpty() && leadDrafts.isEmpty()) {
                                EmptyStateCard(
                                    icon = Icons.Default.Drafts,
                                    title = "No saved drafts yet",
                                    subtitle = "Tap Compose to write a draft, or AI-draft cover letters from your Leads tab.",
                                    actionLabel = "Compose New",
                                    onAction = { composeRequest = ComposeEmailRequest() },
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 92.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(localDrafts, key = { it.id }) { draft ->
                                        DraftCard(
                                            label = "Saved Draft",
                                            to = draft.toAddress.ifBlank { "(No recipient)" },
                                            subject = draft.subject.ifBlank { "(No subject)" },
                                            snippet = draft.bodyText,
                                            timeMs = draft.updatedAtMs,
                                            onOpen = {
                                                composeRequest = ComposeEmailRequest(
                                                    draftId = draft.id,
                                                    to = draft.toAddress,
                                                    cc = draft.ccAddress,
                                                    bcc = draft.bccAddress,
                                                    subject = draft.subject,
                                                    body = draft.bodyText,
                                                    attachResume = draft.attachResume,
                                                )
                                            },
                                            onDelete = { onDeleteLocalDraft(draft.id) },
                                        )
                                    }
                                    items(leadDrafts, key = { "lead_draft_${it.id}" }) { lead ->
                                        DraftCard(
                                            label = "AI Lead Draft · ${lead.companyName}",
                                            to = lead.contactEmail,
                                            subject = lead.draftSubject.ifBlank { "Application for ${lead.jobTitle}" },
                                            snippet = lead.draftBody,
                                            timeMs = lead.updatedAt?.toDate()?.time ?: 0L,
                                            onOpen = {
                                                composeRequest = ComposeEmailRequest(
                                                    to = lead.contactEmail,
                                                    subject = lead.draftSubject.ifBlank { "Application for ${lead.jobTitle}" },
                                                    body = lead.draftBody,
                                                    attachResume = true,
                                                )
                                            },
                                            onDelete = null,
                                        )
                                    }
                                }
                            }
                        } else if (!zohoCredentials.isReadyToSend) {
                            EmptyStateCard(
                                icon = Icons.Default.Inbox,
                                title = "Connect Zoho Mail to activate full inbox",
                                subtitle = "Link your Zoho Mail account via OAuth2 (all 7 regions) or SMTP/IMAP in Settings → API Keys Hub. You can still write and save AI drafts anytime.",
                                actionLabel = "Open API Keys Hub",
                                onAction = onOpenSettingsApiKeys,
                            )
                        } else if (visibleMessages.isEmpty() && !isLoading) {
                            EmptyStateCard(
                                icon = folderIcon(activeFolder),
                                title = "Nothing in ${activeFolder.label}",
                                subtitle = if (searchQuery.isNotBlank()) {
                                    "Try clearing your search or switching folders."
                                } else {
                                    "Tap Refresh to sync your Zoho Mail threads."
                                },
                                actionLabel = "Refresh Mailbox",
                                onAction = onRefreshAll,
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 92.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(visibleMessages, key = { it.messageId }) { msg ->
                                    val matched = matchLeadForMessage(msg)
                                    val isSelected = isSplitScreen && syncedSelected?.messageId == msg.messageId
                                    MailListItemCard(
                                        message = msg,
                                        matchedLead = matched,
                                        isSelected = isSelected,
                                        showFolderTag = activeFolder in setOf(MailFolder.ALL_MAIL, MailFolder.STARRED, MailFolder.RECRUITERS),
                                        onToggleStar = { onToggleStar(msg.messageId) },
                                        onClick = {
                                            selectedMessage = msg
                                            loadedBody = msg.bodyText.ifBlank { msg.snippet }
                                            onMarkMessageRead(msg)
                                            isLoadingBody = true
                                            onLoadBody(msg) { full ->
                                                loadedBody = full
                                                isLoadingBody = false
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // EXTENDED COMPOSE FAB
                    ExtendedFloatingActionButton(
                        onClick = { composeRequest = ComposeEmailRequest() },
                        icon = { Icon(Icons.Default.Create, contentDescription = null) },
                        text = { Text("Compose") },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .testTag("compose_email_fab"),
                    )
                }

                // EXPANDED TABLET / FOLDABLE: SIDE-BY-SIDE READER PANE
                if (isSplitScreen) {
                    VerticalDivider()
                    Box(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight()
                    ) {
                        if (syncedSelected != null) {
                            FullMailReaderPane(
                                message = syncedSelected,
                                bodyText = loadedBody,
                                isLoadingBody = isLoadingBody,
                                matchedLead = matchLeadForMessage(syncedSelected),
                                isAiBusy = isAiBusy,
                                showBackButton = false,
                                onBack = { selectedMessage = null },
                                onToggleStar = { onToggleStar(syncedSelected.messageId) },
                                onToggleUnread = { onToggleReadStatus(syncedSelected) },
                                onDelete = { onDeleteMessage(syncedSelected) { selectedMessage = null } },
                                onReply = { replyReq -> composeRequest = replyReq },
                                onAiSmartReply = { instruction ->
                                    val target = if (syncedSelected.folderType == "SENT") syncedSelected.toAddress else syncedSelected.fromAddress
                                    val cleanTo = extractRawEmail(target)
                                    val replySubj = if (syncedSelected.subject.startsWith("Re:", true)) syncedSelected.subject else "Re: ${syncedSelected.subject}"
                                    val contextBody = loadedBody.ifBlank { syncedSelected.snippet }
                                    onAiAssist(cleanTo, replySubj, contextBody, instruction) { genSubj, genBody ->
                                        composeRequest = ComposeEmailRequest(
                                            to = cleanTo,
                                            subject = genSubj.ifBlank { replySubj },
                                            body = genBody,
                                            incomingContext = contextBody,
                                            attachResume = true,
                                        )
                                    }
                                },
                            )
                        } else {
                            EmptyStateCard(
                                icon = Icons.Default.Search,
                                title = "Select an email to read",
                                subtitle = "Pick any conversation on the left to read, star, forward, or draft an AI Smart Reply.",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MailListItemCard(
    message: MailMessage,
    matchedLead: JobLead?,
    isSelected: Boolean,
    showFolderTag: Boolean,
    onToggleStar: () -> Unit,
    onClick: () -> Unit,
) {
    val isSent = message.folderType == "SENT"
    val primaryAddress = if (isSent) message.toAddress else message.fromAddress
    val displayName = remember(primaryAddress, isSent) {
        val name = senderDisplayName(primaryAddress)
        if (isSent) "To: $name" else name
    }
    val dateLabel = remember(message.receivedTimeMs) { formatRelativeMailDate(message.receivedTimeMs) }

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            message.unread -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isSelected || message.unread) 1.25.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mail_row_${message.messageId}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box {
                MailSenderAvatar(
                    address = primaryAddress,
                    sizeDp = 42,
                    highlightUnread = message.unread,
                )
                if (message.unread) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (message.unread) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (dateLabel.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (message.unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (message.unread) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }

                val cleanSubject = remember(message.subject) {
                    com.example.engine.EmailContentSanitizer.decodeHtmlEntities(message.subject).trim().ifBlank { "(No Subject)" }
                }
                val cleanSnippet = remember(message.snippet) {
                    com.example.engine.EmailContentSanitizer.cleanHtmlToReadableText(message.snippet)
                }

                Text(
                    text = cleanSubject,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (message.unread) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (cleanSnippet.isNotBlank()) {
                    Text(
                        text = cleanSnippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (matchedLead != null) {
                            BadgePill(
                                text = "Recruiter · ${matchedLead.companyName.ifBlank { "Match" }}",
                                containerColor = SemanticSuccess.copy(alpha = 0.14f),
                                contentColor = SemanticSuccess,
                            )
                        }
                        if (showFolderTag) {
                            BadgePill(
                                text = if (isSent) "Sent" else "Inbox",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (message.hasAttachment) {
                            Icon(
                                Icons.Default.AttachFile,
                                contentDescription = "Has attachment",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }

                    Icon(
                        imageVector = if (message.starred) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = if (message.starred) "Unstar" else "Star",
                        tint = if (message.starred) SemanticWarning else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .size(22.dp)
                            .clickable(onClick = onToggleStar),
                    )
                }
            }
        }
    }
}

@Composable
private fun DraftCard(
    label: String,
    to: String,
    subject: String,
    snippet: String,
    timeMs: Long,
    onOpen: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BadgePill(
                        text = label,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    if (timeMs > 0L) {
                        Text(
                            text = formatRelativeMailDate(timeMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text("To: $to", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subject, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (snippet.isNotBlank()) {
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete draft", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

private fun folderIcon(folder: MailFolder): ImageVector = when (folder) {
    MailFolder.INBOX -> Icons.Default.Inbox
    MailFolder.UNREAD -> Icons.Default.MarkEmailUnread
    MailFolder.STARRED -> Icons.Default.Star
    MailFolder.RECRUITERS -> Icons.Default.WorkOutline
    MailFolder.SENT -> Icons.AutoMirrored.Filled.Send
    MailFolder.DRAFTS -> Icons.Default.Drafts
    MailFolder.ALL_MAIL -> Icons.Default.AllInbox
}
