package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class AccentOption(
    val key: String,
    val label: String,
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkContainer: Color,
    val darkOnContainer: Color,
) {
    INDIGO(
        key = "INDIGO",
        label = "Indigo",
        lightPrimary = Color(0xFF4F46E5),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightContainer = Color(0xFFE0E7FF),
        lightOnContainer = Color(0xFF1E1B4B),
        darkPrimary = Color(0xFF818CF8),
        darkOnPrimary = Color(0xFF1E1B4B),
        darkContainer = Color(0xFF312E81),
        darkOnContainer = Color(0xFFE0E7FF),
    ),
    EMERALD(
        key = "EMERALD",
        label = "Emerald",
        lightPrimary = Color(0xFF059669),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightContainer = Color(0xFFD1FAE5),
        lightOnContainer = Color(0xFF064E3B),
        darkPrimary = Color(0xFF34D399),
        darkOnPrimary = Color(0xFF022C22),
        darkContainer = Color(0xFF065F46),
        darkOnContainer = Color(0xFFD1FAE5),
    ),
    BLUE(
        key = "BLUE",
        label = "Blue",
        lightPrimary = Color(0xFF2563EB),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightContainer = Color(0xFFDBEAFE),
        lightOnContainer = Color(0xFF1E3A8A),
        darkPrimary = Color(0xFF60A5FA),
        darkOnPrimary = Color(0xFF0F172A),
        darkContainer = Color(0xFF1E40AF),
        darkOnContainer = Color(0xFFDBEAFE),
    ),
    AMBER(
        key = "AMBER",
        label = "Amber",
        lightPrimary = Color(0xFFD97706),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightContainer = Color(0xFFFEF3C7),
        lightOnContainer = Color(0xFF78350F),
        darkPrimary = Color(0xFFFBBF24),
        darkOnPrimary = Color(0xFF451A03),
        darkContainer = Color(0xFF78350F),
        darkOnContainer = Color(0xFFFEF3C7),
    ),
    ROSE(
        key = "ROSE",
        label = "Rose",
        lightPrimary = Color(0xFFE11D48),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightContainer = Color(0xFFFFE4E6),
        lightOnContainer = Color(0xFF881337),
        darkPrimary = Color(0xFFFB7185),
        darkOnPrimary = Color(0xFF4C0519),
        darkContainer = Color(0xFF881337),
        darkOnContainer = Color(0xFFFFE4E6),
    ),
    VIOLET(
        key = "VIOLET",
        label = "Violet",
        lightPrimary = Color(0xFF7C3AED),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightContainer = Color(0xFFEDE9FE),
        lightOnContainer = Color(0xFF3B0764),
        darkPrimary = Color(0xFFA78BFA),
        darkOnPrimary = Color(0xFF2E1065),
        darkContainer = Color(0xFF5B21B6),
        darkOnContainer = Color(0xFFEDE9FE),
    ),
    TEAL(
        key = "TEAL",
        label = "Teal",
        lightPrimary = Color(0xFF0D9488),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightContainer = Color(0xFFCCFBF1),
        lightOnContainer = Color(0xFF134E4A),
        darkPrimary = Color(0xFF2DD4BF),
        darkOnPrimary = Color(0xFF042F2E),
        darkContainer = Color(0xFF115E59),
        darkOnContainer = Color(0xFFCCFBF1),
    ),
    CORAL(
        key = "CORAL",
        label = "Coral",
        lightPrimary = Color(0xFFEA580C),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightContainer = Color(0xFFFFEDD5),
        lightOnContainer = Color(0xFF7C2D12),
        darkPrimary = Color(0xFFFB923C),
        darkOnPrimary = Color(0xFF431407),
        darkContainer = Color(0xFF9A3412),
        darkOnContainer = Color(0xFFFFEDD5),
    ),
    CYAN(
        key = "CYAN",
        label = "Cyan",
        lightPrimary = Color(0xFF0891B2),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightContainer = Color(0xFFCFFAFE),
        lightOnContainer = Color(0xFF164E63),
        darkPrimary = Color(0xFF22D3EE),
        darkOnPrimary = Color(0xFF083344),
        darkContainer = Color(0xFF155E75),
        darkOnContainer = Color(0xFFCFFAFE),
    ),
    SLATE(
        key = "SLATE",
        label = "Graphite",
        lightPrimary = Color(0xFF334155),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightContainer = Color(0xFFE2E8F0),
        lightOnContainer = Color(0xFF0F172A),
        darkPrimary = Color(0xFFCBD5E1),
        darkOnPrimary = Color(0xFF0F172A),
        darkContainer = Color(0xFF334155),
        darkOnContainer = Color(0xFFF1F5F9),
    );

    companion object {
        fun fromKey(key: String?): AccentOption =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: INDIGO
    }
}

