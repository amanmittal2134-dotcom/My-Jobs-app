package com.example.security

import android.content.Context
import com.example.data.WorkspacePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local persistent store for gradient, frosted-glass, and visual appearance settings.
 * Ensures instant 0ms UI updates (including smooth HSL sliders) and survives restarts
 * without being dropped or rejected by Firestore field allowlists.
 */
data class LocalVisualPreferences(
    val gradientMode: String = "NONE",
    val gradientPresetKey: String = "OCEAN_INDIGO",
    val gradientDirection: String = "DIAGONAL",
    val gradientApplyBackdrop: Boolean = true,
    val gradientApplyButtons: Boolean = true,
    val customGradientStop1Hex: String = "#4F46E5",
    val customGradientStop2Hex: String = "#06B6D4",
    val customGradientStop3Hex: String = "#EC4899",
    val customGradientUseTriple: Boolean = false,
    val frostedGlassWidgets: Boolean = true,
    val glassBlurIntensity: Double = 1.0,
) {
    fun applyTo(remote: WorkspacePreferences): WorkspacePreferences = remote.copy(
        gradientMode = gradientMode,
        gradientPresetKey = gradientPresetKey,
        gradientDirection = gradientDirection,
        gradientApplyBackdrop = gradientApplyBackdrop,
        gradientApplyButtons = gradientApplyButtons,
        customGradientStop1Hex = customGradientStop1Hex,
        customGradientStop2Hex = customGradientStop2Hex,
        customGradientStop3Hex = customGradientStop3Hex,
        customGradientUseTriple = customGradientUseTriple,
        frostedGlassWidgets = frostedGlassWidgets,
        glassBlurIntensity = glassBlurIntensity,
    )
}

class LocalVisualPreferencesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadFromDisk())
    val state: StateFlow<LocalVisualPreferences> = _state.asStateFlow()

    private fun loadFromDisk(): LocalVisualPreferences {
        return LocalVisualPreferences(
            gradientMode = prefs.getString(KEY_GRADIENT_MODE, "NONE") ?: "NONE",
            gradientPresetKey = prefs.getString(KEY_GRADIENT_PRESET, "OCEAN_INDIGO") ?: "OCEAN_INDIGO",
            gradientDirection = prefs.getString(KEY_GRADIENT_DIR, "DIAGONAL") ?: "DIAGONAL",
            gradientApplyBackdrop = prefs.getBoolean(KEY_GRADIENT_BACKDROP, true),
            gradientApplyButtons = prefs.getBoolean(KEY_GRADIENT_BUTTONS, true),
            customGradientStop1Hex = prefs.getString(KEY_STOP1, "#4F46E5") ?: "#4F46E5",
            customGradientStop2Hex = prefs.getString(KEY_STOP2, "#06B6D4") ?: "#06B6D4",
            customGradientStop3Hex = prefs.getString(KEY_STOP3, "#EC4899") ?: "#EC4899",
            customGradientUseTriple = prefs.getBoolean(KEY_USE_TRIPLE, false),
            frostedGlassWidgets = prefs.getBoolean(KEY_FROSTED_GLASS, true),
            glassBlurIntensity = prefs.getFloat(KEY_GLASS_BLUR, 1.0f).toDouble().coerceIn(0.45, 1.5),
        )
    }

    fun saveFromWorkspacePreferences(wp: WorkspacePreferences) {
        val next = LocalVisualPreferences(
            gradientMode = wp.gradientMode,
            gradientPresetKey = wp.gradientPresetKey,
            gradientDirection = wp.gradientDirection,
            gradientApplyBackdrop = wp.gradientApplyBackdrop,
            gradientApplyButtons = wp.gradientApplyButtons,
            customGradientStop1Hex = wp.customGradientStop1Hex,
            customGradientStop2Hex = wp.customGradientStop2Hex,
            customGradientStop3Hex = wp.customGradientStop3Hex,
            customGradientUseTriple = wp.customGradientUseTriple,
            frostedGlassWidgets = wp.frostedGlassWidgets,
            glassBlurIntensity = wp.glassBlurIntensity.coerceIn(0.45, 1.5),
        )
        if (_state.value == next) return
        _state.value = next
        prefs.edit()
            .putString(KEY_GRADIENT_MODE, next.gradientMode)
            .putString(KEY_GRADIENT_PRESET, next.gradientPresetKey)
            .putString(KEY_GRADIENT_DIR, next.gradientDirection)
            .putBoolean(KEY_GRADIENT_BACKDROP, next.gradientApplyBackdrop)
            .putBoolean(KEY_GRADIENT_BUTTONS, next.gradientApplyButtons)
            .putString(KEY_STOP1, next.customGradientStop1Hex)
            .putString(KEY_STOP2, next.customGradientStop2Hex)
            .putString(KEY_STOP3, next.customGradientStop3Hex)
            .putBoolean(KEY_USE_TRIPLE, next.customGradientUseTriple)
            .putBoolean(KEY_FROSTED_GLASS, next.frostedGlassWidgets)
            .putFloat(KEY_GLASS_BLUR, next.glassBlurIntensity.toFloat())
            .apply()
    }

    fun applyTo(remote: WorkspacePreferences, visual: LocalVisualPreferences = _state.value): WorkspacePreferences {
        return visual.applyTo(remote)
    }

    companion object {
        private const val PREFS_NAME = "relaydesk_visual_prefs_v1"
        private const val KEY_GRADIENT_MODE = "gradient_mode"
        private const val KEY_GRADIENT_PRESET = "gradient_preset_key"
        private const val KEY_GRADIENT_DIR = "gradient_direction"
        private const val KEY_GRADIENT_BACKDROP = "gradient_apply_backdrop"
        private const val KEY_GRADIENT_BUTTONS = "gradient_apply_buttons"
        private const val KEY_STOP1 = "custom_stop_1"
        private const val KEY_STOP2 = "custom_stop_2"
        private const val KEY_STOP3 = "custom_stop_3"
        private const val KEY_USE_TRIPLE = "custom_use_triple"
        private const val KEY_FROSTED_GLASS = "frosted_glass_widgets"
        private const val KEY_GLASS_BLUR = "glass_blur_intensity"
    }
}
