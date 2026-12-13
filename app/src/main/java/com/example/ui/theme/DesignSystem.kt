package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.WorkspacePreferences

enum class ThemeMode(
    val key: String,
    val label: String,
) {
    LIGHT("LIGHT", "Light"),
    DARK("DARK", "Dark"),
    SYSTEM("SYSTEM", "System");

    companion object {
        fun fromKey(key: String?): ThemeMode? =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) }

        fun resolve(themeModeKey: String?, legacyDarkTheme: Boolean): ThemeMode =
            fromKey(themeModeKey) ?: if (legacyDarkTheme) DARK else LIGHT
    }
}

enum class UiStyle(
    val key: String,
    val label: String,
    val badge: String,
    val description: String,
    val recommendedFontKey: String,
    val recommendedAccentKey: String,
) {
    MATERIAL_EXPRESSIVE(
        key = "MATERIAL_EXPRESSIVE",
        label = "Material 3 You",
        badge = "Google Pixel",
        description = "Borderless tonal surfaces, organic 24dp cards, pill buttons & Android Dynamic Color",
        recommendedFontKey = "PLUS_JAKARTA_SANS",
        recommendedAccentKey = "BLUE",
    ),
    LIQUID_GLASS(
        key = "LIQUID_GLASS",
        label = "Liquid Glass",
        badge = "iOS 26",
        description = "Translucent water-glass panes, specular light rims, floating glass dock & ambient caustics",
        recommendedFontKey = "INTER",
        recommendedAccentKey = "BLUE",
    ),
    CUPERTINO_MINIMAL(
        key = "CUPERTINO_MINIMAL",
        label = "Cupertino Minimal",
        badge = "iOS Clean",
        description = "Inset grouped white/black cards, quiet 0.5dp hairlines & restrained monochrome chrome",
        recommendedFontKey = "INTER",
        recommendedAccentKey = "BLUE",
    ),
    LINEAR_CRAFT(
        key = "LINEAR_CRAFT",
        label = "Linear Craft",
        badge = "Pro Studio",
        description = "Precision 10dp geometry, stepped neutral layers, fine borders & focus-first hierarchy",
        recommendedFontKey = "INTER",
        recommendedAccentKey = "SLATE",
    ),
    NOTHING_MONO(
        key = "NOTHING_MONO",
        label = "Nothing Industrial",
        badge = "Monochrome",
        description = "High-contrast black & white canvas, sharp 4dp lines, structural borders & mono labels",
        recommendedFontKey = "SPACE_GROTESK",
        recommendedAccentKey = "ROSE",
    ),
    EDITORIAL_PAPER(
        key = "EDITORIAL_PAPER",
        label = "Editorial Paper",
        badge = "Warm Calm",
        description = "Warm parchment canvas, calm borderless stone cards & generous reading whitespace",
        recommendedFontKey = "DM_SANS",
        recommendedAccentKey = "EMERALD",
    );

    companion object {
        fun fromKey(key: String?): UiStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: MATERIAL_EXPRESSIVE
    }
}

@Immutable
data class RelayDeskDesignTokens(
    val style: UiStyle,
    val cardShape: Shape,
    val innerTileShape: Shape,
    val buttonShape: Shape,
    val chipShape: Shape,
    val cardBorderWidth: Dp,
    val cardBorderAlpha: Float,
    val useTonalCards: Boolean,
    val cardPadding: Dp,
    val sectionSpacing: Dp,
    val uppercaseSectionLabels: Boolean,
    val monoSectionLabels: Boolean,
    val navBarTopBorder: Boolean,
    val isLiquidGlass: Boolean = false,
)

