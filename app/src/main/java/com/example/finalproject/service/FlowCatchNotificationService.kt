package com.example.finalproject.service

import android.app.Notification
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.finalproject.repository.TaskRepository

class FlowCatchNotificationService : NotificationListenerService() {

    companion object {
        internal fun shouldIgnoreNotificationFlags(flags: Int, isOngoing: Boolean): Boolean {
            if (isOngoing) return true
            if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return true
            if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return true
            if ((flags and Notification.FLAG_FOREGROUND_SERVICE) != 0) return true
            return false
        }

        internal fun resolveNotificationText(text: String?, bigText: String?): String {
            val cleanText = text?.trim().orEmpty()
            val cleanBigText = bigText?.trim().orEmpty()
            if (cleanText.isEmpty()) return cleanBigText
            if (cleanBigText.isNotEmpty() && cleanBigText.length > cleanText.length) {
                val withoutEllipsis = cleanText.removeSuffix("...").removeSuffix("…").trimEnd()
                if (withoutEllipsis.isNotEmpty() && cleanBigText.startsWith(withoutEllipsis)) {
                    return cleanBigText
                }
            }
            return cleanText
        }
    }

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

        val notification = sbn.notification ?: return

        // Skip Android group summary & ongoing/foreground notifications that duplicate real messages
        if (shouldIgnoreNotificationFlags(notification.flags, sbn.isOngoing)) {
            return
        }

        // Ensure repository is initialized and strictly enforce default-off whitelist BEFORE reading content
        TaskRepository.ensureInitialized(applicationContext)
        if (!TaskRepository.isPackageWhitelisted(packageName)) {
            return
        }

        val extras: Bundle = notification.extras ?: return
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?.toString()?.trim().orEmpty()
        val title = rawTitle.ifEmpty { conversationTitle }.ifEmpty { "未知發送者" }

        val text = resolveNotificationText(
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        )

        if (text.isBlank()) return

        // Check specific sender rules if configured
        if (!TaskRepository.isSenderAllowed(packageName, title)) {
            return
        }

        // Dynamically resolve readable source app name
        val sourceAppName = TaskRepository.resolveAppName(this, packageName)
        val notificationTimestamp = notification.`when`.takeIf { it > 0L } ?: sbn.postTime

        // Send to debouncer, deduplicator & on-device NLP engine (silently collected into Pending Inbox)
        TaskRepository.onNotificationReceived(
            context = this,
            sender = title,
            packageName = packageName,
            sourceAppName = sourceAppName,
            text = text,
            notificationKey = sbn.key,
            notificationTimestamp = notificationTimestamp,
            isSimulated = false
        )
    }
}
