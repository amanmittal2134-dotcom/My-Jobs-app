package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.JobLead
import com.example.engine.RoleSalarySummary
import com.example.engine.SalaryAnalyticsEngine
import com.example.engine.SalaryAnalyticsSnapshot
import com.example.engine.SalaryChartViewMode
import com.example.engine.SalaryDisplayUnit
import com.example.engine.SalaryExperienceTier
import com.example.engine.SalaryLeadObservation
import com.example.ui.theme.FrostedGlassTile
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RelayCard
import com.example.ui.theme.RelayTonalButton
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import kotlin.math.ceil
import kotlin.math.floor

@Composable
fun SalaryInsightsPreviewCard(
    leads: List<JobLead>,
    onOpenSalaryChart: () -> Unit,
) {
    val snapshot = remember(leads) { SalaryAnalyticsEngine.analyze(leads) }
    val unit = snapshot.recommendedUnit
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.tertiary

    RelayCard(
        verticalSpacing = 10.dp,
        modifier = Modifier.testTag("overview_salary_insights_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Default.BarChart,
                    contentDescription = "Salary chart insights",
                    tint = primaryColor,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text(
                        text = "Salary Benchmark",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (snapshot.leadsWithSalary > 0) {
                            "${snapshot.leadsWithSalary} of ${snapshot.totalLeadsAnalyzed} jobs list compensation"
                        } else {
                            "No scraped jobs list numeric salaries yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            RelayTonalButton(
                onClick = onOpenSalaryChart,
                modifier = Modifier.testTag("overview_open_salary_chart_button"),
            ) {
                Text("Analyze")
            }
        }

        if (snapshot.leadsWithSalary > 0) {
            val topRoles = snapshot.roleSummaries.take(4)
            val maxAvg = topRoles.maxOfOrNull { it.avgFor(unit) }?.coerceAtLeast(1.0) ?: 1.0
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SummaryStatPill(
                    label = "Avg Offered",
                    value = SalaryAnalyticsEngine.formatValue(snapshot.overallAvgLpa, unit),
                    modifier = Modifier.weight(1f),
                )
                SummaryStatPill(
                    label = "Top Offer",
                    value = SalaryAnalyticsEngine.formatValue(snapshot.highestOfferLpa, unit),
                    modifier = Modifier.weight(1f),
                )
                SummaryStatPill(
                    label = "Roles",
                    value = "${snapshot.roleSummaries.size}",
                    modifier = Modifier.weight(1f),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                topRoles.forEachIndexed { idx, role ->
                    val ratio = (role.avgFor(unit) / maxAvg).toFloat().coerceIn(0.08f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = role.roleCategory,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(96.dp),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(if (idx == 0) primaryColor else secondaryColor),
                            )
                        }
                        Text(
                            text = SalaryAnalyticsEngine.formatValue(role.overallAvgLpa, unit),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SalaryAnalyticsPanel(
    leads: List<JobLead>,
    onInspectLead: (JobLead) -> Unit,
    onJumpToScraper: () -> Unit = {},
) {
    val tokens = LocalDesignTokens.current
    val snapshot = remember(leads) { SalaryAnalyticsEngine.analyze(leads) }
    var displayUnit by remember(snapshot.recommendedUnit) { mutableStateOf(snapshot.recommendedUnit) }
    var viewMode by remember { mutableStateOf(SalaryChartViewMode.BY_ROLE_AND_EXPERIENCE) }
    var selectedTierFilter by remember { mutableStateOf<SalaryExperienceTier?>(null) }
    var selectedIndex by remember(viewMode, snapshot.leadsWithSalary, selectedTierFilter) { mutableIntStateOf(0) }

    val tierPalette = rememberTierColorMap()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("salary_analytics_panel"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (snapshot.leadsWithSalary == 0) {
            item(key = "salary_empty_state") {
                RelayCard(verticalSpacing = 12.dp) {
                    EmptyStateCard(
                        icon = Icons.Default.Analytics,
                        title = "No salary data in current leads",
                        subtitle = if (leads.isEmpty()) {
                            "Scrape jobs from Naukri, Indeed, or LinkedIn first to compare offered salaries across job roles and experience levels."
                        } else {
                            "None of the ${leads.size} filtered leads include numeric salary or stipend figures. Try clearing filters or scraping Naukri / Indeed boards."
                        },
                        actionLabel = "Run Job Scrape",
                        onAction = onJumpToScraper,
                    )
                }
            }
            return@LazyColumn
        }

        // KPI Summary Strip
        item(key = "salary_kpis") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SummaryStatPill(
                    label = "Avg Salary",
                    value = SalaryAnalyticsEngine.formatValue(snapshot.overallAvgLpa, displayUnit),
                    modifier = Modifier.weight(1f),
                )
                SummaryStatPill(
                    label = "Highest Offer",
                    value = SalaryAnalyticsEngine.formatValue(snapshot.highestOfferLpa, displayUnit),
                    modifier = Modifier.weight(1f),
                )
                SummaryStatPill(
                    label = "Salary Leads",
                    value = "${snapshot.leadsWithSalary}/${snapshot.totalLeadsAnalyzed}",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Chart Controls & Interactive Canvas Card
        item(key = "salary_chart_card") {
            RelayCard(
                verticalSpacing = 12.dp,
                modifier = Modifier.testTag("salary_chart_card"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Offered Salaries Analysis",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Tap any bar or node to inspect role & experience breakdown",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SalaryDisplayUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = displayUnit == unit,
                                onClick = { displayUnit = unit },
                                shape = tokens.chipShape,
                                label = { Text(unit.shortLabel, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("salary_unit_${unit.name.lowercase()}"),
                            )
                        }
                    }
                }

                // Chart View Mode Selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SalaryChartViewMode.entries.forEach { mode ->
                        FilterChip(
                            selected = viewMode == mode,
                            onClick = {
                                viewMode = mode
                                selectedIndex = 0
                            },
                            shape = tokens.chipShape,
                            leadingIcon = {
                                Icon(
                                    imageVector = if (mode == SalaryChartViewMode.BY_EXPERIENCE_PROGRESSION) {
                                        Icons.AutoMirrored.Filled.TrendingUp
                                    } else {
                                        Icons.Default.BarChart
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("salary_mode_${mode.name.lowercase()}"),
                        )
                    }
                }

                // Experience Level Filter (applies to Role views)
                if (viewMode != SalaryChartViewMode.BY_EXPERIENCE_PROGRESSION && snapshot.activeTiers.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = selectedTierFilter == null,
                            onClick = { selectedTierFilter = null },
                            shape = tokens.chipShape,
                            label = { Text("All Exp") },
                            modifier = Modifier.testTag("salary_exp_filter_all"),
                        )
                        snapshot.activeTiers.forEach { tier ->
                            FilterChip(
                                selected = selectedTierFilter == tier,
                                onClick = {
                                    selectedTierFilter = if (selectedTierFilter == tier) null else tier
                                },
                                shape = tokens.chipShape,
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(tierPalette[tier] ?: MaterialTheme.colorScheme.primary)
                                    )
                                },
                                label = { Text(tier.shortLabel) },
                                modifier = Modifier.testTag("salary_exp_filter_${tier.name.lowercase()}"),
                            )
                        }
                    }
                }

                // Interactive Canvas Visualization
                val visibleTiers = remember(snapshot.activeTiers, selectedTierFilter) {
                    selectedTierFilter?.let { listOf(it) } ?: snapshot.activeTiers
                }
                val visibleRoles = remember(snapshot.roleSummaries, selectedTierFilter) {
                    if (selectedTierFilter == null) {
                        snapshot.roleSummaries.take(8)
                    } else {
                        snapshot.roleSummaries
                            .filter { it.byExperience.containsKey(selectedTierFilter) }
                            .take(8)
                    }
                }

                when (viewMode) {
                    SalaryChartViewMode.BY_ROLE_AND_EXPERIENCE -> {
                        GroupedRoleExperienceCanvas(
                            roles = visibleRoles,
                            tiers = visibleTiers,
                            tierPalette = tierPalette,
                            unit = displayUnit,
                            selectedRoleIndex = selectedIndex.coerceIn(0, (visibleRoles.size - 1).coerceAtLeast(0)),
                            onSelectRole = { selectedIndex = it },
                        )
                        ChartLegendRow(
                            entries = visibleTiers.map { it.label to (tierPalette[it] ?: MaterialTheme.colorScheme.primary) }
                        )
                    }

                    SalaryChartViewMode.BY_ROLE_RANGE -> {
                        RoleMinMaxRangeCanvas(
                            roles = visibleRoles,
                            selectedTier = selectedTierFilter,
                            unit = displayUnit,
                            selectedRoleIndex = selectedIndex.coerceIn(0, (visibleRoles.size - 1).coerceAtLeast(0)),
                            onSelectRole = { selectedIndex = it },
                        )
                        ChartLegendRow(
                            entries = listOf(
                                "Min–Max Spread" to MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                "Average Offer" to SemanticSuccess,
                            )
                        )
                    }

                    SalaryChartViewMode.BY_EXPERIENCE_PROGRESSION -> {
                        ExperienceProgressionCanvas(
                            summaries = snapshot.experienceSummaries,
                            unit = displayUnit,
                            selectedTierIndex = selectedIndex.coerceIn(0, (snapshot.experienceSummaries.size - 1).coerceAtLeast(0)),
                            onSelectTier = { selectedIndex = it },
                        )
                        ChartLegendRow(
                            entries = listOf(
                                "Average Offered" to MaterialTheme.colorScheme.primary,
                                "Upper Band (Max)" to SemanticInfo,
                            )
                        )
                    }
                }

                // Interactive Tooltip / Selected Breakdown Card
                AnimatedVisibility(visible = true) {
                    when (viewMode) {
                        SalaryChartViewMode.BY_ROLE_AND_EXPERIENCE,
                        SalaryChartViewMode.BY_ROLE_RANGE -> {
                            val activeRole = visibleRoles.getOrNull(
                                selectedIndex.coerceIn(0, (visibleRoles.size - 1).coerceAtLeast(0))
                            )
                            if (activeRole != null) {
                                RoleTooltipInspectorCard(
                                    role = activeRole,
                                    activeTiers = visibleTiers,
                                    tierPalette = tierPalette,
                                    unit = displayUnit,
                                    onInspectLead = onInspectLead,
                                )
                            }
                        }

                        SalaryChartViewMode.BY_EXPERIENCE_PROGRESSION -> {
                            val activeExp = snapshot.experienceSummaries.getOrNull(
                                selectedIndex.coerceIn(0, (snapshot.experienceSummaries.size - 1).coerceAtLeast(0))
                            )
                            if (activeExp != null) {
                                ExperienceTooltipInspectorCard(
                                    summary = activeExp,
                                    unit = displayUnit,
                                    onInspectLead = onInspectLead,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Complete Role × Experience Matrix Breakdown Table
        item(key = "salary_role_breakdown_list") {
            RelayCard(verticalSpacing = 10.dp) {
                Text(
                    text = "Role & Experience Matrix (${snapshot.roleSummaries.size} roles)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                snapshot.roleSummaries.forEachIndexed { idx, role ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = role.roleCategory,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = role.byExperience.values
                                    .sortedBy { it.experienceTier.sortOrder }
                                    .joinToString(" · ") { cell ->
                                        "${cell.experienceTier.shortLabel}: ${SalaryAnalyticsEngine.formatValue(cell.avgLpa, displayUnit)}"
                                    },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = SalaryAnalyticsEngine.formatValue(role.overallAvgLpa, displayUnit),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "${role.totalCount} ${if (role.totalCount == 1) "job" else "jobs"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberTierColorMap(): Map<SalaryExperienceTier, Color> {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val secondary = MaterialTheme.colorScheme.secondary
    return remember(primary, tertiary, secondary) {
        mapOf(
            SalaryExperienceTier.FRESHER to SemanticInfo,
            SalaryExperienceTier.JUNIOR to primary,
            SalaryExperienceTier.MID to SemanticSuccess,
            SalaryExperienceTier.SENIOR to SemanticWarning,
            SalaryExperienceTier.UNSPECIFIED to secondary,
        )
    }
}

@Composable
private fun GroupedRoleExperienceCanvas(
    roles: List<RoleSalarySummary>,
    tiers: List<SalaryExperienceTier>,
    tierPalette: Map<SalaryExperienceTier, Color>,
    unit: SalaryDisplayUnit,
    selectedRoleIndex: Int,
    onSelectRole: (Int) -> Unit,
) {
    if (roles.isEmpty() || tiers.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val selectedBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    val valueHighlightColor = MaterialTheme.colorScheme.onSurface

    val maxVal = remember(roles, tiers, unit) {
        val peak = roles.flatMap { r -> tiers.mapNotNull { t -> r.byExperience[t]?.avgFor(unit) } }.maxOrNull() ?: 10.0
        computeNiceAxisMax(peak)
    }

    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "grouped_bars_anim",
    )

    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = MonoFontFamily,
        fontSize = 10.sp,
        color = axisLabelColor,
    )
    val activeValStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = MonoFontFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = valueHighlightColor,
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val minClusterWidthDp = (tiers.size * 22 + 34).coerceAtLeast(86)
        val desiredCanvasWidth: Dp = maxOf(maxWidth, (roles.size * minClusterWidthDp + 52).dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            Canvas(
                modifier = Modifier
                    .width(desiredCanvasWidth)
                    .height(236.dp)
                    .semantics { contentDescription = "Grouped salary bar chart by role and experience level" }
                    .pointerInput(roles.size) {
                        detectTapGestures { offset ->
                            val leftPadPx = 46.dp.toPx()
                            val rightPadPx = 12.dp.toPx()
                            val plotW = (size.width - leftPadPx - rightPadPx).coerceAtLeast(1f)
                            val clusterW = plotW / roles.size.coerceAtLeast(1)
                            val idx = floor(((offset.x - leftPadPx) / clusterW).toDouble()).toInt()
                            if (idx in roles.indices) {
                                onSelectRole(idx)
                            }
                        }
                    }
            ) {
                val leftPad = 46.dp.toPx()
                val topPad = 20.dp.toPx()
                val bottomPad = 36.dp.toPx()
                val rightPad = 12.dp.toPx()
                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                drawCartesianGrid(
                    textMeasurer = textMeasurer,
                    maxVal = maxVal,
                    unit = unit,
                    leftPad = leftPad,
                    topPad = topPad,
                    plotW = plotW,
                    plotH = plotH,
                    gridColor = gridColor,
                    labelStyle = labelStyle,
                )

                val clusterW = plotW / roles.size.coerceAtLeast(1)
                val innerPad = (clusterW * 0.14f).coerceAtLeast(6.dp.toPx())
                val usableW = (clusterW - innerPad * 2).coerceAtLeast(12.dp.toPx())
                val gapPx = 3.dp.toPx()
                val barW = ((usableW - gapPx * (tiers.size - 1)) / tiers.size.coerceAtLeast(1))
                    .coerceIn(6.dp.toPx(), 24.dp.toPx())
                val actualGroupW = barW * tiers.size + gapPx * (tiers.size - 1).coerceAtLeast(0)

                roles.forEachIndexed { roleIdx, role ->
                    val clusterLeft = leftPad + roleIdx * clusterW
                    if (roleIdx == selectedRoleIndex) {
                        drawRoundRect(
                            color = selectedBg,
                            topLeft = Offset(clusterLeft + 2.dp.toPx(), topPad),
                            size = Size(clusterW - 4.dp.toPx(), plotH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                        )
                    }

                    val groupStartX = clusterLeft + (clusterW - actualGroupW) / 2f
                    tiers.forEachIndexed { tierIdx, tier ->
                        val cell = role.byExperience[tier]
                        val barX = groupStartX + tierIdx * (barW + gapPx)
                        if (cell != null) {
                            val value = cell.avgFor(unit)
                            val barH = ((value / maxVal) * plotH * animProgress).toFloat().coerceAtLeast(4.dp.toPx())
                            val barTop = topPad + plotH - barH
                            val barColor = tierPalette[tier] ?: Color.Blue
                            drawRoundRect(
                                color = if (roleIdx == selectedRoleIndex) barColor else barColor.copy(alpha = 0.82f),
                                topLeft = Offset(barX, barTop),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                            )

                            if (roleIdx == selectedRoleIndex) {
                                val textRes = textMeasurer.measure(
                                    text = SalaryAnalyticsEngine.formatValue(cell.avgLpa, unit),
                                    style = activeValStyle,
                                    maxLines = 1,
                                )
                                val labelX = (barX + barW / 2f - textRes.size.width / 2f)
                                    .coerceIn(leftPad, size.width - textRes.size.width - 2.dp.toPx())
                                drawText(
                                    textLayoutResult = textRes,
                                    topLeft = Offset(labelX, (barTop - textRes.size.height - 2.dp.toPx()).coerceAtLeast(0f)),
                                )
                            }
                        }
                    }

                    // X-axis Role Label
                    val roleLabel = role.roleCategory.take(13)
                    val xLabel = textMeasurer.measure(
                        text = roleLabel,
                        style = labelStyle.copy(
                            fontWeight = if (roleIdx == selectedRoleIndex) FontWeight.Bold else FontWeight.Normal,
                            color = if (roleIdx == selectedRoleIndex) valueHighlightColor else axisLabelColor,
                        ),
                        maxLines = 1,
                    )
                    drawText(
                        textLayoutResult = xLabel,
                        topLeft = Offset(
                            x = (clusterLeft + (clusterW - xLabel.size.width) / 2f).coerceIn(leftPad, size.width - xLabel.size.width),
                            y = topPad + plotH + 8.dp.toPx(),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun RoleMinMaxRangeCanvas(
    roles: List<RoleSalarySummary>,
    selectedTier: SalaryExperienceTier?,
    unit: SalaryDisplayUnit,
    selectedRoleIndex: Int,
    onSelectRole: (Int) -> Unit,
) {
    if (roles.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val primary = MaterialTheme.colorScheme.primary
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val selectedBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
    val highlightColor = MaterialTheme.colorScheme.onSurface
    val surfaceColor = MaterialTheme.colorScheme.surface

    val points = remember(roles, selectedTier, unit) {
        roles.map { role ->
            val cell = selectedTier?.let { role.byExperience[it] }
            val minV = cell?.minFor(unit) ?: role.minFor(unit)
            val maxV = cell?.maxFor(unit) ?: role.maxFor(unit)
            val avgV = cell?.avgFor(unit) ?: role.avgFor(unit)
            val avgLpa = cell?.avgLpa ?: role.overallAvgLpa
            RangePoint(role.roleCategory, minV, maxV, avgV, avgLpa)
        }
    }

    val maxVal = remember(points) {
        computeNiceAxisMax(points.maxOfOrNull { it.max } ?: 10.0)
    }

    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = MonoFontFamily,
        fontSize = 10.sp,
        color = axisLabelColor,
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val desiredW = maxOf(maxWidth, (points.size * 76 + 52).dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            Canvas(
                modifier = Modifier
                    .width(desiredW)
                    .height(236.dp)
                    .semantics { contentDescription = "Salary min to max range chart across job roles" }
                    .pointerInput(points.size) {
                        detectTapGestures { offset ->
                            val leftPad = 46.dp.toPx()
                            val rightPad = 12.dp.toPx()
                            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                            val colW = plotW / points.size.coerceAtLeast(1)
                            val idx = floor(((offset.x - leftPad) / colW).toDouble()).toInt()
                            if (idx in points.indices) onSelectRole(idx)
                        }
                    }
            ) {
                val leftPad = 46.dp.toPx()
                val topPad = 20.dp.toPx()
                val bottomPad = 36.dp.toPx()
                val rightPad = 12.dp.toPx()
                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                drawCartesianGrid(textMeasurer, maxVal, unit, leftPad, topPad, plotW, plotH, gridColor, labelStyle)

                val colW = plotW / points.size.coerceAtLeast(1)
                val barW = 20.dp.toPx().coerceAtMost(colW * 0.48f)

                points.forEachIndexed { idx, pt ->
                    val colLeft = leftPad + idx * colW
                    val centerX = colLeft + colW / 2f
                    if (idx == selectedRoleIndex) {
                        drawRoundRect(
                            color = selectedBg,
                            topLeft = Offset(colLeft + 3.dp.toPx(), topPad),
                            size = Size(colW - 6.dp.toPx(), plotH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                        )
                    }

                    val yMax = topPad + plotH - ((pt.max / maxVal) * plotH).toFloat()
                    val yMin = topPad + plotH - ((pt.min / maxVal) * plotH).toFloat()
                    val yAvg = topPad + plotH - ((pt.avg / maxVal) * plotH).toFloat()
                    val rangeHeight = (yMin - yMax).coerceAtLeast(6.dp.toPx())

                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(primary.copy(alpha = 0.88f), primary.copy(alpha = 0.35f))
                        ),
                        topLeft = Offset(centerX - barW / 2f, yMax),
                        size = Size(barW, rangeHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )

                    // Average dot indicator
                    drawCircle(
                        color = surfaceColor,
                        radius = 6.dp.toPx(),
                        center = Offset(centerX, yAvg),
                    )
                    drawCircle(
                        color = SemanticSuccess,
                        radius = 4.2.dp.toPx(),
                        center = Offset(centerX, yAvg),
                    )

                    if (idx == selectedRoleIndex) {
                        val valLabel = textMeasurer.measure(
                            text = SalaryAnalyticsEngine.formatValue(pt.avgLpa, unit),
                            style = labelStyle.copy(fontWeight = FontWeight.Bold, color = highlightColor),
                            maxLines = 1,
                        )
                        drawText(
                            textLayoutResult = valLabel,
                            topLeft = Offset(
                                x = (centerX - valLabel.size.width / 2f).coerceIn(leftPad, size.width - valLabel.size.width),
                                y = (yMax - valLabel.size.height - 2.dp.toPx()).coerceAtLeast(0f),
                            ),
                        )
                    }

                    val xLabel = textMeasurer.measure(
                        text = pt.role.take(12),
                        style = labelStyle.copy(
                            fontWeight = if (idx == selectedRoleIndex) FontWeight.Bold else FontWeight.Normal,
                            color = if (idx == selectedRoleIndex) highlightColor else axisLabelColor,
                        ),
                        maxLines = 1,
                    )
                    drawText(
                        textLayoutResult = xLabel,
                        topLeft = Offset(
                            x = (centerX - xLabel.size.width / 2f).coerceIn(leftPad, size.width - xLabel.size.width),
                            y = topPad + plotH + 8.dp.toPx(),
                        ),
                    )
                }
            }
        }
    }
}

private data class RangePoint(
    val role: String,
    val min: Double,
    val max: Double,
    val avg: Double,
    val avgLpa: Double,
)

@Composable
private fun ExperienceProgressionCanvas(
    summaries: List<com.example.engine.ExperienceTierSummary>,
    unit: SalaryDisplayUnit,
    selectedTierIndex: Int,
    onSelectTier: (Int) -> Unit,
) {
    if (summaries.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val primary = MaterialTheme.colorScheme.primary
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val highlightColor = MaterialTheme.colorScheme.onSurface
    val surfaceColor = MaterialTheme.colorScheme.surface

    val maxVal = remember(summaries, unit) {
        val peak = summaries.maxOfOrNull { it.maxFor(unit) } ?: 10.0
        computeNiceAxisMax(peak)
    }
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = MonoFontFamily,
        fontSize = 10.sp,
        color = axisLabelColor,
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(236.dp)
            .semantics { contentDescription = "Salary progression chart across experience levels" }
            .pointerInput(summaries.size) {
                detectTapGestures { offset ->
                    val leftPad = 46.dp.toPx()
                    val rightPad = 14.dp.toPx()
                    val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                    val stepW = plotW / summaries.size.coerceAtLeast(1)
                    val idx = floor(((offset.x - leftPad) / stepW).toDouble()).toInt()
                    if (idx in summaries.indices) onSelectTier(idx)
                }
            }
    ) {
        val leftPad = 46.dp.toPx()
        val topPad = 20.dp.toPx()
        val bottomPad = 36.dp.toPx()
        val rightPad = 14.dp.toPx()
        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        drawCartesianGrid(textMeasurer, maxVal, unit, leftPad, topPad, plotW, plotH, gridColor, labelStyle)

        val stepW = plotW / summaries.size.coerceAtLeast(1)
        val avgPoints = mutableListOf<Offset>()
        val maxPoints = mutableListOf<Offset>()

        summaries.forEachIndexed { idx, s ->
            val cx = leftPad + idx * stepW + stepW / 2f
            val yAvg = topPad + plotH - ((s.avgFor(unit) / maxVal) * plotH).toFloat()
            val yMax = topPad + plotH - ((s.maxFor(unit) / maxVal) * plotH).toFloat()
            avgPoints.add(Offset(cx, yAvg))
            maxPoints.add(Offset(cx, yMax))

            // Subtle column bar behind node
            val barW = 24.dp.toPx().coerceAtMost(stepW * 0.45f)
            drawRoundRect(
                color = if (idx == selectedTierIndex) primary.copy(alpha = 0.20f) else primary.copy(alpha = 0.08f),
                topLeft = Offset(cx - barW / 2f, yAvg),
                size = Size(barW, (topPad + plotH - yAvg).coerceAtLeast(4.dp.toPx())),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
        }

        // Upper Max dashed trend line
        if (maxPoints.size >= 2) {
            val maxPath = Path().apply {
                moveTo(maxPoints.first().x, maxPoints.first().y)
                for (i in 1 until maxPoints.size) lineTo(maxPoints[i].x, maxPoints[i].y)
            }
            drawPath(
                path = maxPath,
                color = SemanticInfo.copy(alpha = 0.75f),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    cap = StrokeCap.Round,
                ),
            )
        }

        // Shaded Area under Avg Line
        if (avgPoints.size >= 2) {
            val areaPath = Path().apply {
                moveTo(avgPoints.first().x, topPad + plotH)
                avgPoints.forEach { lineTo(it.x, it.y) }
                lineTo(avgPoints.last().x, topPad + plotH)
                close()
            }
            drawPath(
                path = areaPath,
                brush = Brush.verticalGradient(
                    colors = listOf(primary.copy(alpha = 0.28f), primary.copy(alpha = 0.02f)),
                    startY = topPad,
                    endY = topPad + plotH,
                ),
            )
            val linePath = Path().apply {
                moveTo(avgPoints.first().x, avgPoints.first().y)
                for (i in 1 until avgPoints.size) lineTo(avgPoints[i].x, avgPoints[i].y)
            }
            drawPath(
                path = linePath,
                color = primary,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        // Data nodes + X-axis labels
        summaries.forEachIndexed { idx, s ->
            val pt = avgPoints[idx]
            val isSel = idx == selectedTierIndex
            if (isSel) {
                drawLine(
                    color = primary.copy(alpha = 0.4f),
                    start = Offset(pt.x, topPad),
                    end = Offset(pt.x, topPad + plotH),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                )
            }
            drawCircle(color = surfaceColor, radius = if (isSel) 7.dp.toPx() else 5.dp.toPx(), center = pt)
            drawCircle(color = primary, radius = if (isSel) 5.dp.toPx() else 3.5.dp.toPx(), center = pt)

            val valueText = textMeasurer.measure(
                text = SalaryAnalyticsEngine.formatValue(s.avgLpa, unit),
                style = labelStyle.copy(
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSel) highlightColor else axisLabelColor,
                ),
                maxLines = 1,
            )
            drawText(
                textLayoutResult = valueText,
                topLeft = Offset(
                    x = (pt.x - valueText.size.width / 2f).coerceIn(leftPad, size.width - valueText.size.width),
                    y = (pt.y - valueText.size.height - 6.dp.toPx()).coerceAtLeast(0f),
                ),
            )

            val xLabel = textMeasurer.measure(
                text = s.tier.shortLabel,
                style = labelStyle.copy(
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSel) highlightColor else axisLabelColor,
                ),
                maxLines = 1,
            )
            drawText(
                textLayoutResult = xLabel,
                topLeft = Offset(
                    x = (pt.x - xLabel.size.width / 2f).coerceIn(leftPad, size.width - xLabel.size.width),
                    y = topPad + plotH + 8.dp.toPx(),
                ),
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCartesianGrid(
    textMeasurer: TextMeasurer,
    maxVal: Double,
    unit: SalaryDisplayUnit,
    leftPad: Float,
    topPad: Float,
    plotW: Float,
    plotH: Float,
    gridColor: Color,
    labelStyle: TextStyle,
) {
    val steps = 4
    for (i in 0..steps) {
        val frac = i / steps.toFloat()
        val y = topPad + plotH * (1f - frac)
        drawLine(
            color = gridColor,
            start = Offset(leftPad, y),
            end = Offset(leftPad + plotW, y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = if (i == 0) null else PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
        )
        val tickValue = maxVal * frac
        val tickRes = textMeasurer.measure(
            text = SalaryAnalyticsEngine.formatAxisTick(tickValue, unit),
            style = labelStyle,
            maxLines = 1,
        )
        drawText(
            textLayoutResult = tickRes,
            topLeft = Offset(
                x = (leftPad - tickRes.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                y = (y - tickRes.size.height / 2f).coerceIn(0f, size.height - tickRes.size.height),
            ),
        )
    }
}

private fun computeNiceAxisMax(peak: Double): Double {
    if (peak <= 0.0) return 10.0
    val padded = peak * 1.18
    return when {
        padded <= 10.0 -> ceil(padded / 2.0) * 2.0
        padded <= 40.0 -> ceil(padded / 5.0) * 5.0
        padded <= 120.0 -> ceil(padded / 10.0) * 10.0
        else -> ceil(padded / 25.0) * 25.0
    }.coerceAtLeast(4.0)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChartLegendRow(entries: List<Pair<String, Color>>) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        entries.forEach { (label, color) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(color),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoleTooltipInspectorCard(
    role: RoleSalarySummary,
    activeTiers: List<SalaryExperienceTier>,
    tierPalette: Map<SalaryExperienceTier, Color>,
    unit: SalaryDisplayUnit,
    onInspectLead: (JobLead) -> Unit,
) {
    val tokens = LocalDesignTokens.current
    FrostedGlassTile(
        shape = tokens.innerTileShape,
        highlighted = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("salary_tooltip_inspector_card"),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = role.roleCategory,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Avg ${SalaryAnalyticsEngine.formatValue(role.overallAvgLpa, unit)} · Range ${SalaryAnalyticsEngine.formatValue(role.overallMinLpa, unit)}–${SalaryAnalyticsEngine.formatValue(role.overallMaxLpa, unit)} (${role.totalCount} jobs)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                activeTiers.mapNotNull { tier -> role.byExperience[tier] }.forEach { cell ->
                    val tierColor = tierPalette[cell.experienceTier] ?: MaterialTheme.colorScheme.primary
                    Surface(
                        shape = tokens.chipShape,
                        color = tierColor.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "${cell.experienceTier.shortLabel}: ${SalaryAnalyticsEngine.formatValue(cell.avgLpa, unit)} (${cell.sampleCount})",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = tierColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            val topLeads = remember(role, activeTiers) {
                activeTiers
                    .flatMap { t -> role.byExperience[t]?.observations.orEmpty() }
                    .sortedByDescending { it.offer.midLpa }
                    .take(3)
            }
            if (topLeads.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    topLeads.forEach { obs ->
                        AssistChip(
                            onClick = { onInspectLead(obs.lead) },
                            shape = tokens.chipShape,
                            leadingIcon = {
                                Icon(Icons.Default.WorkOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            label = {
                                Text(
                                    text = "${obs.lead.companyName.ifBlank { "Lead" }} · ${SalaryAnalyticsEngine.formatValue(obs.offer.midLpa, unit)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExperienceTooltipInspectorCard(
    summary: com.example.engine.ExperienceTierSummary,
    unit: SalaryDisplayUnit,
    onInspectLead: (JobLead) -> Unit,
) {
    val tokens = LocalDesignTokens.current
    FrostedGlassTile(
        shape = tokens.innerTileShape,
        highlighted = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("salary_exp_tooltip_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${summary.tier.label} · ${summary.totalCount} jobs",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Avg ${SalaryAnalyticsEngine.formatValue(summary.avgLpa, unit)} · Spread ${SalaryAnalyticsEngine.formatValue(summary.minLpa, unit)}–${SalaryAnalyticsEngine.formatValue(summary.maxLpa, unit)}" +
                    if (summary.topRole.isNotBlank()) " · Highest avg in ${summary.topRole}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val topObs = remember(summary) {
                summary.observations.sortedByDescending { it.offer.midLpa }.take(3)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                topObs.forEach { obs ->
                    AssistChip(
                        onClick = { onInspectLead(obs.lead) },
                        shape = tokens.chipShape,
                        label = {
                            Text(
                                text = "${obs.roleCategory} @ ${obs.lead.companyName.ifBlank { "Company" }} · ${SalaryAnalyticsEngine.formatValue(obs.offer.midLpa, unit)}",
                                maxLines = 1,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalDesignTokens.current
    FrostedGlassTile(
        shape = tokens.innerTileShape,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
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