fun designTokensFor(style: UiStyle): RelayDeskDesignTokens = when (style) {
    UiStyle.MATERIAL_EXPRESSIVE -> RelayDeskDesignTokens(
        style = style,
        cardShape = RoundedCornerShape(24.dp),
        innerTileShape = RoundedCornerShape(16.dp),
        buttonShape = CircleShape,
        chipShape = CircleShape,
        cardBorderWidth = 0.dp,
        cardBorderAlpha = 0f,
        useTonalCards = true,
        cardPadding = 20.dp,
        sectionSpacing = 20.dp,
        uppercaseSectionLabels = false,
        monoSectionLabels = false,
        navBarTopBorder = false,
    )
    UiStyle.LIQUID_GLASS -> RelayDeskDesignTokens(
        style = style,
        cardShape = RoundedCornerShape(26.dp),
        innerTileShape = RoundedCornerShape(18.dp),
        buttonShape = CircleShape,
        chipShape = CircleShape,
        cardBorderWidth = 1.15.dp,
        cardBorderAlpha = 0.72f,
        useTonalCards = false,
        cardPadding = 20.dp,
        sectionSpacing = 20.dp,
        uppercaseSectionLabels = false,
        monoSectionLabels = false,
        navBarTopBorder = false,
        isLiquidGlass = true,
    )
    UiStyle.CUPERTINO_MINIMAL -> RelayDeskDesignTokens(
        style = style,
        cardShape = RoundedCornerShape(16.dp),
        innerTileShape = RoundedCornerShape(12.dp),
        buttonShape = RoundedCornerShape(12.dp),
        chipShape = RoundedCornerShape(10.dp),
        cardBorderWidth = 0.5.dp,
        cardBorderAlpha = 0.55f,
        useTonalCards = false,
        cardPadding = 20.dp,
        sectionSpacing = 20.dp,
        uppercaseSectionLabels = true,
        monoSectionLabels = false,
        navBarTopBorder = true,
    )
    UiStyle.LINEAR_CRAFT -> RelayDeskDesignTokens(
        style = style,
        cardShape = RoundedCornerShape(12.dp),
        innerTileShape = RoundedCornerShape(8.dp),
        buttonShape = RoundedCornerShape(8.dp),
        chipShape = RoundedCornerShape(6.dp),
        cardBorderWidth = 0.75.dp,
        cardBorderAlpha = 0.85f,
        useTonalCards = false,
        cardPadding = 18.dp,
        sectionSpacing = 18.dp,
        uppercaseSectionLabels = false,
        monoSectionLabels = false,
        navBarTopBorder = true,
    )
    UiStyle.NOTHING_MONO -> RelayDeskDesignTokens(
        style = style,
        cardShape = RoundedCornerShape(4.dp),
        innerTileShape = RoundedCornerShape(2.dp),
        buttonShape = RoundedCornerShape(4.dp),
        chipShape = RoundedCornerShape(2.dp),
        cardBorderWidth = 1.dp,
        cardBorderAlpha = 1f,
        useTonalCards = false,
        cardPadding = 20.dp,
        sectionSpacing = 18.dp,
        uppercaseSectionLabels = true,
        monoSectionLabels = true,
        navBarTopBorder = true,
    )
    UiStyle.EDITORIAL_PAPER -> RelayDeskDesignTokens(
        style = style,
        cardShape = RoundedCornerShape(20.dp),
        innerTileShape = RoundedCornerShape(14.dp),
        buttonShape = RoundedCornerShape(14.dp),
        chipShape = RoundedCornerShape(12.dp),
        cardBorderWidth = 0.dp,
        cardBorderAlpha = 0f,
        useTonalCards = true,
        cardPadding = 22.dp,
        sectionSpacing = 22.dp,
        uppercaseSectionLabels = false,
        monoSectionLabels = false,
        navBarTopBorder = false,
    )
}

fun shapesFor(style: UiStyle): Shapes = when (style) {
    UiStyle.MATERIAL_EXPRESSIVE -> Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )
    UiStyle.LIQUID_GLASS -> Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(26.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )
    UiStyle.CUPERTINO_MINIMAL -> Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(14.dp),
        extraLarge = RoundedCornerShape(20.dp),
    )
    UiStyle.LINEAR_CRAFT -> Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(6.dp),
        medium = RoundedCornerShape(8.dp),
        large = RoundedCornerShape(10.dp),
        extraLarge = RoundedCornerShape(14.dp),
    )
    UiStyle.NOTHING_MONO -> Shapes(
        extraSmall = RoundedCornerShape(2.dp),
        small = RoundedCornerShape(2.dp),
        medium = RoundedCornerShape(4.dp),
        large = RoundedCornerShape(4.dp),
        extraLarge = RoundedCornerShape(6.dp),
    )
    UiStyle.EDITORIAL_PAPER -> Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(18.dp),
        extraLarge = RoundedCornerShape(24.dp),
    )
}

