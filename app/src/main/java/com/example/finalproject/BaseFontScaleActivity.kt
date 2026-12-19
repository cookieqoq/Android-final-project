package com.example.finalproject

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.finalproject.util.DisplayPreferences
import com.example.finalproject.util.FontScalePreset

/**
 * Base Activity that applies the user's selected font scale preset consistently
 * and smoothly recreates when returning from Settings after a font size change.
 */
abstract class BaseFontScaleActivity : AppCompatActivity() {

    private lateinit var appliedFontPreset: FontScalePreset

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(DisplayPreferences.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedFontPreset = DisplayPreferences.getFontScalePreset(this)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        val currentPreset = DisplayPreferences.getFontScalePreset(this)
        if (currentPreset != appliedFontPreset) {
            recreate()
        }
    }
}
