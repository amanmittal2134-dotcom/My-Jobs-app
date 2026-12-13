package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AiModelInfo
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
import com.example.data.AiTaskType
import com.example.data.ApifyAccount
import com.example.data.EncryptedVault
import com.example.data.ExtraApiKeys
import com.example.data.FirebaseHealthStatus
import com.example.data.ResumeRecord
import com.example.data.SortOption
import com.example.data.WorkspacePreferences
import com.example.data.ZohoCredentials
import com.example.data.ZohoRegion
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.RelayCard
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticSuccess

enum class SettingsCategory(val label: String, val tag: String) {
    ALL("All", "settings_cat_all"),
    AI_STUDIO("AI Studio", "settings_cat_ai_studio"),
    API_KEYS("API Keys", "settings_cat_api_keys"),
    APPEARANCE("Appearance", "settings_cat_appearance"),
    OUTREACH("Outreach", "settings_cat_outreach"),
    PROFILE("Resume & Profile", "settings_cat_profile"),
    VAULT("Vault", "settings_cat_vault"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    ownerEmail: String,
    preferences: WorkspacePreferences,
    apifyAccounts: List<ApifyAccount>,
    zohoCredentials: ZohoCredentials,
    extraApiKeys: ExtraApiKeys,
    aiProviders: List<AiProviderProfile>,
    aiTaskRouting: Map<String, String>,
    firebaseHealth: FirebaseHealthStatus?,
    isFirebaseTesting: Boolean,
    testingAiProviderId: String?,
    playgroundOutput: String,
    playgroundProviderUsed: String,
    fetchedModels: List<AiModelInfo> = emptyList(),
    isFetchingModels: Boolean = false,
    resumes: List<ResumeRecord>,
    cloudVaultMeta: EncryptedVault?,
    testingApifyId: String?,
    isZohoTesting: Boolean,
    isVaultBusy: Boolean,
    isAiBusy: Boolean,
    isExtraKeyTesting: Boolean,
    initialCategory: SettingsCategory = SettingsCategory.ALL,
    categoryRequestVersion: Int = 0,
    showBackButton: Boolean = false,
    onBack: () -> Unit = {},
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
    onUpdatePreferences: ((WorkspacePreferences) -> WorkspacePreferences) -> Unit,
    onSaveActorIds: (String, String, String, String, String) -> Unit,
    onAddApifyAccount: (String, String) -> Unit,
    onTestApifyAccount: (String) -> Unit,
    onSetActiveApifyAccount: (String) -> Unit,
    onRemoveApifyAccount: (String) -> Unit,
    onBuildZohoAuthUrl: (ZohoRegion, String, String) -> String,
    onSaveZohoOAuth: (ZohoRegion, String, String, String) -> Unit,
    onExchangeZohoCode: (ZohoRegion, String, String, String, String) -> Unit,
    onSaveZohoSmtpImap: (ZohoRegion, String, String, String, Int, String, Int) -> Unit,
    onTestZohoConnection: () -> Unit,
    onDisconnectZoho: () -> Unit,
    onPurgeZoho: () -> Unit,
    onSaveExtraApiKeys: (ExtraApiKeys) -> Unit,
    onClearExtraApiKeys: () -> Unit,
    onTestSerperKey: (String) -> Unit,
    onTestWebhook: (String, String) -> Unit,
    onImportResumePdf: (Uri) -> Unit,
    onSelectPrimaryResume: (String) -> Unit,
    onDeleteResume: (String) -> Unit,
    onBackupVault: (String) -> Unit,
    onRestoreVault: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    if (showBackButton) {
        BackHandler(onBack = onBack)
    }

    var selectedCategory by remember { mutableStateOf(initialCategory) }
    LaunchedEffect(initialCategory, categoryRequestVersion) {
        selectedCategory = initialCategory
    }

    // Zero-permission Android SAF Document Picker for PDF resumes (Play Policy compliant)
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportResumePdf(uri)
    }

