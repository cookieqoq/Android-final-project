package com.example.finalproject.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import com.example.finalproject.model.TaskEvent
import java.util.TimeZone

object CalendarHelper {

    /**
     * Attempts direct insertion via ContentResolver.
     * Fallback to Intent if direct insertion fails or permission is missing.
     */
    fun addEventToCalendar(context: Context, event: TaskEvent) {
        val success = insertDirectly(context, event)
        if (success) {
            Toast.makeText(context, "✅ 已自動成功寫入 Google 日曆！", Toast.LENGTH_SHORT).show()
        } else {
            // Fallback to Intent pre-filled popup
            openCalendarIntent(context, event)
        }
    }

    private fun insertDirectly(context: Context, event: TaskEvent): Boolean {
        return try {
            val values = ContentValues().apply {
                put(CalendarContract.Events.DTSTART, event.startTimeMillis)
                put(CalendarContract.Events.DTEND, event.endTimeMillis)
                put(CalendarContract.Events.TITLE, "［FlowCatch］" + event.title)
                put(CalendarContract.Events.DESCRIPTION, "來源：${event.sourceApp} (${event.sender})\n原話：\"${event.originalText}\"")
                put(CalendarContract.Events.CALENDAR_ID, 1) // Default primary calendar
                put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                put(CalendarContract.Events.EVENT_LOCATION, "FlowCatch 自動寫入")
            }
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
            uri != null
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun openCalendarIntent(context: Context, event: TaskEvent) {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.startTimeMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.endTimeMillis)
            putExtra(CalendarContract.Events.TITLE, "［FlowCatch］" + event.title)
            putExtra(CalendarContract.Events.DESCRIPTION, "來源：${event.sourceApp} (${event.sender})\n原話：\"${event.originalText}\"")
            putExtra(CalendarContract.Events.EVENT_LOCATION, "FlowCatch 自動寫入")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
            Toast.makeText(context, "請點擊『儲存』完成 Google 日曆入庫", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "無法開啟行事曆應用程式", Toast.LENGTH_SHORT).show()
        }
    }
}
