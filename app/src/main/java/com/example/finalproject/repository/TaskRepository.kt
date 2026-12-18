package com.example.finalproject.repository

import android.os.Handler
import android.os.Looper
import com.example.finalproject.model.AppWhitelistItem
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.model.TaskStatus
import com.example.finalproject.parser.NlpTemporalParser
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

object TaskRepository {

    private val tasksList = CopyOnWriteArrayList<TaskEvent>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    // Whitelist configuration
    private val whitelistOrder = listOf(
        "jp.naver.line.android",
        "com.google.android.gm",
        "com.instagram.android"
    )

    private val whitelistMap = ConcurrentHashMap<String, AppWhitelistItem>().apply {
        put("jp.naver.line.android", AppWhitelistItem("jp.naver.line.android", "LINE", true, "ic_line"))
        put("com.google.android.gm", AppWhitelistItem("com.google.android.gm", "Gmail", true, "ic_gmail"))
        put("com.instagram.android", AppWhitelistItem("com.instagram.android", "Instagram", true, "ic_instagram"))
    }

    // Debounce Buffer
    private class PendingBufferItem(
        val sender: String,
        val packageName: String,
        val sourceApp: String,
        val textBuilder: StringBuilder = StringBuilder(),
        var runnable: Runnable? = null
    )