val LocalDesignTokens = staticCompositionLocalOf {
    designTokensFor(UiStyle.MATERIAL_EXPRESSIVE)
}

val LocalIsDarkTheme = staticCompositionLocalOf { false }

@Immutable
data class GradientSpec(
    val mode: GradientMode = GradientMode.NONE,
    val stops: List<Color> = emptyList(),
    val direction: GradientDirection = GradientDirection.DIAGONAL,
    val applyToBackdrop: Boolean = true,
    val applyToButtons: Boolean = true,
) {
    val isActive: Boolean get() = mode != GradientMode.NONE && stops.size >= 2
    val showsBackdrop: Boolean get() = isActive && applyToBackdrop
    val usesButtonGradient: Boolean get() = isActive && applyToButtons

    fun toBrush(overrideColors: List<Color> = stops): Brush {
        val colors = when {
            overrideColors.size >= 2 -> overrideColors
            overrideColors.size == 1 -> listOf(overrideColors.first(), overrideColors.first())
            else -> listOf(Color(0xFF4F46E5), Color(0xFF06B6D4))
        }
        return when (direction) {
            GradientDirection.VERTICAL -> Brush.verticalGradient(colors)
            GradientDirection.HORIZONTAL -> Brush.horizontalGradient(colors)
            GradientDirection.DIAGONAL -> Brush.linearGradient(colors)
            GradientDirection.RADIAL -> Brush.radialGradient(colors)
        }
    }

    fun toRimBrush(isDark: Boolean): Brush {
        val colors = if (stops.size >= 2) {
            stops.map { it.copy(alpha = if (isDark) 0.42f else 0.34f) }
        } else {
            listOf(Color.White.copy(alpha = 0.2f), Color.White.copy(alpha = 0.1f))
        }
        return Brush.linearGradient(colors)
    }
}

val LocalGradientSpec = staticCompositionLocalOf { GradientSpec() }

@Immutable
data class GlassSpec(
    val enabled: Boolean = true,
    val intensity: Float = 1.0f,
    val blurRadiusDp: Dp = 20.dp,
    val isFullLiquidStyle: Boolean = false,
) {
    val clampedIntensity: Float get() = intensity.coerceIn(0.45f, 1.5f)
}

val LocalGlassSpec = staticCompositionLocalOf { GlassSpec() }

fun resolveGlassSpec(preferences: WorkspacePreferences): GlassSpec {
    val uiStyle = UiStyle.fromKey(preferences.uiStyle)
    val isFullLiquid = uiStyle == UiStyle.LIQUID_GLASS
    val enabled = isFullLiquid || preferences.frostedGlassWidgets
    val intensity = preferences.glassBlurIntensity.toFloat().coerceIn(0.45f, 1.5f)
    val blurDp = if (!enabled) 0.dp else (18f * intensity).dp
    return GlassSpec(
        enabled = enabled,
        intensity = intensity,
        blurRadiusDp = blurDp,
        isFullLiquidStyle = isFullLiquid,
    )
}

