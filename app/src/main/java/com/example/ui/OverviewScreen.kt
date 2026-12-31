package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CampaignFormState
import com.example.data.CampaignRun
import com.example.data.CreditUsageSummary
import com.example.data.FirebaseHealthStatus
import com.example.data.JobLead
import com.example.data.JobSourcePlatform
import com.example.data.LeadStatus
import com.example.data.LinkedInPostDateFilter
import com.example.data.OutreachQueueState
import com.example.data.RecruiterReplyPreview
import com.example.data.SortOption
import com.example.data.WorkspacePreferences
import com.example.data.ZohoInboxLiveStatus
import com.example.engine.ApifyNormalizer
import com.example.engine.ScrapeCursorState
import com.example.security.NetworkSecurityValidator
import com.example.ui.theme.FrostedGlassTile
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.LocalGlassSpec
import com.example.ui.theme.LocalGradientSpec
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
import kotlinx.coroutines.delay

@Composable
fun OverviewScreen(
    preferences: WorkspacePreferences,
    leads: List<JobLead>,
    sentToday: Int,
    unreadMailCount: Int,
    aiEnginesCount: Int,
    firebaseHealth: FirebaseHealthStatus?,
    form: CampaignFormState,
    queueState: OutreachQueueState,
    lastCreditSummary: CreditUsageSummary?,
    latestCampaign: CampaignRun?,
    isCampaignRunning: Boolean,
    campaignProgressLabel: String,
    isAiBusy: Boolean,
    activeApifyLabel: String?,
    zohoConnected: Boolean,
    zohoLiveStatus: ZohoInboxLiveStatus,
    activeCampaignCursor: ScrapeCursorState? = null,
    onUpdateForm: ((CampaignFormState) -> CampaignFormState) -> Unit,
    onAutoFillPrompt: () -> Unit,
    onLaunchCampaign: () -> Unit,
    onResetCampaignCursor: () -> Unit = {},
    onToggleQueuePause: () -> Unit,
    onComposeQuickEmail: () -> Unit,
    onOpenCoverLetterStudio: () -> Unit,
    onSyncReplies: () -> Unit,
    onToggleZohoAutoPolling: () -> Unit,
    onOpenRecruiterMessage: (String) -> Unit,
    onOpenAiStudio: () -> Unit,
    onOpenAiTrainer: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onOpenAppearance: () -> Unit,
    onJumpToLeads: () -> Unit,
    onOpenSalaryChart: () -> Unit = {},
    onJumpToMail: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val readyCount = remember(leads) { leads.count { it.statusEnum == LeadStatus.READY } }
    val repliesCount = remember(leads) { leads.count { it.statusEnum == LeadStatus.REPLIED } }
    val careerPagesCount = remember(leads) { leads.count { it.statusEnum == LeadStatus.CAREER_PAGE } }
    val goalProgress = (sentToday.toFloat() / preferences.dailyGoal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val verticalGap = if (preferences.compactDensity) (tokens.sectionSpacing - 2.dp).coerceAtLeast(14.dp) else (tokens.sectionSpacing + 4.dp)
    val firstName = remember(preferences.senderFullName) {
        preferences.senderFullName.trim().substringBefore(" ").ifBlank { "there" }
    }

    val hasAtmosphericBackdrop = tokens.isLiquidGlass || LocalGlassSpec.current.enabled || LocalGradientSpec.current.showsBackdrop
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(if (hasAtmosphericBackdrop) Color.Transparent else MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(verticalGap),
    ) {
        // 1. CLEAN EDITORIAL HEADER (Generous whitespace, crisp hierarchy)
        item(key = "home_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Hello, $firstName",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (readyCount > 0 || unreadMailCount > 0) {
                        "$readyCount ready to send · $unreadMailCount unread in Mail · $aiEnginesCount AI active"
                    } else {
                        "Your job outreach & mail workspace is ready."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Understated inline service status strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InlineStatusDot(
                        label = if (firebaseHealth?.connected == true) "Firebase ${firebaseHealth.latencyMs}ms" else "Firebase",
                        healthy = firebaseHealth?.connected != false,
                        onClick = onOpenAiStudio,
                        tag = "status_firebase_pill",
                    )
                    InlineStatusDot(
                        label = activeApifyLabel ?: "Apify setup",
                        healthy = activeApifyLabel != null,
                        onClick = onOpenApiKeys,
                        tag = "status_apify_pill",
                    )
                    InlineStatusDot(
                        label = if (zohoConnected) "Zoho Mail" else "Zoho setup",
                        healthy = zohoConnected,
                        onClick = onOpenApiKeys,
                        tag = "status_zoho_pill",
                    )
                }
            }
        }

        // 2. CLEAN NATIVE QUICK ACTIONS ROW (Frosted glass pills when water-glass is active)
        item(key = "home_quick_actions") {
            val useGlassChips = tokens.isLiquidGlass || LocalGlassSpec.current.enabled
            val isDark = LocalIsDarkTheme.current
            val chipColors = if (useGlassChips) {
                AssistChipDefaults.assistChipColors(
                    containerColor = if (isDark) Color(0xFF1A2A42).copy(alpha = 0.56f) else Color.White.copy(alpha = 0.72f),
                    labelColor = MaterialTheme.colorScheme.onSurface,
                    leadingIconContentColor = MaterialTheme.colorScheme.primary,
                )
            } else {
                AssistChipDefaults.assistChipColors()
            }
            val chipBorder = if (useGlassChips) {
                AssistChipDefaults.assistChipBorder(
                    enabled = true,
                    borderColor = if (isDark) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.92f),
                    borderWidth = 1.dp,
                )
            } else {
                AssistChipDefaults.assistChipBorder(enabled = true)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AssistChip(
                    onClick = onOpenCoverLetterStudio,
                    shape = tokens.chipShape,
                    colors = chipColors,
                    border = chipBorder,
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Cover Letter") },
                    modifier = Modifier.testTag("quick_action_cover_letter"),
                )
                AssistChip(
                    onClick = onOpenSalaryChart,
                    shape = tokens.chipShape,
                    colors = chipColors,
                    border = chipBorder,
                    leadingIcon = { Icon(Icons.Default.BarChart, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Salary Chart") },
                    modifier = Modifier.testTag("quick_action_salary_chart"),
                )
                AssistChip(
                    onClick = onOpenAiTrainer,
                    shape = tokens.chipShape,
                    colors = chipColors,
                    border = chipBorder,
                    leadingIcon = { Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Train AI") },
                    modifier = Modifier.testTag("quick_action_train_ai"),
                )
                AssistChip(
                    onClick = onComposeQuickEmail,
                    shape = tokens.chipShape,
                    colors = chipColors,
                    border = chipBorder,
                    leadingIcon = { Icon(Icons.Default.Create, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Compose") },
                    modifier = Modifier.testTag("quick_action_compose"),
                )
                AssistChip(
                    onClick = onSyncReplies,
                    shape = tokens.chipShape,
                    colors = chipColors,
                    border = chipBorder,
                    leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Sync Mail") },
                    modifier = Modifier.testTag("quick_action_sync"),
                )
                AssistChip(
                    onClick = onOpenAppearance,
                    shape = tokens.chipShape,
                    colors = chipColors,
                    border = chipBorder,
                    leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("UI Style") },
                    modifier = Modifier.testTag("quick_action_appearance"),
                )
            }
        }

        // 2.5 REAL-TIME ZOHO MAIL RECRUITER INBOX INDICATOR WIDGET
        item(key = "home_zoho_live_widget") {
            ZohoRecruiterInboxWidget(
                liveStatus = zohoLiveStatus,
                onSyncNow = onSyncReplies,
                onToggleAutoPolling = onToggleZohoAutoPolling,
                onOpenMailInbox = onJumpToMail,
                onOpenRecruiterMessage = onOpenRecruiterMessage,
                onConnectZoho = onOpenApiKeys,
            )
        }

        // 3. DAILY GOAL & CLEAN METRICS OVERVIEW
        item(key = "home_metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RelaySectionLabel(
                    title = "Today",
                    trailing = {
                        Text(
                            text = "$sentToday / ${preferences.dailyGoal} sent",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                RelayCard(verticalSpacing = 16.dp) {
                    LinearProgressIndicator(
                        progress = { goalProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(tokens.chipShape),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        NativeMetricCell(
                            modifier = Modifier.weight(1f),
                            label = "Ready",
                            value = readyCount.toString(),
                            icon = Icons.Default.Email,
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onJumpToLeads,
                        )
                        NativeMetricCell(
                            modifier = Modifier.weight(1f),
                            label = "Unread",
                            value = unreadMailCount.toString(),
                            icon = Icons.Default.MarkEmailUnread,
                            tint = MaterialTheme.colorScheme.tertiary,
                            onClick = onJumpToMail,
                        )
                        NativeMetricCell(
                            modifier = Modifier.weight(1f),
                            label = "Replies",
                            value = repliesCount.toString(),
                            icon = Icons.Default.MarkEmailRead,
                            tint = SemanticSuccess,
                            onClick = onJumpToLeads,
                        )
                        NativeMetricCell(
                            modifier = Modifier.weight(1f),
                            label = "Careers",
                            value = careerPagesCount.toString(),
                            icon = Icons.Default.Language,
                            tint = SemanticWarning,
                            onClick = onJumpToLeads,
                        )
                    }
                }
            }
        }

        // 3.5 OFFERED SALARY BENCHMARK PREVIEW
        if (leads.isNotEmpty()) {
            item(key = "home_salary_benchmark") {
                SalaryInsightsPreviewCard(
                    leads = leads,
                    onOpenSalaryChart = onOpenSalaryChart,
                )
            }
        }

        // 4. COOLDOWN OUTREACH QUEUE
        item(key = "home_queue") {
            CooldownQueueCard(
                queueState = queueState,
                readyCount = readyCount,
                cooldownMinutes = preferences.cooldownMinutes,
                onTogglePauseResume = onToggleQueuePause,
            )
        }

        // 5. MULTI-SOURCE CAMPAIGN LAUNCHER
        item(key = "home_launcher") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RelaySectionLabel(title = "New Campaign")
                CampaignLauncherCard(
                    form = form,
                    isCampaignRunning = isCampaignRunning,
                    progressLabel = campaignProgressLabel,
                    isAiBusy = isAiBusy,
                    activeCampaignCursor = activeCampaignCursor,
                    onUpdateForm = onUpdateForm,
                    onAutoFillPrompt = onAutoFillPrompt,
                    onLaunchCampaign = onLaunchCampaign,
                    onResetCampaignCursor = onResetCampaignCursor,
                )
            }
        }

        // 6. LAST-RUN CREDIT SUMMARY
        item(key = "home_credit_summary") {
            val summaryToShow = lastCreditSummary ?: latestCampaign?.let {
                CreditUsageSummary(
                    jobsScraped = it.jobsScraped,
                    emailsFoundFree = it.emailsFoundFree,
                    googleLookupsUsed = it.googleLookupsUsed,
                    googleLookupCap = it.maxGoogleLookups,
                    careerPagesFound = it.careerPagesFound,
                    sourceLabel = JobSourcePlatform.fromRaw(it.sourcePlatform).label,
                    note = it.summaryNote,
                )
            }
            if (summaryToShow != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RelaySectionLabel(
                        title = "Last Run Summary",
                        trailing = {
                            if (summaryToShow.sourceLabel.isNotBlank()) {
                                Text(
                                    text = summaryToShow.sourceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                    )
                    CreditSummaryCard(summary = summaryToShow)
                }
            }
        }
    }
}

@Composable
private fun InlineStatusDot(
    label: String,
    healthy: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    val dotTint = if (healthy) SemanticSuccess else SemanticWarning
    FrostedGlassTile(
        shape = CircleShape,
        tintColor = dotTint,
        onClick = onClick,
        modifier = Modifier.testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotTint)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NativeMetricCell(
    modifier: Modifier,
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    FrostedGlassTile(
        onClick = onClick,
        shape = tokens.innerTileShape,
        tintColor = tint,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CooldownQueueCard(
    queueState: OutreachQueueState,
    readyCount: Int,
    cooldownMinutes: Int,
    onTogglePauseResume: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val minutes = queueState.remainingCooldownSeconds / 60
    val seconds = queueState.remainingCooldownSeconds % 60
    val formattedTimer = "%02d:%02d".format(minutes, seconds)

    RelayCard(
        highlighted = queueState.active && !queueState.paused,
        verticalSpacing = 10.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                FrostedGlassTile(
                    shape = CircleShape,
                    tintColor = MaterialTheme.colorScheme.primary,
                    highlighted = queueState.active && !queueState.paused,
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = "Cooldown queue timer",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp),
                    )
                }
                Column {
                    Text(
                        text = "${cooldownMinutes}-min Send Queue",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (queueState.active) {
                            if (queueState.paused) "Paused · $readyCount ready" else "Next email in $formattedTimer"
                        } else {
                            "$readyCount ready leads queued"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            RelayTonalButton(
                onClick = onTogglePauseResume,
                modifier = Modifier.testTag("queue_pause_resume_button"),
            ) {
                Icon(
                    imageVector = if (queueState.active && !queueState.paused) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = when {
                        !queueState.active -> "Start"
                        queueState.paused -> "Resume"
                        else -> "Pause"
                    }
                )
            }
        }

        if (queueState.remainingCooldownSeconds > 0) {
            val totalSecs = (cooldownMinutes * 60).coerceAtLeast(1)
            val progress = 1f - (queueState.remainingCooldownSeconds.toFloat() / totalSecs.toFloat())
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(tokens.chipShape),
            )
        }

        Text(
            text = queueState.lastActionMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CampaignLauncherCard(
    form: CampaignFormState,
    isCampaignRunning: Boolean,
    progressLabel: String,
    isAiBusy: Boolean,
    activeCampaignCursor: ScrapeCursorState?,
    onUpdateForm: ((CampaignFormState) -> CampaignFormState) -> Unit,
    onAutoFillPrompt: () -> Unit,
    onLaunchCampaign: () -> Unit,
    onResetCampaignCursor: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val context = LocalContext.current
    val hasContinuation = activeCampaignCursor?.hasProgress == true

    RelayCard(verticalSpacing = 14.dp) {
        // STEP 1 · PICK LOCATION
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "1 · Pick Location",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            OutlinedTextField(
                value = form.location,
                onValueChange = { v -> onUpdateForm { it.copy(location = v) } },
                label = { Text("Location(s)") },
                placeholder = { Text("India, Bengaluru, Delhi NCR, Remote") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("campaign_location_input"),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Place",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                listOf(
                    "India",
                    "Delhi NCR, Noida",
                    "Bengaluru",
                    "Mumbai",
                    "Meerut, Uttar Pradesh, India",
                    "Uttar Pradesh, India",
                    "Remote",
                ).forEach { locPreset ->
                    val shortLabel = when (locPreset) {
                        "Meerut, Uttar Pradesh, India" -> "Meerut, UP"
                        "Uttar Pradesh, India" -> "Uttar Pradesh"
                        else -> locPreset
                    }
                    FilterChip(
                        selected = form.location.equals(locPreset, ignoreCase = true),
                        onClick = { onUpdateForm { it.copy(location = locPreset) } },
                        shape = tokens.chipShape,
                        label = { Text(shortLabel, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("campaign_loc_${shortLabel.lowercase().replace(Regex("""[^a-z0-9]+"""), "_")}"),
                    )
                }
            }
        }

        // STEP 2 · POST / JOB SEARCH & PLATFORM
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "2 · Post / Job Search",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    JobSourcePlatform.LINKEDIN_POSTS,
                    JobSourcePlatform.LINKEDIN_JOBS,
                    JobSourcePlatform.NAUKRI_JOBS,
                    JobSourcePlatform.INDEED_JOBS,
                ).forEach { src ->
                    FilterChip(
                        selected = form.source == src,
                        onClick = { onUpdateForm { it.copy(source = src) } },
                        shape = tokens.chipShape,
                        label = {
                            Text(
                                text = src.badgeLabel,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        },
                        modifier = Modifier.testTag("source_chip_${src.name.lowercase()}"),
                    )
                }
            }
            OutlinedTextField(
                value = form.jobTitles,
                onValueChange = { v -> onUpdateForm { it.copy(jobTitles = v) } },
                label = { Text("Post / Job Search") },
                placeholder = { Text("UI/UX Jobs, Product Designer, Android Developer") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("campaign_job_titles_input"),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Role",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                listOf(
                    "UI/UX Jobs",
                    "UI/UX Designer",
                    "Product Designer",
                    "Android Developer",
                    "Frontend Developer",
                ).forEach { rolePreset ->
                    FilterChip(
                        selected = form.jobTitles.equals(rolePreset, ignoreCase = true),
                        onClick = { onUpdateForm { it.copy(jobTitles = rolePreset) } },
                        shape = tokens.chipShape,
                        label = { Text(rolePreset, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("campaign_role_${rolePreset.lowercase().replace(Regex("""[^a-z0-9]+"""), "_")}"),
                    )
                }
            }
            OutlinedTextField(
                value = form.experienceLevel,
                onValueChange = { v -> onUpdateForm { it.copy(experienceLevel = v) } },
                label = { Text("Experience (optional)") },
                placeholder = { Text("1-2 years") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("Fresher", "1-2 years", "2-4 years", "5+ years").forEach { exp ->
                    FilterChip(
                        selected = form.experienceLevel.equals(exp, ignoreCase = true),
                        onClick = { onUpdateForm { it.copy(experienceLevel = exp) } },
                        shape = tokens.chipShape,
                        label = { Text(exp, style = MaterialTheme.typography.labelMedium) },
                    )
                }
            }
        }

        // STEP 3 · TOP MATCHED OR LATEST
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "3 · Sort Order",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Sort",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SortOption.entries.forEach { opt ->
                    FilterChip(
                        selected = form.sortBy == opt,
                        onClick = { onUpdateForm { it.copy(sortBy = opt) } },
                        shape = tokens.chipShape,
                        label = { Text(opt.label) },
                        modifier = Modifier.testTag("campaign_sort_${opt.name.lowercase()}"),
                    )
                }
            }
            AnimatedVisibility(visible = form.source == JobSourcePlatform.LINKEDIN_POSTS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Time",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LinkedInPostDateFilter.entries.forEach { window ->
                        FilterChip(
                            selected = form.postDateFilter == window,
                            onClick = { onUpdateForm { it.copy(postDateFilter = window) } },
                            shape = tokens.chipShape,
                            label = { Text(window.label) },
                            modifier = Modifier.testTag("campaign_date_filter_${window.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        // STEP 4 · SCRAPE & AUTO-CONTINUE
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "4 · Scrape & Auto-Continue",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Batch",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                listOf(10, 20, 50, 100).forEach { count ->
                    FilterChip(
                        selected = form.scrapeLimit == count,
                        onClick = { onUpdateForm { it.copy(scrapeLimit = count) } },
                        shape = tokens.chipShape,
                        label = { Text("$count jobs") },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = form.scrapeLimit.toString(),
                    onValueChange = { raw ->
                        val n = raw.filter { it.isDigit() }.toIntOrNull() ?: 0
                        onUpdateForm { it.copy(scrapeLimit = n.coerceIn(0, 100)) }
                    },
                    label = { Text("Scrape Count") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = form.maxGoogleLookups.toString(),
                    onValueChange = { raw ->
                        val n = raw.filter { it.isDigit() }.toIntOrNull() ?: 0
                        onUpdateForm { it.copy(maxGoogleLookups = n.coerceIn(0, 100)) }
                    },
                    label = { Text("Max Google") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = form.maxEmailsCap.toString(),
                    onValueChange = { raw ->
                        val n = raw.filter { it.isDigit() }.toIntOrNull() ?: 0
                        onUpdateForm { it.copy(maxEmailsCap = n.coerceIn(0, 200)) }
                    },
                    label = { Text("Max Emails") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }

            // Email Discovery Mode (Economy / Balanced / Deep)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Discovery",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    com.example.engine.EmailDiscoveryMode.entries.forEach { mode ->
                        FilterChip(
                            selected = form.discoveryMode == mode,
                            onClick = { onUpdateForm { it.copy(discoveryMode = mode) } },
                            shape = tokens.chipShape,
                            label = { Text(mode.shortLabel) },
                            modifier = Modifier.testTag("discovery_mode_${mode.name.lowercase()}"),
                        )
                    }
                }
                Text(
                    text = form.discoveryMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Live Auto-Continue status banner when this exact Location + Search + Sort was scraped earlier
            AnimatedVisibility(visible = hasContinuation && activeCampaignCursor != null) {
                activeCampaignCursor?.let { cursor ->
                    FrostedGlassTile(
                        shape = tokens.innerTileShape,
                        tintColor = SemanticInfo,
                        highlighted = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scrape_continuation_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = "Auto-continue cursor",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Auto-Continue Active",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${cursor.nextOffset} scraped so far · next run starts Page ${cursor.nextPage} (#${cursor.nextOffset + 1}+)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            TextButton(
                                onClick = onResetCampaignCursor,
                                enabled = !isCampaignRunning,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reset_scrape_cursor_button"),
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Start Fresh")
                            }
                        }
                    }
                }
            }
        }

        // Optional AI Quick Fill & Live Browser Check Links
        OutlinedTextField(
            value = form.quickPrompt,
            onValueChange = { v -> onUpdateForm { it.copy(quickPrompt = v) } },
            label = { Text("Quick AI prompt (optional)") },
            placeholder = { Text("e.g. Find 20 UI/UX Jobs in India sorted by Latest") },
            trailingIcon = {
                TextButton(
                    onClick = onAutoFillPrompt,
                    enabled = !isAiBusy && form.quickPrompt.isNotBlank(),
                    modifier = Modifier.testTag("ai_autofill_button"),
                ) {
                    if (isAiBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "Auto-fill fields", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fill")
                    }
                }
            },
            minLines = 1,
            maxLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("campaign_quick_prompt_input"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AssistChip(
                onClick = {
                    val effectiveSort = if (form.sortBy == SortOption.BOTH) SortOption.DATE else form.sortBy
                    val url = ApifyNormalizer.buildLinkedInPostsSearchUrl(
                        form.jobTitles.ifBlank { "UI/UX Jobs" },
                        form.location.ifBlank { "India" },
                        form.experienceLevel,
                        effectiveSort,
                    )
                    if (NetworkSecurityValidator.isSafeBrowserUrl(url)) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    }
                },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Live LI Posts") },
                modifier = Modifier.testTag("overview_li_posts_link_chip"),
            )
            AssistChip(
                onClick = {
                    val url = ApifyNormalizer.buildNaukriSearchUrl(
                        form.jobTitles.ifBlank { "UI/UX Jobs" },
                        form.location.ifBlank { "India" },
                        form.experienceLevel,
                        form.sortBy,
                    )
                    if (NetworkSecurityValidator.isSafeBrowserUrl(url)) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    }
                },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Live Naukri Link") },
                modifier = Modifier.testTag("overview_naukri_link_chip"),
            )
            AssistChip(
                onClick = {
                    val url = ApifyNormalizer.buildIndeedSearchUrl(
                        form.jobTitles.ifBlank { "UI/UX Jobs" },
                        form.location.ifBlank { "India" },
                        form.sortBy,
                    )
                    if (NetworkSecurityValidator.isSafeBrowserUrl(url)) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    }
                },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp)) },
                label = { Text("Live Indeed Link") },
                modifier = Modifier.testTag("overview_indeed_link_chip"),
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Auto-Send via Zoho Queue", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = if (form.autoSendEnabled) {
                        "Queues ready leads automatically with cooldown spacing"
                    } else {
                        "Leads hold in Ready tab for manual review"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = form.autoSendEnabled,
                onCheckedChange = { checked -> onUpdateForm { it.copy(autoSendEnabled = checked) } },
                modifier = Modifier.testTag("auto_send_toggle"),
            )
        }

        AnimatedVisibility(visible = isCampaignRunning && progressLabel.isNotBlank()) {
            FrostedGlassTile(
                shape = tokens.innerTileShape,
                tintColor = MaterialTheme.colorScheme.primary,
                highlighted = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = progressLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        RelayPrimaryButton(
            onClick = onLaunchCampaign,
            enabled = !isCampaignRunning,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("launch_campaign_button"),
        ) {
            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            val ctaText = when {
                isCampaignRunning -> "Scraping ${form.source.badgeLabel}…"
                hasContinuation && activeCampaignCursor != null ->
                    "Continue Scrape (+${form.scrapeLimit} from Page ${activeCampaignCursor.nextPage})"
                else ->
                    "Scrape ${form.source.badgeLabel} (${form.sortBy.label})"
            }
            Text(
                text = ctaText,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun CreditSummaryCard(summary: CreditUsageSummary) {
    RelayCard(
        modifier = Modifier.testTag("credit_usage_summary_card"),
        verticalSpacing = 10.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CreditStatCell(Modifier.weight(1f), "Scraped", "${summary.jobsScraped}")
            CreditStatCell(Modifier.weight(1f), "Free Found", "${summary.emailsFoundFree}")
            CreditStatCell(Modifier.weight(1f), "Google", "${summary.googleLookupsUsed}/${summary.googleLookupCap}")
            CreditStatCell(Modifier.weight(1f), "Careers", "${summary.careerPagesFound}")
        }
        if (summary.note.isNotBlank()) {
            Text(
                text = summary.note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CreditStatCell(modifier: Modifier, label: String, value: String) {
    val tokens = LocalDesignTokens.current
    FrostedGlassTile(
        shape = tokens.innerTileShape,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun LiveStatusPulseDot(
    pulsing: Boolean,
    color: Color,
) {
    Box(
        modifier = Modifier.size(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (pulsing) {
            val infiniteTransition = rememberInfiniteTransition(label = "zoho_live_dot_pulse")
            val pulseScaleState = infiniteTransition.animateFloat(
                initialValue = 1f,
                targetValue = 1.65f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "pulse_scale",
            )
            val pulseAlphaState = infiniteTransition.animateFloat(
                initialValue = 0.55f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "pulse_alpha",
            )
            // Read animation states inside graphicsLayer only -> 0 recompositions per frame!
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .graphicsLayer {
                        val s = pulseScaleState.value
                        scaleX = s
                        scaleY = s
                        alpha = pulseAlphaState.value
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}

@Composable
private fun SyncAgeCaption(
    accountEmail: String,
    connected: Boolean,
    isSyncing: Boolean,
    lastSyncedAtMs: Long,
) {
    var nowMs by remember(lastSyncedAtMs) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastSyncedAtMs, connected) {
        if (!connected || lastSyncedAtMs == 0L) return@LaunchedEffect
        while (true) {
            delay(10_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val syncAgeLabel = remember(lastSyncedAtMs, nowMs, connected, isSyncing) {
        when {
            !connected -> "Zoho Mail not connected"
            isSyncing && lastSyncedAtMs == 0L -> "Connecting to Zoho Mail..."
            lastSyncedAtMs == 0L -> "Waiting for first sync"
            else -> {
                val diffSec = ((nowMs - lastSyncedAtMs) / 1000L).coerceAtLeast(0L)
                when {
                    diffSec < 15L -> "Synced just now"
                    diffSec < 60L -> "Synced ${diffSec}s ago"
                    else -> "Synced ${diffSec / 60L}m ago"
                }
            }
        }
    }
    Text(
        text = if (accountEmail.isNotBlank()) "$accountEmail · $syncAgeLabel" else syncAgeLabel,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun ZohoRecruiterInboxWidget(
    liveStatus: ZohoInboxLiveStatus,
    onSyncNow: () -> Unit,
    onToggleAutoPolling: () -> Unit,
    onOpenMailInbox: () -> Unit,
    onOpenRecruiterMessage: (String) -> Unit,
    onConnectZoho: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val unreadRecruiterCount = liveStatus.unreadRecruiterReplies.size

    val statusColor = when {
        !liveStatus.connected -> SemanticWarning
        liveStatus.errorMessage != null -> SemanticDanger
        !liveStatus.autoPollingEnabled -> SemanticWarning
        else -> SemanticSuccess
    }
    val statusBadgeText = when {
        !liveStatus.connected -> "SETUP"
        liveStatus.isSyncing -> "SYNCING"
        !liveStatus.autoPollingEnabled -> "PAUSED"
        else -> "LIVE"
    }

    RelayCard(
        highlighted = unreadRecruiterCount > 0,
        verticalSpacing = 12.dp,
        modifier = Modifier.testTag("zoho_live_inbox_widget"),
    ) {
        // Header Row: Isolated Live Pulsing Dot + Title + Auto-Poll & Refresh Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiveStatusPulseDot(
                pulsing = liveStatus.connected && liveStatus.autoPollingEnabled,
                color = statusColor,
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Zoho Recruiter Inbox",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = tokens.chipShape,
                        color = statusColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                    ) {
                        Text(
                            text = statusBadgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                SyncAgeCaption(
                    accountEmail = liveStatus.accountEmail,
                    connected = liveStatus.connected,
                    isSyncing = liveStatus.isSyncing,
                    lastSyncedAtMs = liveStatus.lastSyncedAtMs,
                )
            }

            if (liveStatus.connected) {
                IconButton(
                    onClick = onToggleAutoPolling,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("zoho_live_autopoll_toggle"),
                ) {
                    Icon(
                        imageVector = if (liveStatus.autoPollingEnabled) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (liveStatus.autoPollingEnabled) "Pause real-time Zoho inbox watcher" else "Resume real-time Zoho inbox watcher",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onSyncNow,
                    enabled = !liveStatus.isSyncing,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("zoho_live_sync_button"),
                ) {
                    if (liveStatus.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Sync Zoho Mail inbox now",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        if (!liveStatus.connected) {
            FrostedGlassTile(
                shape = tokens.innerTileShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Connect Zoho Mail via OAuth2 or SMTP/IMAP to monitor unread recruiter replies in real time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    RelayTonalButton(
                        onClick = onConnectZoho,
                        modifier = Modifier.testTag("zoho_live_connect_button"),
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Connect Zoho Mail")
                    }
                }
            }
        } else {
            // Unread Recruiter Replies Count & Total Unread Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FrostedGlassTile(
                    shape = tokens.innerTileShape,
                    tintColor = if (unreadRecruiterCount > 0) SemanticSuccess else null,
                    highlighted = unreadRecruiterCount > 0,
                    modifier = Modifier.weight(1.3f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (unreadRecruiterCount > 0) Icons.Default.NotificationsActive else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (unreadRecruiterCount > 0) SemanticSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = unreadRecruiterCount.toString(),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = if (unreadRecruiterCount > 0) SemanticSuccess else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Unread Recruiter Replies",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                FrostedGlassTile(
                    shape = tokens.innerTileShape,
                    modifier = Modifier.weight(0.9f),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = liveStatus.unreadInboxCount.toString(),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Inbox Unread",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (!liveStatus.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = tokens.innerTileShape,
                    color = SemanticDanger.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = liveStatus.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = SemanticDanger,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            if (liveStatus.unreadRecruiterReplies.isNotEmpty()) {
                val replyReferenceMs = remember(liveStatus.lastSyncedAtMs) { System.currentTimeMillis() }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    liveStatus.unreadRecruiterReplies.take(3).forEach { reply ->
                        RecruiterReplyStatusRow(
                            reply = reply,
                            nowMs = replyReferenceMs,
                            onClick = { onOpenRecruiterMessage(reply.messageId) },
                        )
                    }
                    if (unreadRecruiterCount > 3) {
                        Text(
                            text = "+${unreadRecruiterCount - 3} more unread recruiter replies in Mail",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable(onClick = onOpenMailInbox)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
            } else {
                Text(
                    text = if (liveStatus.autoPollingEnabled) {
                        "Watching Zoho Mail every 30s — new recruiter responses pop in here automatically."
                    } else {
                        "Live 30s watcher is paused. Tap Play or Sync anytime to check replies."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenMailInbox,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("zoho_live_open_mail_button"),
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Mail", maxLines = 1)
                }
                RelayTonalButton(
                    onClick = onSyncNow,
                    enabled = !liveStatus.isSyncing,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("zoho_live_sync_replies_button"),
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (liveStatus.isSyncing) "Syncing..." else "Sync Replies", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun RecruiterReplyStatusRow(
    reply: RecruiterReplyPreview,
    nowMs: Long,
    onClick: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val timeLabel = remember(reply.receivedTimeMs, nowMs) {
        if (reply.receivedTimeMs <= 0L) "New"
        else {
            val mins = ((nowMs - reply.receivedTimeMs) / 60_000L).coerceAtLeast(0L)
            when {
                mins < 1L -> "Just now"
                mins < 60L -> "${mins}m ago"
                mins < 1440L -> "${mins / 60L}h ago"
                else -> "${mins / 1440L}d ago"
            }
        }
    }

    FrostedGlassTile(
        onClick = onClick,
        shape = tokens.innerTileShape,
        tintColor = SemanticSuccess,
        highlighted = reply.directLeadMatch,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("zoho_live_reply_card_${reply.messageId}"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(SemanticSuccess)
                    )
                    Text(
                        text = reply.companyName.ifBlank { reply.senderName },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = tokens.chipShape,
                        color = if (reply.directLeadMatch) SemanticSuccess.copy(alpha = 0.14f) else SemanticInfo.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = if (reply.directLeadMatch) "Matched Lead" else "Recruiter",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (reply.directLeadMatch) SemanticSuccess else SemanticInfo,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (reply.jobTitle.isNotBlank()) {
                Text(
                    text = "${reply.jobTitle} · ${reply.senderName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = reply.subject,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (reply.snippet.isNotBlank()) {
                Text(
                    text = reply.snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

