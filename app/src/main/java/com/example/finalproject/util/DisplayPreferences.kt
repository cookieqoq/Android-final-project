package com.example.finalproject.util

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit

enum class FontScalePreset(val key: String, val label: String, val scale: Float) {
    STANDARD("standard", "標準", 1.0f),
    LARGE("large", "大字", 1.18f),
    EXTRA_LARGE("extra_large", "特大（長輩）", 1.35f);

    companion object {
        fun fromKey(key: String?): FontScalePreset {
            return entries.firstOrNull { it.key == key } ?: STANDARD
        }
    }
}

/**
 * Persists user-selected font scale preset and wraps Activity base Contexts cleanly
 * so every screen scales proportionally without breaking minimalist card layouts.
 */
object DisplayPreferences {

    private const val PREFS_NAME = "flowcatch_display_prefs"
    private const val KEY_FONT_SCALE = "font_scale_preset"

    fun getFontScalePreset(context: Context): FontScalePreset {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return FontScalePreset.fromKey(prefs.getString(KEY_FONT_SCALE, FontScalePreset.STANDARD.key))
    }

    fun setFontScalePreset(context: Context, preset: FontScalePreset) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit {
            putString(KEY_FONT_SCALE, preset.key)
        }
    }

    fun wrapContext(base: Context): Context {
        val preset = getFontScalePreset(base)
        if (preset == FontScalePreset.STANDARD) {
            return base
        }
        val config = Configuration(base.resources.configuration)
        config.fontScale = maxOf(config.fontScale, preset.scale)
        return base.createConfigurationContext(config)
    }
}