fun resolveGradientSpec(preferences: WorkspacePreferences): GradientSpec {
    val mode = GradientMode.fromKey(preferences.gradientMode)
    val direction = GradientDirection.fromKey(preferences.gradientDirection)
    val stops: List<Color> = when (mode) {
        GradientMode.NONE -> emptyList()
        GradientMode.DUAL -> {
            val preset = GradientPreset.fromKey(preferences.gradientPresetKey, preferTriple = false)
            if (preset.isTriple) preset.stops.take(2) else preset.stops
        }
        GradientMode.TRIPLE -> {
            val preset = GradientPreset.fromKey(preferences.gradientPresetKey, preferTriple = true)
            if (preset.isTriple) preset.stops else listOf(preset.stops[0], lerp(preset.stops[0], preset.stops[1], 0.5f), preset.stops[1])
        }
        GradientMode.CUSTOM -> {
            val c1 = parseHexColorOrNull(preferences.customGradientStop1Hex) ?: Color(0xFF4F46E5)
            val c2 = parseHexColorOrNull(preferences.customGradientStop2Hex) ?: Color(0xFF06B6D4)
            if (preferences.customGradientUseTriple) {
                val c3 = parseHexColorOrNull(preferences.customGradientStop3Hex) ?: Color(0xFFEC4899)
                listOf(c1, c2, c3)
            } else {
                listOf(c1, c2)
            }
        }
    }
    return GradientSpec(
        mode = mode,
        stops = stops,
        direction = direction,
        applyToBackdrop = preferences.gradientApplyBackdrop,
        applyToButtons = preferences.gradientApplyButtons,
    )
}

@Composable
fun GradientAppBackdrop(
    isDark: Boolean,
    gradientSpec: GradientSpec,
    baseBackground: Color,
    modifier: Modifier = Modifier,
) {
    if (!gradientSpec.showsBackdrop) return
    val rawStops = gradientSpec.stops
    val tintedStops = rawStops.mapIndexed { index, stop ->
        val strength = if (isDark) {
            when (index) {
                0 -> 0.28f
                1 -> 0.22f
                else -> 0.26f
            }
        } else {
            when (index) {
                0 -> 0.16f
                1 -> 0.12f
                else -> 0.15f
            }
        }
        lerp(baseBackground, stop, strength)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val brush = when (gradientSpec.direction) {
                GradientDirection.VERTICAL -> Brush.verticalGradient(tintedStops)
                GradientDirection.HORIZONTAL -> Brush.horizontalGradient(tintedStops)
                GradientDirection.DIAGONAL -> Brush.linearGradient(
                    colors = tintedStops,
                    start = Offset.Zero,
                    end = Offset(w, h),
                )
                GradientDirection.RADIAL -> Brush.radialGradient(
                    colors = tintedStops,
                    center = Offset(w * 0.24f, h * 0.18f),
                    radius = maxOf(w, h) * 0.95f,
                )
            }
            drawRect(brush = brush, size = size)
        }

        // GPU-blurred atmospheric accent blooms for water-glass refraction depth
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(32.dp, BlurredEdgeTreatment.Rectangle),
        ) {
            val w = size.width
            val h = size.height
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        rawStops.first().copy(alpha = if (isDark) 0.22f else 0.15f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.12f, h * 0.10f),
                    radius = maxOf(w, h) * 0.52f,
                ),
                size = size,
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        rawStops.last().copy(alpha = if (isDark) 0.20f else 0.14f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.88f, h * 0.85f),
                    radius = maxOf(w, h) * 0.56f,
                ),
                size = size,
            )
        }
    }
}

/**
 * Ambient water-light caustic backdrop rendered behind screens when Liquid Glass or
 * Frosted Glass Widgets are active, providing optical color & luminance behind translucent cards.
 */