    var senderName by remember(preferences.senderFullName) { mutableStateOf(preferences.senderFullName) }
    var senderEmail by remember(preferences.senderEmail) { mutableStateOf(preferences.senderEmail) }
    var senderPhone by remember(preferences.senderPhone) { mutableStateOf(preferences.senderPhone) }
    var senderPortfolio by remember(preferences.senderPortfolioUrl) { mutableStateOf(preferences.senderPortfolioUrl) }
    var senderLinkedin by remember(preferences.senderLinkedinUrl) { mutableStateOf(preferences.senderLinkedinUrl) }
    var senderGithub by remember(preferences.senderGithubUrl) { mutableStateOf(preferences.senderGithubUrl) }
    var senderSignature by remember(preferences.senderSignature) { mutableStateOf(preferences.senderSignature) }

    var vaultPassphrase by remember { mutableStateOf("") }

    val showAiStudio = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.AI_STUDIO
    val showApiKeys = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.API_KEYS
    val showAppearance = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.APPEARANCE
    val showOutreach = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.OUTREACH
    val showProfile = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.PROFILE
    val showVault = selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.VAULT

    Column(modifier = Modifier.fillMaxSize()) {
        // Sleek airy header with crisp dark/light contrast
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showBackButton) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Workspace Studio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "v${com.example.BuildConfig.VERSION_NAME} · AI Engines · API Keys",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            BadgePill(
                text = if (firebaseHealth?.connected == true) "Cloud Live" else "Vault Ready",
                containerColor = SemanticSuccess.copy(alpha = 0.14f),
                contentColor = SemanticSuccess,
            )
        }

        // CATEGORY NAVIGATION STRIP
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SettingsCategory.entries.forEach { cat ->
                val icon = when (cat) {
                    SettingsCategory.AI_STUDIO -> Icons.Default.AutoAwesome
                    SettingsCategory.API_KEYS -> Icons.Default.Key
                    SettingsCategory.APPEARANCE -> Icons.Default.Palette
                    SettingsCategory.OUTREACH -> Icons.Default.Tune
                    SettingsCategory.PROFILE -> Icons.Default.Person
                    SettingsCategory.VAULT -> Icons.Default.Security
                    SettingsCategory.ALL -> null
                }
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    leadingIcon = icon?.let {
                        { Icon(it, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    },
                    label = { Text(cat.label) },
                    modifier = Modifier.testTag(cat.tag),
                )
            }
        }

        HorizontalDivider()

        val spacing = if (preferences.compactDensity) 16.dp else 22.dp
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            // 1. MULTI-AI STUDIO & LIVE FIREBASE CONNECTION HUB
            if (showAiStudio) {
                item(key = "ai_studio_section") {
                    SettingsAiStudioSection(
                        ownerEmail = ownerEmail,
                        firebaseHealth = firebaseHealth,
                        isFirebaseTesting = isFirebaseTesting,
                        aiProviders = aiProviders,
                        aiTaskRouting = aiTaskRouting,
                        testingAiProviderId = testingAiProviderId,
                        isAiBusy = isAiBusy,
                        playgroundOutput = playgroundOutput,
                        playgroundProviderUsed = playgroundProviderUsed,
                        fetchedModels = fetchedModels,
                        isFetchingModels = isFetchingModels,
                        onTestFirebaseConnection = onTestFirebaseConnection,
                        onAddAiProvider = onAddAiProvider,
                        onUpdateAiProvider = onUpdateAiProvider,
                        onFetchModels = onFetchModels,
                        onClearFetchedModels = onClearFetchedModels,
                        onToggleAiProvider = onToggleAiProvider,
                        onTestAiProvider = onTestAiProvider,
                        onRemoveAiProvider = onRemoveAiProvider,
                        onAssignTaskRoute = onAssignTaskRoute,
                        onUseProviderEverywhere = onUseProviderEverywhere,
                        onRunPlayground = onRunPlayground,
                    )
                }
            }

            // 2. DEDICATED API KEYS & CREDENTIALS HUB
            if (showApiKeys) {
                item(key = "api_keys_hub") {
                    SettingsApiKeysHub(
                        preferences = preferences,
                        apifyAccounts = apifyAccounts,
                        zohoCredentials = zohoCredentials,
                        extraApiKeys = extraApiKeys,
                        testingApifyId = testingApifyId,
                        isZohoTesting = isZohoTesting,
                        isExtraKeyTesting = isExtraKeyTesting,
                        onSaveActorIds = onSaveActorIds,
                        onAddApifyAccount = onAddApifyAccount,
                        onTestApifyAccount = onTestApifyAccount,
                        onSetActiveApifyAccount = onSetActiveApifyAccount,
                        onRemoveApifyAccount = onRemoveApifyAccount,
                        onBuildZohoAuthUrl = onBuildZohoAuthUrl,
                        onSaveZohoOAuth = onSaveZohoOAuth,
                        onExchangeZohoCode = onExchangeZohoCode,
                        onSaveZohoSmtpImap = onSaveZohoSmtpImap,
                        onTestZohoConnection = onTestZohoConnection,
                        onDisconnectZoho = onDisconnectZoho,
                        onPurgeZoho = onPurgeZoho,
                        onSaveExtraApiKeys = onSaveExtraApiKeys,
                        onClearExtraApiKeys = onClearExtraApiKeys,
                        onTestSerperKey = onTestSerperKey,
                        onTestWebhook = onTestWebhook,
                    )
                }
            }

            // 3. APPEARANCE: 10 ACCENTS, 4 SURFACES, 10 GOOGLE FONTS, FONT SIZE SLIDER
            if (showAppearance) {
                item(key = "appearance_studio") {
                    SettingsAppearanceSection(
                        preferences = preferences,
                        onUpdatePreferences = onUpdatePreferences,
                    )
                }
            }

            // 4. OUTREACH, SCRAPER DEFAULTS & SAFETY CONTROLS
            if (showOutreach) {
                item(key = "outreach_settings") {
                    OutreachAutomationSettingsCard(
                        preferences = preferences,
                        onUpdatePreferences = onUpdatePreferences,
                    )
                }
            }

            // 5. RESUME VAULT & SENDER PROFILE
            if (showProfile) {
                item(key = "resume_vault") {
                    SettingsSectionCard(title = "Resume Vault", icon = Icons.Default.Description) {
                        Text(
                            text = "Upload PDF resumes to auto-extract candidate profile & skills with AI and auto-attach your default resume to outgoing Zoho applications.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
                                .testTag("upload_resume_pdf_button"),
                        ) {
                            if (isAiBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text("Analyzing Resume...")
                            } else {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Upload Resume (PDF / TXT / DOCX)")
                            }
                        }

                        resumes.forEach { res ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        RadioButton(
                                            selected = res.primaryResume || res.id == preferences.defaultResumeId,
                                            onClick = { onSelectPrimaryResume(res.id) },
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(res.fileName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = "${res.sizeBytes / 1024} KB · ${res.extractedSkills.size} skills",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(onClick = { onDeleteResume(res.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete resume", tint = SemanticDanger)
                                        }
                                    }
                                    if (res.candidateSummary.isNotBlank()) {
                                        Text(res.candidateSummary, style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (res.extractedSkills.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            res.extractedSkills.take(8).forEach { sk ->
                                                BadgePill(
                                                    text = sk,
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "sender_profile") {
                    SettingsSectionCard(title = "Sender Profile & Signature", icon = Icons.Default.Person) {
                        OutlinedTextField(value = senderName, onValueChange = { senderName = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = senderEmail, onValueChange = { senderEmail = it }, label = { Text("Contact Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = senderPhone, onValueChange = { senderPhone = it }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = senderPortfolio, onValueChange = { senderPortfolio = it }, label = { Text("Portfolio URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = senderLinkedin, onValueChange = { senderLinkedin = it }, label = { Text("LinkedIn URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = senderGithub, onValueChange = { senderGithub = it }, label = { Text("GitHub URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = senderSignature,
                            onValueChange = { senderSignature = it },
                            label = { Text("Default Email Signature") },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FilledTonalButton(
                            onClick = {
                                onUpdatePreferences {
                                    it.copy(
                                        senderFullName = senderName.trim(),
                                        senderEmail = senderEmail.trim(),
                                        senderPhone = senderPhone.trim(),
                                        senderPortfolioUrl = senderPortfolio.trim(),
                                        senderLinkedinUrl = senderLinkedin.trim(),
                                        senderGithubUrl = senderGithub.trim(),
                                        senderSignature = senderSignature.trim(),
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Save & Sync Sender Profile") }
                    }
                }
            }

            // 6. ACCOUNT & CROSS-DEVICE ENCRYPTED VAULT
            if (showVault) {
                item(key = "cloud_vault") {
                    SettingsSectionCard(title = "Account & Cross-Device Vault", icon = Icons.Default.Security) {
                        Text(
                            text = "Verified Owner: $ownerEmail",
                            style = MaterialTheme.typography.titleSmall,
                            color = SemanticSuccess,
                        )
                        Text(
                            text = if (cloudVaultMeta != null) {
                                "Encrypted cloud backup active · ${cloudVaultMeta.keyCount} secret entries protected with PBKDF2-SHA256 (${cloudVaultMeta.iterations} iters) + AES-256-GCM."
                            } else {
                                "No encrypted cloud backup yet. Enter a Sync Passphrase below to back up all AI Studio keys, Apify tokens, Zoho Mail credentials, and enrichment keys."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        OutlinedTextField(
                            value = vaultPassphrase,
                            onValueChange = { vaultPassphrase = it },
                            label = { Text("Sync Passphrase (min 6 chars)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_passphrase_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { onBackupVault(vaultPassphrase) },
                                enabled = !isVaultBusy && vaultPassphrase.length >= 6,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vault_backup_button"),
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Encrypt & Backup")
                            }
                            FilledTonalButton(
                                onClick = { onRestoreVault(vaultPassphrase) },
                                enabled = !isVaultBusy && vaultPassphrase.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vault_restore_button"),
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore Vault")
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = SemanticDanger, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Sign Out", color = SemanticDanger)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutreachAutomationSettingsCard(
    preferences: WorkspacePreferences,
    onUpdatePreferences: ((WorkspacePreferences) -> WorkspacePreferences) -> Unit,
) {
    SettingsSectionCard(title = "Outreach, Scraper & Safety Settings", icon = Icons.Default.Tune) {
        Text(
            text = "Defaults applied to new scraping campaigns, cooldown sending, and AI email drafts. Synced automatically across devices.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            var goalText by remember(preferences.dailyGoal) { mutableStateOf(preferences.dailyGoal.toString()) }
            OutlinedTextField(
                value = goalText,
                onValueChange = { raw ->
                    goalText = raw.filter { it.isDigit() }
                    goalText.toIntOrNull()?.let { n ->
                        if (n in 1..500) onUpdatePreferences { it.copy(dailyGoal = n) }
                    }
                },
                label = { Text("Daily Goal") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            var coolText by remember(preferences.cooldownMinutes) { mutableStateOf(preferences.cooldownMinutes.toString()) }
            OutlinedTextField(
                value = coolText,
                onValueChange = { raw ->
                    coolText = raw.filter { it.isDigit() }
                    coolText.toIntOrNull()?.let { n ->
                        if (n in 1..60) onUpdatePreferences { it.copy(cooldownMinutes = n) }
                    }
                },
                label = { Text("Cooldown (min)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            var limitText by remember(preferences.defaultScrapeLimit) { mutableStateOf(preferences.defaultScrapeLimit.toString()) }
            OutlinedTextField(
                value = limitText,
                onValueChange = { raw ->
                    limitText = raw.filter { it.isDigit() }
                    limitText.toIntOrNull()?.let { n ->
                        if (n in 1..200) onUpdatePreferences { it.copy(defaultScrapeLimit = n) }
                    }
                },
                label = { Text("Scrape Cap") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            var googleCapText by remember(preferences.defaultGoogleCap) { mutableStateOf(preferences.defaultGoogleCap.toString()) }
            OutlinedTextField(
                value = googleCapText,
                onValueChange = { raw ->
                    googleCapText = raw.filter { it.isDigit() }
                    googleCapText.toIntOrNull()?.let { n ->
                        if (n in 0..200) onUpdatePreferences { it.copy(defaultGoogleCap = n) }
                    }
                },
                label = { Text("Google Cap") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            var emailsCapText by remember(preferences.defaultEmailsCap) { mutableStateOf(preferences.defaultEmailsCap.toString()) }
            OutlinedTextField(
                value = emailsCapText,
                onValueChange = { raw ->
                    emailsCapText = raw.filter { it.isDigit() }
                    emailsCapText.toIntOrNull()?.let { n ->
                        if (n in 0..500) onUpdatePreferences { it.copy(defaultEmailsCap = n) }
                    }
                },
                label = { Text("Emails Cap") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }

        Text("Default Campaign Sort Order", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SortOption.entries.forEach { sort ->
                FilterChip(
                    selected = preferences.defaultSortOrder.equals(sort.name, ignoreCase = true),
                    onClick = { onUpdatePreferences { it.copy(defaultSortOrder = sort.name) } },
                    label = { Text(sort.label) },
                )
            }
        }

        HorizontalDivider()

        SettingsToggleRow(
            title = "Strict Role & Experience Filter",
            subtitle = "Skip off-role or senior-mismatched listings before spending Google credits",
            checked = preferences.strictRelevanceFilter,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(strictRelevanceFilter = v) } },
            tag = "toggle_strict_relevance",
        )
        SettingsToggleRow(
            title = "Strict Duplicate Company Guard",
            subtitle = "Prevent emailing the same company or HR address twice",
            checked = preferences.strictDuplicateGuard,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(strictDuplicateGuard = v) } },
            tag = "toggle_duplicate_guard",
        )
        SettingsToggleRow(
            title = "Auto-Draft AI Outreach Emails",
            subtitle = "Automatically draft personalized cover letters when queuing",
            checked = preferences.autoDraftAi,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(autoDraftAi = v) } },
            tag = "toggle_auto_draft_ai",
        )
        SettingsToggleRow(
            title = "Include Portfolio & Social Links",
            subtitle = "Weave Portfolio, LinkedIn, and GitHub URLs into AI-generated cover letters",
            checked = preferences.includeSocialLinks,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(includeSocialLinks = v) } },
            tag = "toggle_include_social_links",
        )
        SettingsToggleRow(
            title = "Confirm Before Manual Send",
            subtitle = "Keep manual review prompt active before dispatching individual emails",
            checked = preferences.confirmBeforeSend,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(confirmBeforeSend = v) } },
            tag = "toggle_confirm_before_send",
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
internal fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    RelayCard(verticalSpacing = 16.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(
                text = if (tokens.uppercaseSectionLabels) title.uppercase() else title,
                color = MaterialTheme.colorScheme.onSurface,
                style = if (tokens.monoSectionLabels) {
                    MaterialTheme.typography.titleSmall.copy(fontFamily = com.example.ui.theme.MonoFontFamily)
                } else {
                    MaterialTheme.typography.titleMedium
                },
            )
        }
        content()
    }
}
