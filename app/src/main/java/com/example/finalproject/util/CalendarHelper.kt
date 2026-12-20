package com.example.finalproject.util

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.example.finalproject.model.TaskEvent
import java.util.TimeZone

object CalendarHelper {

    private const val TAG = "CalendarHelper"
    private const val GOOGLE_ACCOUNT_TYPE = "com.google"
    private const val DEFAULT_DURATION_MILLIS = 3600_000L

    data class CalendarCandidate(
        val id: Long,
        val displayName: String,
        val accountName: String,
        val accountType: String,
        val accessLevel: Int,
        val isVisible: Boolean,
        val isPrimary: Boolean
    )

    sealed class CalendarAddResult {
        data class DirectInserted(
            val calendarName: String,
            val accountName: String,
            val isGoogleCalendar: Boolean
        ) : CalendarAddResult()

        data object OpenedCalendarIntent : CalendarAddResult()
        data object NoWritableCalendar : CalendarAddResult()
        data class Failed(val reason: String) : CalendarAddResult()
    }

    /**
     * Attempts direct insertion via ContentResolver into the user's primary writable Google Calendar.
     * Falls back to Intent.ACTION_INSERT if calendar permissions are missing or direct insertion fails.
     * When permissions are granted but no writable calendar exists on the device, notifies the user
     * instead of silently failing or falsely marking the task as added.
     */
    fun addEventToCalendar(context: Context, event: TaskEvent): CalendarAddResult {
        val safeStartMillis = event.startTimeMillis
        val safeEndMillis = maxOf(event.endTimeMillis, safeStartMillis + DEFAULT_DURATION_MILLIS)

        if (hasCalendarPermissions(context)) {
            val writableCalendars = queryWritableCalendars(context)
            val targetCalendar = selectBestCalendar(writableCalendars)
            if (targetCalendar == null) {
                Log.w(TAG, "No writable calendar found on device (account not signed in or not synced).")
                notifyNoWritableCalendar(context)
                return CalendarAddResult.NoWritableCalendar
            }

            val inserted = insertDirectly(
                context = context,
                event = event,
                calendarId = targetCalendar.id,
                startMillis = safeStartMillis,
                endMillis = safeEndMillis
            )
            if (inserted) {
                val isGoogle = targetCalendar.accountType == GOOGLE_ACCOUNT_TYPE
                val label = targetCalendar.displayName.ifBlank {
                    targetCalendar.accountName.ifBlank { "預設日曆" }
                }
                val message = if (isGoogle) {
                    "✅ 已自動寫入 Google 日曆（$label）"
                } else {
                    "✅ 已自動寫入行事曆（$label）"
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                return CalendarAddResult.DirectInserted(
                    calendarName = label,
                    accountName = targetCalendar.accountName,
                    isGoogleCalendar = isGoogle
                )
            }
        }

        return openCalendarIntent(
            context = context,
            event = event,
            startMillis = safeStartMillis,
            endMillis = safeEndMillis
        )
    }

    fun hasCalendarPermissions(context: Context): Boolean {
        val canRead = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        val canWrite = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
        return canRead && canWrite
    }

    internal fun selectBestCalendar(candidates: List<CalendarCandidate>): CalendarCandidate? {
        return candidates
            .filter { it.accessLevel >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR }
            .maxWithOrNull(
                compareBy<CalendarCandidate> { it.accountType == GOOGLE_ACCOUNT_TYPE }
                    .thenBy { it.isPrimary }
                    .thenBy { it.isVisible }
                    .thenByDescending { it.id }
            )
    }

    internal fun buildEventDescription(event: TaskEvent): String {
        val base = "來源：${event.sourceApp} (${event.sender})\n原話：\"${event.originalText}\""
        return if (event.note.isNotBlank()) {
            "$base\n備註：${event.note.trim()}"
        } else {
            base
        }
    }

    private fun queryWritableCalendars(context: Context): List<CalendarCandidate> {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.VISIBLE,
            CalendarContract.Calendars.IS_PRIMARY
        )
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val selectionArgs = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())

        val result = mutableListOf<CalendarCandidate>()
        try {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Calendars._ID)
                val nameIdx = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val accountNameIdx = cursor.getColumnIndex(CalendarContract.Calendars.ACCOUNT_NAME)
                val accountTypeIdx = cursor.getColumnIndex(CalendarContract.Calendars.ACCOUNT_TYPE)
                val accessIdx = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
                val visibleIdx = cursor.getColumnIndex(CalendarContract.Calendars.VISIBLE)
                val primaryIdx = cursor.getColumnIndex(CalendarContract.Calendars.IS_PRIMARY)

