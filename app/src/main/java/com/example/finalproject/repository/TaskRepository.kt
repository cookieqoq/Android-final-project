package com.example.finalproject.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.finalproject.model.AppWhitelistItem
import com.example.finalproject.model.FilterRuleMode
import com.example.finalproject.model.SenderFilterRule
import com.example.finalproject.model.TaskCategory
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.model.TaskStatus
import com.example.finalproject.parser.NlpTemporalParser
import com.example.finalproject.widget.TodoWidgetProvider
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

object TaskRepository {

    private data class CuratedAppSpec(
        val packageName: String,
        val defaultName: String,
        val iconName: String
    )

    private val curatedApps = listOf(
        CuratedAppSpec("jp.naver.line.android", "LINE", "ic_line"),
        CuratedAppSpec("com.discord", "Discord", "ic_discord"),
        CuratedAppSpec("com.google.android.gm", "Gmail", "ic_gmail"),
        CuratedAppSpec("com.instagram.android", "Instagram", "ic_instagram"),
        CuratedAppSpec("com.google.android.apps.messaging", "簡訊", "ic_sms"),
        CuratedAppSpec("com.shopee.tw", "蝦皮購物", "ic_shopee")
    )

    private val curatedOrderMap: Map<String, Int> = curatedApps
        .mapIndexed { index, spec -> spec.packageName to index }
        .toMap()

    private val tasksList = CopyOnWriteArrayList<TaskEvent>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    // Persisted enabled package names — ALWAYS defaults to empty (all OFF) for privacy!
    private val enabledWhitelistPackages = ConcurrentHashMap.newKeySet<String>()

    // Discovered + curated app catalog (keyed by packageName)
    private val whitelistCatalog = ConcurrentHashMap<String, AppWhitelistItem>()

    // User-configured sender filter rules (defaults to empty; persisted locally)
    private val senderFilterRules = CopyOnWriteArrayList<SenderFilterRule>()

    @Volatile
    private var storage: TaskStorage? = null

    @Volatile
    private var isInitialized: Boolean = false

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var ownPackageName: String = "com.example.finalproject"

    // Debounce Buffer & Deduplication State (guarded by debounceLock)
    private val debounceLock = Any()

    private class PendingBufferItem(
        val sender: String,
        val packageName: String,
        val sourceApp: String,
        val fragments: MutableList<String> = mutableListOf(),
        var runnable: Runnable? = null
    ) {
        fun appendFragmentIfNew(rawText: String): Boolean {
            val trimmed = rawText.trim()
            if (trimmed.isEmpty()) return false
            val normNew = normalizeForDedup(trimmed)
            if (fragments.any { isSameOrSenderPrefixedText(normalizeForDedup(it), normNew) }) {
                return false
            }
            fragments.add(trimmed)
            return true
        }

        fun combinedText(): String = fragments.joinToString(" ")
    }

    private data class RecentNotificationEntry(
        val packageName: String,
        val notificationKey: String?,
        val notificationTimestamp: Long,
        val normalizedText: String,
        val receivedAtMillis: Long
    )

    private const val RECENT_EXACT_DEDUP_WINDOW_MILLIS = 120_000L
    private const val RECENT_CROSS_SENDER_DEDUP_WINDOW_MILLIS = 30_000L
    private const val RECENT_TASK_DEDUP_WINDOW_MILLIS = 60_000L

    private val debounceMap = HashMap<String, PendingBufferItem>()
    private val recentNotifications = ArrayDeque<RecentNotificationEntry>()

    private fun mainHandlerOrNull(): Handler? {
        return runCatching {
            Looper.getMainLooper()?.let { Handler(it) }
        }.getOrNull()
    }

    init {
        seedCuratedCatalog(installedPackages = emptySet())
    }

    /**
     * Lightweight initialization for background notification capture without rescanning installed apps.
     */
    fun ensureInitialized(context: Context) {
        val appContext = context.applicationContext
        appContextRef = appContext
        ownPackageName = appContext.packageName
        if (!isInitialized) {
            synchronized(this) {
                if (!isInitialized) {
                    val store = AndroidLocalTaskStore(appContext)
                    storage = store
                    loadFromStorage(store)
                    isInitialized = true
                }
            }
        }
    }

    /**
     * Initializes on-device persistence and refreshes installed apps.
     * Safe to call multiple times (idempotent for storage load).
     */
    fun init(context: Context) {
        ensureInitialized(context)
        refreshInstalledApps(context.applicationContext)
    }

