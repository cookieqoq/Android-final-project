package com.example.finalproject.util

import android.content.Context
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object PomodoroAlertHelper {

    /**
     * Plays ringtone and/or vibrates according to the user's Pomodoro alert settings.
     * Triggered when a work session finishes (ready for break) and when a break session finishes.
     */
    fun triggerPhaseAlert(
        context: Context,
        enableRingtone: Boolean,
        enableVibration: Boolean
    ) {
        if (enableRingtone) {
            playAlertTone(context)
        }
        if (enableVibration) {
            vibratePattern(context)
        }
    }

    private fun playAlertTone(context: Context) {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: return
            val ringtone = RingtoneManager.getRingtone(context.applicationContext, uri)
            ringtone?.play()
        } catch (_: Exception) {
            // Safely ignore if device has no ringtone available
        }
    }

    private fun vibratePattern(context: Context) {
        try {
            val pattern = longArrayOf(0L, 350L, 180L, 350L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager =
                    context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator?.vibrate(
                    VibrationEffect.createWaveform(pattern, -1)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(pattern, -1)
                }
            }
        } catch (_: Exception) {
            // Safely ignore if vibrator service is unavailable
        }
    }
}
