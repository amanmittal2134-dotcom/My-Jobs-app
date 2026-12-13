package com.example.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.security.findActivity

private fun buildColorScheme(
    darkTheme: Boolean,
    accent: AccentOption,
    uiStyle: UiStyle,
    surfaceStyle: SurfaceStyle,
): ColorScheme {
    // 1. Style-native base palettes (avoiding generic dark-navy AI slop)
    val baseBg: Color
    val baseSurf: Color
    val baseSurfVar: Color
    val baseOnSurf: Color
    val baseOnSurfVar: Color
    val baseCLowest: Color
    val baseCLow: Color
    val baseCMid: Color
    val baseCHigh: Color
    val baseCHighest: Color
    val baseOutline: Color
    val baseOutlineVar: Color

    if (darkTheme) {
        when (uiStyle) {
            UiStyle.MATERIAL_EXPRESSIVE -> {
                // Authentic Google Pixel / M3 neutral-tonal dark surface ramp
                baseBg = Color(0xFF121316)
                baseSurf = Color(0xFF121316)
                baseSurfVar = Color(0xFF282A2F)
                baseOnSurf = Color(0xFFE3E2E6)
                baseOnSurfVar = Color(0xFFA8ABB3)
                baseCLowest = Color(0xFF0D0E11)
                baseCLow = Color(0xFF1A1C20)
                baseCMid = Color(0xFF1E2025)
                baseCHigh = Color(0xFF282B31)
                baseCHighest = Color(0xFF33363D)
                baseOutline = Color(0xFF474A52)
                baseOutlineVar = Color(0xFF2E3138)
            }
            UiStyle.LIQUID_GLASS -> {
                // Deep oceanic dark glass with crisp luminous ink
                baseBg = Color(0xFF060B16)
                baseSurf = Color(0xFF121D30)
                baseSurfVar = Color(0xFF1D2C45)
                baseOnSurf = Color(0xFFF3F8FF)
                baseOnSurfVar = Color(0xFFA7BCD6)
                baseCLowest = Color(0xFF050A14)
                baseCLow = Color(0xFF111C2F)
                baseCMid = Color(0xFF17253D)
                baseCHigh = Color(0xFF1F314F)
                baseCHighest = Color(0xFF283E63)
                baseOutline = Color(0xFF47638A)
                baseOutlineVar = Color(0xFF2B4163)
            }
            UiStyle.CUPERTINO_MINIMAL -> {
                // Pure iOS dark grouped palette
                baseBg = Color(0xFF000000)
                baseSurf = Color(0xFF1C1C1E)
                baseSurfVar = Color(0xFF2C2C2E)
                baseOnSurf = Color(0xFFFFFFFF)
                baseOnSurfVar = Color(0xFF98989F)
                baseCLowest = Color(0xFF000000)
                baseCLow = Color(0xFF1C1C1E)
                baseCMid = Color(0xFF242426)
                baseCHigh = Color(0xFF2C2C2E)
                baseCHighest = Color(0xFF3A3A3C)
                baseOutline = Color(0xFF48484A)
                baseOutlineVar = Color(0xFF38383A)
            }
            UiStyle.LINEAR_CRAFT -> {
                // Refined Linear / Raycast neutral dark zinc
                baseBg = Color(0xFF0C0D10)
                baseSurf = Color(0xFF14161B)
                baseSurfVar = Color(0xFF1D2027)
                baseOnSurf = Color(0xFFF3F4F6)
                baseOnSurfVar = Color(0xFF9CA3AF)
                baseCLowest = Color(0xFF090A0C)
                baseCLow = Color(0xFF14161B)
                baseCMid = Color(0xFF1A1D24)
                baseCHigh = Color(0xFF22262F)
                baseCHighest = Color(0xFF2B303B)
                baseOutline = Color(0xFF373C49)
                baseOutlineVar = Color(0xFF242833)
            }
            UiStyle.NOTHING_MONO -> {
                // Stark Nothing OS / Teenage Engineering pure black
                baseBg = Color(0xFF000000)
                baseSurf = Color(0xFF0A0A0A)
                baseSurfVar = Color(0xFF171717)
                baseOnSurf = Color(0xFFFAFAFA)
                baseOnSurfVar = Color(0xFFA3A3A3)
                baseCLowest = Color(0xFF000000)
                baseCLow = Color(0xFF0F0F0F)
                baseCMid = Color(0xFF171717)
                baseCHigh = Color(0xFF202020)
                baseCHighest = Color(0xFF2B2B2B)
                baseOutline = Color(0xFF525252)
                baseOutlineVar = Color(0xFF333333)
            }
            UiStyle.EDITORIAL_PAPER -> {
                // Warm charcoal & espresso editorial dark
                baseBg = Color(0xFF161412)
                baseSurf = Color(0xFF161412)
                baseSurfVar = Color(0xFF2B2622)
                baseOnSurf = Color(0xFFF5F0E8)
                baseOnSurfVar = Color(0xFFB5ACA0)
                baseCLowest = Color(0xFF100E0C)
                baseCLow = Color(0xFF1F1C19)
                baseCMid = Color(0xFF25211D)
                baseCHigh = Color(0xFF2E2924)
                baseCHighest = Color(0xFF3A342E)
                baseOutline = Color(0xFF504840)
                baseOutlineVar = Color(0xFF342E28)
            }
        }
    } else {
        when (uiStyle) {
            UiStyle.MATERIAL_EXPRESSIVE -> {
                // Authentic Google Material 3 clean light tonal ramp
                baseBg = Color(0xFFFBFBFD)
                baseSurf = Color(0xFFFBFBFD)
                baseSurfVar = Color(0xFFE7EAF1)
                baseOnSurf = Color(0xFF1A1C1E)
                baseOnSurfVar = Color(0xFF565B64)
                baseCLowest = Color(0xFFFFFFFF)
                baseCLow = Color(0xFFF2F4F8)
                baseCMid = Color(0xFFECEFF5)
                baseCHigh = Color(0xFFE5E9F0)
                baseCHighest = Color(0xFFDDE2EB)
                baseOutline = Color(0xFF747880)
                baseOutlineVar = Color(0xFFDCE0E8)
            }
            UiStyle.LIQUID_GLASS -> {
                // Crystal glacier light water-glass ramp with sharp dark ink
                baseBg = Color(0xFFEAF3FD)
                baseSurf = Color(0xFFF6FAFF)
                baseSurfVar = Color(0xFFDCEAF9)
                baseOnSurf = Color(0xFF0C1524)
                baseOnSurfVar = Color(0xFF475B75)
                baseCLowest = Color(0xFFFFFFFF)
                baseCLow = Color(0xFFF2F8FF)
                baseCMid = Color(0xFFE7F2FE)
                baseCHigh = Color(0xFFDBEAF9)
                baseCHighest = Color(0xFFCDE1F5)
                baseOutline = Color(0xFF7B98B8)
                baseOutlineVar = Color(0xFFBDD5EE)
            }
            UiStyle.CUPERTINO_MINIMAL -> {
                // Pure iOS light grouped palette
                baseBg = Color(0xFFF2F2F7)
                baseSurf = Color(0xFFFFFFFF)
                baseSurfVar = Color(0xFFE5E5EA)
                baseOnSurf = Color(0xFF000000)
                baseOnSurfVar = Color(0xFF6C6C70)
                baseCLowest = Color(0xFFFFFFFF)
                baseCLow = Color(0xFFFFFFFF)
                baseCMid = Color(0xFFF2F2F7)
                baseCHigh = Color(0xFFE5E5EA)
                baseCHighest = Color(0xFFD1D1D6)
                baseOutline = Color(0xFFC6C6C8)
                baseOutlineVar = Color(0xFFD8D8DC)
            }
            UiStyle.LINEAR_CRAFT -> {
                // Swiss precision crisp light neutral
                baseBg = Color(0xFFF8F9FA)
                baseSurf = Color(0xFFFFFFFF)
                baseSurfVar = Color(0xFFF0F2F5)
                baseOnSurf = Color(0xFF111318)
                baseOnSurfVar = Color(0xFF5C6370)
                baseCLowest = Color(0xFFFFFFFF)
                baseCLow = Color(0xFFFFFFFF)
                baseCMid = Color(0xFFF3F4F6)
                baseCHigh = Color(0xFFEAECEF)
                baseCHighest = Color(0xFFE1E4E8)
                baseOutline = Color(0xFFD0D5DD)
                baseOutlineVar = Color(0xFFE4E7EC)
            }
            UiStyle.NOTHING_MONO -> {
                // Stark high-contrast pure white
                baseBg = Color(0xFFFFFFFF)
                baseSurf = Color(0xFFFFFFFF)
                baseSurfVar = Color(0xFFF3F3F3)
                baseOnSurf = Color(0xFF0A0A0A)
                baseOnSurfVar = Color(0xFF525252)
                baseCLowest = Color(0xFFFFFFFF)
                baseCLow = Color(0xFFF7F7F7)
                baseCMid = Color(0xFFEEEEEE)
                baseCHigh = Color(0xFFE5E5E5)
                baseCHighest = Color(0xFFD4D4D4)
                baseOutline = Color(0xFF262626)
                baseOutlineVar = Color(0xFFC4C4C4)
            }
            UiStyle.EDITORIAL_PAPER -> {
                // Warm Kinfolk / Readwise parchment
                baseBg = Color(0xFFF7F3EC)
                baseSurf = Color(0xFFF7F3EC)
                baseSurfVar = Color(0xFFE8E0D4)
                baseOnSurf = Color(0xFF1F1B17)
                baseOnSurfVar = Color(0xFF665C52)
                baseCLowest = Color(0xFFFFFCF7)
                baseCLow = Color(0xFFEFEAE0)
                baseCMid = Color(0xFFE9E2D6)
                baseCHigh = Color(0xFFE2D9CA)
                baseCHighest = Color(0xFFD9CEBC)
                baseOutline = Color(0xFF9C9082)
                baseOutlineVar = Color(0xFFDDD3C4)
            }
        }
    }

    // 2. Apply optional SurfaceStyle refinement (AMOLED / Warm / Accent Tint)
    val accentTint = if (darkTheme) accent.darkPrimary else accent.lightPrimary
    val bg: Color
    val surf: Color
    val cLow: Color
    val cMid: Color
    val cHigh: Color
    val outlineVar: Color

    when (surfaceStyle) {
        SurfaceStyle.DEFAULT -> {
            bg = baseBg
            surf = baseSurf
            cLow = baseCLow
            cMid = baseCMid
            cHigh = baseCHigh
            outlineVar = baseOutlineVar
        }
        SurfaceStyle.AMOLED -> {
            bg = if (darkTheme) Color(0xFF000000) else Color(0xFFFFFFFF)
            surf = if (darkTheme) Color(0xFF0A0A0C) else Color(0xFFFFFFFF)
            cLow = if (darkTheme) Color(0xFF111114) else Color(0xFFF6F6F7)
            cMid = if (darkTheme) Color(0xFF18181D) else Color(0xFFEFEFF1)
            cHigh = if (darkTheme) Color(0xFF202027) else Color(0xFFE5E5E8)
            outlineVar = if (darkTheme) Color(0xFF27272A) else Color(0xFFE4E4E7)
        }
        SurfaceStyle.WARM -> {
            bg = if (darkTheme) WarmDarkBackground else WarmLightBackground
            surf = if (darkTheme) WarmDarkSurface else WarmLightSurface
            cLow = if (darkTheme) Color(0xFF211C17) else Color(0xFFF2ECE2)
            cMid = if (darkTheme) Color(0xFF29231D) else Color(0xFFEBE3D7)
            cHigh = if (darkTheme) Color(0xFF332B24) else Color(0xFFE2D8C9)
            outlineVar = if (darkTheme) WarmDarkOutlineVariant else WarmLightOutlineVariant
        }
        SurfaceStyle.TINTED -> {
            bg = lerp(baseBg, accentTint, if (darkTheme) 0.045f else 0.03f)
            surf = lerp(baseSurf, accentTint, if (darkTheme) 0.055f else 0.02f)
            cLow = lerp(baseCLow, accentTint, if (darkTheme) 0.08f else 0.055f)
            cMid = lerp(baseCMid, accentTint, if (darkTheme) 0.11f else 0.075f)
            cHigh = lerp(baseCHigh, accentTint, if (darkTheme) 0.14f else 0.10f)
            outlineVar = lerp(baseOutlineVar, accentTint, 0.16f)
        }
    }

    return if (darkTheme) {
        darkColorScheme(
            primary = accent.darkPrimary,
            onPrimary = accent.darkOnPrimary,
            primaryContainer = accent.darkContainer,
            onPrimaryContainer = accent.darkOnContainer,
            secondary = lerp(accent.darkPrimary, Color(0xFF94A3B8), 0.35f),
            onSecondary = Color(0xFF111318),
            secondaryContainer = lerp(cHigh, accent.darkPrimary, 0.22f),
            onSecondaryContainer = baseOnSurf,
            tertiary = Color(0xFF38BDF8),
            onTertiary = Color(0xFF082F49),
            background = bg,
            onBackground = baseOnSurf,
            surface = surf,
            onSurface = baseOnSurf,
            surfaceVariant = baseSurfVar,
            onSurfaceVariant = baseOnSurfVar,
            surfaceContainerLowest = baseCLowest,
            surfaceContainerLow = cLow,
            surfaceContainer = cMid,
            surfaceContainerHigh = cHigh,
            surfaceContainerHighest = baseCHighest,
            outline = baseOutline,
            outlineVariant = outlineVar,
            error = Color(0xFFF87171),
            onError = Color(0xFF450A0A),
            errorContainer = Color(0xFF7F1D1D),
            onErrorContainer = Color(0xFFFEE2E2),
        )
    } else {
        lightColorScheme(
            primary = accent.lightPrimary,
            onPrimary = accent.lightOnPrimary,
            primaryContainer = accent.lightContainer,
            onPrimaryContainer = accent.lightOnContainer,
            secondary = lerp(accent.lightPrimary, Color(0xFF475569), 0.35f),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = lerp(cLow, accent.lightPrimary, 0.14f),
            onSecondaryContainer = baseOnSurf,
            tertiary = Color(0xFF0284C7),
            onTertiary = Color(0xFFFFFFFF),
            background = bg,
            onBackground = baseOnSurf,
            surface = surf,
            onSurface = baseOnSurf,
            surfaceVariant = baseSurfVar,
            onSurfaceVariant = baseOnSurfVar,
            surfaceContainerLowest = baseCLowest,
            surfaceContainerLow = cLow,
            surfaceContainer = cMid,
            surfaceContainerHigh = cHigh,
            surfaceContainerHighest = baseCHighest,
            outline = baseOutline,
            outlineVariant = outlineVar,
            error = Color(0xFFDC2626),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF7F1D1D),
        )
    }
}

