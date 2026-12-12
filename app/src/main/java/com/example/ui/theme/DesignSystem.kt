package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
        cardPadding = 18.dp,
        sectionSpacing = 14.dp,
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
        cardPadding = 18.dp,
        sectionSpacing = 14.dp,
        uppercaseSectionLabels = false,
        monoSectionLabels = false,
        navBarTopBorder = false,
        isLiquidGlass = true,
    )
    UiStyle.CUPERTINO_MINIMAL -> RelayDeskDesignTokens(
        style = style,
        cardShape = RoundedCornerShape(14.dp),
        innerTileShape = RoundedCornerShape(10.dp),
        buttonShape = RoundedCornerShape(12.dp),
        chipShape = RoundedCornerShape(10.dp),
        cardBorderWidth = 0.5.dp,
        cardBorderAlpha = 0.55f,
        useTonalCards = false,
        cardPadding = 16.dp,
        sectionSpacing = 14.dp,
        uppercaseSectionLabels = true,
        monoSectionLabels = false,
        navBarTopBorder = true,
    )
    UiStyle.LINEAR_CRAFT -> RelayDeskDesignTokens(
        style = style,
        cardShape = RoundedCornerShape(10.dp),
        innerTileShape = RoundedCornerShape(8.dp),
        buttonShape = RoundedCornerShape(8.dp),
        chipShape = RoundedCornerShape(6.dp),
        cardBorderWidth = 0.75.dp,
        cardBorderAlpha = 0.85f,
        useTonalCards = false,
        cardPadding = 15.dp,
        sectionSpacing = 12.dp,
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
        cardPadding = 16.dp,
        sectionSpacing = 12.dp,
        uppercaseSectionLabels = true,
        monoSectionLabels = true,
        navBarTopBorder = true,
    )
    UiStyle.EDITORIAL_PAPER -> RelayDeskDesignTokens(
        style = style,
        cardShape = RoundedCornerShape(18.dp),
        innerTileShape = RoundedCornerShape(12.dp),
        buttonShape = RoundedCornerShape(14.dp),
        chipShape = RoundedCornerShape(12.dp),
        cardBorderWidth = 0.dp,
        cardBorderAlpha = 0f,
        useTonalCards = true,
        cardPadding = 18.dp,
        sectionSpacing = 16.dp,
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

/**
 * Ambient water-light caustic backdrop rendered behind all screens when Liquid Glass (iOS 26)
 * is active, giving translucent glass panes real optical depth in both Light and Dark mode.
 */
@Composable
fun LiquidGlassBackdrop(
    isDark: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Base atmospheric water gradient
        val baseColors = if (isDark) {
            listOf(
                Color(0xFF040914),
                lerp(Color(0xFF081427), accentColor, 0.14f),
                Color(0xFF060C1A),
            )
        } else {
            listOf(
                Color(0xFFE7F2FD),
                lerp(Color(0xFFF3F8FF), accentColor, 0.06f),
                Color(0xFFE2EEFA),
            )
        }
        drawRect(
            brush = Brush.verticalGradient(colors = baseColors),
            size = size,
        )

        // Upper-left luminous water caustic pool
        drawRect(
            brush = Brush.radialGradient(
                colors = if (isDark) {
                    listOf(
                        Color(0xFF38BDF8).copy(alpha = 0.24f),
                        accentColor.copy(alpha = 0.10f),
                        Color.Transparent,
                    )
                } else {
                    listOf(
                        Color(0xFF7DD3FC).copy(alpha = 0.34f),
                        Color(0xFFBAE6FD).copy(alpha = 0.16f),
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
                        accentColor.copy(alpha = 0.22f),
                        Color(0xFF1D4ED8).copy(alpha = 0.08f),
                        Color.Transparent,
                    )
                } else {
                    listOf(
                        accentColor.copy(alpha = 0.17f),
                        Color(0xFFE0F2FE).copy(alpha = 0.22f),
                        Color.Transparent,
                    )
                },
                center = Offset(w * 0.88f, h * 0.42f),
                radius = w.coerceAtLeast(h) * 0.56f,
            ),
            size = size,
        )

        // Lower-left soft glacier/aqua bloom for the floating glass dock
        drawRect(
            brush = Brush.radialGradient(
                colors = if (isDark) {
                    listOf(
                        Color(0xFF22D3EE).copy(alpha = 0.16f),
                        Color(0xFF6366F1).copy(alpha = 0.08f),
                        Color.Transparent,
                    )
                } else {
                    listOf(
                        Color(0xFFFFFFFF).copy(alpha = 0.62f),
                        Color(0xFF67E8F9).copy(alpha = 0.16f),
                        Color.Transparent,
                    )
                },
                center = Offset(w * 0.28f, h * 0.88f),
                radius = w.coerceAtLeast(h) * 0.58f,
            ),
            size = size,
        )
    }
}

