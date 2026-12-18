package com.example.finalproject.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.finalproject.repository.TaskRepository

class FlowCatchNotificationService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        val packageName = sbn.packageName ?: return

        // Ignore FlowCatch's own notifications to prevent infinite self-triggering loop!
        if (packageName == applicationContext.packageName || packageName == "com.example.finalproject") {
            return
        }

        // Ignore Android system notifications
        if (packageName == "android" || packageName.startsWith("com.android.")) {
            return
        }

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "未知發送者"
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        if (text.isBlank()) return

        // Check package whitelist and specific sender rules
        if (!TaskRepository.isSenderAllowed(packageName, title)) {
            return
        }

        // Map package name to readable source app name
        val sourceAppName = when (packageName) {
            "jp.naver.line.android" -> "LINE"
            "com.google.android.gm" -> "Gmail"
            "com.instagram.android" -> "Instagram"
            else -> packageName
        }

        // Send to debouncer & NLP engine
        TaskRepository.onNotificationReceived(
            context = this,
            sender = title,
            packageName = packageName,
            sourceAppName = sourceAppName,
            text = text
        )
    }
}