@Composable
fun RelayDeskTheme(
    darkTheme: Boolean = false,
    accent: AccentOption = AccentOption.INDIGO,
    uiStyle: UiStyle = UiStyle.MATERIAL_EXPRESSIVE,
    dynamicColor: Boolean = false,
    surfaceStyle: SurfaceStyle = SurfaceStyle.DEFAULT,
    fontStyle: AppFontStyle = AppFontStyle.PLUS_JAKARTA_SANS,
    fontScale: Float = 1.0f,
    gradientSpec: GradientSpec = GradientSpec(),
    glassSpec: GlassSpec = GlassSpec(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useAndroidDynamic = dynamicColor &&
        uiStyle == UiStyle.MATERIAL_EXPRESSIVE &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val baseColorScheme = remember(darkTheme, accent, uiStyle, surfaceStyle, useAndroidDynamic) {
        if (useAndroidDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            buildColorScheme(
                darkTheme = darkTheme,
                accent = accent,
                uiStyle = uiStyle,
                surfaceStyle = surfaceStyle,
            )
        }
    }
    val colorScheme = remember(baseColorScheme, gradientSpec, darkTheme, useAndroidDynamic) {
        if (!gradientSpec.isActive || useAndroidDynamic) {
            baseColorScheme
        } else {
            val leadStop = gradientSpec.stops.first()
            val tailStop = gradientSpec.stops.last()
            val adaptedPrimary = if (darkTheme) {
                if (leadStop.luminance() < 0.35f) lerp(leadStop, Color.White, 0.35f) else leadStop
            } else {
                if (leadStop.luminance() > 0.65f) lerp(leadStop, Color(0xFF0F172A), 0.30f) else leadStop
            }
            val adaptedOnPrimary = if (adaptedPrimary.luminance() > 0.56f) Color(0xFF0F172A) else Color.White
            val adaptedContainer = if (darkTheme) {
                lerp(baseColorScheme.surfaceContainerHigh, adaptedPrimary, 0.32f)
            } else {
                lerp(Color.White, adaptedPrimary, 0.16f)
            }
            val adaptedTertiary = if (darkTheme) {
                if (tailStop.luminance() < 0.35f) lerp(tailStop, Color.White, 0.32f) else tailStop
            } else {
                if (tailStop.luminance() > 0.65f) lerp(tailStop, Color(0xFF0F172A), 0.25f) else tailStop
            }
            baseColorScheme.copy(
                primary = adaptedPrimary,
                onPrimary = adaptedOnPrimary,
                primaryContainer = adaptedContainer,
                onPrimaryContainer = baseColorScheme.onSurface,
                tertiary = adaptedTertiary,
            )
        }
    }
    val typography = remember(fontStyle, fontScale) {
        buildRelayDeskTypography(fontStyle = fontStyle, fontScale = fontScale)
    }
    val shapes = remember(uiStyle) { shapesFor(uiStyle) }
    val tokens = remember(uiStyle) { designTokensFor(uiStyle) }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = context.findActivity()?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalDesignTokens provides tokens,
        LocalIsDarkTheme provides darkTheme,
        LocalGradientSpec provides gradientSpec,
        LocalGlassSpec provides glassSpec,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes,
        ) {
            CompositionLocalProvider(LocalContentColor provides colorScheme.onBackground) {
                content()
            }
        }
    }
}
