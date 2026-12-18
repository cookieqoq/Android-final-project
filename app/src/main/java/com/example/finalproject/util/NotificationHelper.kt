package com.example.finalproject.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.finalproject.MainActivity
import com.example.finalproject.R
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.receiver.NotificationActionReceiver

object NotificationHelper {

    private const val CHANNEL_ID = "flowcatch_heads_up_channel"
    private const val CHANNEL_NAME = "FlowCatch 微確認懸浮快訊"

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

            val headsUpChannel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "用於跳出零手動行程微確認懸浮快訊卡片"
                enableVibration(true)
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(headsUpChannel)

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
     * Minimalist grid-styled confirmation heads-up notification.
     */
    fun showHeadsUpNotification(context: Context, event: TaskEvent) {
        createNotificationChannel(context)

        val notificationId = event.id.hashCode()

        val intentAddCalendar = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_ADD_CALENDAR
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, event.id)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val pendingIntentAddCalendar = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 1,
            intentAddCalendar,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val intentSaveTodo = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_SAVE_TODO
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, event.id)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val pendingIntentSaveTodo = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 2,
            intentSaveTodo,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val intentIgnore = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_IGNORE
            putExtra(NotificationActionReceiver.EXTRA_TASK_ID, event.id)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val pendingIntentIgnore = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 3,
            intentIgnore,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val appColorRes = when (event.sourceApp.uppercase()) {
            "LINE" -> R.color.app_line
            "GMAIL" -> R.color.app_gmail
            "INSTAGRAM" -> R.color.app_instagram
            else -> R.color.brand_primary
        }
        val customGridView = RemoteViews(context.packageName, R.layout.notification_confirm_card).apply {
            setTextViewText(R.id.tvNotifAppTag, event.sourceApp)
            setInt(
                R.id.tvNotifAppTag,
                "setBackgroundColor",
                ContextCompat.getColor(context, appColorRes)
            )
            setTextViewText(R.id.tvNotifTaskTitle, event.title)
            setTextViewText(R.id.tvNotifTime, event.formattedTimeText)
            setTextViewText(R.id.tvNotifSender, event.sender)
            setTextViewText(R.id.tvNotifQuote, "「${event.originalText}」")
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(event.title)
            .setContentText("${event.formattedTimeText} ｜ ${event.sourceApp}")
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(customGridView)
            .setCustomBigContentView(customGridView)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setAutoCancel(true)
            .addAction(0, "加入日曆", pendingIntentAddCalendar)
            .addAction(0, "轉為待辦", pendingIntentSaveTodo)
            .addAction(0, "略過", pendingIntentIgnore)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(notificationId, builder.build())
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
