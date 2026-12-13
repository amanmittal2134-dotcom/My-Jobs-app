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

// Warm Editorial Palette overrides used by Theme.kt
val WarmLightBackground = Color(0xFFFAF6F0)
val WarmLightSurface = Color(0xFFFFFDF9)
val WarmLightOutlineVariant = Color(0xFFE8DFD3)

val WarmDarkBackground = Color(0xFF120F0C)
val WarmDarkSurface = Color(0xFF1B1612)
val WarmDarkOutlineVariant = Color(0xFF2C241E)

// Semantic Status Colors
val SemanticSuccess = Color(0xFF10B981)
val SemanticWarning = Color(0xFFF59E0B)
val SemanticDanger = Color(0xFFEF4444)
val SemanticInfo = Color(0xFF3B82F6)

enum class GradientMode(
    val key: String,
    val label: String,
    val subtitle: String,
) {
    NONE("NONE", "Solid", "Standard solid accent"),
    DUAL("DUAL", "Dual", "2-stop harmonic blend"),
    TRIPLE("TRIPLE", "Triple", "3-stop multi-color flow"),
    CUSTOM("CUSTOM", "Custom", "Build your own 2 or 3 stops");

    companion object {
        fun fromKey(key: String?): GradientMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: NONE
    }
}

enum class GradientDirection(
    val key: String,
    val label: String,
) {
    VERTICAL("VERTICAL", "Top → Bottom"),
    HORIZONTAL("HORIZONTAL", "Left → Right"),
    DIAGONAL("DIAGONAL", "Diagonal ↘"),
    RADIAL("RADIAL", "Radial Glow");

    companion object {
        fun fromKey(key: String?): GradientDirection =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DIAGONAL
    }
}

enum class GradientPreset(
    val key: String,
    val label: String,
    val isTriple: Boolean,
    val stops: List<Color>,
) {
    // Dual (2-Stop) Gradients
    OCEAN_INDIGO(
        key = "OCEAN_INDIGO",
        label = "Ocean Indigo",
        isTriple = false,
        stops = listOf(Color(0xFF4F46E5), Color(0xFF06B6D4)),
    ),
    SUNSET_CORAL(
        key = "SUNSET_CORAL",
        label = "Sunset Coral",
        isTriple = false,
        stops = listOf(Color(0xFFF97316), Color(0xFFEC4899)),
    ),
    AURORA_MINT(
        key = "AURORA_MINT",
        label = "Aurora Mint",
        isTriple = false,
        stops = listOf(Color(0xFF10B981), Color(0xFF3B82F6)),
    ),
    ROYAL_VIOLET(
        key = "ROYAL_VIOLET",
        label = "Royal Violet",
        isTriple = false,
        stops = listOf(Color(0xFF7C3AED), Color(0xFF2563EB)),
    ),
    ROSE_EMBER(
        key = "ROSE_EMBER",
        label = "Rose Ember",
        isTriple = false,
        stops = listOf(Color(0xFFE11D48), Color(0xFFF59E0B)),
    ),
    ARCTIC_SLATE(
        key = "ARCTIC_SLATE",
        label = "Arctic Slate",
        isTriple = false,
        stops = listOf(Color(0xFF334155), Color(0xFF0891B2)),
    ),

    // Triple (3-Stop) Gradients
    PRISM_DUSK(
        key = "PRISM_DUSK",
        label = "Prism Dusk",
        isTriple = true,
        stops = listOf(Color(0xFF6366F1), Color(0xFFEC4899), Color(0xFFF59E0B)),
    ),
    NORDIC_AURORA(
        key = "NORDIC_AURORA",
        label = "Nordic Aurora",
        isTriple = true,
        stops = listOf(Color(0xFF0EA5E9), Color(0xFF10B981), Color(0xFF6366F1)),
    ),
    NEON_PULSE(
        key = "NEON_PULSE",
        label = "Neon Pulse",
        isTriple = true,
        stops = listOf(Color(0xFF2563EB), Color(0xFF7C3AED), Color(0xFF06B6D4)),
    ),
    SOLAR_FLARE(
        key = "SOLAR_FLARE",
        label = "Solar Flare",
        isTriple = true,
        stops = listOf(Color(0xFFEF4444), Color(0xFFF59E0B), Color(0xFFEC4899)),
    ),
    JADE_LAGOON(
        key = "JADE_LAGOON",
        label = "Jade Lagoon",
        isTriple = true,
        stops = listOf(Color(0xFF059669), Color(0xFF14B8A6), Color(0xFF38BDF8)),
    ),
    SAKURA_SKY(
        key = "SAKURA_SKY",
        label = "Sakura Sky",
        isTriple = true,
        stops = listOf(Color(0xFFEC4899), Color(0xFF8B5CF6), Color(0xFF3B82F6)),
    );

    companion object {
        val dualPresets: List<GradientPreset> get() = entries.filter { !it.isTriple }
        val triplePresets: List<GradientPreset> get() = entries.filter { it.isTriple }

        fun fromKey(key: String?, preferTriple: Boolean = false): GradientPreset {
            val found = entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
            if (found != null) return found
            return if (preferTriple) PRISM_DUSK else OCEAN_INDIGO
        }
    }
}

val CUSTOM_GRADIENT_SWATCHES = listOf(
    Color(0xFF4F46E5),
    Color(0xFF2563EB),
    Color(0xFF06B6D4),
    Color(0xFF10B981),
    Color(0xFF84CC16),
    Color(0xFFF59E0B),
    Color(0xFFF97316),
    Color(0xFFEF4444),
    Color(0xFFE11D48),
    Color(0xFFEC4899),
    Color(0xFF8B5CF6),
    Color(0xFF334155),
)

fun parseHexColorOrNull(rawHex: String): Color? {
    val clean = rawHex.trim().removePrefix("#").uppercase()
    if (clean.length != 6 && clean.length != 8) return null
    val parsed = clean.toLongOrNull(16) ?: return null
    val argb = if (clean.length == 6) (0xFF000000L or parsed) else parsed
    return Color(argb.toInt())
}

fun colorToHexString(color: Color): String {
    val r = (color.red * 255f).toInt().coerceIn(0, 255)
    val g = (color.green * 255f).toInt().coerceIn(0, 255)
    val b = (color.blue * 255f).toInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(r, g, b)
}

fun hslToComposeColor(hue: Float, saturation: Float, lightness: Float): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val l = lightness.coerceIn(0f, 1f)
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

fun composeColorToHsl(color: Color): Triple<Float, Float, Float> {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val l = (max + min) / 2f
    val s = if (delta < 0.0001f) 0f else delta / (1f - kotlin.math.abs(2f * l - 1f))
    val h = when {
        delta < 0.0001f -> 0f
        max == r -> 60f * (((g - b) / delta) % 6f)
        max == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    return Triple(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

