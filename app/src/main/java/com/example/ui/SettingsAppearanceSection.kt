package com.example.ui

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.WorkspacePreferences
import com.example.ui.theme.AccentOption
import com.example.ui.theme.AppFontStyle
import com.example.ui.theme.GradientMode
import com.example.ui.theme.LocalDesignTokens
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.SurfaceStyle
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UiStyle
import com.example.ui.theme.designTokensFor
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAppearanceSection(
    preferences: WorkspacePreferences,
    onUpdatePreferences: ((WorkspacePreferences) -> WorkspacePreferences) -> Unit,
) {
    val activeStyle = UiStyle.fromKey(preferences.uiStyle)
    val activeAccent = AccentOption.fromKey(preferences.accentColor)
    val activeSurface = SurfaceStyle.fromKey(preferences.surfaceStyle)
    val activeFont = AppFontStyle.fromKey(preferences.fontStyle)
    val tokens = LocalDesignTokens.current
    var sliderScale by remember(preferences.fontScale) {
        mutableFloatStateOf(preferences.fontScale.toFloat().coerceIn(0.85f, 1.30f))
    }

    Column(verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing)) {
        // 1. UI DESIGN LANGUAGE SWITCHER (5 REAL DESIGN SYSTEMS)
        SettingsSectionCard(title = "UI Design System (Switch Full Look)", icon = Icons.Default.Style) {
            Text(
                text = "Change the entire app's visual language—shapes, surfaces, borders, headers, and spacing—instantly from here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                UiStyle.entries.forEach { style ->
                    val selected = activeStyle == style
                    val previewTokens = remember(style) { designTokensFor(style) }
                    val border = if (selected) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else if (previewTokens.cardBorderWidth > 0.dp) {
                        BorderStroke(previewTokens.cardBorderWidth, MaterialTheme.colorScheme.outlineVariant)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }

                    Surface(
                        shape = previewTokens.cardShape,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = border,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onUpdatePreferences {
                                    it.copy(
                                        uiStyle = style.key,
                                        surfaceStyle = SurfaceStyle.DEFAULT.key,
                                    )
                                }
                            }
                            .testTag("ui_style_${style.key.lowercase()}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Mini visual wireframe thumbnail showing this design language's actual geometry
                            UiStyleMiniPreview(style = style)

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Surface(
                                        shape = previewTokens.chipShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    ) {
                                        Text(
                                            text = style.badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = style.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Active UI style",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Android 12+ Material You Wallpaper Dynamic Color Toggle
            if (activeStyle == UiStyle.MATERIAL_EXPRESSIVE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Material You Dynamic Color", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Match your Android wallpaper colors automatically",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.dynamicColor,
                        onCheckedChange = { enabled ->
                            onUpdatePreferences { it.copy(dynamicColor = enabled) }
                        },
                        modifier = Modifier.testTag("dynamic_color_switch"),
                    )
                }
            }
        }

        // 2. COLOR, SURFACE & TYPOGRAPHY STUDIO
        SettingsSectionCard(title = "Theme, Colors & Typography", icon = Icons.Default.Palette) {
            val activeThemeMode = ThemeMode.resolve(preferences.themeMode, preferences.darkTheme)
            val isDarkNow = LocalIsDarkTheme.current

            // APPEARANCE MODE (LIGHT / DARK / SYSTEM)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Appearance Mode", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Switch between Light, Dark, or follow your phone's system theme",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val modeOptions = listOf(
                        Triple(ThemeMode.LIGHT, "Light", Icons.Outlined.LightMode),
                        Triple(ThemeMode.DARK, "Dark", Icons.Outlined.DarkMode),
                        Triple(ThemeMode.SYSTEM, "System", Icons.Outlined.BrightnessAuto),
                    )
                    modeOptions.forEach { (mode, label, icon) ->
                        val selected = activeThemeMode == mode
                        Surface(
                            shape = tokens.chipShape,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (tokens.isLiquidGlass) 0.55f else 1f)
                            },
                            border = if (selected) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable {
                                    onUpdatePreferences {
                                        it.copy(
                                            themeMode = mode.key,
                                            darkTheme = when (mode) {
                                                ThemeMode.DARK -> true
                                                ThemeMode.LIGHT -> false
                                                ThemeMode.SYSTEM -> isDarkNow
                                            },
                                        )
                                    }
                                }
                                .testTag("theme_mode_${mode.key.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Compact Spacing", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Tighter vertical spacing for scanning more leads",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = preferences.compactDensity,
                    onCheckedChange = { compact -> onUpdatePreferences { it.copy(compactDensity = compact) } },
                    modifier = Modifier.testTag("compact_density_switch"),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // iOS WATER GLASS BLUR & TRANSLUCENT FROSTED CARDS
            var glassIntensitySlider by remember(preferences.glassBlurIntensity) {
                mutableFloatStateOf(preferences.glassBlurIntensity.toFloat().coerceIn(0.45f, 1.50f))
            }
            val glassControlsVisible = preferences.frostedGlassWidgets || activeStyle == UiStyle.LIQUID_GLASS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.BlurOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text("Water Glass Blur & Frosted Cards", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Translucent frosted blur and specular glass rims on dashboard widgets",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = glassControlsVisible,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences {
                            it.copy(
                                frostedGlassWidgets = enabled,
                                uiStyle = if (!enabled && it.uiStyle == UiStyle.LIQUID_GLASS.key) {
                                    UiStyle.MATERIAL_EXPRESSIVE.key
                                } else {
                                    it.uiStyle
                                },
                            )
                        }
                    },
                    modifier = Modifier.testTag("frosted_glass_widgets_switch"),
                )
            }

            AnimatedVisibility(visible = glassControlsVisible) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Glass Blur & Frost Depth",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${(glassIntensitySlider * 18f).roundToInt()}dp blur",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = glassIntensitySlider,
                        onValueChange = { raw ->
                            glassIntensitySlider = raw.coerceIn(0.45f, 1.50f)
                        },
                        onValueChangeFinished = {
                            onUpdatePreferences { it.copy(glassBlurIntensity = glassIntensitySlider.toDouble()) }
                        },
                        valueRange = 0.45f..1.50f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("glass_blur_intensity_slider"),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            "Subtle Mist" to 0.60f,
                            "Water Glass" to 1.00f,
                            "Deep Frost" to 1.40f,
                        ).forEach { (presetLabel, presetVal) ->
                            FilterChip(
                                selected = kotlin.math.abs(glassIntensitySlider - presetVal) < 0.12f,
                                onClick = {
                                    glassIntensitySlider = presetVal
                                    onUpdatePreferences { it.copy(glassBlurIntensity = presetVal.toDouble()) }
                                },
                                label = { Text(presetLabel) },
                                shape = tokens.chipShape,
                                modifier = Modifier.testTag("glass_preset_${presetLabel.lowercase().replace(" ", "_")}"),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // SURFACE / BACKGROUND PALETTE STYLE
            Text("Surface Tone", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SurfaceStyle.entries.forEach { style ->
                    FilterChip(
                        selected = activeSurface == style,
                        onClick = { onUpdatePreferences { it.copy(surfaceStyle = style.key) } },
                        label = { Text(style.label) },
                        shape = tokens.chipShape,
                        modifier = Modifier.testTag("surface_${style.key.lowercase()}"),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // 10 ACCENT COLOR SWATCHES (2 rows x 5)
            Text("Accent Color (10 Palettes)", style = MaterialTheme.typography.titleSmall)
            AccentOption.entries.chunked(5).forEach { rowAccents ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    rowAccents.forEach { accent ->
                        val selected = activeAccent == accent && !preferences.dynamicColor
                        val swatchColor = if (isDarkNow) accent.darkPrimary else accent.lightPrimary
                        val checkTint = if (isDarkNow) accent.darkOnPrimary else accent.lightOnPrimary
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(56.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        onUpdatePreferences {
                                            it.copy(
                                                accentColor = accent.key,
                                                dynamicColor = false,
                                                gradientMode = GradientMode.NONE.key,
                                            )
                                        }
                                    }
                                    .testTag("accent_${accent.key.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = accent.label,
                                        tint = checkTint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = accent.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            SettingsGradientColorSection(
                preferences = preferences,
                onUpdatePreferences = onUpdatePreferences,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // FONT SIZE SCALE SLIDER + PRESETS
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Default.FormatSize,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text("Text Size", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    text = "${(sliderScale * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Slider(
                value = sliderScale,
                onValueChange = { raw ->
                    val snapped = (raw * 20f).roundToInt() / 20f
                    sliderScale = snapped.coerceIn(0.85f, 1.30f)
                },
                onValueChangeFinished = {
                    onUpdatePreferences { it.copy(fontScale = sliderScale.toDouble()) }
                },
                valueRange = 0.85f..1.30f,
                steps = 8,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("font_size_slider"),
            )

            val sizePresets = listOf(
                "Small" to 0.90f,
                "Standard" to 1.00f,
                "Large" to 1.15f,
                "Extra Large" to 1.25f,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                sizePresets.forEach { (label, preset) ->
                    val isSelected = kotlin.math.abs(sliderScale - preset) < 0.03f
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            sliderScale = preset
                            onUpdatePreferences { it.copy(fontScale = preset.toDouble()) }
                        },
                        label = { Text(label) },
                        shape = tokens.chipShape,
                        modifier = Modifier.testTag("font_size_preset_${label.lowercase().replace(" ", "_")}"),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // 10 CURATED LOCAL GOOGLE FONTS PICKER
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Default.FontDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text("Typeface (10 Local Fonts)", style = MaterialTheme.typography.titleSmall)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppFontStyle.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { font ->
                            val selected = activeFont == font
                            Surface(
                                shape = tokens.innerTileShape,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = if (selected) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else if (tokens.cardBorderWidth > 0.dp) {
                                    BorderStroke(tokens.cardBorderWidth, MaterialTheme.colorScheme.outlineVariant)
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        onUpdatePreferences { it.copy(fontStyle = font.key) }
                                    }
                                    .testTag("font_style_${font.key.lowercase()}"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Aa",
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontFamily = font.fontFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                        )
                                        if (selected) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = "Selected font",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = font.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = font.fontFamily),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = font.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = {
                        sliderScale = 1.0f
                        onUpdatePreferences {
                            it.copy(
                                darkTheme = false,
                                themeMode = ThemeMode.SYSTEM.key,
                                uiStyle = UiStyle.MATERIAL_EXPRESSIVE.key,
                                dynamicColor = false,
                                accentColor = AccentOption.INDIGO.key,
                                surfaceStyle = SurfaceStyle.DEFAULT.key,
                                fontStyle = AppFontStyle.PLUS_JAKARTA_SANS.key,
                                fontScale = 1.0,
                                compactDensity = false,
                                gradientMode = GradientMode.NONE.key,
                            )
                        }
                    },
                    modifier = Modifier.testTag("reset_appearance_button"),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset to Material 3 Default")
                }
            }
        }
    }
}

@Composable
private fun UiStyleMiniPreview(style: UiStyle) {
    val tokens = remember(style) { designTokensFor(style) }
    val isDark = LocalIsDarkTheme.current

    if (style == UiStyle.LIQUID_GLASS) {
        val bgBrush = if (isDark) {
            Brush.linearGradient(listOf(Color(0xFF071428), Color(0xFF0E294B), Color(0xFF081224)))
        } else {
            Brush.linearGradient(listOf(Color(0xFFCDE9FE), Color(0xFFEFF7FF), Color(0xFFBAE6FD)))
        }
        val glassCardBrush = if (isDark) {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f)))
        } else {
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.45f)))
        }
        val rimBrush = Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.95f), Color(0xFF38BDF8).copy(alpha = 0.45f), Color.White.copy(alpha = 0.4f)),
        )
        Box(
            modifier = Modifier
                .size(width = 50.dp, height = 56.dp)
                .clip(tokens.innerTileShape)
                .background(bgBrush)
                .border(1.dp, rimBrush, tokens.innerTileShape)
                .padding(6.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clip(tokens.innerTileShape)
                        .background(glassCardBrush)
                        .border(0.9.dp, rimBrush, tokens.innerTileShape),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0EA5E9))
                        .border(0.75.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(glassCardBrush)
                        .border(0.75.dp, rimBrush, CircleShape)
                        .align(Alignment.CenterHorizontally),
                )
            }
        }
        return
    }

    val (bg, cardBg, accent, line) = when (style) {
        UiStyle.MATERIAL_EXPRESSIVE -> listOf(
            Color(0xFFFBFBFD), Color(0xFFE8EEF8), Color(0xFF2563EB), Color.Transparent
        )
        UiStyle.LIQUID_GLASS -> listOf(
            Color(0xFFEAF3FD), Color(0xFFFFFFFF), Color(0xFF0EA5E9), Color(0xFFBAE6FD)
        )
        UiStyle.CUPERTINO_MINIMAL -> listOf(
            Color(0xFFF2F2F7), Color(0xFFFFFFFF), Color(0xFF007AFF), Color(0xFFD1D1D6)
        )
        UiStyle.LINEAR_CRAFT -> listOf(
            Color(0xFF0C0D10), Color(0xFF171A21), Color(0xFF818CF8), Color(0xFF2B303B)
        )
        UiStyle.NOTHING_MONO -> listOf(
            Color(0xFF000000), Color(0xFF0F0F0F), Color(0xFFEF4444), Color(0xFF525252)
        )
        UiStyle.EDITORIAL_PAPER -> listOf(
            Color(0xFFF7F3EC), Color(0xFFEAE2D5), Color(0xFF059669), Color.Transparent
        )
    }

    Surface(
        shape = tokens.innerTileShape,
        color = bg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(width = 50.dp, height = 56.dp),
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Mini card
            Surface(
                shape = tokens.innerTileShape,
                color = cardBg,
                border = if (line != Color.Transparent) BorderStroke(0.75.dp, line) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
            ) {}
            // Mini button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(tokens.buttonShape)
                    .background(accent),
            )
            // Mini bottom bar
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(4.dp)
                    .clip(tokens.chipShape)
                    .background(if (bg == Color(0xFF000000) || bg == Color(0xFF0C0D10)) Color(0xFF52525B) else Color(0xFF94A3B8))
                    .align(Alignment.CenterHorizontally),
            )
        }
    }
}