@Composable
fun LiquidGlassBackdrop(
    isDark: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    subtleMode: Boolean = false,
) {
    val bloomScale = if (subtleMode) 0.72f else 1.0f

    Box(modifier = modifier.fillMaxSize()) {
        // Base atmospheric water gradient
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseColors = if (isDark) {
                listOf(
                    Color(0xFF040914),
                    lerp(Color(0xFF091529), accentColor, 0.14f * bloomScale),
                    Color(0xFF060C1A),
                )
            } else {
                listOf(
                    Color(0xFFE7F2FD),
                    lerp(Color(0xFFF4F8FE), accentColor, 0.06f * bloomScale),
                    Color(0xFFE4EFFA),
                )
            }
            drawRect(
                brush = Brush.verticalGradient(colors = baseColors),
                size = size,
            )
        }

        // GPU-blurred caustic light pools that softly refract through frosted cards above
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(30.dp, BlurredEdgeTreatment.Rectangle),
        ) {
            val w = size.width
            val h = size.height

            // Upper-left luminous glacier caustic pool
            drawRect(
                brush = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(
                            Color(0xFF38BDF8).copy(alpha = 0.26f * bloomScale),
                            accentColor.copy(alpha = 0.12f * bloomScale),
                            Color.Transparent,
                        )
                    } else {
                        listOf(
                            Color(0xFF7DD3FC).copy(alpha = 0.38f * bloomScale),
                            Color(0xFFBAE6FD).copy(alpha = 0.20f * bloomScale),
                            Color.Transparent,
                        )
                    },
                    center = Offset(w * 0.15f, h * 0.10f),
                    radius = w.coerceAtLeast(h) * 0.62f,
                ),
                size = size,
            )

            // Mid-right accent refraction orb
            drawRect(
                brush = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(
                            accentColor.copy(alpha = 0.24f * bloomScale),
                            Color(0xFF1D4ED8).copy(alpha = 0.10f * bloomScale),
                            Color.Transparent,
                        )
                    } else {
                        listOf(
                            accentColor.copy(alpha = 0.19f * bloomScale),
                            Color(0xFFE0F2FE).copy(alpha = 0.24f * bloomScale),
                            Color.Transparent,
                        )
                    },
                    center = Offset(w * 0.88f, h * 0.40f),
                    radius = w.coerceAtLeast(h) * 0.56f,
                ),
                size = size,
            )

            // Lower-left soft aqua bloom behind lower cards & floating dock
            drawRect(
                brush = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(
                            Color(0xFF22D3EE).copy(alpha = 0.18f * bloomScale),
                            Color(0xFF6366F1).copy(alpha = 0.10f * bloomScale),
                            Color.Transparent,
                        )
                    } else {
                        listOf(
                            Color(0xFFFFFFFF).copy(alpha = 0.64f * bloomScale),
                            Color(0xFF67E8F9).copy(alpha = 0.20f * bloomScale),
                            Color.Transparent,
                        )
                    },
                    center = Offset(w * 0.28f, h * 0.86f),
                    radius = w.coerceAtLeast(h) * 0.58f,
                ),
                size = size,
            )
        }
    }
}

/**
 * Multi-layer iOS-inspired Water Glass container with:
 * 1. GPU-blurred caustic light dispersion underlay (RenderEffect blur on API 31+)
 * 2. Translucent frosted ice/obsidian diffusion veil
 * 3. Top water-meniscus specular reflection + bottom caustic bounce
 * 4. Diagonal beveled specular highlight rim
 * 5. Razor-sharp unblurred foreground content
 */
