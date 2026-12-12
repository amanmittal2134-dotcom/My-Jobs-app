package com.example.ui.theme

import androidx.annotation.FontRes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

enum class AppFontStyle(
    val key: String,
    val label: String,
    val category: String,
    @FontRes val fontRes: Int,
) {
    PLUS_JAKARTA_SANS(
        key = "PLUS_JAKARTA_SANS",
        label = "Plus Jakarta Sans",
        category = "Modern Sans",
        fontRes = R.font.plus_jakarta_sans,
    ),
    SPACE_GROTESK(
        key = "SPACE_GROTESK",
        label = "Space Grotesk",
        category = "Editorial Tech",
        fontRes = R.font.space_grotesk,
    ),
    INTER(
        key = "INTER",
        label = "Inter",
        category = "Crisp UI",
        fontRes = R.font.inter,
    ),
    OUTFIT(
        key = "OUTFIT",
        label = "Outfit",
        category = "Clean Geometric",
        fontRes = R.font.outfit,
    ),
    DM_SANS(
        key = "DM_SANS",
        label = "DM Sans",
        category = "Minimal Swiss",
        fontRes = R.font.dm_sans,
    ),
    MANROPE(
        key = "MANROPE",
        label = "Manrope",
        category = "Sharp Sans",
        fontRes = R.font.manrope,
    ),
    NUNITO(
        key = "NUNITO",
        label = "Nunito",
        category = "Soft Rounded",
        fontRes = R.font.nunito,
    ),
    POPPINS(
        key = "POPPINS",
        label = "Poppins",
        category = "Bold Geometric",
        fontRes = R.font.poppins,
    ),
    MERRIWEATHER(
        key = "MERRIWEATHER",
        label = "Merriweather",
        category = "Classic Serif",
        fontRes = R.font.merriweather,
    ),
    JETBRAINS_MONO(
        key = "JETBRAINS_MONO",
        label = "JetBrains Mono",
        category = "Developer Mono",
        fontRes = R.font.jetbrains_mono,
    );

    val fontFamily: FontFamily = FontFamily(
        Font(fontRes, FontWeight.Normal),
        Font(fontRes, FontWeight.Medium),
        Font(fontRes, FontWeight.SemiBold),
        Font(fontRes, FontWeight.Bold),
    )

    companion object {
        fun fromKey(key: String?): AppFontStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: PLUS_JAKARTA_SANS
    }
}

val DisplayFontFamily: FontFamily get() = AppFontStyle.SPACE_GROTESK.fontFamily
val BodyFontFamily: FontFamily get() = AppFontStyle.PLUS_JAKARTA_SANS.fontFamily
val MonoFontFamily: FontFamily get() = AppFontStyle.JETBRAINS_MONO.fontFamily

fun buildRelayDeskTypography(
    fontStyle: AppFontStyle = AppFontStyle.PLUS_JAKARTA_SANS,
    fontScale: Float = 1.0f,
): Typography {
    val scale = fontScale.coerceIn(0.85f, 1.30f)
    val selected = fontStyle.fontFamily
    val mono = MonoFontFamily

    return Typography(
        displaySmall = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.Bold,
            fontSize = (32f * scale).sp,
            lineHeight = (38f * scale).sp,
            letterSpacing = (-0.4).sp,
        ),
        headlineLarge = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.Bold,
            fontSize = (26f * scale).sp,
            lineHeight = (32f * scale).sp,
            letterSpacing = (-0.3).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.SemiBold,
            fontSize = (22f * scale).sp,
            lineHeight = (28f * scale).sp,
            letterSpacing = (-0.2).sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.SemiBold,
            fontSize = (18f * scale).sp,
            lineHeight = (24f * scale).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.SemiBold,
            fontSize = (18f * scale).sp,
            lineHeight = (24f * scale).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.SemiBold,
            fontSize = (15f * scale).sp,
            lineHeight = (22f * scale).sp,
        ),
        titleSmall = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.SemiBold,
            fontSize = (13f * scale).sp,
            lineHeight = (18f * scale).sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.Normal,
            fontSize = (15f * scale).sp,
            lineHeight = (22f * scale).sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.Normal,
            fontSize = (13f * scale).sp,
            lineHeight = (20f * scale).sp,
        ),
        bodySmall = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.Normal,
            fontSize = (12f * scale).sp,
            lineHeight = (16f * scale).sp,
        ),
        labelLarge = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.SemiBold,
            fontSize = (13f * scale).sp,
            lineHeight = (18f * scale).sp,
        ),
        labelMedium = TextStyle(
            fontFamily = selected,
            fontWeight = FontWeight.Medium,
            fontSize = (11f * scale).sp,
            lineHeight = (16f * scale).sp,
            letterSpacing = 0.25.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = mono,
            fontWeight = FontWeight.Medium,
            fontSize = (10f * scale).sp,
            lineHeight = (14f * scale).sp,
            letterSpacing = 0.35.sp,
        ),
    )
}

val RelayDeskTypography: Typography = buildRelayDeskTypography()
