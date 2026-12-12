package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiProviderProfile
import com.example.data.AiTrainerMessage
import com.example.data.AiTrainingProfile
import com.example.data.BUILT_IN_FIREBASE_AI_ID
import com.example.data.ResumeRecord
import com.example.data.WorkspacePreferences
import com.example.ui.theme.SemanticSuccess

private enum class TrainerStudioTab(val label: String) {
    CHAT("Train Chat"),
    INSTRUCTIONS("Instructions"),
    RESUME_INFO("Resume & Info"),
}

private val QUICK_TEACH_STARTERS = listOf(
    "Always keep my cold emails under 110 words and lead with measurable portfolio impact.",
    "Remember: I'm targeting UI/UX & Product Designer roles, 1-2 years experience, India or Remote.",
    "My availability: Immediate joiner, open to hybrid/remote, happy to share case studies on a quick call.",
    "Test: Write a short recruiter outreach email for a Product Designer role at Swiggy using my current brain.",
    "Critique my uploaded resume and suggest 3 stronger bullet points I should add to my knowledge base.",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiTrainerScreen(
    trainingProfile: AiTrainingProfile,
    trainerMessages: List<AiTrainerMessage>,
    preferences: WorkspacePreferences,
    resumes: List<ResumeRecord>,
    aiProviders: List<AiProviderProfile>,
    isAiBusy: Boolean,
    onSendChatMessage: (messageText: String, providerIdOverride: String?) -> Unit,
    onClearChat: () -> Unit,
    onUpdateTrainingProfile: ((AiTrainingProfile) -> AiTrainingProfile) -> Unit,
    onAddManualRule: (String) -> Unit,
    onRemoveRule: (String) -> Unit,
    onImportResumePdf: (Uri) -> Unit,
    onSelectPrimaryResume: (String) -> Unit,
    onDeleteResume: (String) -> Unit,
    onUpdatePreferences: ((WorkspacePreferences) -> WorkspacePreferences) -> Unit,
    onOpenAiStudioSettings: () -> Unit,
) {
    var activeTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedEngineId by rememberSaveable { mutableStateOf(BUILT_IN_FIREBASE_AI_ID) }
    val enabledProviders = remember(aiProviders) {
        aiProviders.filter { it.enabled && it.apiKey.isNotBlank() }
    }
    val primaryResume = remember(resumes, preferences.defaultResumeId) {
        resumes.firstOrNull { it.id == preferences.defaultResumeId }
            ?: resumes.firstOrNull { it.primaryResume }
            ?: resumes.firstOrNull()
    }

    LaunchedEffect(enabledProviders) {
        if (selectedEngineId != BUILT_IN_FIREBASE_AI_ID && enabledProviders.none { it.id == selectedEngineId }) {
            selectedEngineId = BUILT_IN_FIREBASE_AI_ID
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Integrated Studio Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Psychology,
                                contentDescription = "AI Trainer Brain",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AI Trainer & Brain",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${trainingProfile.trainedRules.size} rules · " +
                                    (primaryResume?.fileName ?: "No PDF resume") + " · Synced",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (activeTabIndex == 0 && trainerMessages.size > 1) {
                            IconButton(
                                onClick = onClearChat,
                                modifier = Modifier.testTag("trainer_clear_chat_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = "Clear training chat",
                                )
                            }
                        }
                        FilledTonalIconButton(
                            onClick = onOpenAiStudioSettings,
                            modifier = Modifier.testTag("trainer_manage_apis_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Hub,
                                contentDescription = "Manage AI APIs",
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }

                // Engine Selector Strip (Firebase AI + Connected Multi-AI Providers)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = selectedEngineId == BUILT_IN_FIREBASE_AI_ID,
                        onClick = { selectedEngineId = BUILT_IN_FIREBASE_AI_ID },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                        },
                        label = { Text("Firebase AI", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("trainer_engine_firebase"),
                    )
                    enabledProviders.forEach { provider ->
                        FilterChip(
                            selected = selectedEngineId == provider.id,
                            onClick = { selectedEngineId = provider.id },
                            label = {
                                Text(
                                    text = "${provider.label} · ${provider.effectiveModel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                )
                            },
                            modifier = Modifier.testTag("trainer_engine_${provider.id}"),
                        )
                    }
                }
            }
        }

        // 3-Segment Studio Tabs
        PrimaryTabRow(
            selectedTabIndex = activeTabIndex,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            TrainerStudioTab.entries.forEachIndexed { idx, tab ->
                val icon = when (tab) {
                    TrainerStudioTab.CHAT -> Icons.Default.AutoAwesome
                    TrainerStudioTab.INSTRUCTIONS -> Icons.Default.Rule
                    TrainerStudioTab.RESUME_INFO -> Icons.Default.Description
                }
                Tab(
                    selected = activeTabIndex == idx,
                    onClick = { activeTabIndex = idx },
                    modifier = Modifier.testTag("trainer_subtab_${tab.name.lowercase()}"),
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Sub-Tab Content
        Box(modifier = Modifier.weight(1f)) {
            when (activeTabIndex) {
                0 -> TrainerChatTab(
                    messages = trainerMessages,
                    isAiBusy = isAiBusy,
                    selectedEngineId = selectedEngineId,
                    onSendMessage = { text -> onSendChatMessage(text, selectedEngineId) },
                    onRemoveRule = onRemoveRule,
                )
                1 -> TrainerInstructionsTab(
                    profile = trainingProfile,
                    onSaveProfile = onUpdateTrainingProfile,
                    onAddManualRule = onAddManualRule,
                    onRemoveRule = onRemoveRule,
                )
                else -> TrainerResumeAndKnowledgeTab(
                    profile = trainingProfile,
                    preferences = preferences,
                    resumes = resumes,
                    isAiBusy = isAiBusy,
                    onImportResumePdf = onImportResumePdf,
                    onSelectPrimaryResume = onSelectPrimaryResume,
                    onDeleteResume = onDeleteResume,
                    onSaveKnowledgeBase = { newText ->
                        onUpdateTrainingProfile { it.copy(knowledgeBaseText = newText) }
                    },
                    onUpdatePreferences = onUpdatePreferences,
                )
            }
        }
    }
}

@Composable
private fun TrainerChatTab(
    messages: List<AiTrainerMessage>,
    isAiBusy: Boolean,
    selectedEngineId: String,
    onSendMessage: (String) -> Unit,
    onRemoveRule: (String) -> Unit,
) {
    var draftText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, isAiBusy) {
        val target = (messages.size + if (isAiBusy) 1 else 0 - 1).coerceAtLeast(0)
        if (target >= 0) {
            listState.animateScrollToItem(target)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(messages, key = { it.id }) { msg ->
                TrainerMessageBubble(
                    message = msg,
                    onRemoveRule = onRemoveRule,
                )
            }

            if (isAiBusy) {
                item(key = "trainer_typing_indicator") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Learning & drafting response…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick-Teach Starter Prompts Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val labels = listOf(
                "Set email length & style",
                "Teach target roles",
                "Save availability",
                "Test: Draft Swiggy pitch",
                "Critique my resume",
            )
            labels.forEachIndexed { idx, chipLabel ->
                AssistChip(
                    onClick = {
                        if (!isAiBusy) {
                            draftText = QUICK_TEACH_STARTERS[idx]
                        }
                    },
                    label = {
                        Text(
                            text = chipLabel,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    modifier = Modifier.testTag("trainer_starter_chip_$idx"),
                )
            }
        }

        // Bottom Multi-Line Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    placeholder = {
                        Text(
                            text = if (selectedEngineId == BUILT_IN_FIREBASE_AI_ID) {
                                "Teach a rule, paste notes, or test a pitch…"
                            } else {
                                "Chat & train with selected AI engine…"
                            },
                            maxLines = 2,
                        )
                    },
                    minLines = 1,
                    maxLines = 5,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trainer_chat_input"),
                )
                FilledIconButton(
                    onClick = {
                        val clean = draftText.trim()
                        if (clean.isNotBlank() && !isAiBusy) {
                            draftText = ""
                            onSendMessage(clean)
                        }
                    },
                    enabled = draftText.isNotBlank() && !isAiBusy,
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("trainer_chat_send"),
                ) {
                    if (isAiBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send training message",
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrainerMessageBubble(
    message: AiTrainerMessage,
    onRemoveRule: (String) -> Unit,
) {
    val context = LocalContext.current
    val isUser = message.fromUser

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            shape = if (isUser) {
                RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
            } else {
                RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
            },
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 520.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = message.engineLabel.ifBlank { "RelayDesk AI" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("AI Trainer Reply", message.text))
                            },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy response",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                SelectionContainer {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isUser) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }

                // Inline "Learned & Saved to Memory" chips with undo remove button
                if (message.learnedRules.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = SemanticSuccess,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Saved to AI Memory (${message.learnedRules.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = SemanticSuccess,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            message.learnedRules.forEach { rule ->
                                Surface(
                                    shape = CircleShape,
                                    color = SemanticSuccess.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, SemanticSuccess.copy(alpha = 0.35f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = rule,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.widthIn(max = 240.dp),
                                        )
                                        IconButton(
                                            onClick = { onRemoveRule(rule) },
                                            modifier = Modifier.size(22.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Undo learned rule",
                                                modifier = Modifier.size(13.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
}