@Composable
fun LiquidGlassContainer(
    shape: Shape,
    modifier: Modifier = Modifier,
    isDark: Boolean = LocalIsDarkTheme.current,
    tintColor: Color? = null,
    highlighted: Boolean = false,
    elevationShadow: Dp = 0.dp,
    blurRadius: Dp = LocalGlassSpec.current.blurRadiusDp,
    intensity: Float = LocalGlassSpec.current.clampedIntensity,
    content: @Composable () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val activeTint = tintColor ?: primary
    val safeBlur = blurRadius.coerceIn(0.dp, 32.dp)
    val frostStrength = (0.85f + 0.15f * intensity).coerceIn(0.75f, 1.15f)

    val topFill = when {
        tintColor != null -> lerp(
            if (isDark) Color(0xFF17273F) else Color.White,
            tintColor,
            if (isDark) 0.28f else 0.20f,
        ).copy(alpha = ((if (isDark) 0.54f else 0.68f) * frostStrength).coerceIn(0.35f, 0.88f))
        highlighted -> lerp(
            if (isDark) Color(0xFF1A2D49) else Color.White,
            primary,
            if (isDark) 0.22f else 0.13f,
        ).copy(alpha = ((if (isDark) 0.58f else 0.72f) * frostStrength).coerceIn(0.38f, 0.90f))
        isDark -> Color(0xFF15243A).copy(alpha = (0.52f * frostStrength).coerceIn(0.34f, 0.84f))
        else -> Color.White.copy(alpha = (0.68f * frostStrength).coerceIn(0.45f, 0.86f))
    }
    val bottomFill = when {
        tintColor != null -> lerp(
            if (isDark) Color(0xFF0C1526) else Color(0xFFF0F7FF),
            tintColor,
            if (isDark) 0.18f else 0.12f,
        ).copy(alpha = ((if (isDark) 0.40f else 0.46f) * frostStrength).coerceIn(0.26f, 0.76f))
        highlighted -> lerp(
            if (isDark) Color(0xFF0E1A2E) else Color(0xFFEFF6FF),
            primary,
            if (isDark) 0.14f else 0.08f,
        ).copy(alpha = ((if (isDark) 0.44f else 0.52f) * frostStrength).coerceIn(0.28f, 0.78f))
        isDark -> Color(0xFF0B1424).copy(alpha = (0.38f * frostStrength).coerceIn(0.24f, 0.72f))
        else -> Color(0xFFF1F7FE).copy(alpha = (0.46f * frostStrength).coerceIn(0.30f, 0.74f))
    }

    val specularRimBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (highlighted) 0.52f else 0.36f),
                if (highlighted) activeTint.copy(alpha = 0.48f) else Color(0xFF7DD3FC).copy(alpha = 0.24f),
                Color.White.copy(alpha = 0.08f),
                Color(0xFF38BDF8).copy(alpha = 0.22f),
            ),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                if (highlighted) activeTint.copy(alpha = 0.42f) else Color(0xFF7DD3FC).copy(alpha = 0.44f),
                Color.White.copy(alpha = 0.46f),
                Color.White.copy(alpha = 0.88f),
            ),
        )
    }

    val shadowModifier = if (elevationShadow > 0.dp) {
        Modifier.shadow(
            elevation = elevationShadow,
            shape = shape,
            ambientColor = if (isDark) Color.Black.copy(alpha = 0.65f) else Color(0xFF0F294A).copy(alpha = 0.14f),
            spotColor = if (isDark) Color.Black.copy(alpha = 0.65f) else Color(0xFF0F294A).copy(alpha = 0.14f),
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(shadowModifier)
            .clip(shape),
    ) {
        // Layer 1: GPU-blurred caustic dispersion underlay (isolated so foreground text stays crisp)
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(
                    if (safeBlur > 0.dp) {
                        Modifier.blur(safeBlur, BlurredEdgeTreatment.Rectangle)
                    } else {
                        Modifier
                    }
                )
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                if (isDark) Color.White.copy(alpha = 0.11f * intensity) else Color.White.copy(alpha = 0.58f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.14f, size.height * 0.12f),
                            radius = size.maxDimension * 0.62f,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                activeTint.copy(alpha = (if (isDark) 0.24f else 0.15f) * intensity.coerceAtMost(1.25f)),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.86f, size.height * 0.78f),
                            radius = size.maxDimension * 0.65f,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                tertiary.copy(alpha = (if (isDark) 0.14f else 0.10f) * intensity.coerceAtMost(1.25f)),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.45f, size.height * 0.95f),
                            radius = size.maxDimension * 0.52f,
                        ),
                    )
                },
        )

        // Layer 2 & 3: Translucent frost diffusion veil + top meniscus reflection + specular rim
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(listOf(topFill, bottomFill)))
                .drawBehind {
                    // Subtle diagonal crystal sheen
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.06f else 0.24f),
                                Color.Transparent,
                                Color.White.copy(alpha = if (isDark) 0.04f else 0.14f),
                            ),
                        ),
                    )
                    // Top water-meniscus reflection arc
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.11f else 0.46f),
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = size.height * 0.34f,
                        ),
                    )
                    // Bottom subtle caustic bounce
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                activeTint.copy(alpha = if (isDark) 0.07f else 0.05f),
                            ),
                            startY = size.height * 0.72f,
                            endY = size.height,
                        ),
                    )
                }
                .border(
                    width = if (highlighted) 1.4.dp else 1.15.dp,
                    brush = specularRimBrush,
                    shape = shape,
                ),
        )

        // Layer 4: Unblurred, crisp foreground content with explicit high-contrast contentColor
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

/**
 * Compact frosted translucent inner tile for nested dashboard widgets (KPIs, reply rows,
 * status tiles, credit counters). Automatically falls back cleanly when glass is off.
 */
