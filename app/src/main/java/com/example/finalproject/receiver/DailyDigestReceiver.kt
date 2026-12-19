package com.example.finalproject.receiver

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.util.DailyDigestScheduler
import com.example.finalproject.util.NotificationHelper

class DailyDigestReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val appContext = context.applicationContext

        if (!DailyDigestScheduler.isEnabled(appContext)) return

        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                DailyDigestScheduler.rescheduleIfEnabled(appContext)
                return
            }
            DailyDigestScheduler.ACTION_DAILY_DIGEST -> {
                TaskRepository.init(appContext)
                val pendingCount = TaskRepository.getPendingTasks().size
                val priorityCount = TaskRepository.getPriorityPendingCount()

                // Only notify if there are pending items waiting in the Inbox
                if (pendingCount > 0) {
                    NotificationHelper.showDailyDigestNotification(
                        context = appContext,
                        pendingCount = pendingCount,
                        priorityCount = priorityCount
                    )
                }

                // Schedule tomorrow's single daily digest
                DailyDigestScheduler.scheduleNext(appContext)
            }
        }
    }
}