/**
 * Reusable refractive iOS Liquid Glass container with translucent frost fill,
 * soft top-edge internal sheen, and diagonal specular highlight rim.
 */
@Composable
fun LiquidGlassContainer(
    shape: Shape,
    modifier: Modifier = Modifier,
    isDark: Boolean = LocalIsDarkTheme.current,
    tintColor: Color? = null,
    highlighted: Boolean = false,
    elevationShadow: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val topFill = when {
        tintColor != null -> lerp(
            if (isDark) Color(0xFF1B2B44) else Color.White,
            tintColor,
            if (isDark) 0.30f else 0.22f,
        ).copy(alpha = if (isDark) 0.58f else 0.72f)
        highlighted -> lerp(
            if (isDark) Color(0xFF1C2D4A) else Color.White,
            primary,
            if (isDark) 0.24f else 0.14f,
        ).copy(alpha = if (isDark) 0.62f else 0.76f)
        isDark -> Color(0xFF1A2840).copy(alpha = 0.56f)
        else -> Color.White.copy(alpha = 0.72f)
    }
    val bottomFill = when {
        tintColor != null -> lerp(
            if (isDark) Color(0xFF0E1728) else Color(0xFFF0F7FF),
            tintColor,
            if (isDark) 0.20f else 0.14f,
        ).copy(alpha = if (isDark) 0.42f else 0.48f)
        highlighted -> lerp(
            if (isDark) Color(0xFF101C32) else Color(0xFFEFF6FF),
            primary,
            if (isDark) 0.15f else 0.08f,
        ).copy(alpha = if (isDark) 0.46f else 0.54f)
        isDark -> Color(0xFF0D1627).copy(alpha = 0.38f)
        else -> Color(0xFFF2F8FF).copy(alpha = 0.46f)
    }

    val specularRimBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (highlighted) 0.48f else 0.34f),
                if (highlighted) primary.copy(alpha = 0.45f) else Color(0xFF7DD3FC).copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f),
                Color(0xFF38BDF8).copy(alpha = 0.18f),
            ),
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                if (highlighted) primary.copy(alpha = 0.42f) else Color(0xFF7DD3FC).copy(alpha = 0.42f),
                Color.White.copy(alpha = 0.42f),
                Color.White.copy(alpha = 0.85f),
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
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topFill, bottomFill)))
            .drawBehind {
                // Subtle upper water-meniscus reflection gleam
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.09f else 0.42f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = size.height * 0.38f,
                    ),
                )
            }
            .border(
                width = if (highlighted) 1.35.dp else 1.1.dp,
                brush = specularRimBrush,
                shape = shape,
            ),
    ) {
        content()
    }
}

/**
 * Style-aware native container that automatically switches between:
 * - Material 3 borderless tonal containers
 * - iOS 26 Liquid Glass translucent specular water-glass panes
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
    verticalSpacing: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalDesignTokens.current
    val padding = contentPadding ?: PaddingValues(tokens.cardPadding)

    if (tokens.isLiquidGlass) {
        LiquidGlassContainer(
            shape = tokens.cardShape,
            modifier = modifier.fillMaxWidth(),
            tintColor = containerColor,
            highlighted = highlighted,
            elevationShadow = if (LocalIsDarkTheme.current) 6.dp else 8.dp,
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

    val resolvedColor = containerColor ?: when {
        highlighted -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        tokens.useTonalCards -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surface
    }
    val resolvedBorder = when {
        highlighted && tokens.cardBorderWidth > 0.dp ->
            BorderStroke(tokens.cardBorderWidth, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        tokens.cardBorderWidth > 0.dp ->
            BorderStroke(tokens.cardBorderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.cardBorderAlpha))
        else -> null
    }

    Surface(
        shape = tokens.cardShape,
        color = resolvedColor,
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
            color = if (tokens.style == UiStyle.MATERIAL_EXPRESSIVE || tokens.isLiquidGlass) {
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
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = tokens.buttonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        border = if (tokens.isLiquidGlass) {
            BorderStroke(1.dp, Color.White.copy(alpha = if (LocalIsDarkTheme.current) 0.28f else 0.55f))
        } else {
            null
        },
        modifier = modifier.heightIn(min = 48.dp),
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
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = tokens.buttonShape,
        border = if (tokens.isLiquidGlass) {
            BorderStroke(1.dp, Color.White.copy(alpha = if (LocalIsDarkTheme.current) 0.22f else 0.72f))
        } else {
            null
        },
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        content()
    }
}