@Composable
fun FrostedGlassTile(
    shape: Shape,
    modifier: Modifier = Modifier,
    tintColor: Color? = null,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val glassSpec = LocalGlassSpec.current
    val tokens = LocalDesignTokens.current
    val isDark = LocalIsDarkTheme.current

    if (!glassSpec.enabled && !tokens.isLiquidGlass) {
        val fallbackColor = when {
            tintColor != null -> tintColor.copy(alpha = if (isDark) 0.16f else 0.11f)
            highlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        }
        val fallbackBorder = when {
            highlighted -> BorderStroke(1.dp, (tintColor ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.38f))
            tokens.cardBorderWidth > 0.dp -> BorderStroke(tokens.cardBorderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            else -> null
        }
        if (onClick != null) {
            Surface(
                onClick = onClick,
                shape = shape,
                color = fallbackColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = fallbackBorder,
                modifier = modifier,
            ) {
                content()
            }
        } else {
            Surface(
                shape = shape,
                color = fallbackColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = fallbackBorder,
                modifier = modifier,
            ) {
                content()
            }
        }
        return
    }

    val topTint = when {
        tintColor != null -> lerp(
            if (isDark) Color(0xFF1A2942) else Color.White,
            tintColor,
            if (isDark) 0.28f else 0.18f,
        ).copy(alpha = if (isDark) 0.50f else 0.72f)
        highlighted -> lerp(
            if (isDark) Color(0xFF1A2C48) else Color.White,
            MaterialTheme.colorScheme.primary,
            if (isDark) 0.22f else 0.14f,
        ).copy(alpha = if (isDark) 0.54f else 0.76f)
        isDark -> Color(0xFF1A2840).copy(alpha = 0.44f)
        else -> Color.White.copy(alpha = 0.66f)
    }
    val bottomTint = when {
        tintColor != null -> lerp(
            if (isDark) Color(0xFF0E182B) else Color(0xFFF3F8FF),
            tintColor,
            if (isDark) 0.18f else 0.10f,
        ).copy(alpha = if (isDark) 0.36f else 0.48f)
        isDark -> Color(0xFF101B2F).copy(alpha = 0.34f)
        else -> Color(0xFFEEF6FF).copy(alpha = 0.44f)
    }
    val rimColor = tintColor ?: if (highlighted) MaterialTheme.colorScheme.primary else Color(0xFF7DD3FC)
    val rimBrush = if (isDark) {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (highlighted) 0.40f else 0.26f),
                rimColor.copy(alpha = if (highlighted || tintColor != null) 0.42f else 0.18f),
                Color.White.copy(alpha = 0.08f),
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.94f),
                rimColor.copy(alpha = if (highlighted || tintColor != null) 0.36f else 0.28f),
                Color.White.copy(alpha = 0.72f),
            )
        )
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topTint, bottomTint)))
            .border(width = if (highlighted) 1.15.dp else 0.85.dp, brush = rimBrush, shape = shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            ),
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            content()
        }
    }
}

/**
 * Style-aware native container that automatically switches between:
 * - iOS 26 Liquid / Water Glass translucent blurred frosted panes
 * - Material 3 borderless tonal containers
 * - Cupertino quiet grouped surfaces with 0.5dp hairlines
 * - Linear precision stepped layers
 * - Nothing high-contrast structural frames
 * - Editorial warm calm surfaces
 */
