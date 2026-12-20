package com.example.finalproject.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.example.finalproject.model.TaskStatus
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.util.CalendarHelper
import com.example.finalproject.util.PomodoroTimerManager

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_ADD_CALENDAR = "com.example.finalproject.ACTION_ADD_CALENDAR"
        const val ACTION_SAVE_TODO = "com.example.finalproject.ACTION_SAVE_TODO"
        const val ACTION_IGNORE = "com.example.finalproject.ACTION_IGNORE"
        const val ACTION_PAUSE_POMODORO = "com.example.finalproject.ACTION_PAUSE_POMODORO"
        const val ACTION_RESUME_POMODORO = "com.example.finalproject.ACTION_RESUME_POMODORO"
        const val ACTION_STOP_POMODORO = "com.example.finalproject.ACTION_STOP_POMODORO"
        const val ACTION_START_BREAK = "com.example.finalproject.ACTION_START_BREAK"
        const val ACTION_EXTEND_5_MIN = "com.example.finalproject.ACTION_EXTEND_5_MIN"

        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        TaskRepository.init(context.applicationContext)

        when (intent.action) {
            ACTION_PAUSE_POMODORO -> {
                PomodoroTimerManager.pause(context)
                return
            }
            ACTION_RESUME_POMODORO -> {
                PomodoroTimerManager.resume(context)
                return
            }
            ACTION_STOP_POMODORO -> {
                PomodoroTimerManager.stop(context)
                Toast.makeText(context, "已結束番茄鐘計時", Toast.LENGTH_SHORT).show()
                return
            }
            ACTION_START_BREAK -> {
                PomodoroTimerManager.startBreak(context)
                Toast.makeText(
                    context,
                    "開始休息 ${PomodoroTimerManager.breakMinutes} 分鐘",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            ACTION_EXTEND_5_MIN -> {
                PomodoroTimerManager.extendWorkFiveMinutes(context)
                Toast.makeText(context, "已延長工作 5 分鐘", Toast.LENGTH_SHORT).show()
                return
            }
        }

        val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)

        // Cancel the notification
        if (notificationId != -1) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(notificationId)
        }

        val task = TaskRepository.getTasks().find { it.id == taskId } ?: return

        when (intent.action) {
            ACTION_ADD_CALENDAR -> {
                when (CalendarHelper.addEventToCalendar(context, task)) {
                    is CalendarHelper.CalendarAddResult.DirectInserted,
                    CalendarHelper.CalendarAddResult.OpenedCalendarIntent -> {
                        TaskRepository.updateTaskStatus(taskId, TaskStatus.CALENDAR_ADDED)
                    }
                    CalendarHelper.CalendarAddResult.NoWritableCalendar,
                    is CalendarHelper.CalendarAddResult.Failed -> {
                        // Keep task status unchanged when calendar write cannot proceed
                    }
                }
            }
            ACTION_SAVE_TODO -> {
                TaskRepository.updateTaskStatus(taskId, TaskStatus.TODO_SAVED)
                Toast.makeText(context, "已轉為待辦事項", Toast.LENGTH_SHORT).show()
            }
            ACTION_IGNORE -> {
                TaskRepository.updateTaskStatus(taskId, TaskStatus.IGNORED)
                Toast.makeText(context, "已略過該行程卡片", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
