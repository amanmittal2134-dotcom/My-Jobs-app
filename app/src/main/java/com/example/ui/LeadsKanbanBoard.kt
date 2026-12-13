package com.example.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.JobLead
import com.example.data.KanbanStage
import com.example.data.LeadStatus
import com.example.engine.KanbanCsvExporter
import com.example.ui.theme.LiquidGlassContainer
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LeadsKanbanBoard(
    leads: List<JobLead>,
    allWorkspaceLeads: List<JobLead> = leads,
    onInspectLead: (JobLead) -> Unit,
    onMoveStage: (JobLead, KanbanStage, String?) -> Unit,
    onSaveNotes: (String, String) -> Unit,
    onSendNow: (JobLead) -> Unit,
    onOpenCoverLetterStudio: (JobLead) -> Unit = {},
    onOpenUrl: (String) -> Unit,
    onDialPhone: (String) -> Unit,
    onNotifyMessage: (Boolean, String) -> Unit = { _, _ -> },
) {
    val tokens = LocalDesignTokens.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val lazyRowState = rememberLazyListState()
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = lazyRowState)

    val leadsByStage = remember(leads) {
        val grouped = leads.groupBy { it.kanbanStage }
        KanbanStage.entries.associateWith { stage -> grouped[stage].orEmpty() }
    }

    // Active drag state (long-press any card to drop onto bottom stage dock)
    var boardOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var draggingLead by remember { mutableStateOf<JobLead?>(null) }
    var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
    val dropZoneBounds = remember { mutableStateMapOf<KanbanStage, Rect>() }
    val hoveredDropStage = remember(draggingLead, dragPointerInRoot, dropZoneBounds.toMap()) {
        if (draggingLead == null) null
        else dropZoneBounds.entries.firstOrNull { (_, rect) -> rect.contains(dragPointerInRoot) }?.key
    }

    var editingStageLead by remember { mutableStateOf<JobLead?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { boardOriginInRoot = it.positionInRoot() }
            .testTag("leads_kanban_board"),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Pipeline Stage Quick-Jump Ribbon & Conversion Stats
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KanbanStage.entries.forEachIndexed { idx, stage ->
                    val count = leadsByStage[stage]?.size ?: 0
                    val stageColor = stageAccentColor(stage)
                    Surface(
                        onClick = { scope.launch { lazyRowState.animateScrollToItem(idx) } },
                        shape = tokens.chipShape,
                        color = stageColor.copy(alpha = 0.13f),
                        border = BorderStroke(1.dp, stageColor.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("kanban_pill_${stage.name.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(stageColor)
                            )
                            Text(
                                text = "${stage.title} ($count)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Helpful funnel & Export CSV action bar
            val appliedCount = leadsByStage[KanbanStage.APPLIED]?.size ?: 0
            val interviewingCount = leadsByStage[KanbanStage.INTERVIEWING]?.size ?: 0
            val offerCount = leadsByStage[KanbanStage.OFFER]?.size ?: 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "$appliedCount applied · $interviewingCount interviewing · $offerCount offers · Long-press card to move",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = { showExportDialog = true },
                    enabled = allWorkspaceLeads.isNotEmpty() || leads.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("kanban_export_csv_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Export CSV",
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Export CSV",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }

            // 2. Responsive Horizontal Kanban Columns
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val columnWidth = if (maxWidth >= 600.dp) {
                    312.dp
                } else {
                    (maxWidth - 46.dp).coerceIn(268.dp, 328.dp)
                }

                LazyRow(
                    state = lazyRowState,
                    flingBehavior = snapBehavior,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(KanbanStage.entries, key = { it.name }) { stage ->
                        val columnLeads = leadsByStage[stage].orEmpty()
                        KanbanColumn(
                            stage = stage,
                            leads = columnLeads,
                            draggingLeadId = draggingLead?.id,
                            modifier = Modifier
                                .width(columnWidth)
                                .fillMaxHeight()
                                .testTag("kanban_column_${stage.name.lowercase()}"),
                            onInspectLead = onInspectLead,
                            onEditStageOrNote = { editingStageLead = it },
                            onMoveStage = { lead, target -> onMoveStage(lead, target, null) },
                            onSendNow = onSendNow,
                            onOpenCoverLetterStudio = onOpenCoverLetterStudio,
                            onOpenUrl = onOpenUrl,
                            onDialPhone = onDialPhone,
                            onDragStart = { lead, rootPos ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                draggingLead = lead
                                dragPointerInRoot = rootPos
                            },
                            onDragMove = { rootPos ->
                                dragPointerInRoot = rootPos
                            },
                            onDragEnd = {
                                val lead = draggingLead
                                val target = hoveredDropStage
                                if (lead != null && target != null && target != lead.kanbanStage) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onMoveStage(lead, target, null)
                                }
                                draggingLead = null
                            },
                            onDragCancel = {
                                draggingLead = null
                            },
                        )
                    }
                }
            }
        }

        // 3. Floating Stage Drop Dock (appears while dragging a Kanban card)
        AnimatedVisibility(
            visible = draggingLead != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .zIndex(20f),
        ) {
            KanbanDropDock(
                currentStage = draggingLead?.kanbanStage,
                hoveredStage = hoveredDropStage,
                onUpdateBounds = { stage, rect -> dropZoneBounds[stage] = rect },
            )
        }

        // 4. Floating Ghost Preview Following Finger While Dragging
        draggingLead?.let { activeLead ->
            val localOffset = dragPointerInRoot - boardOriginInRoot
            Surface(
                shape = tokens.cardShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .zIndex(30f)
                    .graphicsLayer {
                        translationX = (localOffset.x - 180f).coerceAtLeast(12f)
                        translationY = (localOffset.y - 110f).coerceAtLeast(12f)
                    }
                    .width(210.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = activeLead.jobTitle.ifBlank { "Untitled Role" },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = hoveredDropStage?.let { "Drop into ${it.title}" }
                            ?: activeLead.companyName.ifBlank { "Drag onto a stage below" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    // 5. Stage Switcher & Interview/Offer Note Dialog
    editingStageLead?.let { lead ->
        KanbanStageAndNotesDialog(
            lead = lead,
            onDismiss = { editingStageLead = null },
            onSave = { targetStage, noteText ->
                if (targetStage != lead.kanbanStage) {
                    onMoveStage(lead, targetStage, noteText)
                } else {
                    onSaveNotes(lead.id, noteText)
                }
                editingStageLead = null
            },
        )
    }

    // 6. Export CSV Report Dialog (Save to Device via SAF or Share via FileProvider)
    if (showExportDialog) {
        KanbanCsvExportDialog(
            filteredLeads = leads,
            allWorkspaceLeads = allWorkspaceLeads,
            onDismiss = { showExportDialog = false },
            onNotifyMessage = onNotifyMessage,
        )
    }
}

@Composable
private fun KanbanColumn(
    stage: KanbanStage,
    leads: List<JobLead>,
    draggingLeadId: String?,
    modifier: Modifier = Modifier,
    onInspectLead: (JobLead) -> Unit,
    onEditStageOrNote: (JobLead) -> Unit,
    onMoveStage: (JobLead, KanbanStage) -> Unit,
    onSendNow: (JobLead) -> Unit,
    onOpenCoverLetterStudio: (JobLead) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDialPhone: (String) -> Unit,
    onDragStart: (JobLead, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val stageColor = stageAccentColor(stage)
    val columnContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxSize()) {
            // Column Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(stageColor.copy(alpha = if (LocalIsDarkTheme.current) 0.16f else 0.10f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = stageColor.copy(alpha = 0.20f),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = stageIcon(stage),
                            contentDescription = null,
                            tint = stageColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stage.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stage.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BadgePill(
                    text = leads.size.toString(),
                    containerColor = stageColor.copy(alpha = 0.18f),
                    contentColor = stageColor,
                )
            }

            HorizontalDivider(color = stageColor.copy(alpha = 0.22f))

            if (leads.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = stageIcon(stage),
                            contentDescription = null,
                            tint = stageColor.copy(alpha = 0.45f),
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = "No roles in ${stage.title}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stageEmptyHint(stage),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        items = leads,
                        key = { it.id.ifBlank { "${it.jobTitle}_${it.companyName}_${it.jobUrl}" } },
                    ) { lead ->
                        KanbanLeadCard(
                            lead = lead,
                            stage = stage,
                            stageColor = stageColor,
                            isBeingDragged = draggingLeadId == lead.id,
                            onInspect = { onInspectLead(lead) },
                            onEditStageOrNote = { onEditStageOrNote(lead) },
                            onMoveStage = { target -> onMoveStage(lead, target) },
                            onSendNow = { onSendNow(lead) },
                            onOpenCoverLetter = { onOpenCoverLetterStudio(lead) },
                            onOpenUrl = onOpenUrl,
                            onDialPhone = onDialPhone,
                            onDragStart = { rootPos -> onDragStart(lead, rootPos) },
                            onDragMove = onDragMove,
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragCancel,
                        )
                    }
                }
            }
        }
    }

    if (tokens.isLiquidGlass) {
        LiquidGlassContainer(
            shape = tokens.cardShape,
            modifier = modifier,
            elevationShadow = 4.dp,
        ) {
            columnContent()
        }
    } else {
        Surface(
            shape = tokens.cardShape,
            color = if (tokens.useTonalCards) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = if (tokens.cardBorderWidth > 0.dp) tokens.cardBorderWidth else 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
            ),
            modifier = modifier,
        ) {
            columnContent()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KanbanLeadCard(
    lead: JobLead,
    stage: KanbanStage,
    stageColor: Color,
    isBeingDragged: Boolean,
    onInspect: () -> Unit,
    onEditStageOrNote: () -> Unit,
    onMoveStage: (KanbanStage) -> Unit,
    onSendNow: () -> Unit,
    onOpenCoverLetter: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDialPhone: (String) -> Unit,
    onDragStart: (Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    var cardPositionInRoot by remember { mutableStateOf(Offset.Zero) }
    val prevStage = KanbanStage.entries.getOrNull(stage.ordinal - 1)
    val nextStage = KanbanStage.entries.getOrNull(stage.ordinal + 1)

    Surface(
        shape = tokens.innerTileShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isBeingDragged) 1.5.dp else 1.dp,
            color = if (isBeingDragged) stageColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (isBeingDragged) 0.42f else 1f }
            .onGloballyPositioned { cardPositionInRoot = it.positionInRoot() }
            .pointerInput(lead.id, stage) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        onDragStart(cardPositionInRoot + localOffset)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        onDragMove(cardPositionInRoot + change.position)
                    },
                    onDragEnd = onDragEnd,
                    onDragCancel = onDragCancel,
                )
            }
            .clickable(onClick = onInspect)
            .testTag("kanban_card_${lead.id}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Badges row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                        text = "${lead.aiMatchScore}%",
                        containerColor = scoreColor.copy(alpha = 0.14f),
                        contentColor = scoreColor,
                    )
                }
                if (lead.statusEnum == LeadStatus.REPLIED ||
                    lead.statusEnum == LeadStatus.SENT ||
                    lead.statusEnum == LeadStatus.BOUNCED
                ) {
                    val subColor = when (lead.statusEnum) {
                        LeadStatus.REPLIED -> SemanticSuccess
                        LeadStatus.BOUNCED -> SemanticDanger
                        else -> SemanticInfo
                    }
                    BadgePill(
                        text = lead.statusEnum.label,
                        containerColor = subColor.copy(alpha = 0.14f),
                        contentColor = subColor,
                    )
                }
            }

            // Title & Company
            Text(
                text = lead.jobTitle.ifBlank { "Untitled Role" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(lead.companyName.ifBlank { "Company TBD" })
                    if (lead.location.isNotBlank()) append(" · ${lead.location}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            // Contact Affordances Row
            if (lead.contactEmail.isNotBlank() || lead.contactPhone.isNotBlank() || lead.bestExternalLink.isNotBlank()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (lead.contactEmail.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            Icon(
                                Icons.Default.Email,
                                contentDescription = "Has email",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = lead.contactEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (lead.contactPhone.isNotBlank()) {
                        Surface(
                            onClick = { onDialPhone(lead.contactPhone) },
                            shape = tokens.chipShape,
                            color = SemanticSuccess.copy(alpha = 0.12f),
                        ) {
                            Icon(
                                Icons.Default.Phone,
                                contentDescription = "Call recruiter",
                                tint = SemanticSuccess,
                                modifier = Modifier.padding(5.dp).size(13.dp),
                            )
                        }
                    }
                    if (lead.bestExternalLink.isNotBlank()) {
                        Surface(
                            onClick = { onOpenUrl(lead.bestExternalLink) },
                            shape = tokens.chipShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open job link",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(5.dp).size(13.dp),
                            )
                        }
                    }
                }
            }

            // Stage Note Preview
            if (lead.stageNotes.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = stageColor.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = lead.stageNotes,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Quick Stage Controls & Actions Row (48dp-safe touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = { prevStage?.let(onMoveStage) },
                    enabled = prevStage != null,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .testTag("kanban_prev_${lead.id}"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = prevStage?.let { "Move back to ${it.title}" } ?: "At first stage",
                        modifier = Modifier.size(16.dp),
                    )
                }

                FilledTonalButton(
                    onClick = onEditStageOrNote,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("kanban_stage_note_${lead.id}"),
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (lead.stageNotes.isBlank()) "Move / Note" else "Edit Note",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }

                IconButton(
                    onClick = onOpenCoverLetter,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .testTag("kanban_ai_cover_${lead.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Generate AI cover letter",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }

                if (stage == KanbanStage.PROSPECTS && lead.contactEmail.isNotBlank()) {
                    IconButton(
                        onClick = onSendNow,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .testTag("kanban_send_${lead.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send application email",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                IconButton(
                    onClick = { nextStage?.let(onMoveStage) },
                    enabled = nextStage != null,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .testTag("kanban_next_${lead.id}"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = nextStage?.let { "Advance to ${it.title}" } ?: "At final stage",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun KanbanDropDock(
    currentStage: KanbanStage?,
    hoveredStage: KanbanStage?,
    onUpdateBounds: (KanbanStage, Rect) -> Unit,
) {
    val tokens = LocalDesignTokens.current
    Surface(
        shape = tokens.cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("kanban_drop_dock"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = hoveredStage?.let { "Release to move to ${it.title}" } ?: "Drop onto a stage",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                KanbanStage.entries.forEach { stage ->
                    val isHovered = hoveredStage == stage
                    val isCurrent = currentStage == stage
                    val color = stageAccentColor(stage)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isHovered -> color.copy(alpha = 0.28f)
                            isCurrent -> MaterialTheme.colorScheme.surfaceVariant
                            else -> color.copy(alpha = 0.10f)
                        },
                        border = BorderStroke(
                            width = if (isHovered) 2.dp else 1.dp,
                            color = if (isHovered) color else color.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .onGloballyPositioned { coords ->
                                onUpdateBounds(stage, coords.boundsInRoot())
                            },
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = stageIcon(stage),
                                contentDescription = stage.title,
                                tint = color,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stage.title,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isHovered) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KanbanStageAndNotesDialog(
    lead: JobLead,
    onDismiss: () -> Unit,
    onSave: (KanbanStage, String) -> Unit,
) {
    var selectedStage by remember(lead.id) { mutableStateOf(lead.kanbanStage) }
    var noteText by remember(lead.id) { mutableStateOf(lead.stageNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = lead.jobTitle.ifBlank { "Update Application Stage" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (lead.companyName.isNotBlank()) {
                    Text(
                        text = lead.companyName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pipeline Stage", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    KanbanStage.entries.forEach { stage ->
                        FilterChip(
                            selected = selectedStage == stage,
                            onClick = { selectedStage = stage },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (selectedStage == stage) Icons.Default.Check else stageIcon(stage),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(stage.title) },
                            modifier = Modifier.testTag("dialog_stage_${stage.name.lowercase()}"),
                        )
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Interview / Offer Notes") },
                    placeholder = { Text("e.g. Round 2 on Thu 3 PM · 18 LPA budget") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("kanban_stage_notes_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedStage, noteText) },
                modifier = Modifier.testTag("kanban_stage_save_button"),
            ) {
                Text("Save Stage")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun stageAccentColor(stage: KanbanStage): Color = when (stage) {
    KanbanStage.PROSPECTS -> MaterialTheme.colorScheme.primary
    KanbanStage.APPLIED -> SemanticInfo
    KanbanStage.INTERVIEWING -> SemanticWarning
    KanbanStage.OFFER -> SemanticSuccess
    KanbanStage.CLOSED -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun stageIcon(stage: KanbanStage): ImageVector = when (stage) {
    KanbanStage.PROSPECTS -> Icons.Default.WorkOutline
    KanbanStage.APPLIED -> Icons.AutoMirrored.Filled.Send
    KanbanStage.INTERVIEWING -> Icons.Default.Groups
    KanbanStage.OFFER -> Icons.Default.EmojiEvents
    KanbanStage.CLOSED -> Icons.Default.Archive
}

private fun stageEmptyHint(stage: KanbanStage): String = when (stage) {
    KanbanStage.PROSPECTS -> "Scraped jobs waiting for outreach or application appear here."
    KanbanStage.APPLIED -> "Sent Zoho emails and manually applied jobs track here."
    KanbanStage.INTERVIEWING -> "Move cards here when recruiters reply or book rounds."
    KanbanStage.OFFER -> "Celebrate and track job offers & compensation notes here."
    KanbanStage.CLOSED -> "Rejected, skipped, or bounced roles stay archived here."
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KanbanCsvExportDialog(
    filteredLeads: List<JobLead>,
    allWorkspaceLeads: List<JobLead>,
    onDismiss: () -> Unit,
    onNotifyMessage: (Boolean, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasFilterDifference = allWorkspaceLeads.size != filteredLeads.size

    var exportAllWorkspace by remember(hasFilterDifference, filteredLeads.size) {
        mutableStateOf(filteredLeads.isEmpty() || !hasFilterDifference)
    }
    var includeClosed by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }

    val selectedPool = if (exportAllWorkspace) allWorkspaceLeads else filteredLeads
    val exportRows = remember(selectedPool, includeClosed) {
        if (includeClosed) selectedPool else selectedPool.filter { it.kanbanStage != KanbanStage.CLOSED }
    }
    val historyCount = remember(exportRows) {
        exportRows.sumOf { maxOf(1, it.stageHistory.size) }
    }
    val stageBreakdown = remember(exportRows) {
        val grouped = exportRows.groupBy { it.kanbanStage }
        KanbanStage.entries.mapNotNull { stage ->
            val count = grouped[stage]?.size ?: 0
            if (count > 0) "${stage.title}: $count" else null
        }.joinToString(" · ").ifBlank { "No matching applications" }
    }
    val suggestedFileName = remember { KanbanCsvExporter.suggestedFileName() }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isExporting = true
        scope.launch {
            val csvText = withContext(Dispatchers.Default) {
                KanbanCsvExporter.buildCsvReport(
                    leads = selectedPool,
                    includeClosed = includeClosed,
                )
            }
            val result = withContext(Dispatchers.IO) {
                KanbanCsvExporter.writeCsvToUri(context, uri, csvText)
            }
            isExporting = false
            result.onSuccess {
                onNotifyMessage(true, "Saved CSV report (${exportRows.size} applications).")
                onDismiss()
            }.onFailure { err ->
                onNotifyMessage(false, err.localizedMessage ?: "Failed to write CSV file.")
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Export Kanban CSV Report",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${exportRows.size} applications · $historyCount history events",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (hasFilterDifference) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Scope", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = !exportAllWorkspace,
                                onClick = { exportAllWorkspace = false },
                                label = { Text("Filtered (${filteredLeads.size})") },
                                modifier = Modifier.testTag("csv_scope_filtered_chip"),
                            )
                            FilterChip(
                                selected = exportAllWorkspace,
                                onClick = { exportAllWorkspace = true },
                                label = { Text("All Workspace (${allWorkspaceLeads.size})") },
                                modifier = Modifier.testTag("csv_scope_all_chip"),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Include Closed Stages",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Rejected, skipped, and bounced roles",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = includeClosed,
                        onCheckedChange = { includeClosed = it },
                        modifier = Modifier.testTag("csv_include_closed_switch"),
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stageBreakdown,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "File: $suggestedFileName",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Includes stage, status, contact info, notes & full status timeline.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            isExporting = true
                            scope.launch {
                                val csvText = withContext(Dispatchers.Default) {
                                    KanbanCsvExporter.buildCsvReport(
                                        leads = selectedPool,
                                        includeClosed = includeClosed,
                                    )
                                }
                                val uriRes = withContext(Dispatchers.IO) {
                                    KanbanCsvExporter.createShareableCsvUri(
                                        context = context,
                                        fileName = suggestedFileName,
                                        csvContent = csvText,
                                    )
                                }
                                isExporting = false
                                uriRes.onSuccess { uri ->
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/csv"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, "RelayDesk Kanban Application Report")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching {
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Share Kanban CSV Report")
                                        )
                                        onNotifyMessage(true, "Prepared CSV report (${exportRows.size} applications).")
                                        onDismiss()
                                    }.onFailure { err ->
                                        onNotifyMessage(false, err.localizedMessage ?: "No app found to share CSV.")
                                    }
                                }.onFailure { err ->
                                    onNotifyMessage(false, err.localizedMessage ?: "Failed to prepare CSV share file.")
                                }
                            }
                        },
                        enabled = exportRows.isNotEmpty() && !isExporting,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("csv_share_button"),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share", maxLines = 1)
                    }

                    Button(
                        onClick = { createDocumentLauncher.launch(suggestedFileName) },
                        enabled = exportRows.isNotEmpty() && !isExporting,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("csv_save_device_button"),
                    ) {
                        Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save .CSV", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isExporting,
                modifier = Modifier.testTag("csv_export_cancel_button"),
            ) {
                Text("Close")
            }
        },
    )
}
