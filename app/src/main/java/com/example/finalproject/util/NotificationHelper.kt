package com.example.finalproject.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.finalproject.MainActivity
import com.example.finalproject.R
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.receiver.NotificationActionReceiver

object NotificationHelper {

    private const val LEGACY_HEADS_UP_CHANNEL_ID = "flowcatch_heads_up_channel"

    private const val DAILY_DIGEST_CHANNEL_ID = "flowcatch_daily_digest_channel"
    private const val DAILY_DIGEST_CHANNEL_NAME = "FlowCatch 每日待確認彙整提醒"
    private const val DAILY_DIGEST_NOTIFICATION_ID = 9010

    private const val POMODORO_CHANNEL_ID = "flowcatch_pomodoro_channel"
    private const val POMODORO_CHANNEL_NAME = "FlowCatch 番茄鐘狀態列計時"

    // Dedicated silent high-importance channel so PomodoroAlertHelper fully controls ring/vibrate toggles
    private const val POMODORO_ALERT_CHANNEL_ID = "flowcatch_pomodoro_phase_alert_channel"
    private const val POMODORO_ALERT_CHANNEL_NAME = "FlowCatch 番茄鐘階段切換提醒"

    private const val POMODORO_NOTIFICATION_ID = 9001
    private const val POMODORO_DONE_NOTIFICATION_ID = 9002

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Remove legacy vibrating heads-up channel; task capture now uses silent Inbox mode
            notificationManager.deleteNotificationChannel(LEGACY_HEADS_UP_CHANNEL_ID)

            val dailyDigestChannel = NotificationChannel(
                DAILY_DIGEST_CHANNEL_ID,
                DAILY_DIGEST_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "於使用者自訂時段發送一次待確認清單彙整提醒"
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(dailyDigestChannel)

            val pomodoroChannel = NotificationChannel(
                POMODORO_CHANNEL_ID,
                POMODORO_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "於系統狀態列與通知欄顯示番茄鐘倒數、暫停狀態與累計工作時間"
                enableVibration(false)
                setSound(null, null)
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(pomodoroChannel)

            val pomodoroAlertChannel = NotificationChannel(
                POMODORO_ALERT_CHANNEL_ID,
                POMODORO_ALERT_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "番茄鐘工作結束選擇休息／延長與休息結束提醒（由設定頁開關控制響鈴與震動）"
                enableVibration(false)
                setSound(null, null)
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(pomodoroAlertChannel)
        }
    }

    /**
     * Gentle once-a-day summary notification reminding the user to review pending Inbox cards.
     */
    fun showDailyDigestNotification(
        context: Context,
        pendingCount: Int,
        priorityCount: Int
    ) {
        if (pendingCount <= 0) return
        createNotificationChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            DAILY_DIGEST_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prioritySuffix = if (priorityCount > 0) "（含 $priorityCount 筆重要）" else ""
        val contentText = "目前共有 $pendingCount 筆待確認行程$prioritySuffix，點此一鍵整理"

        val notification = NotificationCompat.Builder(context, DAILY_DIGEST_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("待確認清單彙整")
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(DAILY_DIGEST_NOTIFICATION_ID, notification)
    }

    /**
     * Promoted Live Update notification so Android 16+ displays a compact live timer chip
     * directly in the system status bar (and cleanly shows "暫停" when paused without dismissing).
     */
    fun showOrUpdatePomodoroNotification(
        context: Context,
        task: TaskEvent,
        remainingSeconds: Long,
        remainingText: String,
        accumulatedText: String,
        phase: PomodoroTimerManager.PomodoroPhase,
        isPaused: Boolean
    ) {
        createNotificationChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            POMODORO_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleActionIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = if (isPaused) {
                NotificationActionReceiver.ACTION_RESUME_POMODORO
            } else {
                NotificationActionReceiver.ACTION_PAUSE_POMODORO
            }
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, task.id)
        }
        val togglePendingIntent = PendingIntent.getBroadcast(
            context,
            POMODORO_NOTIFICATION_ID + 1,
            toggleActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_STOP_POMODORO
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, task.id)
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            POMODORO_NOTIFICATION_ID + 2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val phaseLabel = if (phase == PomodoroTimerManager.PomodoroPhase.BREAK) "休息中" else "工作中"
        val statusTag = if (isPaused) "已暫停" else phaseLabel
        val title = "[$statusTag] ${task.title}"
        val summaryLine = "剩餘 $remainingText ｜ 累計工作 $accumulatedText"

        val statusBarChipText = when {
            isPaused -> "暫停"
            phase == PomodoroTimerManager.PomodoroPhase.BREAK -> "休$remainingText"
            else -> remainingText
        }

        val builder = NotificationCompat.Builder(context, POMODORO_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(summaryLine)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("狀態：$statusTag\n剩餘時間：$remainingText\n累計工作：$accumulatedText")
            )
            .setRequestPromotedOngoing(true)
            .setShortCriticalText(statusBarChipText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(contentPendingIntent)
            .addAction(0, if (isPaused) "繼續" else "暫停", togglePendingIntent)
            .addAction(0, "結束", stopPendingIntent)

        if (!isPaused && remainingSeconds > 0L) {
            builder
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis() + remainingSeconds * 1000L)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder
                .setShowWhen(false)
                .setUsesChronometer(false)
        }

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(POMODORO_NOTIFICATION_ID, builder.build())
    }

    /**
     * Shown when work phase reaches 00:00 -> offers "開始休息" or "再五分鐘" (or "結束").
     * Also updates the ongoing status-bar chip to "時間到".
     */
    fun showWorkFinishedPromptNotification(
        context: Context,
        task: TaskEvent,
        breakMinutes: Int,
        accumulatedText: String
    ) {
        createNotificationChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            POMODORO_DONE_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val startBreakIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_START_BREAK
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, task.id)
        }
        val startBreakPendingIntent = PendingIntent.getBroadcast(
            context,
            POMODORO_DONE_NOTIFICATION_ID + 1,
            startBreakIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val extendIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_EXTEND_5_MIN
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, task.id)
        }
        val extendPendingIntent = PendingIntent.getBroadcast(
            context,
            POMODORO_DONE_NOTIFICATION_ID + 2,
            extendIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_STOP_POMODORO
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, task.id)
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            context,
            POMODORO_DONE_NOTIFICATION_ID + 3,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, POMODORO_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("[工作時間到] ${task.title}")
            .setContentText("累計工作 $accumulatedText ｜ 選擇休息 $breakMinutes 分鐘或再五分鐘")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("專注階段已完成！\n累計工作：$accumulatedText\n請選擇開始休息（$breakMinutes 分鐘）或延長再五分鐘。")
            )
            .setRequestPromotedOngoing(true)
            .setShortCriticalText("時間到")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "開始休息", startBreakPendingIntent)
            .addAction(0, "再五分鐘", extendPendingIntent)
            .addAction(0, "結束", stopPendingIntent)
            .build()

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(POMODORO_NOTIFICATION_ID, notification)
    }

    fun showBreakFinishedNotification(
        context: Context,
        task: TaskEvent,
        accumulatedText: String
    ) {
        createNotificationChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            POMODORO_DONE_NOTIFICATION_ID + 10,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, POMODORO_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("[休息結束] ${task.title}")
            .setContentText("休息時間到，準備進入下一輪專注 ｜ 累計工作 $accumulatedText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(POMODORO_DONE_NOTIFICATION_ID, notification)
    }

    fun cancelPomodoroNotification(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(POMODORO_NOTIFICATION_ID)
    }

    fun cancelPomodoroPhaseAlert(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(POMODORO_DONE_NOTIFICATION_ID)
    }
}
