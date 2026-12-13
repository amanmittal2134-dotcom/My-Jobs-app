package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.WorkspacePreferences
import com.example.ui.theme.CUSTOM_GRADIENT_SWATCHES
import com.example.ui.theme.GradientDirection
import com.example.ui.theme.GradientMode
import com.example.ui.theme.GradientPreset
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.LocalGradientSpec
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.colorToHexString
import com.example.ui.theme.composeColorToHsl
import com.example.ui.theme.hslToComposeColor
import com.example.ui.theme.parseHexColorOrNull
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsGradientColorSection(
    preferences: WorkspacePreferences,
    onUpdatePreferences: ((WorkspacePreferences) -> WorkspacePreferences) -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val gradientSpec = LocalGradientSpec.current
    val activeMode = GradientMode.fromKey(preferences.gradientMode)
    val activePreset = GradientPreset.fromKey(
        preferences.gradientPresetKey,
        preferTriple = activeMode == GradientMode.TRIPLE,
    )
    val activeDirection = GradientDirection.fromKey(preferences.gradientDirection)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Gradient,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Gradient Colors (Dual · Triple · Custom)",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = activeMode.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Mode Chips: Solid / Dual / Triple / Custom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GradientMode.entries.forEach { mode ->
                FilterChip(
                    selected = activeMode == mode,
                    onClick = {
                        onUpdatePreferences { prefs ->
                            val nextPresetKey = when (mode) {
                                GradientMode.DUAL -> {
                                    val cur = GradientPreset.fromKey(prefs.gradientPresetKey)
                                    if (!cur.isTriple) cur.key else GradientPreset.OCEAN_INDIGO.key
                                }
                                GradientMode.TRIPLE -> {
                                    val cur = GradientPreset.fromKey(prefs.gradientPresetKey, preferTriple = true)
                                    if (cur.isTriple) cur.key else GradientPreset.PRISM_DUSK.key
                                }
                                else -> prefs.gradientPresetKey
                            }
                            prefs.copy(
                                gradientMode = mode.key,
                                gradientPresetKey = nextPresetKey,
                                dynamicColor = if (mode != GradientMode.NONE) false else prefs.dynamicColor,
                            )
                        }
                    },
                    shape = tokens.chipShape,
                    label = { Text(mode.label) },
                    modifier = Modifier.testTag("gradient_mode_${mode.key.lowercase()}"),
                )
            }
        }

        // Live Gradient Banner Preview when active
        AnimatedVisibility(visible = activeMode != GradientMode.NONE && gradientSpec.stops.size >= 2) {
            val previewBrush = gradientSpec.toBrush()
            val textContrast = if (gradientSpec.stops.map { it.luminance() }.average() > 0.56) {
                Color(0xFF0F172A)
            } else {
                Color.White
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(tokens.innerTileShape)
                    .background(previewBrush)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        shape = tokens.innerTileShape,
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("gradient_live_preview"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (activeMode) {
                                GradientMode.DUAL -> "Dual · ${activePreset.label}"
                                GradientMode.TRIPLE -> "Triple · ${activePreset.label}"
                                GradientMode.CUSTOM -> if (preferences.customGradientUseTriple) "Custom 3-Stop" else "Custom 2-Stop"
                                GradientMode.NONE -> "Solid"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = textContrast,
                        )
                        Text(
                            text = "${activeDirection.label} · ${gradientSpec.stops.joinToString(" → ") { colorToHexString(it) }}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = textContrast.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        gradientSpec.stops.forEach { stop ->
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(stop)
                                    .border(1.dp, textContrast.copy(alpha = 0.7f), CircleShape),
                            )
                        }
                    }
                }
            }
        }

        // DUAL PRESETS GRID
        AnimatedVisibility(visible = activeMode == GradientMode.DUAL) {
            GradientPresetGrid(
                presets = GradientPreset.dualPresets,
                activePresetKey = activePreset.key,
                onSelectPreset = { preset ->
                    onUpdatePreferences {
                        it.copy(
                            gradientMode = GradientMode.DUAL.key,
                            gradientPresetKey = preset.key,
                            dynamicColor = false,
                        )
                    }
                },
            )
        }

        // TRIPLE PRESETS GRID
        AnimatedVisibility(visible = activeMode == GradientMode.TRIPLE) {
            GradientPresetGrid(
                presets = GradientPreset.triplePresets,
                activePresetKey = activePreset.key,
                onSelectPreset = { preset ->
                    onUpdatePreferences {
                        it.copy(
                            gradientMode = GradientMode.TRIPLE.key,
                            gradientPresetKey = preset.key,
                            dynamicColor = false,
                        )
                    }
                },
            )
        }

        // CUSTOM GRADIENT STUDIO
        AnimatedVisibility(visible = activeMode == GradientMode.CUSTOM) {
            CustomGradientEditor(
                preferences = preferences,
                onUpdatePreferences = onUpdatePreferences,
            )
        }

        // DIRECTION & SCOPE CONTROLS
        AnimatedVisibility(visible = activeMode != GradientMode.NONE) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Gradient Direction", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GradientDirection.entries.forEach { dir ->
                        FilterChip(
                            selected = activeDirection == dir,
                            onClick = { onUpdatePreferences { it.copy(gradientDirection = dir.key) } },
                            shape = tokens.chipShape,
                            label = { Text(dir.label) },
                            modifier = Modifier.testTag("gradient_dir_${dir.key.lowercase()}"),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Apply to Screen Background", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Soft multi-stop atmospheric gradient backdrop across tabs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.gradientApplyBackdrop,
                        onCheckedChange = { enabled ->
                            onUpdatePreferences { it.copy(gradientApplyBackdrop = enabled) }
                        },
                        modifier = Modifier.testTag("gradient_backdrop_switch"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Apply to Primary Buttons", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Render launch & primary CTA buttons with your active gradient",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.gradientApplyButtons,
                        onCheckedChange = { enabled ->
                            onUpdatePreferences { it.copy(gradientApplyButtons = enabled) }
                        },
                        modifier = Modifier.testTag("gradient_buttons_switch"),
                    )
                }
            }
        }
    }
}