    /**
     * Test hook for JVM unit tests using an in-memory TaskStorage without Android Context.
     */
    internal fun initForTesting(testStorage: TaskStorage) {
        synchronized(this) {
            appContextRef = null
            storage = testStorage
            synchronized(debounceLock) {
                debounceMap.clear()
                recentNotifications.clear()
            }
            loadFromStorage(testStorage)
            seedCuratedCatalog(installedPackages = emptySet())
            isInitialized = true
        }
    }

    private fun loadFromStorage(store: TaskStorage) {
        tasksList.clear()
        tasksList.addAll(store.loadTasks())

        enabledWhitelistPackages.clear()
        enabledWhitelistPackages.addAll(
            store.loadEnabledWhitelistPackages().filterNot { isBlockedSystemPackage(it) }
        )

        senderFilterRules.clear()
        senderFilterRules.addAll(store.loadSenderFilterRules())
    }

    private fun seedCuratedCatalog(installedPackages: Set<String>) {
        for (spec in curatedApps) {
            val existing = whitelistCatalog[spec.packageName]
            whitelistCatalog[spec.packageName] = AppWhitelistItem(
                packageName = spec.packageName,
                appName = existing?.appName ?: spec.defaultName,
                isEnabled = enabledWhitelistPackages.contains(spec.packageName),
                iconName = spec.iconName,
                isCommonApp = true,
                isInstalled = installedPackages.contains(spec.packageName)
            )
        }
    }

