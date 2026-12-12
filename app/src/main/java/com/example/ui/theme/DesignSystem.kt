package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

/**
 * Style-aware native container that automatically switches between:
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
    verticalSpacing: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalDesignTokens.current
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
    val padding = contentPadding ?: PaddingValues(tokens.cardPadding)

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
            color = if (tokens.style == UiStyle.MATERIAL_EXPRESSIVE) {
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
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        content()
    }
}
