package com.example.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.data.SortOption
import com.example.data.WorkspacePreferences
import com.example.engine.ApifyNormalizer
import com.example.security.NetworkSecurityValidator
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RelayCard
import com.example.ui.theme.RelayPrimaryButton
import com.example.ui.theme.RelaySectionLabel
import com.example.ui.theme.RelayTonalButton
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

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
    onUpdateForm: ((CampaignFormState) -> CampaignFormState) -> Unit,
    onAutoFillPrompt: () -> Unit,
    onLaunchCampaign: () -> Unit,
    onToggleQueuePause: () -> Unit,
    onComposeQuickEmail: () -> Unit,
    onSyncReplies: () -> Unit,
    onOpenAiStudio: () -> Unit,
    onOpenAiTrainer: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onOpenAppearance: () -> Unit,
    onJumpToLeads: () -> Unit,
    onJumpToMail: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val readyCount = leads.count { it.statusEnum == LeadStatus.READY }
    val repliesCount = leads.count { it.statusEnum == LeadStatus.REPLIED }
    val careerPagesCount = leads.count { it.statusEnum == LeadStatus.CAREER_PAGE }
    val goalProgress = (sentToday.toFloat() / preferences.dailyGoal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val verticalGap = if (preferences.compactDensity) (tokens.sectionSpacing - 4.dp).coerceAtLeast(8.dp) else tokens.sectionSpacing
    val firstName = preferences.senderFullName.trim().substringBefore(" ").ifBlank { "there" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(if (tokens.isLiquidGlass) Color.Transparent else MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(verticalGap),
    ) {
        // 1. CLEAN EDITORIAL HEADER (No dark gradient box, no glowing AI-slop banner)
        item(key = "home_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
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

        // 2. CLEAN NATIVE QUICK ACTIONS ROW
        item(key = "home_quick_actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = onOpenAiTrainer,
                    shape = tokens.chipShape,
                    leadingIcon = { Icon(Icons.Default.Psychology, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Train AI") },
                    modifier = Modifier.testTag("quick_action_train_ai"),
                )
                AssistChip(
                    onClick = onComposeQuickEmail,
                    shape = tokens.chipShape,
                    leadingIcon = { Icon(Icons.Default.Create, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Compose") },
                    modifier = Modifier.testTag("quick_action_compose"),
                )
                AssistChip(
                    onClick = onSyncReplies,
                    shape = tokens.chipShape,
                    leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Sync Mail") },
                    modifier = Modifier.testTag("quick_action_sync"),
                )
                AssistChip(
                    onClick = onOpenAppearance,
                    shape = tokens.chipShape,
                    leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("UI Style") },
                    modifier = Modifier.testTag("quick_action_appearance"),
                )
            }
        }

        // 3. DAILY GOAL & CLEAN METRICS OVERVIEW
        item(key = "home_metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                RelayCard(verticalSpacing = 14.dp) {
                    LinearProgressIndicator(
                        progress = { goalProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(tokens.chipShape),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                    onUpdateForm = onUpdateForm,
                    onAutoFillPrompt = onAutoFillPrompt,
                    onLaunchCampaign = onLaunchCampaign,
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
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (healthy) SemanticSuccess else SemanticWarning)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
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
    Surface(
        onClick = onClick,
        shape = tokens.innerTileShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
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
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = "Cooldown queue timer",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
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
    onUpdateForm: ((CampaignFormState) -> CampaignFormState) -> Unit,
    onAutoFillPrompt: () -> Unit,
    onLaunchCampaign: () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val context = LocalContext.current
    RelayCard(verticalSpacing = 12.dp) {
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
            value = form.quickPrompt,
            onValueChange = { v -> onUpdateForm { it.copy(quickPrompt = v) } },
            label = { Text("Quick prompt (optional)") },
            placeholder = { Text("Find 20 Product Designer roles on Indeed or Naukri in India for 1-2 yrs") },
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
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("campaign_quick_prompt_input"),
        )

        OutlinedTextField(
            value = form.jobTitles,
            onValueChange = { v -> onUpdateForm { it.copy(jobTitles = v) } },
            label = { Text("Job Profile / Title(s)") },
            placeholder = { Text("UI/UX Designer, Product Designer") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("campaign_job_titles_input"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = form.location,
                onValueChange = { v -> onUpdateForm { it.copy(location = v) } },
                label = { Text("Location(s)") },
                placeholder = { Text("Meerut, Uttar Pradesh, India") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("campaign_location_input"),
            )
            OutlinedTextField(
                value = form.experienceLevel,
                onValueChange = { v -> onUpdateForm { it.copy(experienceLevel = v) } },
                label = { Text("Experience") },
                placeholder = { Text("1-2 years") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }

        // Quick Location Presets (supports multi-city/state/country hierarchy)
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
                "Meerut, Uttar Pradesh, India",
                "Uttar Pradesh, India",
                "Delhi NCR, Noida",
                "Bengaluru",
                "Mumbai",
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

        // Quick Experience Presets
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

        // How Much to Scrape Quick Presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Scrape",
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

        // Direct Live Filtered LinkedIn Posts, Naukri & Indeed Search Links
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
                        form.jobTitles.ifBlank { "UI/UX Designer" },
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
                        form.jobTitles.ifBlank { "UI/UX Designer" },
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
                        form.jobTitles.ifBlank { "UI/UX Designer" },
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
            Surface(
                shape = tokens.innerTileShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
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
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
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
            Text(
                text = if (isCampaignRunning) "Running campaign…" else "Launch ${form.source.badgeLabel} Campaign",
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
    Surface(
        shape = tokens.innerTileShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (tokens.cardBorderWidth > 0.dp) {
            BorderStroke(tokens.cardBorderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        } else null,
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