    /**
     * Dynamically queries installed launcher apps on the device and merges them with curated apps.
     * Newly discovered apps always default to OFF (isEnabled = false).
     */
    fun refreshInstalledApps(context: Context) {
        val pm = context.packageManager
        val installedSet = HashSet<String>()
        val discovered = LinkedHashMap<String, String>()

        val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    launcherIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            }
        }.getOrDefault(emptyList())

        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (isBlockedSystemPackage(pkg)) continue
            installedSet.add(pkg)
            if (!discovered.containsKey(pkg)) {
                val label = runCatching { info.loadLabel(pm).toString() }.getOrNull()
                    ?.trim()
                    .orEmpty()
                discovered[pkg] = label.ifEmpty { pkg }
            }
        }

        whitelistCatalog.clear()

        // 1. Always include curated common apps so they are easy to find/test
        for (spec in curatedApps) {
            val resolvedName = discovered[spec.packageName] ?: spec.defaultName
            whitelistCatalog[spec.packageName] = AppWhitelistItem(
                packageName = spec.packageName,
                appName = resolvedName,
                isEnabled = enabledWhitelistPackages.contains(spec.packageName),
                iconName = spec.iconName,
                isCommonApp = true,
                isInstalled = installedSet.contains(spec.packageName)
            )
        }

        // 2. Add all other installed user apps (default OFF unless already enabled by user)
        for ((pkg, label) in discovered) {
            if (whitelistCatalog.containsKey(pkg)) continue
            whitelistCatalog[pkg] = AppWhitelistItem(
                packageName = pkg,
                appName = label,
                isEnabled = enabledWhitelistPackages.contains(pkg),
                iconName = "ic_app",
                isCommonApp = false,
                isInstalled = true
            )
        }

        // 3. Preserve any previously enabled package even if not in launcher list
        for (pkg in enabledWhitelistPackages) {
            if (!whitelistCatalog.containsKey(pkg) && !isBlockedSystemPackage(pkg)) {
                val label = resolveLabelFromPackageManager(context, pkg) ?: pkg
                whitelistCatalog[pkg] = AppWhitelistItem(
                    packageName = pkg,
                    appName = label,
                    isEnabled = true,
                    iconName = "ic_app",
                    isCommonApp = false,
                    isInstalled = installedSet.contains(pkg)
                )
            }
        }
    }

    private fun resolveLabelFromPackageManager(context: Context, packageName: String): String? {
        return runCatching {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    fun resolveAppName(context: Context?, packageName: String): String {
        whitelistCatalog[packageName]?.appName?.let { return it }
        curatedApps.find { it.packageName == packageName }?.defaultName?.let { return it }
        if (context != null) {
            resolveLabelFromPackageManager(context, packageName)?.let { return it }
        }
        return packageName
    }

    private fun isBlockedSystemPackage(packageName: String): Boolean {
        return packageName == ownPackageName ||
            packageName == "com.example.finalproject" ||
            packageName == "android" ||
            packageName == "com.android.systemui" ||
            packageName == "com.android.settings"
    }

    fun registerListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun unregisterListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        val handler = mainHandlerOrNull()
        if (handler != null) {
            handler.post {
                for (listener in listeners) {
                    listener.invoke()
                }
            }
        } else {
            for (listener in listeners) {
                listener.invoke()
            }
        }
    }

    fun saveTasks() {
        storage?.saveTasks(tasksList.toList())
        appContextRef?.let { ctx ->
            runCatching { TodoWidgetProvider.requestWidgetUpdate(ctx) }
        }
    }

    fun getTasks(): List<TaskEvent> = tasksList.toList()

    fun getTaskById(taskId: String): TaskEvent? = tasksList.find { it.id == taskId }

    fun getPendingTasks(): List<TaskEvent> = tasksList
        .filter { it.status == TaskStatus.PENDING }
        .sortedByDescending { it.isPriority }

    fun getPriorityPendingCount(): Int = tasksList
        .count { it.status == TaskStatus.PENDING && it.isPriority }

    fun getScheduledActiveTasks(): List<TaskEvent> = tasksList
        .filter { (it.status == TaskStatus.CALENDAR_ADDED || it.status == TaskStatus.TODO_SAVED) && !it.isCompleted }
        .sortedWith(compareByDescending<TaskEvent> { it.isPriority }.thenBy { it.startTimeMillis })

    fun getCompletedTasks(): List<TaskEvent> = tasksList
        .filter { (it.status == TaskStatus.CALENDAR_ADDED || it.status == TaskStatus.TODO_SAVED) && it.isCompleted }
        .sortedByDescending { it.completedAt ?: it.createdAt }

    /**
     * Returns whitelist items sorted cleanly:
     * 1. Enabled apps first
     * 2. Curated common communication apps
     * 3. Remaining installed apps alphabetically
     */
    fun getWhitelistItems(): List<AppWhitelistItem> {
        return whitelistCatalog.values
            .map { item -> item.copy(isEnabled = enabledWhitelistPackages.contains(item.packageName)) }
            .sortedWith(
                compareByDescending<AppWhitelistItem> { it.isEnabled }
                    .thenByDescending { it.isCommonApp }
                    .thenBy { curatedOrderMap[it.packageName] ?: Int.MAX_VALUE }
                    .thenBy { it.appName.lowercase() }
            )
    }

    fun getEnabledWhitelistCount(): Int = enabledWhitelistPackages.size

    fun isPackageWhitelisted(packageName: String): Boolean {
        if (isBlockedSystemPackage(packageName)) {
            return false
        }
        return enabledWhitelistPackages.contains(packageName)
    }

    fun setPackageWhitelisted(packageName: String, enabled: Boolean) {
        if (isBlockedSystemPackage(packageName)) return
        if (enabled) {
            enabledWhitelistPackages.add(packageName)
        } else {
            enabledWhitelistPackages.remove(packageName)
        }
        whitelistCatalog[packageName]?.isEnabled = enabled
        storage?.saveEnabledWhitelistPackages(enabledWhitelistPackages.toSet())
        notifyListeners()
    }

    fun getSenderFilterRules(): List<SenderFilterRule> = senderFilterRules.toList()

    fun addSenderFilterRule(rule: SenderFilterRule) {
        senderFilterRules.add(rule)
        storage?.saveSenderFilterRules(senderFilterRules.toList())
        notifyListeners()
    }

    fun removeSenderFilterRule(ruleId: String) {
        if (senderFilterRules.removeAll { it.id == ruleId }) {
            storage?.saveSenderFilterRules(senderFilterRules.toList())
            notifyListeners()
        }
    }

    /**
     * Checks if the sender name matches the user's configured ALLOW rules for this app.
     * - First requires the package to be explicitly enabled in the whitelist (default OFF).
     * - If NO ALLOW rules are configured for this package -> capture all senders from this whitelisted app.
     * - If ALLOW rules ARE configured -> only capture if sender contains at least one enabled ALLOW keyword.
     */
    fun isSenderAllowed(packageName: String, senderName: String): Boolean {
        if (!isPackageWhitelisted(packageName)) return false

        val activeAllowRules = senderFilterRules.filter {
            it.isEnabled &&
                it.mode == FilterRuleMode.ALLOW &&
                (it.packageName == packageName || it.packageName == "ALL")
        }

        if (activeAllowRules.isEmpty()) {
            return true
        }

        return activeAllowRules.any { rule ->
            senderName.contains(rule.senderKeyword, ignoreCase = true)
        }
    }

    /**
     * Returns the matched exclusion keyword if sender or text hits an active EXCLUDE rule.
     */
    fun findMatchingExcludeKeyword(packageName: String, senderName: String, text: String): String? {
        val activeExcludeRules = senderFilterRules.filter {
            it.isEnabled &&
                it.mode == FilterRuleMode.EXCLUDE &&
                (it.packageName == packageName || it.packageName == "ALL")
        }
        return activeExcludeRules.firstOrNull { rule ->
            senderName.contains(rule.senderKeyword, ignoreCase = true) ||
                text.contains(rule.senderKeyword, ignoreCase = true)
        }?.senderKeyword
    }

    /**
     * Returns true if sender or text matches any active PRIORITY rule for this app.
     */
    fun matchesPriorityRule(packageName: String, senderName: String, text: String): Boolean {
        val activePriorityRules = senderFilterRules.filter {
            it.isEnabled &&
                it.mode == FilterRuleMode.PRIORITY &&
                (it.packageName == packageName || it.packageName == "ALL")
        }
        return activePriorityRules.any { rule ->
            senderName.contains(rule.senderKeyword, ignoreCase = true) ||
                text.contains(rule.senderKeyword, ignoreCase = true)
        }
    }

    internal fun normalizeForDedup(text: String): String {
        return text.trim()
            .replace(Regex("\\s+"), " ")
            .lowercase()
    }

    internal fun isSameOrSenderPrefixedText(normA: String, normB: String): Boolean {
        if (normA.isEmpty() || normB.isEmpty()) return false
        if (normA == normB) return true
        val shorter = if (normA.length <= normB.length) normA else normB
        val longer = if (normA.length <= normB.length) normB else normA
        if (shorter.length < 4) return false
        if (!longer.endsWith(shorter)) return false
        val prefix = longer.substring(0, longer.length - shorter.length).trimEnd()
        return prefix.endsWith(":") ||
            prefix.endsWith("：") ||
            prefix.endsWith("-") ||
            prefix.endsWith("｜")
    }

    private fun isDuplicateRecentNotificationLocked(
        packageName: String,
        notificationKey: String?,
        notificationTimestamp: Long,
        normalizedText: String,
        nowMillis: Long
    ): Boolean {
        while (recentNotifications.isNotEmpty() &&
            nowMillis - recentNotifications.first().receivedAtMillis > RECENT_EXACT_DEDUP_WINDOW_MILLIS
        ) {
            recentNotifications.removeFirst()
        }

        return recentNotifications.any { entry ->
            if (entry.packageName != packageName) return@any false
            val ageMillis = nowMillis - entry.receivedAtMillis
            val sameKeyAndTimestamp = !notificationKey.isNullOrBlank() &&
                entry.notificationKey == notificationKey &&
                notificationTimestamp > 0L &&
                entry.notificationTimestamp == notificationTimestamp &&
                isSameOrSenderPrefixedText(entry.normalizedText, normalizedText)

            val sameExactTextWithinWindow = entry.normalizedText == normalizedText &&
                ageMillis <= RECENT_EXACT_DEDUP_WINDOW_MILLIS

            val senderPrefixedWithinShortWindow = ageMillis <= RECENT_CROSS_SENDER_DEDUP_WINDOW_MILLIS &&
                isSameOrSenderPrefixedText(entry.normalizedText, normalizedText)

            sameKeyAndTimestamp || sameExactTextWithinWindow || senderPrefixedWithinShortWindow
        }
    }

    private fun isDuplicateExistingTask(
        event: TaskEvent,
        nowMillis: Long
    ): Boolean {
        val normEventText = normalizeForDedup(event.originalText)
        val normEventTitle = normalizeForDedup(event.title)
        return tasksList.any { existing ->
            if (existing.sourceApp != event.sourceApp) return@any false
            val normExistingText = normalizeForDedup(existing.originalText)
            val textMatches = isSameOrSenderPrefixedText(normExistingText, normEventText)
            if (existing.status == TaskStatus.PENDING) {
                val sameTitleAndTime = existing.startTimeMillis == event.startTimeMillis &&
                    normalizeForDedup(existing.title) == normEventTitle
                textMatches || sameTitleAndTime
            } else {
                textMatches && (nowMillis - existing.createdAt) <= RECENT_TASK_DEDUP_WINDOW_MILLIS
            }
        }
    }

    /**
     * Buffers incoming notifications per sender, deduplicates repeated system/app reposts,
     * runs on-device NLP parsing, and silently collects valid time-bound events into the
     * Pending Inbox without firing popups, sound, or vibration.
     */
    fun onNotificationReceived(
        context: Context? = null,
        sender: String,
        packageName: String,
        sourceAppName: String,
        text: String,
        debounceMillis: Long = 1500L,
        notificationKey: String? = null,
        notificationTimestamp: Long = 0L,
        isSimulated: Boolean = false,
        onLog: ((String) -> Unit)? = null
    ) {
        if (!isPackageWhitelisted(packageName)) {
            onLog?.invoke("［白名單未開啟］「$sourceAppName」尚未開啟監聽白名單，已依隱私保護略過。")
            return
        }

        val trimmedText = text.trim()
        if (trimmedText.isEmpty()) return

        val excludedKeyword = findMatchingExcludeKeyword(packageName, sender, trimmedText)
        if (excludedKeyword != null) {
            onLog?.invoke("［排除規則攔截］命中排除關鍵字『$excludedKeyword』，已略過此通知。")
            return
        }

        if (!isSenderAllowed(packageName, sender)) {
            onLog?.invoke("［來源過濾攔截］發送者『$sender』未符合僅收發送者規則，略過此通知。")
            return
        }

        val normalizedText = normalizeForDedup(trimmedText)
        val nowMillis = System.currentTimeMillis()
        val key = "$packageName:$sender"
        val handler = mainHandlerOrNull()

        var mergedExisting = false
        var scheduledRunnable: Runnable? = null

        synchronized(debounceLock) {
            if (!isSimulated && isDuplicateRecentNotificationLocked(
                    packageName = packageName,
                    notificationKey = notificationKey,
                    notificationTimestamp = notificationTimestamp,
                    normalizedText = normalizedText,
                    nowMillis = nowMillis
                )
            ) {
                onLog?.invoke("［重複通知略過］近期已處理過相同通知片段，略過重複抓取。")
                return
            }

            if (!isSimulated) {
                recentNotifications.addLast(
                    RecentNotificationEntry(
                        packageName = packageName,
                        notificationKey = notificationKey,
                        notificationTimestamp = notificationTimestamp,
                        normalizedText = normalizedText,
                        receivedAtMillis = nowMillis
                    )
                )
            }

            val existingBuffer = debounceMap[key]
            val bufferItem = if (existingBuffer != null) {
                existingBuffer.runnable?.let { handler?.removeCallbacks(it) }
                if (!existingBuffer.appendFragmentIfNew(trimmedText)) {
                    // Identical fragment already buffered; keep existing timer alive if present
                    val prev = existingBuffer.runnable
                    if (prev != null && handler != null && debounceMillis > 0L) {
                        handler.postDelayed(prev, debounceMillis)
                    }
                    return
                }
                mergedExisting = true
                existingBuffer
            } else {
                PendingBufferItem(sender, packageName, sourceAppName).also {
                    it.appendFragmentIfNew(trimmedText)
                    debounceMap[key] = it
                }
            }

            lateinit var runnableRef: Runnable
            runnableRef = Runnable {
                val combinedText = synchronized(debounceLock) {
                    // Abort if a newer fragment superseded this runnable before it entered the lock
                    if (debounceMap[key] !== bufferItem || bufferItem.runnable !== runnableRef) {
                        return@Runnable
                    }
                    debounceMap.remove(key)
                    bufferItem.combinedText()
                }

                val combinedExcluded = findMatchingExcludeKeyword(packageName, sender, combinedText)
                if (combinedExcluded != null) {
                    onLog?.invoke("［排除規則攔截］合併後命中排除關鍵字『$combinedExcluded』，已略過。")
                    return@Runnable
                }

                onLog?.invoke("［本機語意解析］邊緣運算中，擷取日期時間與事件...")

                val event = NlpTemporalParser.parse(sender, combinedText, sourceAppName)
                if (event.isNoise) {
                    onLog?.invoke("［雜訊過濾］偵測為${event.noiseReason}，已自動略過，不納入待確認清單。")
                    return@Runnable
                }
                if (event.isQuestion) {
                    onLog?.invoke("［問句過濾］偵測為疑問／確認語句，已自動略過，不納入待確認清單。")
                    return@Runnable
                }
                if (!event.hasTimeInfo) {
                    onLog?.invoke("［無時間資訊］訊息未包含明確日期或截止時間，已自動略過。")
                    return@Runnable
                }

                // Apply priority tagging if matched
                if (matchesPriorityRule(packageName, sender, combinedText)) {
                    event.isPriority = true
                }

                // Final safety dedup before storing into Pending Inbox
                val added = synchronized(debounceLock) {
                    if (!isSimulated && isDuplicateExistingTask(event, System.currentTimeMillis())) {
                        false
                    } else {
                        tasksList.add(0, event)
                        true
                    }
                }
                if (!added) {
                    onLog?.invoke("［重複任務略過］待確認清單已有相同行程，已略過重複建立：「${event.title}」")
                    return@Runnable
                }

                saveTasks()
                val priorityTag = if (event.isPriority) "［★ 優先置頂］" else ""
                onLog?.invoke("［安靜收入待確認清單］$priorityTag 標題: 「${event.title}」｜時間: ${event.formattedTimeText}（無彈窗／無震動干擾）")

                notifyListeners()
            }

            bufferItem.runnable = runnableRef
            if (handler != null && debounceMillis > 0L) {
                handler.postDelayed(runnableRef, debounceMillis)
            } else {
                scheduledRunnable = runnableRef
            }
        }

        onLog?.invoke("［收到通知片段］來源：$sourceAppName｜發送者：$sender｜內容：\"$trimmedText\"")
        if (mergedExisting) {
            onLog?.invoke("［防抖機制觸發］檢測到同發送者連續訊息，自動合併內文中...")
        }
        scheduledRunnable?.run()
    }

    /**
     * Imports user-pasted text or on-device OCR text directly into the silent Pending Inbox.
     * Unlike passive notification capture, manual import preserves the item even when no explicit
     * date/time is detected so the user can adjust time on the detail screen.
     */
    fun importManualText(
        rawText: String,
        sourceAppName: String = "手動匯入",
        senderName: String = "手動匯入"
    ): TaskEvent? {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) return null

        val parsed = NlpTemporalParser.parse(senderName, cleaned, sourceAppName)
        val event = if (parsed.hasTimeInfo) {
            parsed
        } else {
            val fallbackTitle = parsed.title.takeIf { it.isNotBlank() && it != "待辦工作事項" }
                ?: cleaned.lineSequence().firstOrNull { it.isNotBlank() }?.take(40)?.trim()
                ?: "待確認事項"
            parsed.copy(
                title = fallbackTitle,
                hasTimeInfo = false,
                isQuestion = false,
                isNoise = false,
                noiseReason = "",
                note = "未偵測到明確時間，可點選編輯調整",
                category = NlpTemporalParser.classifyCategory(senderName, cleaned)
            )
        }

        if (matchesPriorityRule("ALL", senderName, cleaned)) {
            event.isPriority = true
        }

        tasksList.add(0, event)
        saveTasks()
        notifyListeners()
        return event
    }

    fun updateTaskStatus(taskId: String, newStatus: TaskStatus) {
        val task = tasksList.find { it.id == taskId }
        if (task != null) {
            task.status = newStatus
            if (newStatus == TaskStatus.CALENDAR_ADDED || newStatus == TaskStatus.TODO_SAVED) {
                task.isCompleted = false
                task.completedAt = null
            }
            saveTasks()
            notifyListeners()
        }
    }

    fun toggleTaskCompleted(taskId: String, completed: Boolean) {
        val task = tasksList.find { it.id == taskId }
        if (task != null) {
            task.isCompleted = completed
            task.completedAt = if (completed) System.currentTimeMillis() else null
            saveTasks()
            notifyListeners()
        }
    }

    fun updateTaskDetails(
        taskId: String,
        title: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        formattedTimeText: String,
        note: String,
        category: TaskCategory? = null
    ) {
        val task = tasksList.find { it.id == taskId }
        if (task != null) {
            task.title = title
            task.startTimeMillis = startTimeMillis
            task.endTimeMillis = endTimeMillis
            task.formattedTimeText = formattedTimeText
            task.note = note
            if (category != null) {
                task.category = category
            }
            saveTasks()
            notifyListeners()
        }
    }

    fun deleteTask(taskId: String) {
        if (tasksList.removeAll { it.id == taskId }) {
            saveTasks()
            notifyListeners()
        }
    }

    fun clearCompletedTasks(): Int {
        val before = tasksList.size
        tasksList.removeAll { it.isCompleted }
        val removed = before - tasksList.size
        if (removed > 0) {
            saveTasks()
            notifyListeners()
        }
        return removed
    }

    fun clearAllTasks() {
        tasksList.clear()
        saveTasks()
        notifyListeners()
    }
}
