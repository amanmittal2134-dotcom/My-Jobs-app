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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiModelInfo
import com.example.data.AiProviderType
import com.example.data.ModelFilterMode
import com.example.data.ModelPricingTier
import com.example.engine.MultiAiClient
import com.example.security.NetworkSecurityValidator
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SemanticInfo
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

@Composable
internal fun ProviderSetupGuideCard(
    providerType: AiProviderType,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showSteps by rememberSaveable(providerType.name) { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (providerType.hasFreeTier) {
                SemanticSuccess.copy(alpha = 0.32f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("provider_guide_card_${providerType.name.lowercase()}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = providerType.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        BadgePill(
                            text = providerType.freeTierBadge,
                            containerColor = if (providerType.hasFreeTier) {
                                SemanticSuccess.copy(alpha = 0.16f)
                            } else {
                                SemanticWarning.copy(alpha = 0.16f)
                            },
                            contentColor = if (providerType.hasFreeTier) SemanticSuccess else SemanticWarning,
                        )
                    }
                    Text(
                        text = providerType.freeTierNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (providerType.apiKeyUrl.isNotBlank() &&
                    NetworkSecurityValidator.isSafeBrowserUrl(providerType.apiKeyUrl)
                ) {
                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(providerType.apiKeyUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("open_api_portal_${providerType.name.lowercase()}"),
                    ) {
                        Text("Get API Key")
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open ${providerType.label} website",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (providerType.setupSteps.isNotEmpty()) {
                    TextButton(
                        onClick = { showSteps = !showSteps },
                        modifier = Modifier.testTag("toggle_setup_steps_${providerType.name.lowercase()}"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (showSteps) "Hide steps" else "How to get key")
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = if (showSteps) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showSteps && providerType.setupSteps.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    providerType.setupSteps.forEachIndexed { index, step ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiveModelCatalogPicker(
    providerType: AiProviderType,
    selectedModelId: String,
    liveModels: List<AiModelInfo>,
    isLiveCatalogLoaded: Boolean,
    onSelectModel: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val catalog = remember(providerType, liveModels, isLiveCatalogLoaded) {
        if (isLiveCatalogLoaded && liveModels.isNotEmpty()) {
            liveModels
        } else {
            MultiAiClient.fallbackCatalogModels(providerType)
        }
    }

    val freeCount = remember(catalog) {
        catalog.count { it.pricingTier == ModelPricingTier.FREE || it.pricingTier == ModelPricingTier.FREEMIUM }
    }
    val paidCount = remember(catalog) {
        catalog.count { it.pricingTier == ModelPricingTier.PAID }
    }

    var filterMode by remember(providerType.name, isLiveCatalogLoaded) {
        mutableStateOf(
            if (freeCount > 0 && paidCount > 0) ModelFilterMode.FREE_ONLY else ModelFilterMode.ALL
        )
    }
    var searchQuery by remember(providerType.name) { mutableStateOf("") }
    var showAllExpanded by remember(providerType.name, filterMode, searchQuery) { mutableStateOf(false) }

    val filteredModels = remember(catalog, filterMode, searchQuery) {
        val byTier = when (filterMode) {
            ModelFilterMode.ALL -> catalog
            ModelFilterMode.FREE_ONLY -> catalog.filter {
                it.pricingTier == ModelPricingTier.FREE || it.pricingTier == ModelPricingTier.FREEMIUM
            }
            ModelFilterMode.PAID_ONLY -> catalog.filter {
                it.pricingTier == ModelPricingTier.PAID
            }
        }
        val q = searchQuery.trim()
        if (q.isBlank()) {
            byTier
        } else {
            byTier.filter {
                it.id.contains(q, ignoreCase = true) ||
                    it.displayName.contains(q, ignoreCase = true) ||
                    it.priceLabel.contains(q, ignoreCase = true)
            }
        }
    }

    val visibleLimit = if (showAllExpanded) 40 else 8
    val visibleModels = filteredModels.take(visibleLimit)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isLiveCatalogLoaded) SemanticSuccess else MaterialTheme.colorScheme.outline),
                )
                Text(
                    text = if (isLiveCatalogLoaded) {
                        "Live Verified Models (${catalog.size})"
                    } else {
                        "Popular Models · Tap Fetch Live for real-time list"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isLiveCatalogLoaded) SemanticSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Free / All / Paid Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (freeCount > 0) {
                FilterChip(
                    selected = filterMode == ModelFilterMode.FREE_ONLY,
                    onClick = { filterMode = ModelFilterMode.FREE_ONLY },
                    label = { Text("Free ($freeCount)") },
                    modifier = Modifier.testTag("model_filter_free"),
                )
            }
            FilterChip(
                selected = filterMode == ModelFilterMode.ALL,
                onClick = { filterMode = ModelFilterMode.ALL },
                label = { Text("All (${catalog.size})") },
                modifier = Modifier.testTag("model_filter_all"),
            )
            if (paidCount > 0) {
                FilterChip(
                    selected = filterMode == ModelFilterMode.PAID_ONLY,
                    onClick = { filterMode = ModelFilterMode.PAID_ONLY },
                    label = { Text("Paid ($paidCount)") },
                    modifier = Modifier.testTag("model_filter_paid"),
                )
            }
        }

        if (catalog.size > 8) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search models (e.g. llama, gemini, qwen, deepseek)...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("model_catalog_search_input"),
            )
        }

        if (visibleModels.isEmpty()) {
            Text(
                text = "No models match this filter. Try switching to All or clearing search.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleModels.forEach { model ->
                    val isSelected = selectedModelId.equals(model.id, ignoreCase = true)
                    val tierColor = when (model.pricingTier) {
                        ModelPricingTier.FREE -> SemanticSuccess
                        ModelPricingTier.FREEMIUM -> SemanticInfo
                        ModelPricingTier.PAID -> SemanticWarning
                        ModelPricingTier.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val tierText = when (model.pricingTier) {
                        ModelPricingTier.FREE -> "FREE"
                        ModelPricingTier.FREEMIUM -> "FREE TIER"
                        ModelPricingTier.PAID -> "PAID"
                        ModelPricingTier.UNKNOWN -> "LIVE"
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable { onSelectModel(model.id) }
                            .testTag("model_chip_${model.id.replace('/', '_')}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = model.id,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitleParts = buildList {
                                    if (model.priceLabel.isNotBlank()) add(model.priceLabel)
                                    if (model.contextWindow > 0) add("${model.contextWindow / 1000}K ctx")
                                }
                                if (subtitleParts.isNotEmpty()) {
                                    Text(
                                        text = subtitleParts.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            BadgePill(
                                text = tierText,
                                containerColor = tierColor.copy(alpha = 0.16f),
                                contentColor = tierColor,
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected model",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (filteredModels.size > visibleLimit) {
                TextButton(
                    onClick = { showAllExpanded = !showAllExpanded },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text("Show more (${filteredModels.size - visibleLimit} more available)")
                }
            }
        }
    }
}