                while (cursor.moveToNext()) {
                    if (idIdx < 0 || accessIdx < 0) continue
                    result.add(
                        CalendarCandidate(
                            id = cursor.getLong(idIdx),
                            displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else "",
                            accountName = if (accountNameIdx >= 0) cursor.getString(accountNameIdx).orEmpty() else "",
                            accountType = if (accountTypeIdx >= 0) cursor.getString(accountTypeIdx).orEmpty() else "",
                            accessLevel = cursor.getInt(accessIdx),
                            isVisible = visibleIdx >= 0 && cursor.getInt(visibleIdx) == 1,
                            isPrimary = primaryIdx >= 0 && cursor.getInt(primaryIdx) == 1
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing calendar permission when querying calendars", e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query writable calendars", e)
        }
        return result
    }

    private fun insertDirectly(
        context: Context,
        event: TaskEvent,
        calendarId: Long,
        startMillis: Long,
        endMillis: Long
    ): Boolean {
        return try {
            val values = ContentValues().apply {
                put(CalendarContract.Events.DTSTART, startMillis)
                put(CalendarContract.Events.DTEND, endMillis)
                put(CalendarContract.Events.TITLE, "［FlowCatch］" + event.title)
                put(CalendarContract.Events.DESCRIPTION, buildEventDescription(event))
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                put(CalendarContract.Events.EVENT_LOCATION, "FlowCatch 自動寫入")
            }
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            if (uri == null) {
                Log.w(TAG, "ContentResolver.insert returned null for calendarId=$calendarId")
            }
            uri != null
        } catch (e: Exception) {
            Log.e(TAG, "Direct calendar insert failed for calendarId=$calendarId", e)
            false
        }
    }

    private fun openCalendarIntent(
        context: Context,
        event: TaskEvent,
        startMillis: Long,
        endMillis: Long
    ): CalendarAddResult {
        val intent = buildInsertIntent(context, event, startMillis, endMillis, useMimeTypeFallback = false)
        val resolved = intent.resolveActivity(context.packageManager) != null
        val launchIntent = if (resolved) {
            intent
        } else {
            buildInsertIntent(context, event, startMillis, endMillis, useMimeTypeFallback = true)
        }

        return try {
            context.startActivity(launchIntent)
            Toast.makeText(context, "請在行事曆頁面點擊「儲存」完成 Google 日曆加入", Toast.LENGTH_SHORT).show()
            CalendarAddResult.OpenedCalendarIntent
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch calendar insert intent", e)
            Toast.makeText(context, "無法開啟行事曆應用程式", Toast.LENGTH_SHORT).show()
            CalendarAddResult.Failed(e.message ?: "無法開啟行事曆應用程式")
        }
    }

    private fun buildInsertIntent(
        context: Context,
        event: TaskEvent,
        startMillis: Long,
        endMillis: Long,
        useMimeTypeFallback: Boolean
    ): Intent {
        return Intent(Intent.ACTION_INSERT).apply {
            if (useMimeTypeFallback) {
                type = "vnd.android.cursor.dir/event"
            } else {
                data = CalendarContract.Events.CONTENT_URI
            }
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            putExtra(CalendarContract.Events.TITLE, "［FlowCatch］" + event.title)
            putExtra(CalendarContract.Events.DESCRIPTION, buildEventDescription(event))
            putExtra(CalendarContract.Events.EVENT_LOCATION, "FlowCatch 自動寫入")
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    private fun notifyNoWritableCalendar(context: Context) {
        if (context is Activity && !context.isFinishing && !context.isDestroyed) {
            AlertDialog.Builder(context)
                .setTitle("尚未登入或同步 Google 日曆")
                .setMessage(
                    "系統偵測不到任何可寫入的行事曆帳號（常見原因：Google 日曆尚未登入帳號或尚未完成同步）。\n\n" +
                        "請先開啟「Google 日曆」登入並同步帳號後再試一次，或先使用「轉待辦」保存。"
                )
                .setNegativeButton("稍後再說", null)
                .setPositiveButton("開啟 Google 日曆") { _, _ ->
                    openCalendarAppHome(context)
                }
                .show()
        } else {
            Toast.makeText(
                context,
                "找不到可寫入的行事曆，請先登入並同步 Google 日曆",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openCalendarAppHome(context: Context) {
        val googleCalendarLaunch = context.packageManager
            .getLaunchIntentForPackage("com.google.android.calendar")
        val fallbackIntent = Intent.makeMainSelectorActivity(
            Intent.ACTION_MAIN,
            Intent.CATEGORY_APP_CALENDAR
        )
        val targetIntent = (googleCalendarLaunch ?: fallbackIntent).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(targetIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open calendar app", e)
            Toast.makeText(context, "找不到可開啟的行事曆應用程式", Toast.LENGTH_SHORT).show()
        }
    }
}
