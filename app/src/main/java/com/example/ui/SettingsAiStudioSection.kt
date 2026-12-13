package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
import com.example.data.AiTaskType
import com.example.data.BUILT_IN_FIREBASE_AI_ID
import com.example.data.FirebaseHealthStatus
import com.example.security.NetworkSecurityValidator
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

private val PLAYGROUND_PRESETS = listOf(
    "Company Research" to "Give me a quick interview & outreach brief for applying to ",
    "Cold Pitch" to "Write a 4-sentence cold LinkedIn/email pitch for a Product/Engineering role at ",
    "Interview Prep" to "Give me 5 sharp technical & behavioral interview questions with brief winning answers for ",
    "Resume Polish" to "Rewrite and quantify these resume achievements for higher ATS impact:\n",
    "LinkedIn DM" to "Draft a concise 280-character LinkedIn hiring manager DM for ",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAiStudioSection(
    ownerEmail: String,
    firebaseHealth: FirebaseHealthStatus?,
    isFirebaseTesting: Boolean,
    aiProviders: List<AiProviderProfile>,
    aiTaskRouting: Map<String, String>,
    testingAiProviderId: String?,
    isAiBusy: Boolean,
    playgroundOutput: String,
    playgroundProviderUsed: String,
    fetchedModels: List<String> = emptyList(),
    isFetchingModels: Boolean = false,
    onTestFirebaseConnection: () -> Unit,
    onAddAiProvider: (String, AiProviderType, String, String, String, String) -> Unit,
    onUpdateAiProvider: (String, String, String, String, String) -> Unit,
    onFetchModels: (AiProviderType, String, String) -> Unit,
    onClearFetchedModels: () -> Unit = {},
    onToggleAiProvider: (String, Boolean) -> Unit,
    onTestAiProvider: (String) -> Unit,
    onRemoveAiProvider: (String) -> Unit,
    onAssignTaskRoute: (AiTaskType, String) -> Unit,
    onRunPlayground: (String, String, String?) -> Unit,
) {
    val context = LocalContext.current

    // Add provider form state (rememberSaveable prevents resets on LazyColumn scroll/rotation)
    var selectedTypeName by rememberSaveable { mutableStateOf(AiProviderType.GEMINI_API.name) }
    val selectedType = AiProviderType.fromRaw(selectedTypeName)
    var label by rememberSaveable { mutableStateOf("") }
    var apiKey by rememberSaveable { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var modelName by rememberSaveable { mutableStateOf(selectedType.defaultModel) }
    var baseUrl by rememberSaveable { mutableStateOf(selectedType.defaultBaseUrl) }
    var persona by rememberSaveable { mutableStateOf("") }
    var fetchedTargetTypeName by rememberSaveable { mutableStateOf(AiProviderType.GEMINI_API.name) }

    // Inline edit state for existing provider cards
    var editingProviderId by rememberSaveable { mutableStateOf<String?>(null) }
    var editLabel by rememberSaveable { mutableStateOf("") }
    var editModel by rememberSaveable { mutableStateOf("") }
    var editBaseUrl by rememberSaveable { mutableStateOf("") }
    var editPersona by rememberSaveable { mutableStateOf("") }

    // Playground state
    var playgroundMode by remember { mutableStateOf(PLAYGROUND_PRESETS.first().first) }
    var playgroundPrompt by remember { mutableStateOf("") }
    var playgroundEngineId by remember { mutableStateOf(BUILT_IN_FIREBASE_AI_ID) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. LIVE FIREBASE CONNECTION & DIAGNOSTICS CARD
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (firebaseHealth?.connected == true) SemanticSuccess.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("firebase_connection_card"),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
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
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = (if (firebaseHealth?.connected == true) SemanticSuccess else SemanticWarning).copy(alpha = 0.14f),
                            modifier = Modifier.size(40.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = if (firebaseHealth?.connected == true) SemanticSuccess else SemanticWarning,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Firebase Cloud Connection",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = when {
                                    isFirebaseTesting -> "Verifying live Firestore round-trip..."
                                    firebaseHealth?.connected == true -> "Connected · ${firebaseHealth.latencyMs}ms · $ownerEmail"
                                    !firebaseHealth?.errorMessage.isNullOrBlank() -> firebaseHealth.errorMessage
                                    else -> "Ready · Tap Ping to verify live sync"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (firebaseHealth?.connected == true) SemanticSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = onTestFirebaseConnection,
                        enabled = !isFirebaseTesting,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("ping_firebase_button"),
                    ) {
                        if (isFirebaseTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ping")
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BadgePill(
                        text = "Auth: Google Owner",
                        containerColor = SemanticSuccess.copy(alpha = 0.13f),
                        contentColor = SemanticSuccess,
                    )
                    BadgePill(
                        text = if (firebaseHealth?.connected == true) "Firestore: Live Sync" else "Firestore: Configured",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    BadgePill(
                        text = "Firebase AI Logic: Active",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }

                if (firebaseHealth?.projectId?.isNotBlank() == true) {
                    Text(
                        text = "Project: ${firebaseHealth.projectId}  ·  DB: ${firebaseHealth.databaseId.take(26)}...",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 2. MULTI-AI API PROVIDERS MANAGER
        SettingsSectionCard(title = "Multi-AI API Studio (${aiProviders.size + 1} Engines)", icon = Icons.Default.Hub) {
            Text(
                text = "Connect multiple AI APIs (Google Gemini, Groq, OpenRouter, OpenAI, Claude, DeepSeek, or custom OpenAI endpoints). Keys stay encrypted in Android Keystore and sync with your Cloud Vault.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Always-on built-in Firebase AI card
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(SemanticSuccess)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Built-in Firebase AI Logic (Default Fallback)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "gemini-4-hydrogen + gemini-3.5-flash-lite · Zero API key needed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BadgePill(
                        text = "Built-in",
                        containerColor = SemanticSuccess.copy(alpha = 0.14f),
                        contentColor = SemanticSuccess,
                    )
                }
            }

            // User-added AI provider cards
            aiProviders.forEach { profile ->
                val isTestingThis = testingAiProviderId == profile.id
                val isEditingThis = editingProviderId == profile.id
                val normalizedSavedModel = NetworkSecurityValidator.normalizeModelIdentifier(
                    rawModel = profile.effectiveModel,
                    providerType = profile.providerType,
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${profile.typeEnum.label} · ${normalizedSavedModel.ifBlank { profile.effectiveModel }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Switch(
                                checked = profile.enabled,
                                onCheckedChange = { onToggleAiProvider(profile.id, it) },
                            )
                        }

                        if (profile.lastVerifiedText.isNotBlank()) {
                            val isErr = profile.lastVerifiedText.startsWith("Error:")
                            Text(
                                text = profile.lastVerifiedText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isErr) SemanticDanger else SemanticSuccess,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (isEditingThis) {
                            val editNormalized = NetworkSecurityValidator.normalizeModelIdentifier(
                                rawModel = editModel,
                                providerType = profile.providerType,
                            )
                            val editValidation = NetworkSecurityValidator.validateModelIdentifier(
                                editNormalized.ifBlank { profile.typeEnum.defaultModel }
                            )
                            val editSuggested = (
                                (if (fetchedTargetTypeName == profile.providerType) fetchedModels else emptyList()) +
                                    profile.typeEnum.suggestedModels
                                ).distinct()

                            HorizontalDivider()
                            OutlinedTextField(
                                value = editLabel,
                                onValueChange = { editLabel = it },
                                label = { Text("Custom Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                OutlinedTextField(
                                    value = editModel,
                                    onValueChange = { editModel = it },
                                    label = { Text("Model ID") },
                                    isError = editModel.isNotBlank() && editValidation.isFailure,
                                    supportingText = {
                                        when {
                                            editModel.isNotBlank() && editValidation.isFailure -> Text(
                                                editValidation.exceptionOrNull()?.localizedMessage ?: "Invalid model ID",
                                                color = SemanticDanger,
                                            )
                                            editModel.isNotBlank() && editNormalized != editModel.trim() -> Text(
                                                "Saves as API ID: $editNormalized",
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            else -> Text("Tap a preset chip below or enter an ID")
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("edit_ai_provider_model_${profile.id}"),
                                )
                                OutlinedButton(
                                    onClick = {
                                        fetchedTargetTypeName = profile.providerType
                                        onFetchModels(profile.typeEnum, profile.apiKey, editBaseUrl)
                                    },
                                    enabled = !isFetchingModels && profile.apiKey.isNotBlank(),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                                    modifier = Modifier.padding(top = 6.dp),
                                ) {
                                    if (isFetchingModels && fetchedTargetTypeName == profile.providerType) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Refresh, contentDescription = "Fetch models", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Fetch")
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                editSuggested.forEach { candidateId ->
                                    FilterChip(
                                        selected = editNormalized.equals(candidateId, ignoreCase = true),
                                        onClick = { editModel = candidateId },
                                        label = { Text(candidateId, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                            }
                            if (profile.typeEnum == AiProviderType.CUSTOM_OPENAI || profile.typeEnum == AiProviderType.OPENROUTER) {
                                OutlinedTextField(
                                    value = editBaseUrl,
                                    onValueChange = { editBaseUrl = it },
                                    label = { Text("Endpoint URL") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            OutlinedTextField(
                                value = editPersona,
                                onValueChange = { editPersona = it },
                                label = { Text("Optional Role / Tone Instruction") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(onClick = { editingProviderId = null }) {
                                    Text("Cancel")
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        val finalModel = editNormalized.ifBlank { profile.typeEnum.defaultModel }
                                        onUpdateAiProvider(profile.id, editLabel, finalModel, editBaseUrl, editPersona)
                                        editingProviderId = null
                                    },
                                    enabled = editModel.isBlank() || editValidation.isSuccess,
                                    modifier = Modifier.testTag("save_ai_provider_${profile.id}"),
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save & Retest")
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { onTestAiProvider(profile.id) },
                                enabled = !isTestingThis,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                if (isTestingThis) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Testing...")
                                } else {
                                    Text("Test Key")
                                }
                            }
                            BadgePill(
                                text = if (profile.enabled) "Active" else "Paused",
                                containerColor = if (profile.enabled) SemanticSuccess.copy(alpha = 0.13f) else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (profile.enabled) SemanticSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    if (isEditingThis) {
                                        editingProviderId = null
                                    } else {
                                        editingProviderId = profile.id
                                        editLabel = profile.label
                                        editModel = normalizedSavedModel.ifBlank { profile.effectiveModel }
                                        editBaseUrl = profile.effectiveBaseUrl
                                        editPersona = profile.systemPersona
                                    }
                                },
                                modifier = Modifier.testTag("edit_ai_provider_${profile.id}"),
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit AI provider", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = {
                                if (isEditingThis) editingProviderId = null
                                onRemoveAiProvider(profile.id)
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete AI provider", tint = SemanticDanger)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

            Text("Add New AI Provider", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

            // Provider preset chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AiProviderType.entries.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = {
                            if (selectedType != type) {
                                selectedTypeName = type.name
                                modelName = type.defaultModel
                                baseUrl = type.defaultBaseUrl
                                onClearFetchedModels()
                            }
                        },
                        label = { Text(type.label) },
                        modifier = Modifier.testTag("ai_provider_type_${type.name.lowercase()}"),
                    )
                }
            }

            Text(
                text = selectedType.freeTierNote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Custom Name") },
                placeholder = { Text("e.g. Fast Groq Writer / Claude Pro") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_provider_label_input"),
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("${selectedType.label} API Key") },
                placeholder = { Text("Paste API key (auto-cleans Bearer/quotes)") },
                singleLine = true,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showApiKey = !showApiKey }) {
                        Icon(
                            imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showApiKey) "Hide API key" else "Show API key",
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_provider_key_input"),
            )

            val normalizedPreview = NetworkSecurityValidator.normalizeModelIdentifier(
                rawModel = modelName,
                providerType = selectedType.name,
            )
            val modelValidation = NetworkSecurityValidator.validateModelIdentifier(
                normalizedPreview.ifBlank { selectedType.defaultModel }
            )
            val hasSavedKeyForType = aiProviders.any { it.typeEnum == selectedType && it.apiKey.isNotBlank() }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("Model ID") },
                    placeholder = { Text(selectedType.defaultModel) },
                    isError = modelName.isNotBlank() && modelValidation.isFailure,
                    supportingText = {
                        when {
                            modelName.isNotBlank() && modelValidation.isFailure -> Text(
                                modelValidation.exceptionOrNull()?.localizedMessage ?: "Invalid AI model name.",
                                color = SemanticDanger,
                            )
                            modelName.isNotBlank() && normalizedPreview != modelName.trim() -> Text(
                                "Saves as API ID: $normalizedPreview",
                                color = MaterialTheme.colorScheme.primary,
                            )
                            else -> Text("Pick a chip below or type any API model ID")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_provider_model_input"),
                )
                FilledTonalButton(
                    onClick = {
                        fetchedTargetTypeName = selectedType.name
                        onFetchModels(selectedType, apiKey, baseUrl)
                    },
                    enabled = !isFetchingModels && (apiKey.isNotBlank() || hasSavedKeyForType),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("fetch_ai_models_button"),
                ) {
                    if (isFetchingModels && fetchedTargetTypeName == selectedType.name) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fetch Models")
                    }
                }
            }

            // One-tap suggested + live-fetched model ID chips
            val combinedModels = (
                (if (fetchedTargetTypeName == selectedType.name) fetchedModels else emptyList()) +
                    selectedType.suggestedModels
                ).distinct()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                combinedModels.forEach { candidateId ->
                    FilterChip(
                        selected = normalizedPreview.equals(candidateId, ignoreCase = true),
                        onClick = { modelName = candidateId },
                        label = { Text(candidateId, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("model_chip_${candidateId.replace('/', '_')}"),
                    )
                }
            }

            if (selectedType == AiProviderType.CUSTOM_OPENAI || selectedType == AiProviderType.OPENROUTER) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = persona,
                onValueChange = { persona = it },
                label = { Text("Optional Role / Tone Instruction") },
                placeholder = { Text("e.g. Concise startup tone, emphasize design systems") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = {
                    val resolvedModel = normalizedPreview.ifBlank { selectedType.defaultModel }
                    onAddAiProvider(label, selectedType, apiKey, resolvedModel, baseUrl, persona)
                    if (modelName.isBlank() || modelValidation.isSuccess) {
                        label = ""
                        apiKey = ""
                        persona = ""
                    }
                },
                enabled = apiKey.isNotBlank() && (modelName.isBlank() || modelValidation.isSuccess),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_ai_provider_button"),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Encrypt, Save & Test AI Provider")
            }
        }

        // 3. TASK-TO-AI ROUTER (Assign different AIs to different jobs)
        SettingsSectionCard(title = "Task-to-AI Router", icon = Icons.Default.Route) {
            Text(
                text = "Choose which AI handles each job inside RelayDesk. If an external provider hits rate limits, RelayDesk fails over to Built-in Firebase AI automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val enabledExternal = aiProviders.filter { it.enabled && it.apiKey.isNotBlank() }

            AiTaskType.entries.forEach { task ->
                val assignedId = aiTaskRouting[task.name] ?: BUILT_IN_FIREBASE_AI_ID
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = task.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = assignedId == BUILT_IN_FIREBASE_AI_ID,
                            onClick = { onAssignTaskRoute(task, BUILT_IN_FIREBASE_AI_ID) },
                            label = { Text("Firebase AI") },
                        )
                        enabledExternal.forEach { prov ->
                            FilterChip(
                                selected = assignedId == prov.id,
                                onClick = { onAssignTaskRoute(task, prov.id) },
                                label = { Text(prov.label) },
                            )
                        }
                    }
                }
            }
        }

        // 4. MULTI-AI LIVE PLAYGROUND (Run any AI for research, pitches, interview prep, resume polish)
        SettingsSectionCard(title = "Multi-AI Copilot Playground", icon = Icons.Default.AutoAwesome) {
            Text(
                text = "Test or run any connected AI engine right here for company research, cold pitches, interview prep, or resume rewrites.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Quick Task Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PLAYGROUND_PRESETS.forEach { (presetTitle, presetStarter) ->
                    FilterChip(
                        selected = playgroundMode == presetTitle,
                        onClick = {
                            playgroundMode = presetTitle
                            if (playgroundPrompt.isBlank() || PLAYGROUND_PRESETS.any { playgroundPrompt == it.second }) {
                                playgroundPrompt = presetStarter
                            }
                        },
                        label = { Text(presetTitle) },
                    )
                }
            }

            // Engine picker
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = playgroundEngineId == BUILT_IN_FIREBASE_AI_ID,
                    onClick = { playgroundEngineId = BUILT_IN_FIREBASE_AI_ID },
                    label = { Text("Firebase AI") },
                )
                aiProviders.filter { it.enabled }.forEach { prov ->
                    FilterChip(
                        selected = playgroundEngineId == prov.id,
                        onClick = { playgroundEngineId = prov.id },
                        label = { Text(prov.label) },
                    )
                }
            }

            OutlinedTextField(
                value = playgroundPrompt,
                onValueChange = { playgroundPrompt = it },
                label = { Text("Prompt for $playgroundMode") },
                placeholder = { Text("e.g. Research Razorpay Product Designer role & write 3 talking points") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_playground_prompt_input"),
            )

            Button(
                onClick = { onRunPlayground(playgroundPrompt, playgroundMode, playgroundEngineId) },
                enabled = !isAiBusy && playgroundPrompt.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("run_ai_playground_button"),
            ) {
                if (isAiBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Generating...")
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Run AI Task")
                }
            }

            if (playgroundOutput.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = playgroundProviderUsed.ifBlank { "AI Output" },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("RelayDesk AI Output", playgroundOutput))
                                },
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy AI response", modifier = Modifier.size(18.dp))
                            }
                        }
                        SelectionContainer {
                            Text(
                                text = playgroundOutput,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}