    private val debounceMap = ConcurrentHashMap<String, PendingBufferItem>()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun registerListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun unregisterListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        mainHandler.post {
            for (listener in listeners) {
                listener.invoke()
            }
        }
    }

    fun getTasks(): List<TaskEvent> = tasksList.toList()

    fun getTaskById(taskId: String): TaskEvent? = tasksList.find { it.id == taskId }

    fun getPendingTasks(): List<TaskEvent> = tasksList.filter { it.status == TaskStatus.PENDING }

    fun getScheduledActiveTasks(): List<TaskEvent> = tasksList
        .filter { (it.status == TaskStatus.CALENDAR_ADDED || it.status == TaskStatus.TODO_SAVED) && !it.isCompleted }
        .sortedBy { it.startTimeMillis }

    fun getCompletedTasks(): List<TaskEvent> = tasksList
        .filter { (it.status == TaskStatus.CALENDAR_ADDED || it.status == TaskStatus.TODO_SAVED) && it.isCompleted }
        .sortedByDescending { it.completedAt ?: it.createdAt }

    fun getWhitelistItems(): List<AppWhitelistItem> = whitelistOrder.mapNotNull { whitelistMap[it] }

    fun isPackageWhitelisted(packageName: String): Boolean {
        if (packageName == "com.example.finalproject" || packageName == "android" || packageName.startsWith("com.android.")) {
            return false
        }
        return whitelistMap[packageName]?.isEnabled == true
    }

    fun setPackageWhitelisted(packageName: String, enabled: Boolean) {
        whitelistMap[packageName]?.isEnabled = enabled
        notifyListeners()
    }

    // Sender / Source Filter Rules
    private val senderFilterRules = CopyOnWriteArrayList<com.example.finalproject.model.SenderFilterRule>().apply {
        add(com.example.finalproject.model.SenderFilterRule(packageName = "jp.naver.line.android", sourceApp = "LINE", senderKeyword = "雅婷"))
        add(com.example.finalproject.model.SenderFilterRule(packageName = "jp.naver.line.android", sourceApp = "LINE", senderKeyword = "品牌營運長"))
        add(com.example.finalproject.model.SenderFilterRule(packageName = "com.google.android.gm", sourceApp = "Gmail", senderKeyword = "籌備組"))
        add(com.example.finalproject.model.SenderFilterRule(packageName = "com.google.android.gm", sourceApp = "Gmail", senderKeyword = "Sarah"))
        add(com.example.finalproject.model.SenderFilterRule(packageName = "com.instagram.android", sourceApp = "Instagram", senderKeyword = "design_studio"))
        add(com.example.finalproject.model.SenderFilterRule(packageName = "com.instagram.android", sourceApp = "Instagram", senderKeyword = "Alex"))
    }

    fun getSenderFilterRules(): List<com.example.finalproject.model.SenderFilterRule> = senderFilterRules.toList()

    fun addSenderFilterRule(rule: com.example.finalproject.model.SenderFilterRule) {
        senderFilterRules.add(rule)
        notifyListeners()
    }

    fun removeSenderFilterRule(ruleId: String) {
        senderFilterRules.removeAll { it.id == ruleId }
        notifyListeners()
    }

    /**
     * Checks if the sender name matches the user's configured Sender Filter Rules for this app.
     * If NO rules are configured/enabled for this package -> capture all senders by default.
     * If rules ARE configured/enabled -> only capture if sender contains at least one enabled keyword.
     */
    fun isSenderAllowed(packageName: String, senderName: String): Boolean {
        if (!isPackageWhitelisted(packageName)) return false

        val activeRulesForApp = senderFilterRules.filter {
            it.isEnabled && (it.packageName == packageName || it.packageName == "ALL" || packageName.lowercase().contains(it.sourceApp.lowercase()))
        }

        if (activeRulesForApp.isEmpty()) {
            return true // Default capture all senders if no specific sender rule defined
        }

        return activeRulesForApp.any { rule ->
            senderName.contains(rule.senderKeyword, ignoreCase = true)
        }
    }

    /**
     * Buffer notification with 5-8 second debounce window per sender
     */
    fun onNotificationReceived(
        context: android.content.Context? = null,
        sender: String,
        packageName: String,
        sourceAppName: String,
        text: String,
        debounceMillis: Long = 1500L,
        onLog: ((String) -> Unit)? = null
    ) {
        if (!isSenderAllowed(packageName, sender)) {
            onLog?.invoke("［來源過濾攔截］發送者『$sender』未符合指定關鍵字過濾規則，忽略此推播。")
            return
        }

        val key = "$packageName:$sender"
        onLog?.invoke("［收到通知片段］來源：$sourceAppName｜發送者：$sender｜內容：\"$text\"")

        var bufferItem = debounceMap[key]
        if (bufferItem != null && bufferItem.runnable != null) {
            // Cancel existing timer (debounce reset)
            mainHandler.removeCallbacks(bufferItem.runnable!!)
            bufferItem.textBuilder.append(" ").append(text)
            onLog?.invoke("［防抖機制觸發］檢測到同發送者連續訊息，自動合併內文中...")
        } else {
            bufferItem = PendingBufferItem(sender, packageName, sourceAppName)
            bufferItem.textBuilder.append(text)
            debounceMap[key] = bufferItem
        }

        val runnable = Runnable {
            val combinedText = bufferItem.textBuilder.toString()
            debounceMap.remove(key)
            onLog?.invoke("［NLP 語意引擎啟動］邊緣計算中，檢測時間與任務名稱...")

            val event = NlpTemporalParser.parse(sender, combinedText, sourceAppName)
            if (event.isQuestion) {
                onLog?.invoke("［問句過濾］偵測為疑問／確認語句（如「可以開會嗎」），自動過濾略過，不納入行程卡片！")
                return@Runnable
            }
            if (!event.hasTimeInfo) {
                onLog?.invoke("［時間語意過濾］訊息內文不包含任何有效時間或死線資訊（如一般聊天對話），自動過濾略過，不跳出懸浮快訊！")
                return@Runnable
            }

            tasksList.add(0, event) // insert at top
            onLog?.invoke("［解析成功］標題: 「${event.title}」｜時間: ${event.formattedTimeText}")

            context?.let { ctx ->
                com.example.finalproject.util.NotificationHelper.showHeadsUpNotification(ctx, event)
            }

            notifyListeners()
        }

        bufferItem.runnable = runnable
        mainHandler.postDelayed(runnable, debounceMillis)
    }

    fun updateTaskStatus(taskId: String, newStatus: TaskStatus) {
        val task = tasksList.find { it.id == taskId }
        if (task != null) {
            task.status = newStatus
            if (newStatus == TaskStatus.CALENDAR_ADDED || newStatus == TaskStatus.TODO_SAVED) {
                task.isCompleted = false
                task.completedAt = null
            }
            notifyListeners()
        }
    }

    fun toggleTaskCompleted(taskId: String, completed: Boolean) {
        val task = tasksList.find { it.id == taskId }
        if (task != null) {
            task.isCompleted = completed
            task.completedAt = if (completed) System.currentTimeMillis() else null
            notifyListeners()
        }
    }

    fun updateTaskDetails(
        taskId: String,
        title: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        formattedTimeText: String,
        note: String
    ) {
        val task = tasksList.find { it.id == taskId }
        if (task != null) {
            task.title = title
            task.startTimeMillis = startTimeMillis
            task.endTimeMillis = endTimeMillis
            task.formattedTimeText = formattedTimeText
            task.note = note
            notifyListeners()
        }
    }

    fun deleteTask(taskId: String) {
        if (tasksList.removeAll { it.id == taskId }) {
            notifyListeners()
        }
    }

    fun clearCompletedTasks(): Int {
        val before = tasksList.size
        tasksList.removeAll { it.isCompleted }
        val removed = before - tasksList.size
        if (removed > 0) {
            notifyListeners()
        }
        return removed
    }

    fun clearAllTasks() {
        tasksList.clear()
        notifyListeners()
    }
}