@Composable
private fun GradientPresetGrid(
    presets: List<GradientPreset>,
    activePresetKey: String,
    onSelectPreset: (GradientPreset) -> Unit,
) {
    val tokens = LocalDesignTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        presets.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { preset ->
                    val selected = activePresetKey.equals(preset.key, ignoreCase = true)
                    Surface(
                        shape = tokens.innerTileShape,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .clickable { onSelectPreset(preset) }
                            .testTag("gradient_preset_${preset.key.lowercase()}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(22.dp)
                                    .clip(tokens.chipShape)
                                    .background(Brush.horizontalGradient(preset.stops)),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected gradient",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomGradientEditor(
    preferences: WorkspacePreferences,
    onUpdatePreferences: ((WorkspacePreferences) -> WorkspacePreferences) -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val useTriple = preferences.customGradientUseTriple
    var activeStopIndex by remember(useTriple) { mutableIntStateOf(0) }

    val stop1 = parseHexColorOrNull(preferences.customGradientStop1Hex) ?: Color(0xFF4F46E5)
    val stop2 = parseHexColorOrNull(preferences.customGradientStop2Hex) ?: Color(0xFF06B6D4)
    val stop3 = parseHexColorOrNull(preferences.customGradientStop3Hex) ?: Color(0xFFEC4899)
    val stopsList = if (useTriple) listOf(stop1, stop2, stop3) else listOf(stop1, stop2)
    val safeIndex = activeStopIndex.coerceIn(0, stopsList.lastIndex)
    val selectedColor = stopsList[safeIndex]
    val (baseHue, baseSat, baseLight) = remember(selectedColor) { composeColorToHsl(selectedColor) }
    var draftHue by remember(safeIndex, selectedColor) { mutableFloatStateOf(baseHue) }
    var draftSat by remember(safeIndex, selectedColor) { mutableFloatStateOf(baseSat) }
    var draftLight by remember(safeIndex, selectedColor) { mutableFloatStateOf(baseLight) }
    val previewColor = remember(draftHue, draftSat, draftLight) {
        hslToComposeColor(draftHue, draftSat, draftLight)
    }

    var hexDraft by remember(safeIndex, selectedColor) {
        mutableStateOf(colorToHexString(selectedColor))
    }

    fun updateStopColor(index: Int, color: Color) {
        val hex = colorToHexString(color)
        onUpdatePreferences { prefs ->
            when (index) {
                0 -> prefs.copy(customGradientStop1Hex = hex, gradientMode = GradientMode.CUSTOM.key, dynamicColor = false)
                1 -> prefs.copy(customGradientStop2Hex = hex, gradientMode = GradientMode.CUSTOM.key, dynamicColor = false)
                else -> prefs.copy(customGradientStop3Hex = hex, gradientMode = GradientMode.CUSTOM.key, dynamicColor = false)
            }
        }
    }

    Surface(
        shape = tokens.innerTileShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("custom_gradient_editor"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 2-Stop vs 3-Stop Custom Switcher + Swap/Randomize
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = !useTriple,
                    onClick = {
                        onUpdatePreferences { it.copy(customGradientUseTriple = false, gradientMode = GradientMode.CUSTOM.key) }
                    },
                    shape = tokens.chipShape,
                    label = { Text("2 Stops") },
                    modifier = Modifier.testTag("custom_gradient_stops_2"),
                )
                FilterChip(
                    selected = useTriple,
                    onClick = {
                        onUpdatePreferences { it.copy(customGradientUseTriple = true, gradientMode = GradientMode.CUSTOM.key) }
                    },
                    shape = tokens.chipShape,
                    label = { Text("3 Stops") },
                    modifier = Modifier.testTag("custom_gradient_stops_3"),
                )
                Spacer(Modifier.weight(1f))
                AssistChip(
                    onClick = {
                        onUpdatePreferences { prefs ->
                            if (prefs.customGradientUseTriple) {
                                prefs.copy(
                                    customGradientStop1Hex = prefs.customGradientStop3Hex,
                                    customGradientStop3Hex = prefs.customGradientStop1Hex,
                                )
                            } else {
                                prefs.copy(
                                    customGradientStop1Hex = prefs.customGradientStop2Hex,
                                    customGradientStop2Hex = prefs.customGradientStop1Hex,
                                )
                            }
                        }
                    },
                    shape = tokens.chipShape,
                    leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Swap") },
                    modifier = Modifier.testTag("custom_gradient_swap_button"),
                )
            }

            // Select which Stop (1, 2, or 3) to edit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                stopsList.forEachIndexed { idx, color ->
                    val isActiveStop = safeIndex == idx
                    FilterChip(
                        selected = isActiveStop,
                        onClick = { activeStopIndex = idx },
                        shape = tokens.chipShape,
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), CircleShape),
                            )
                        },
                        label = { Text("Stop ${idx + 1}") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_gradient_stop_tab_${idx + 1}"),
                    )
                }
            }

            // Quick Rich Swatch Picker
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CUSTOM_GRADIENT_SWATCHES.forEach { swatch ->
                    val isMatched = colorToHexString(swatch) == colorToHexString(selectedColor)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (isMatched) 2.5.dp else 1.dp,
                                color = if (isMatched) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape,
                            )
                            .clickable { updateStopColor(safeIndex, swatch) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isMatched) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = if (swatch.luminance() > 0.56f) Color.Black else Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            // HSL Fine-Tuning Sliders (smooth local drag, commit on release to avoid per-pixel full-theme recomposition)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Hue (${draftHue.roundToInt()}°)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(previewColor)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                    )
                }
                Slider(
                    value = draftHue,
                    onValueChange = { newHue ->
                        draftHue = newHue
                        draftSat = draftSat.coerceAtLeast(0.35f)
                        draftLight = draftLight.coerceIn(0.25f, 0.72f)
                        hexDraft = colorToHexString(hslToComposeColor(draftHue, draftSat, draftLight))
                    },
                    onValueChangeFinished = {
                        updateStopColor(safeIndex, hslToComposeColor(draftHue, draftSat, draftLight))
                    },
                    valueRange = 0f..360f,
                    modifier = Modifier.testTag("custom_gradient_hue_slider"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saturation (${(draftSat * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = draftSat,
                            onValueChange = { newSat ->
                                draftSat = newSat
                                hexDraft = colorToHexString(hslToComposeColor(draftHue, draftSat, draftLight))
                            },
                            onValueChangeFinished = {
                                updateStopColor(safeIndex, hslToComposeColor(draftHue, draftSat, draftLight))
                            },
                            valueRange = 0f..1f,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lightness (${(draftLight * 100).roundToInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = draftLight,
                            onValueChange = { newLight ->
                                draftLight = newLight
                                hexDraft = colorToHexString(hslToComposeColor(draftHue, draftSat, draftLight))
                            },
                            onValueChangeFinished = {
                                updateStopColor(safeIndex, hslToComposeColor(draftHue, draftSat, draftLight))
                            },
                            valueRange = 0.15f..0.85f,
                        )
                    }
                }
            }

            // Hex Code Input + Randomize Chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = hexDraft,
                    onValueChange = { raw ->
                        hexDraft = raw.take(9)
                        parseHexColorOrNull(raw)?.let { parsed ->
                            updateStopColor(safeIndex, parsed)
                        }
                    },
                    label = { Text("Stop ${safeIndex + 1} Hex") },
                    placeholder = { Text("#4F46E5") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_gradient_hex_input"),
                )
                AssistChip(
                    onClick = {
                        val shuffled = CUSTOM_GRADIENT_SWATCHES.shuffled()
                        onUpdatePreferences {
                            it.copy(
                                gradientMode = GradientMode.CUSTOM.key,
                                customGradientStop1Hex = colorToHexString(shuffled[0]),
                                customGradientStop2Hex = colorToHexString(shuffled[1]),
                                customGradientStop3Hex = colorToHexString(shuffled[2]),
                                dynamicColor = false,
                            )
                        }
                    },
                    shape = tokens.chipShape,
                    leadingIcon = { Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Surprise") },
                    modifier = Modifier.testTag("custom_gradient_randomize_button"),
                )
            }
        }
    }
}
