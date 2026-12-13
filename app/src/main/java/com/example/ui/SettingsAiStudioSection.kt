package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.AiModelInfo
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
import com.example.data.AiTaskType
import com.example.data.BUILT_IN_FIREBASE_AI_ID
import com.example.data.FirebaseHealthStatus
import com.example.security.NetworkSecurityValidator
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
    fetchedModels: List<AiModelInfo> = emptyList(),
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
    onUseProviderEverywhere: (String) -> Unit = {},
    onRunPlayground: (String, String, String?) -> Unit,
) {
    val context = LocalContext.current

    // Add provider form state
    var showFreeProvidersOnly by rememberSaveable { mutableStateOf(true) }
    var selectedTypeName by rememberSaveable { mutableStateOf(AiProviderType.GEMINI_API.name) }
    val selectedType = AiProviderType.fromRaw(selectedTypeName)
    var label by rememberSaveable { mutableStateOf("") }
    var apiKey by rememberSaveable { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }
    var modelName by rememberSaveable { mutableStateOf(selectedType.defaultModel) }
    var baseUrl by rememberSaveable { mutableStateOf(selectedType.defaultBaseUrl) }
    var persona by rememberSaveable { mutableStateOf("") }
    var fetchedTargetTypeName by rememberSaveable { mutableStateOf("") }

    // Inline edit state for existing provider cards
    var editingProviderId by rememberSaveable { mutableStateOf<String?>(null) }
    var editLabel by rememberSaveable { mutableStateOf("") }
    var editModel by rememberSaveable { mutableStateOf("") }
    var editBaseUrl by rememberSaveable { mutableStateOf("") }
    var editPersona by rememberSaveable { mutableStateOf("") }

    // Collapsible sections to keep workspace calm and uncrowded
    var showTaskRouter by rememberSaveable { mutableStateOf(false) }
    var showPlayground by rememberSaveable { mutableStateOf(false) }

    // Playground state (auto-defaults to active routed or first connected provider)
    val enabledExternal = remember(aiProviders) {
        aiProviders.filter { it.enabled && it.apiKey.isNotBlank() }
    }
    var playgroundMode by remember { mutableStateOf(PLAYGROUND_PRESETS.first().first) }
    var playgroundPrompt by remember { mutableStateOf("") }
    var playgroundEngineId by remember {
        mutableStateOf(
            aiTaskRouting[AiTaskType.PLAYGROUND_RESEARCH.name]
                ?.takeIf { id -> id == BUILT_IN_FIREBASE_AI_ID || enabledExternal.any { it.id == id } }
                ?: enabledExternal.firstOrNull()?.id
                ?: BUILT_IN_FIREBASE_AI_ID
        )
    }
    LaunchedEffect(enabledExternal) {
        if (playgroundEngineId != BUILT_IN_FIREBASE_AI_ID && enabledExternal.none { it.id == playgroundEngineId }) {
            playgroundEngineId = enabledExternal.firstOrNull()?.id ?: BUILT_IN_FIREBASE_AI_ID
        }
    }

    val freeProviderCount = remember { AiProviderType.entries.count { it.hasFreeTier } }
    val visibleProviderTypes = remember(showFreeProvidersOnly) {
        if (showFreeProvidersOnly) AiProviderType.entries.filter { it.hasFreeTier } else AiProviderType.entries
    }

    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        // 1. COMPACT CLOUD STATUS ROW
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(
                1.dp,
                if (firebaseHealth?.connected == true) SemanticSuccess.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("firebase_connection_card"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = (if (firebaseHealth?.connected == true) SemanticSuccess else SemanticWarning).copy(alpha = 0.15f),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = if (firebaseHealth?.connected == true) SemanticSuccess else SemanticWarning,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Firebase Sync",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = when {
                                isFirebaseTesting -> "Checking connection..."
                                firebaseHealth?.connected == true -> "Live · ${firebaseHealth.latencyMs}ms · $ownerEmail"
                                !firebaseHealth?.errorMessage.isNullOrBlank() -> firebaseHealth.errorMessage
                                else -> "Ready · $ownerEmail"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (firebaseHealth?.connected == true) SemanticSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onTestFirebaseConnection,
                    enabled = !isFirebaseTesting,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("ping_firebase_button"),
                ) {
                    if (isFirebaseTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ping")
                    }
                }
            }
        }

        // 2. CONNECTED AI ENGINES + ADD NEW FREE/PAID AI PROVIDER
        SettingsSectionCard(title = "Connected AI Engines (${aiProviders.size})", icon = Icons.Default.Hub) {
            if (aiProviders.isEmpty()) {
                Text(
                    text = "Connect any free AI API below (Google Gemini, Groq, OpenRouter, Cerebras, SambaNova, Mistral, GitHub Models, and more). Your keys stay encrypted on device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Connected provider cards
            aiProviders.forEach { profile ->
                val isTestingThis = testingAiProviderId == profile.id
                val isEditingThis = editingProviderId == profile.id
                val isDefaultEverywhere = AiTaskType.entries.all { aiTaskRouting[it.name] == profile.id }
                val normalizedSavedModel = NetworkSecurityValidator.normalizeModelIdentifier(
                    rawModel = profile.effectiveModel,
                    providerType = profile.providerType,
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(
                        width = if (isDefaultEverywhere && profile.enabled) 1.5.dp else 1.dp,
                        color = if (isDefaultEverywhere && profile.enabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = profile.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isDefaultEverywhere && profile.enabled) {
                                        BadgePill(
                                            text = "Default",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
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
                            val isLiveForEdit = fetchedTargetTypeName == profile.providerType && fetchedModels.isNotEmpty()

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
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("edit_ai_provider_model_${profile.id}"),
                                )
                                FilledTonalButton(
                                    onClick = {
                                        fetchedTargetTypeName = profile.providerType
                                        onFetchModels(profile.typeEnum, profile.apiKey, editBaseUrl)
                                    },
                                    enabled = !isFetchingModels && (profile.apiKey.isNotBlank() || profile.typeEnum.supportsPublicModelCatalog),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                                    modifier = Modifier.padding(top = 6.dp),
                                ) {
                                    if (isFetchingModels && fetchedTargetTypeName == profile.providerType) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Refresh, contentDescription = "Fetch live models", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Live")
                                    }
                                }
                            }

                            LiveModelCatalogPicker(
                                providerType = profile.typeEnum,
                                selectedModelId = editNormalized,
                                liveModels = if (isLiveForEdit) fetchedModels else emptyList(),
                                isLiveCatalogLoaded = isLiveForEdit,
                                onSelectModel = { editModel = it },
                            )

                            if (profile.typeEnum == AiProviderType.CUSTOM_OPENAI || profile.typeEnum == AiProviderType.OPENROUTER) {
                                OutlinedTextField(
                                    value = editBaseUrl,
                                    onValueChange = { editBaseUrl = it },
                                    label = { Text("Endpoint URL") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(onClick = { editingProviderId = null }) { Text("Cancel") }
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
                                    Text("Save & Test")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { onTestAiProvider(profile.id) },
                                enabled = !isTestingThis,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                if (isTestingThis) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Testing")
                                } else {
                                    Text("Test")
                                }
                            }
                            if (profile.enabled && !isDefaultEverywhere) {
                                FilledTonalButton(
                                    onClick = { onUseProviderEverywhere(profile.id) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("use_everywhere_${profile.id}"),
                                ) {
                                    Text("Use Everywhere")
                                }
                            }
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

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // ADD NEW AI PROVIDER HEADER + FREE/ALL FILTER
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Add New AI Provider",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = showFreeProvidersOnly,
                    onClick = {
                        showFreeProvidersOnly = true
                        if (!selectedType.hasFreeTier) {
                            selectedTypeName = AiProviderType.GEMINI_API.name
                            modelName = AiProviderType.GEMINI_API.defaultModel
                            baseUrl = AiProviderType.GEMINI_API.defaultBaseUrl
                            onClearFetchedModels()
                        }
                    },
                    label = { Text("Free APIs ($freeProviderCount)") },
                    modifier = Modifier.testTag("provider_filter_free_only"),
                )
                FilterChip(
                    selected = !showFreeProvidersOnly,
                    onClick = { showFreeProvidersOnly = false },
                    label = { Text("All Providers (${AiProviderType.entries.size})") },
                    modifier = Modifier.testTag("provider_filter_all"),
                )
            }

            // Provider preset chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                visibleProviderTypes.forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = {
                            if (selectedType != type) {
                                selectedTypeName = type.name
                                modelName = type.defaultModel
                                baseUrl = type.defaultBaseUrl
                                fetchedTargetTypeName = ""
                                onClearFetchedModels()
                            }
                        },
                        label = {
                            Text(
                                text = if (type.hasFreeTier) "${type.label} · Free" else type.label,
                                maxLines = 1,
                            )
                        },
                        modifier = Modifier.testTag("ai_provider_type_${type.name.lowercase()}"),
                    )
                }
            }

            // Direct Website Link + Step-by-Step Setup Instructions Card
            ProviderSetupGuideCard(providerType = selectedType)

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Custom Name (optional)") },
                placeholder = { Text("e.g. My Free Groq / Gemini Key") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_provider_label_input"),
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("${selectedType.label} API Key") },
                placeholder = { Text("Paste API key here") },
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
            val canFetchLive = !isFetchingModels && (
                apiKey.isNotBlank() || hasSavedKeyForType || selectedType.supportsPublicModelCatalog
            )
            val isLiveForAdd = fetchedTargetTypeName == selectedType.name && fetchedModels.isNotEmpty()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("Selected Model ID") },
                    placeholder = { Text(selectedType.defaultModel) },
                    isError = modelName.isNotBlank() && modelValidation.isFailure,
                    supportingText = {
                        when {
                            modelName.isNotBlank() && modelValidation.isFailure -> Text(
                                modelValidation.exceptionOrNull()?.localizedMessage ?: "Invalid AI model name.",
                                color = SemanticDanger,
                            )
                            modelName.isNotBlank() && normalizedPreview != modelName.trim() -> Text(
                                "Saves as: $normalizedPreview",
                                color = MaterialTheme.colorScheme.primary,
                            )
                            else -> Text("Pick a verified model below or tap Fetch Live")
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
                    enabled = canFetchLive,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("fetch_ai_models_button"),
                ) {
                    if (isFetchingModels && fetchedTargetTypeName == selectedType.name) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fetch Live")
                    }
                }
            }

            // Live Verified Model Catalog with Free / Paid / All Filter & Search
            LiveModelCatalogPicker(
                providerType = selectedType,
                selectedModelId = normalizedPreview,
                liveModels = if (isLiveForAdd) fetchedModels else emptyList(),
                isLiveCatalogLoaded = isLiveForAdd,
                onSelectModel = { modelName = it },
            )

            if (selectedType == AiProviderType.CUSTOM_OPENAI || selectedType == AiProviderType.OPENROUTER) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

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
                Text("Save & Test AI Provider")
            }
        }

        // 3. COLLAPSIBLE TASK-TO-AI ROUTER (keeps Settings uncluttered)
        SettingsSectionCard(title = "Task-to-AI Router", icon = Icons.Default.Route) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Assign specific AI providers to Outreach, Mail Replies, Resume Analysis & Prompts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showTaskRouter = !showTaskRouter }) {
                    Text(if (showTaskRouter) "Hide" else "Configure")
                    Icon(
                        imageVector = if (showTaskRouter) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            AnimatedVisibility(visible = showTaskRouter) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    AiTaskType.entries.forEach { task ->
                        val assignedId = aiTaskRouting[task.name] ?: BUILT_IN_FIREBASE_AI_ID
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = task.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
            }
        }

        // 4. COLLAPSIBLE QUICK AI PLAYGROUND
        SettingsSectionCard(title = "Quick AI Playground", icon = Icons.Default.AutoAwesome) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Run quick prompts against any connected AI engine.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showPlayground = !showPlayground }) {
                    Text(if (showPlayground) "Hide" else "Open")
                    Icon(
                        imageVector = if (showPlayground) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            AnimatedVisibility(visible = showPlayground) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        enabledExternal.forEach { prov ->
                            FilterChip(
                                selected = playgroundEngineId == prov.id,
                                onClick = { playgroundEngineId = prov.id },
                                label = { Text(prov.label) },
                            )
                        }
                        FilterChip(
                            selected = playgroundEngineId == BUILT_IN_FIREBASE_AI_ID,
                            onClick = { playgroundEngineId = BUILT_IN_FIREBASE_AI_ID },
                            label = { Text("Firebase AI") },
                        )
                    }

                    OutlinedTextField(
                        value = playgroundPrompt,
                        onValueChange = { playgroundPrompt = it },
                        label = { Text("Prompt for $playgroundMode") },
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
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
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
    }
}