enum class SurfaceStyle(
    val key: String,
    val label: String,
    val description: String,
) {
    DEFAULT("DEFAULT", "Crisp Slate", "Balanced neutral surfaces"),
    AMOLED("AMOLED", "Pure Contrast", "True black dark & pure white light"),
    WARM("WARM", "Warm Editorial", "Warm paper & espresso tones"),
    TINTED("TINTED", "Accent Wash", "Subtle tint matched to your accent");

    companion object {
        fun fromKey(key: String?): SurfaceStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DEFAULT
    }
}

// Crisp Editorial Swiss Neutral Palette (Default)
val LightBackground = Color(0xFFF8FAFC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF1F5F9)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF475569)
val LightOutline = Color(0xFFCBD5E1)
val LightOutlineVariant = Color(0xFFE2E8F0)

val DarkBackground = Color(0xFF090E1A)
val DarkSurface = Color(0xFF111827)
val DarkSurfaceVariant = Color(0xFF1E293B)
val DarkOnSurface = Color(0xFFF8FAFC)
val DarkOnSurfaceVariant = Color(0xFF94A3B8)
val DarkOutline = Color(0xFF334155)
val DarkOutlineVariant = Color(0xFF1E293B)

// Warm Editorial Palette
val WarmLightBackground = Color(0xFFFAF6F0)
val WarmLightSurface = Color(0xFFFFFDF9)
val WarmLightSurfaceVariant = Color(0xFFF3ECE2)
val WarmLightOnSurface = Color(0xFF1F1A14)
val WarmLightOnSurfaceVariant = Color(0xFF62574A)
val WarmLightOutline = Color(0xFFD6C9B8)
val WarmLightOutlineVariant = Color(0xFFE8DFD3)

val WarmDarkBackground = Color(0xFF120F0C)
val WarmDarkSurface = Color(0xFF1B1612)
val WarmDarkSurfaceVariant = Color(0xFF28211B)
val WarmDarkOnSurface = Color(0xFFFAF5EE)
val WarmDarkOnSurfaceVariant = Color(0xFFB7A99A)
val WarmDarkOutline = Color(0xFF473B31)
val WarmDarkOutlineVariant = Color(0xFF2C241E)

// Semantic Status Colors
val SemanticSuccess = Color(0xFF10B981)
val SemanticSuccessBgLight = Color(0xFFECFDF5)
val SemanticSuccessBgDark = Color(0xFF064E3B)

val SemanticWarning = Color(0xFFF59E0B)
val SemanticWarningBgLight = Color(0xFFFFFBEB)
val SemanticWarningBgDark = Color(0xFF78350F)

val SemanticDanger = Color(0xFFEF4444)
val SemanticDangerBgLight = Color(0xFFFEF2F2)
val SemanticDangerBgDark = Color(0xFF7F1D1D)

val SemanticInfo = Color(0xFF3B82F6)
val SemanticInfoBgLight = Color(0xFFEFF6FF)
val SemanticInfoBgDark = Color(0xFF1E3A8A)
