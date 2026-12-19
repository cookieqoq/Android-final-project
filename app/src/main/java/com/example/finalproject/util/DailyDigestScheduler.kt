package com.example.finalproject.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import com.example.finalproject.receiver.DailyDigestReceiver
import java.util.Calendar
import java.util.Locale

/**
 * Schedules a single gentle daily summary reminder (e.g., before bedtime or after work)
 * only when the user opts in and there are pending items waiting in the Inbox.
 * Uses exact alarms when permitted so the reminder arrives on time rather than being
 * delayed by Doze/inexact batching.
 */
object DailyDigestScheduler {

    private const val PREFS_NAME = "flowcatch_daily_digest_prefs"
    private const val KEY_ENABLED = "digest_enabled"
    private const val KEY_HOUR = "digest_hour"
    private const val KEY_MINUTE = "digest_minute"
    private const val REQUEST_CODE = 7101

    const val DEFAULT_HOUR = 21
    const val DEFAULT_MINUTE = 0

    const val ACTION_DAILY_DIGEST = "com.example.finalproject.ACTION_DAILY_DIGEST"

    fun isEnabled(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_ENABLED, false)
    }

    fun getHour(context: Context): Int {
        return prefs(context).getInt(KEY_HOUR, DEFAULT_HOUR).coerceIn(0, 23)
    }

    fun getMinute(context: Context): Int {
        return prefs(context).getInt(KEY_MINUTE, DEFAULT_MINUTE).coerceIn(0, 59)
    }

    fun formatTime(hour: Int, minute: Int): String {
        return String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    fun buildExactAlarmSettingsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = android.net.Uri.parse("package:${context.packageName}")
        }
    }

    fun updateSettings(context: Context, enabled: Boolean, hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        prefs(context).edit {
            putBoolean(KEY_ENABLED, enabled)
            putInt(KEY_HOUR, safeHour)
            putInt(KEY_MINUTE, safeMinute)
        }
        if (enabled) {
            scheduleNext(context, safeHour, safeMinute)
        } else {
            cancel(context)
        }
    }

    fun rescheduleIfEnabled(context: Context) {
        if (isEnabled(context)) {
            scheduleNext(context, getHour(context), getMinute(context))
        }
    }

    fun scheduleNext(context: Context, hour: Int = getHour(context), minute: Int = getMinute(context)) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAtMillis = computeNextTriggerMillis(System.currentTimeMillis(), hour, minute)
        val pendingIntent = buildPendingIntent(context)
        alarmManager.cancel(pendingIntent)

        if (canScheduleExactAlarms(context)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // Fall through to tight window alarm if permission was revoked concurrently
            }
        }

        // Tighter 1-minute window fallback when exact alarm permission is not yet granted
        alarmManager.setWindow(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            60_000L,
            pendingIntent
        )
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildPendingIntent(context))
    }

    /**
     * Computes the next wall-clock timestamp matching [hour]:[minute] strictly after [nowMillis].
     */
    fun computeNextTriggerMillis(nowMillis: Long, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context.applicationContext, DailyDigestReceiver::class.java).apply {
            action = ACTION_DAILY_DIGEST
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
