package com.example.finalproject.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.finalproject.repository.TaskRepository

class FlowCatchNotificationService : NotificationListenerService() {

    override fun onCreate() {
        super.onCreate()
        TaskRepository.init(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        val packageName = sbn.packageName ?: return

        // Ignore FlowCatch's own notifications and core Android system notifications
        if (packageName == applicationContext.packageName ||
            packageName == "com.example.finalproject" ||
            packageName == "android" ||
            packageName == "com.android.systemui" ||
            packageName == "com.android.settings"
        ) {
            return
        }

        // Ensure repository is initialized and strictly enforce default-off whitelist BEFORE reading content
        TaskRepository.init(applicationContext)
        if (!TaskRepository.isPackageWhitelisted(packageName)) {
            return
        }

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "未知發送者"
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        if (text.isBlank()) return

        // Check specific sender rules if configured
        if (!TaskRepository.isSenderAllowed(packageName, title)) {
            return
        }

        // Dynamically resolve readable source app name
        val sourceAppName = TaskRepository.resolveAppName(this, packageName)

        // Send to debouncer & on-device NLP engine (silently collected into Pending Inbox)
        TaskRepository.onNotificationReceived(
            context = this,
            sender = title,
            packageName = packageName,
            sourceAppName = sourceAppName,
            text = text
        )
    }
}
