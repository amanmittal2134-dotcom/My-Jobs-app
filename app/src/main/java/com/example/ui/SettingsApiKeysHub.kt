package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.ApifyAccount
import com.example.data.ExtraApiKeys
import com.example.data.WorkspacePreferences
import com.example.data.ZohoAuthMode
import com.example.data.ZohoCredentials
import com.example.data.ZohoRegion
import com.example.engine.ZohoMailService
import com.example.security.NetworkSecurityValidator
import com.example.ui.theme.SemanticDanger
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsApiKeysHub(
    preferences: WorkspacePreferences,
    apifyAccounts: List<ApifyAccount>,
    zohoCredentials: ZohoCredentials,
    extraApiKeys: ExtraApiKeys,
    testingApifyId: String?,
    isZohoTesting: Boolean,
    isExtraKeyTesting: Boolean,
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
) {
    val context = LocalContext.current

    // Apify states
    var newApifyLabel by remember { mutableStateOf("") }
    var newApifyToken by remember { mutableStateOf("") }
    var showApifyToken by remember { mutableStateOf(false) }

    var actorLiPosts by remember(preferences.linkedinPostsActorId) { mutableStateOf(preferences.linkedinPostsActorId) }
    var actorLiJobs by remember(preferences.linkedinJobsActorId) { mutableStateOf(preferences.linkedinJobsActorId) }
    var actorNaukri by remember(preferences.naukriJobsActorId) { mutableStateOf(preferences.naukriJobsActorId) }
    var actorIndeed by remember(preferences.indeedJobsActorId) { mutableStateOf(preferences.indeedJobsActorId) }
    var actorGoogle by remember(preferences.googleSearchActorId) { mutableStateOf(preferences.googleSearchActorId) }

    // Zoho states
    var zohoRegion by remember(zohoCredentials.region) { mutableStateOf(zohoCredentials.regionEnum) }
    var zohoAuthMode by remember(zohoCredentials.authMode) { mutableStateOf(zohoCredentials.authModeEnum) }
    var zohoClientId by remember(zohoCredentials.clientId) { mutableStateOf(zohoCredentials.clientId) }
    var zohoClientSecret by remember { mutableStateOf("") }
    var zohoRedirectUri by remember(zohoCredentials.redirectUri) { mutableStateOf(zohoCredentials.redirectUri) }
    var showZohoSecret by remember { mutableStateOf(false) }
    var zohoAuthCode by remember { mutableStateOf("") }
    var zohoEmail by remember(zohoCredentials.accountEmail) { mutableStateOf(zohoCredentials.accountEmail) }
    var zohoAppPassword by remember { mutableStateOf("") }
    var showZohoAppPass by remember { mutableStateOf(false) }
    var zohoSmtpHost by remember(zohoCredentials.smtpHost, zohoRegion) {
        mutableStateOf(zohoCredentials.smtpHost.ifBlank { zohoRegion.defaultSmtpHost })
    }
    var zohoImapHost by remember(zohoCredentials.imapHost, zohoRegion) {
        mutableStateOf(zohoCredentials.imapHost.ifBlank { zohoRegion.defaultImapHost })
    }

    // Extra API keys states
    var serperKey by remember(extraApiKeys.serperApiKey) { mutableStateOf(extraApiKeys.serperApiKey) }
    var showSerperKey by remember { mutableStateOf(false) }
    var googleCseKey by remember(extraApiKeys.googleCseApiKey) { mutableStateOf(extraApiKeys.googleCseApiKey) }
    var showGoogleCseKey by remember { mutableStateOf(false) }
    var googleCseCx by remember(extraApiKeys.googleCseCx) { mutableStateOf(extraApiKeys.googleCseCx) }
    var hunterKey by remember(extraApiKeys.hunterApiKey) { mutableStateOf(extraApiKeys.hunterApiKey) }
    var showHunterKey by remember { mutableStateOf(false) }
    var webhookUrl by remember(extraApiKeys.webhookUrl) { mutableStateOf(extraApiKeys.webhookUrl) }
    var webhookSecret by remember(extraApiKeys.webhookSecret) { mutableStateOf(extraApiKeys.webhookSecret) }
    var showWebhookSecret by remember { mutableStateOf(false) }

    val activeApifyCount = apifyAccounts.count { !it.outOfCredits }
    val totalSecretsCount = apifyAccounts.size +
        (if (zohoCredentials.isReadyToSend || zohoCredentials.clientSecret.isNotBlank()) 1 else 0) +
        extraApiKeys.configuredCount

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. DEDICATED API KEYS HUB OVERVIEW BANNER
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("api_keys_hub_overview"),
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Default.Hub,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text("API Keys & Credentials Hub", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "$totalSecretsCount encrypted keys stored locally",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    BadgePill(
                        text = "AES-256 Keystore",
                        containerColor = SemanticSuccess.copy(alpha = 0.14f),
                        contentColor = SemanticSuccess,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    KeyStatusChip("Firebase AI Logic", true, "Built-in")
                    KeyStatusChip("Apify Pool", activeApifyCount > 0, "$activeApifyCount active")
                    KeyStatusChip("Apify MCP", activeApifyCount > 0, if (activeApifyCount > 0) "Ready" else "Needs Apify")
                    KeyStatusChip("Zoho Mail", zohoCredentials.isReadyToSend, if (zohoCredentials.isReadyToSend) "Connected" else "Setup")
                    KeyStatusChip("Serper.dev", extraApiKeys.serperApiKey.isNotBlank(), if (extraApiKeys.serperApiKey.isNotBlank()) "Saved" else "Optional")
                    KeyStatusChip("Google CSE", extraApiKeys.googleCseApiKey.isNotBlank() && extraApiKeys.googleCseCx.isNotBlank(), if (extraApiKeys.googleCseApiKey.isNotBlank()) "Saved" else "Optional")
                    KeyStatusChip("Hunter.io", extraApiKeys.hunterApiKey.isNotBlank(), if (extraApiKeys.hunterApiKey.isNotBlank()) "Saved" else "Optional")
                    KeyStatusChip("Webhook", extraApiKeys.webhookUrl.isNotBlank(), if (extraApiKeys.webhookUrl.isNotBlank()) "Saved" else "Optional")
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "All keys below are encrypted at rest with Android Keystore and included automatically when you back up your Cross-Device Vault.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 2. MULTI-ACCOUNT APIFY POOL & ACTORS
        SettingsSectionCard(title = "Apify Scraper API Keys & Actors", icon = Icons.Default.Key) {
            Text(
                text = "Paste multiple Apify tokens for automatic credit failover. Tokens are auto-cleaned (strips Bearer, token=, quotes).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            apifyAccounts.forEach { acc ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(acc.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = buildString {
                                        if (acc.verifiedUsername.isNotBlank()) append("@${acc.verifiedUsername} · ")
                                        append(acc.remainingCreditsText.ifBlank { "Tap Test to verify credits" })
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val (badgeText, badgeCol) = when {
                                acc.outOfCredits -> "Out of Credits" to SemanticDanger
                                acc.active -> "Active" to SemanticSuccess
                                else -> "Backup" to MaterialTheme.colorScheme.primary
                            }
                            BadgePill(badgeText, badgeCol.copy(alpha = 0.14f), badgeCol)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onTestApifyAccount(acc.id) },
                                enabled = testingApifyId != acc.id,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text(if (testingApifyId == acc.id) "Testing..." else "Test")
                            }
                            if (!acc.active) {
                                FilledTonalButton(
                                    onClick = { onSetActiveApifyAccount(acc.id) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Text("Set Active")
                                }
                            }
                            IconButton(onClick = { onRemoveApifyAccount(acc.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove account", tint = SemanticDanger)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = newApifyLabel,
                onValueChange = { newApifyLabel = it },
                label = { Text("Account Label") },
                placeholder = { Text("Primary Personal / Backup #2") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SecretApiField(
                value = newApifyToken,
                onValueChange = { newApifyToken = it },
                label = "Apify API Token",
                placeholder = "apify_api_... (auto-cleans Bearer/token=)",
                visible = showApifyToken,
                onToggleVisible = { showApifyToken = !showApifyToken },
                testTagName = "apify_token_input",
            )
            Button(
                onClick = {
                    onAddApifyAccount(newApifyLabel, newApifyToken)
                    newApifyLabel = ""
                    newApifyToken = ""
                },
                enabled = newApifyToken.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_apify_account_button"),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save & Verify Apify Account")
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text("Apify Actor IDs (accepts full URLs or username~actor)", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = actorLiPosts,
                onValueChange = { actorLiPosts = it },
                label = { Text("LinkedIn Posts Actor") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = actorLiJobs,
                onValueChange = { actorLiJobs = it },
                label = { Text("LinkedIn Jobs Actor") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = actorNaukri,
                onValueChange = { actorNaukri = it },
                label = { Text("Naukri Jobs Actor") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = actorIndeed,
                onValueChange = { actorIndeed = it },
                label = { Text("Indeed Jobs Actor") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = actorGoogle,
                onValueChange = { actorGoogle = it },
                label = { Text("Google Search Snippet Actor") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FilledTonalButton(
                onClick = { onSaveActorIds(actorLiPosts, actorLiJobs, actorNaukri, actorIndeed, actorGoogle) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Normalize & Save Actor IDs")
            }
        }

        // 3. SEARCH, ENRICHMENT & WEBHOOK API KEYS
        SettingsSectionCard(title = "Search, Enrichment & Webhook API Keys", icon = Icons.Default.Search) {
            Text(
                text = "Optional keys that accelerate recruitment email discovery and save Apify credits. RelayDesk runs local extraction & cache → external job & official careers pages (robots.txt aware) → Serper.dev / Google CSE / Apify Google → optional Hunter.io domain search & verification.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SecretApiField(
                value = serperKey,
                onValueChange = { serperKey = it },
                label = "Serper.dev API Key (Fast Google Snippets)",
                placeholder = "Paste Serper X-API-KEY",
                visible = showSerperKey,
                onToggleVisible = { showSerperKey = !showSerperKey },
                testTagName = "serper_api_key_input",
            )
            SecretApiField(
                value = googleCseKey,
                onValueChange = { googleCseKey = it },
                label = "Google Custom Search API Key",
                placeholder = "AIza... (optional direct Google CSE)",
                visible = showGoogleCseKey,
                onToggleVisible = { showGoogleCseKey = !showGoogleCseKey },
                testTagName = "google_cse_key_input",
            )
            OutlinedTextField(
                value = googleCseCx,
                onValueChange = { googleCseCx = it },
                label = { Text("Google Custom Search Engine ID (CX)") },
                placeholder = { Text("e.g. 0123456789abcdef:ghijkl") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("google_cse_cx_input"),
            )
            SecretApiField(
                value = hunterKey,
                onValueChange = { hunterKey = it },
                label = "Hunter.io API Key (Domain Email Fallback)",
                placeholder = "Optional domain-search enrichment key",
                visible = showHunterKey,
                onToggleVisible = { showHunterKey = !showHunterKey },
                testTagName = "hunter_api_key_input",
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            Text("Outbound Notification Webhook (Optional)", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = webhookUrl,
                onValueChange = { webhookUrl = it },
                label = { Text("HTTPS Webhook URL") },
                placeholder = { Text("https://hooks.example.com/relaydesk") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("webhook_url_input"),
            )
            SecretApiField(
                value = webhookSecret,
                onValueChange = { webhookSecret = it },
                label = "Webhook Bearer Secret (Optional)",
                placeholder = "Sent in Authorization: Bearer header",
                visible = showWebhookSecret,
                onToggleVisible = { showWebhookSecret = !showWebhookSecret },
                testTagName = "webhook_secret_input",
            )

            Button(
                onClick = {
                    onSaveExtraApiKeys(
                        ExtraApiKeys(
                            serperApiKey = serperKey,
                            googleCseApiKey = googleCseKey,
                            googleCseCx = googleCseCx,
                            hunterApiKey = hunterKey,
                            webhookUrl = webhookUrl,
                            webhookSecret = webhookSecret,
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_extra_api_keys_button"),
            ) {
                Text("Encrypt & Save Integration Keys")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onTestSerperKey(serperKey) },
                    enabled = !isExtraKeyTesting && serperKey.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (isExtraKeyTesting) "Testing..." else "Test Serper")
                }
                OutlinedButton(
                    onClick = { onTestWebhook(webhookUrl, webhookSecret) },
                    enabled = !isExtraKeyTesting && webhookUrl.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Ping Webhook")
                }
                TextButton(
                    onClick = {
                        serperKey = ""
                        googleCseKey = ""
                        googleCseCx = ""
                        hunterKey = ""
                        webhookUrl = ""
                        webhookSecret = ""
                        onClearExtraApiKeys()
                    },
                ) {
                    Text("Clear", color = SemanticDanger)
                }
            }
        }

        // 4. ZOHO MAIL API KEYS & CREDENTIALS
        SettingsSectionCard(title = "Zoho Mail OAuth2 & SMTP/IMAP Keys", icon = Icons.Default.Email) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (zohoCredentials.isReadyToSend) {
                        "Connected: ${zohoCredentials.accountEmail.ifBlank { zohoCredentials.regionEnum.label }}"
                    } else "Not Connected",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (zohoCredentials.isReadyToSend) SemanticSuccess else SemanticWarning,
                )
                BadgePill(
                    text = zohoAuthMode.label,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZohoAuthMode.entries.forEach { mode ->
                    FilterChip(
                        selected = zohoAuthMode == mode,
                        onClick = { zohoAuthMode = mode },
                        label = { Text(mode.label) },
                    )
                }
            }

            Text("Zoho Data Center Region", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ZohoRegion.entries.forEach { reg ->
                    FilterChip(
                        selected = zohoRegion == reg,
                        onClick = {
                            zohoRegion = reg
                            zohoSmtpHost = reg.defaultSmtpHost
                            zohoImapHost = reg.defaultImapHost
                        },
                        label = { Text(".${reg.code}") },
                    )
                }
            }

            if (zohoAuthMode == ZohoAuthMode.OAUTH) {
                val hasSecretReady = zohoClientSecret.isNotBlank() || zohoCredentials.clientSecret.isNotBlank()
                val effectiveRedirectForCopy = zohoRedirectUri.trim().ifBlank { ZohoMailService.DEFAULT_SERVER_REDIRECT_URI }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Server-Based Zoho OAuth Checklist",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "1. In Zoho API Console (api-console.zoho.${zohoRegion.code}), pick Server-based Applications and paste the exact Redirect URI below.\n2. Enter Client ID + Secret, tap Connect Zoho, and approve Mail scopes.\n3. Copy the ENTIRE redirected browser URL (even if localhost shows a blank/error page) and paste it below — RelayDesk auto-detects your code & Zoho region.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Text("Redirect URI Preset", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = zohoRedirectUri.trim() == ZohoMailService.DEFAULT_SERVER_REDIRECT_URI,
                        onClick = { zohoRedirectUri = ZohoMailService.DEFAULT_SERVER_REDIRECT_URI },
                        label = { Text("Server-Based (Recommended)") },
                    )
                    FilterChip(
                        selected = zohoRedirectUri.trim() == ZohoMailService.MOBILE_DEEP_LINK_REDIRECT_URI,
                        onClick = { zohoRedirectUri = ZohoMailService.MOBILE_DEEP_LINK_REDIRECT_URI },
                        label = { Text("Mobile Deep Link") },
                    )
                    FilterChip(
                        selected = zohoRedirectUri.isBlank(),
                        onClick = { zohoRedirectUri = "" },
                        label = { Text("Self Client (No URI)") },
                    )
                }

                OutlinedTextField(
                    value = zohoRedirectUri,
                    onValueChange = { zohoRedirectUri = it },
                    label = { Text("Authorized Redirect URI (must match Zoho Console)") },
                    placeholder = { Text(ZohoMailService.DEFAULT_SERVER_REDIRECT_URI) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Zoho Redirect URI", effectiveRedirectForCopy))
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Redirect URI", modifier = Modifier.size(18.dp))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zoho_redirect_uri_input"),
                )

                OutlinedTextField(
                    value = zohoClientId,
                    onValueChange = { zohoClientId = it },
                    label = { Text("Zoho Client ID") },
                    placeholder = { Text("1000.XXXXXXXXXXXXXXXXXXXXXXXXXXXXXX") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zoho_client_id_input"),
                )
                SecretApiField(
                    value = zohoClientSecret,
                    onValueChange = { zohoClientSecret = it },
                    label = if (zohoCredentials.clientSecret.isNotBlank()) "Zoho Client Secret (saved — leave blank to keep)" else "Zoho Client Secret",
                    placeholder = "Paste Zoho OAuth Client Secret",
                    visible = showZohoSecret,
                    onToggleVisible = { showZohoSecret = !showZohoSecret },
                    testTagName = "zoho_client_secret_input",
                )
                if (!hasSecretReady) {
                    Text(
                        text = "Enter your Zoho Client Secret before connecting so the 60-second grant code can be exchanged immediately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SemanticWarning,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { onSaveZohoOAuth(zohoRegion, zohoClientId, zohoClientSecret, zohoRedirectUri) },
                        enabled = zohoClientId.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("zoho_save_keys_button"),
                    ) { Text("Save Keys") }
                    Button(
                        onClick = {
                            val redirectToUse = zohoRedirectUri.trim().ifBlank { ZohoMailService.DEFAULT_SERVER_REDIRECT_URI }
                            if (zohoRedirectUri.isBlank()) zohoRedirectUri = redirectToUse
                            onSaveZohoOAuth(zohoRegion, zohoClientId, zohoClientSecret, redirectToUse)
                            val authUrl = onBuildZohoAuthUrl(zohoRegion, zohoClientId, redirectToUse)
                            if (NetworkSecurityValidator.isSafeBrowserUrl(authUrl) &&
                                authUrl.startsWith("https://accounts.zoho.")
                            ) {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl))) }
                            }
                        },
                        enabled = zohoClientId.isNotBlank() && hasSecretReady,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("zoho_connect_button"),
                    ) { Text("Connect Zoho") }
                }

                OutlinedTextField(
                    value = zohoAuthCode,
                    onValueChange = { zohoAuthCode = it },
                    label = { Text("Paste Redirected URL or Grant Code") },
                    placeholder = { Text("https://localhost/zoho-callback?code=1000...&location=in") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zoho_auth_code_input"),
                )
                OutlinedButton(
                    onClick = {
                        onExchangeZohoCode(
                            zohoRegion,
                            zohoClientId,
                            zohoClientSecret,
                            zohoRedirectUri,
                            zohoAuthCode,
                        )
                        zohoAuthCode = ""
                    },
                    enabled = zohoAuthCode.isNotBlank() && zohoClientId.isNotBlank() && hasSecretReady && !isZohoTesting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("zoho_exchange_code_button"),
                ) {
                    Text(if (isZohoTesting) "Exchanging..." else "Exchange Code for Token")
                }
            } else {
                OutlinedTextField(
                    value = zohoEmail,
                    onValueChange = { zohoEmail = it },
                    label = { Text("Zoho Mail Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SecretApiField(
                    value = zohoAppPassword,
                    onValueChange = { zohoAppPassword = it },
                    label = if (zohoCredentials.appPassword.isNotBlank()) "Zoho App Password (saved — leave blank to keep)" else "Zoho App Password",
                    placeholder = "Paste 16-char Zoho App Password",
                    visible = showZohoAppPass,
                    onToggleVisible = { showZohoAppPass = !showZohoAppPass },
                    testTagName = "zoho_app_password_input",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = zohoSmtpHost,
                        onValueChange = { zohoSmtpHost = it },
                        label = { Text("SMTP Host") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = zohoImapHost,
                        onValueChange = { zohoImapHost = it },
                        label = { Text("IMAP Host") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Button(
                    onClick = {
                        onSaveZohoSmtpImap(zohoRegion, zohoEmail, zohoAppPassword, zohoSmtpHost, 465, zohoImapHost, 993)
                        zohoAppPassword = ""
                    },
                    enabled = zohoEmail.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save SMTP/IMAP Credentials") }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onTestZohoConnection,
                    enabled = !isZohoTesting,
                    modifier = Modifier.weight(1f),
                ) { Text(if (isZohoTesting) "Testing..." else "Test Mail") }
                TextButton(onClick = onDisconnectZoho) { Text("Disconnect") }
                TextButton(onClick = onPurgeZoho) { Text("Purge", color = SemanticDanger) }
            }
        }
    }
}

@Composable
private fun KeyStatusChip(label: String, active: Boolean, status: String) {
    val tint = if (active) SemanticSuccess else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (active) SemanticSuccess.copy(alpha = 0.13f) else MaterialTheme.colorScheme.surfaceContainerLow
    BadgePill(
        text = "$label · $status",
        containerColor = bg,
        contentColor = tint,
    )
}

@Composable
private fun SecretApiField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    testTagName: String,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = onToggleVisible) {
                Icon(
                    imageVector = if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (visible) "Hide secret" else "Show secret",
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTagName),
    )
}