@Composable
fun RelayCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    containerColor: Color? = null,
    contentPadding: PaddingValues? = null,
    verticalSpacing: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val glassSpec = LocalGlassSpec.current
    val gradientSpec = LocalGradientSpec.current
    val isDark = LocalIsDarkTheme.current
    val padding = contentPadding ?: PaddingValues(tokens.cardPadding)

    if (tokens.isLiquidGlass || glassSpec.enabled) {
        val gradientTint = if (containerColor == null && gradientSpec.isActive) {
            gradientSpec.stops.firstOrNull()
        } else {
            containerColor
        }
        LiquidGlassContainer(
            shape = tokens.cardShape,
            modifier = modifier.fillMaxWidth(),
            isDark = isDark,
            tintColor = gradientTint,
            highlighted = highlighted,
            elevationShadow = if (isDark) 8.dp else 10.dp,
            blurRadius = glassSpec.blurRadiusDp,
            intensity = glassSpec.clampedIntensity,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(padding),
                verticalArrangement = Arrangement.spacedBy(verticalSpacing),
                content = content,
            )
        }
        return
    }

    val baseResolvedColor = containerColor ?: when {
        highlighted -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f)
        tokens.useTonalCards -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surface
    }
    val resolvedColor = if (gradientSpec.showsBackdrop) {
        baseResolvedColor.copy(alpha = if (isDark) 0.82f else 0.88f)
    } else {
        baseResolvedColor
    }
    val resolvedBorder = when {
        gradientSpec.showsBackdrop ->
            BorderStroke(
                width = if (highlighted) 1.35.dp else tokens.cardBorderWidth.coerceAtLeast(0.85.dp),
                brush = gradientSpec.toRimBrush(isDark),
            )
        highlighted && tokens.cardBorderWidth > 0.dp ->
            BorderStroke(tokens.cardBorderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        tokens.cardBorderWidth > 0.dp ->
            BorderStroke(tokens.cardBorderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.cardBorderAlpha))
        else -> null
    }

    Surface(
        shape = tokens.cardShape,
        color = resolvedColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = resolvedBorder,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            content = content,
        )
    }
}

@Composable
fun RelaySectionLabel(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val tokens = LocalDesignTokens.current
    val glassSpec = LocalGlassSpec.current
    val displayTitle = if (tokens.uppercaseSectionLabels) title.uppercase() else title
    val baseStyle = when {
        tokens.monoSectionLabels -> MaterialTheme.typography.labelSmall.copy(
            fontFamily = MonoFontFamily,
            letterSpacing = 1.1.sp,
            fontWeight = FontWeight.SemiBold,
        )
        tokens.uppercaseSectionLabels -> MaterialTheme.typography.labelMedium.copy(
            letterSpacing = 0.8.sp,
            fontWeight = FontWeight.SemiBold,
        )
        else -> MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.SemiBold,
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = displayTitle,
            style = baseStyle,
            color = if (tokens.style == UiStyle.MATERIAL_EXPRESSIVE || tokens.isLiquidGlass || glassSpec.enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        trailing?.invoke()
    }
}

@Composable
fun RelayPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val gradientSpec = LocalGradientSpec.current
    val useGrad = gradientSpec.usesButtonGradient && enabled
    val avgLuminance = if (useGrad) {
        gradientSpec.stops.map { it.luminance() }.average()
    } else 0.0
    val gradContentColor = if (avgLuminance > 0.56) Color(0xFF0F172A) else Color.White

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = tokens.buttonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (useGrad) Color.Transparent else MaterialTheme.colorScheme.primary,
            contentColor = if (useGrad) gradContentColor else MaterialTheme.colorScheme.onPrimary,
        ),
        border = if (tokens.isLiquidGlass || LocalGlassSpec.current.enabled) {
            BorderStroke(1.dp, Color.White.copy(alpha = if (LocalIsDarkTheme.current) 0.28f else 0.55f))
        } else {
            null
        },
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(
                if (useGrad) {
                    Modifier
                        .clip(tokens.buttonShape)
                        .background(gradientSpec.toBrush())
                } else {
                    Modifier
                }
            ),
    ) {
        content()
    }
}

@Composable
fun RelayTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val glassSpec = LocalGlassSpec.current
    val isDark = LocalIsDarkTheme.current
    val useFrosted = tokens.isLiquidGlass || glassSpec.enabled
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = tokens.buttonShape,
        colors = if (useFrosted) {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = if (isDark) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                } else {
                    Color.White.copy(alpha = 0.70f)
                },
                contentColor = MaterialTheme.colorScheme.primary,
            )
        } else {
            ButtonDefaults.filledTonalButtonColors()
        },
        border = if (useFrosted) {
            BorderStroke(
                width = 0.9.dp,
                color = if (isDark) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.88f),
            )
        } else {
            null
        },
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        content()
    }
}
