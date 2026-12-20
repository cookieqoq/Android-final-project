package com.example.finalproject

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.method.ScrollingMovementMethod
import android.view.View
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.finalproject.databinding.ActivityMainBinding
import com.example.finalproject.databinding.DialogQuickImportBinding
import com.example.finalproject.model.TaskCategory
import com.example.finalproject.model.TaskStatus
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.ui.TaskCardAdapter
import com.example.finalproject.ui.TodoTaskAdapter
import com.example.finalproject.util.CalendarHelper
import com.example.finalproject.util.NotificationPermissionHelper
import com.example.finalproject.util.PomodoroTimerManager
import com.example.finalproject.util.SampleData
import com.example.finalproject.util.ScreenshotOcrHelper
import com.google.android.material.chip.Chip
import com.google.android.material.tabs.TabLayout

class MainActivity : BaseFontScaleActivity() {

    companion object {
        const val EXTRA_TARGET_TAB = "extra_target_tab"
    }

    private lateinit var binding: ActivityMainBinding

    private lateinit var pendingCardAdapter: TaskCardAdapter
    private lateinit var scheduledTodoAdapter: TodoTaskAdapter
    private lateinit var completedTodoAdapter: TodoTaskAdapter

    private var pomodoroPromptDialog: androidx.appcompat.app.AlertDialog? = null
    private var quickImportDialog: androidx.appcompat.app.AlertDialog? = null
    private var activeImportBinding: DialogQuickImportBinding? = null
    private var lastImportUsedOcr: Boolean = false
    private var selectedCategoryFilter: TaskCategory? = null
    private var lastShownPromptToken: Long = -1L

    private val screenshotPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            if (activeImportBinding == null || quickImportDialog?.isShowing != true) {
                showQuickImportDialog(initialImageUri = uri)
            } else {
                runOcrIntoActiveImportDialog(uri)
            }
        }
    }

    private val repoListener: () -> Unit = {
        updateAllViews()
    }

    private val pomodoroListener: () -> Unit = {
        updatePomodoroUI()
    }

    private val logStringBuilder = java.lang.StringBuilder("[System Ready] FlowCatch 零手動行程自動化系統已啟動\n")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val initialHeaderTopPadding = binding.headerContainer.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.headerContainer.setPadding(
                binding.headerContainer.paddingLeft,
                initialHeaderTopPadding + systemBars.top,
                binding.headerContainer.paddingRight,
                binding.headerContainer.paddingBottom
            )
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            insets
        }

        // Initialize local persistence, notification channels & Pomodoro settings
        TaskRepository.init(this)
        com.example.finalproject.util.NotificationHelper.createNotificationChannel(this)
        PomodoroTimerManager.init(this)

        // Request Permissions if needed
        requestRequiredPermissions()

        setupRecyclerViews()
        setupTabs()
        setupSandboxUI()
        setupPermissionBanner()
        setupSettingsButton()
        setupCategoryFilter()

        binding.btnQuickImport.setOnClickListener {
            showQuickImportDialog()
        }

        binding.btnEmptyOpenWhitelist.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.tvHeaderMiniTimer.setOnClickListener {
            if (PomodoroTimerManager.timerState == PomodoroTimerManager.TimerState.WORK_FINISHED_PROMPT) {
                showWorkFinishedPromptDialog()
            } else {
                binding.tabLayout.getTabAt(2)?.select()
            }
        }

        // Register Repository & Pomodoro listeners for live UI sync
        TaskRepository.registerListener(repoListener)
        PomodoroTimerManager.registerListener(pomodoroListener)

        // Initial view load
        updateAllViews()

        // Handle incoming Android Share Intent or Widget target tab selection
        applyTargetTabFromIntent(intent)
        handleIncomingShareIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyTargetTabFromIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun applyTargetTabFromIntent(incomingIntent: Intent?) {
        val targetTab = incomingIntent?.getIntExtra(EXTRA_TARGET_TAB, -1) ?: -1
        if (targetTab in 0..3) {
            binding.tabLayout.getTabAt(targetTab)?.select()
            incomingIntent?.removeExtra(EXTRA_TARGET_TAB)
        }
    }

    override fun onResume() {
        super.onResume()
        checkPermissionState()
        updateAllViews()
    }

    override fun onDestroy() {
        pomodoroPromptDialog?.dismiss()
        pomodoroPromptDialog = null
        quickImportDialog?.dismiss()
        quickImportDialog = null
        activeImportBinding = null
        TaskRepository.unregisterListener(repoListener)
        PomodoroTimerManager.unregisterListener(pomodoroListener)
        super.onDestroy()
    }

    private fun requestRequiredPermissions() {
        val permissionsList = mutableListOf(
            android.Manifest.permission.READ_CALENDAR,
            android.Manifest.permission.WRITE_CALENDAR
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            permissionsList.add(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = permissionsList.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 100)
        }
    }

    private fun setupPermissionBanner() {
        checkPermissionState()
        binding.btnGrantPermission.setOnClickListener {
            showPrivacyPermissionDialog()
        }
        binding.viewPermissionDot.setOnClickListener {
            Toast.makeText(this, "🟢 系統通知監聽服務：已啟用", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showPrivacyPermissionDialog() {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("開啟通知讀取前，請安心確認")
            .setMessage(
                "• 預設全部關閉：未勾選的網銀、健保快易通與私人對話絕不讀取。\n\n" +
                    "• 純本機端解析：通知文字只留在手機內處理，不上傳任何雲端伺服器。\n\n" +
                    "• 不影響他處響鈴：絕不關閉其他 App 的聲音與震動，家人急事不漏接。"
            )
            .setNegativeButton("稍後再說", null)
            .setPositiveButton("了解並前往授權") { _, _ ->
                NotificationPermissionHelper.openNotificationListenerSettings(this)
            }
            .show()
    }

    private fun setupCategoryFilter() {
        binding.chipGroupCategoryFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            selectedCategoryFilter = when (checkedId) {
                R.id.chipFilterWork -> TaskCategory.WORK
                R.id.chipFilterStudy -> TaskCategory.STUDY
                R.id.chipFilterMedical -> TaskCategory.MEDICAL
                R.id.chipFilterCommunity -> TaskCategory.COMMUNITY
                R.id.chipFilterErrand -> TaskCategory.ERRAND
                else -> null
            }
            updateAllViews()
        }
    }

    private fun handleIncomingShareIntent(incomingIntent: Intent?) {
        if (incomingIntent?.action != Intent.ACTION_SEND) return
        val mimeType = incomingIntent.type ?: return
        when {
            mimeType.startsWith("text/") -> {
                val sharedText = incomingIntent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                if (sharedText.isNotEmpty()) {
                    showQuickImportDialog(initialText = sharedText)
                }
            }
            mimeType.startsWith("image/") -> {
                val imageUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    incomingIntent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    incomingIntent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (imageUri != null) {
                    showQuickImportDialog(initialImageUri = imageUri)
                }
            }
        }
        // Prevent re-triggering on configuration recreation
        incomingIntent.action = Intent.ACTION_MAIN
    }

    private fun showQuickImportDialog(
        initialText: String = "",
        initialImageUri: Uri? = null
    ) {
        if (isFinishing || isDestroyed) return
        quickImportDialog?.dismiss()

        val dialogBinding = DialogQuickImportBinding.inflate(layoutInflater)
        activeImportBinding = dialogBinding
        lastImportUsedOcr = initialImageUri != null

        if (initialText.isNotBlank()) {
            dialogBinding.etImportText.setText(initialText)
        }

        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .setCancelable(true)
            .create()

        dialogBinding.btnCloseImport.setOnClickListener {
            dialog.dismiss()
        }

        dialogBinding.btnPickScreenshot.setOnClickListener {
            screenshotPickerLauncher.launch("image/*")
        }

        dialogBinding.btnConfirmImport.setOnClickListener {
            val text = dialogBinding.etImportText.text?.toString()?.trim().orEmpty()
            if (text.isEmpty()) {
                Toast.makeText(this, "請貼上文字或先選擇截圖辨識", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val sourceLabel = if (lastImportUsedOcr) "截圖辨識" else "手動匯入"
            val imported = TaskRepository.importManualText(
                rawText = text,
                sourceAppName = sourceLabel,
                senderName = sourceLabel
            )
            if (imported != null) {
                dialog.dismiss()
                val msg = if (imported.hasTimeInfo) {
                    "已解析並加入「待確認」清單"
                } else {
                    "已加入「待確認」（未偵測到時間，可點擊編輯）"
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                appendLog("［$sourceLabel］已新增「${imported.title}」（${imported.category.label}）")
                binding.tabLayout.getTabAt(0)?.select()
            }
        }

        dialog.setOnDismissListener {
            if (activeImportBinding === dialogBinding) {
                activeImportBinding = null
            }
        }
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        quickImportDialog = dialog
        dialog.show()

        if (initialImageUri != null) {
            runOcrIntoActiveImportDialog(initialImageUri)
        }
    }

    private fun runOcrIntoActiveImportDialog(imageUri: Uri) {
        val dialogBinding = activeImportBinding ?: return
        dialogBinding.tvImportOcrStatus.visibility = View.VISIBLE
        dialogBinding.tvImportOcrStatus.text = "本機截圖文字辨識中..."
        dialogBinding.btnPickScreenshot.isEnabled = false
        dialogBinding.btnConfirmImport.isEnabled = false

        ScreenshotOcrHelper.recognizeFromUri(
            context = this,
            imageUri = imageUri,
            onSuccess = { extractedText ->
                lastImportUsedOcr = true
                dialogBinding.btnPickScreenshot.isEnabled = true
                dialogBinding.btnConfirmImport.isEnabled = true
                dialogBinding.etImportText.setText(extractedText)
                dialogBinding.etImportText.setSelection(0)
                dialogBinding.tvImportOcrStatus.text = "已完成本機辨識，可捲動微調後按「加入待確認」"
            },
            onError = { errorMsg ->
                dialogBinding.btnPickScreenshot.isEnabled = true
                dialogBinding.btnConfirmImport.isEnabled = true
                dialogBinding.tvImportOcrStatus.text = errorMsg
            }
        )
    }

    private fun setupSettingsButton() {
        binding.btnOpenSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun checkPermissionState() {
        val granted = NotificationPermissionHelper.isNotificationListenerGranted(this)
        if (granted) {
            binding.viewPermissionDot.visibility = View.VISIBLE
            binding.btnGrantPermission.visibility = View.GONE
        } else {
            binding.viewPermissionDot.visibility = View.GONE
            binding.btnGrantPermission.visibility = View.VISIBLE
        }
    }

    private fun setupRecyclerViews() {
        // Tab 1: Pending Micro-Commit Cards
        pendingCardAdapter = TaskCardAdapter(
            tasks = emptyList(),
            onAddCalendarClicked = { task ->
                when (val result = CalendarHelper.addEventToCalendar(this, task)) {
                    is CalendarHelper.CalendarAddResult.DirectInserted -> {
                        TaskRepository.updateTaskStatus(task.id, TaskStatus.CALENDAR_ADDED)
                        appendLog("［使用者動作］已自動寫入日曆（${result.calendarName}）：標題「${task.title}」")
                    }
                    CalendarHelper.CalendarAddResult.OpenedCalendarIntent -> {
                        TaskRepository.updateTaskStatus(task.id, TaskStatus.CALENDAR_ADDED)
                        appendLog("［使用者動作］已開啟日曆預填畫面：標題「${task.title}」")
                    }
                    CalendarHelper.CalendarAddResult.NoWritableCalendar -> {
                        appendLog("［日曆寫入中止］裝置尚未登入或同步可用日曆帳號：「${task.title}」")
                    }
                    is CalendarHelper.CalendarAddResult.Failed -> {
                        appendLog("［日曆寫入失敗］${result.reason}：「${task.title}」")
                    }
                }
            },
            onSaveTodoClicked = { task ->
                TaskRepository.updateTaskStatus(task.id, TaskStatus.TODO_SAVED)
                Toast.makeText(this, "✅ 已成功存入本機待辦庫！", Toast.LENGTH_SHORT).show()
                appendLog("［使用者動作］轉為待辦事項：標題「${task.title}」")
            },
            onIgnoreClicked = { task ->
                TaskRepository.updateTaskStatus(task.id, TaskStatus.IGNORED)
                Toast.makeText(this, "已略過該條通知", Toast.LENGTH_SHORT).show()
                appendLog("［使用者動作］略過卡片：標題「${task.title}」")
            },
            onCardClicked = { task ->
                openTaskDetail(task.id)
            }
        )
        binding.rvPendingCards.layoutManager = LinearLayoutManager(this)
        binding.rvPendingCards.adapter = pendingCardAdapter

        // Tab 3: Dedicated Scheduled Active To-Do List
        scheduledTodoAdapter = TodoTaskAdapter(
            tasks = emptyList(),
            onToggleCompleted = { task, isChecked ->
                if (isChecked) {
                    PomodoroTimerManager.stopIfActive(this, task.id)
                }
                TaskRepository.toggleTaskCompleted(task.id, isChecked)
                if (isChecked) {
                    Toast.makeText(this, "🎉 已完成：「${task.title}」", Toast.LENGTH_SHORT).show()
                    appendLog("［待辦勾選］已完成行程：「${task.title}」")
                }
            },
            onTaskClicked = { task ->
                openTaskDetail(task.id)
            },
            onPomodoroPrimaryClicked = { task ->
                when (PomodoroTimerManager.getTaskState(task.id)) {
                    PomodoroTimerManager.TimerState.IDLE -> {
                        PomodoroTimerManager.start(this, task.id)
                        Toast.makeText(this, "開始番茄鐘計時（已顯示於上方通知欄）", Toast.LENGTH_SHORT).show()
                        appendLog("［番茄鐘開始］「${task.title}」")
                    }
                    PomodoroTimerManager.TimerState.RUNNING -> {
                        PomodoroTimerManager.pause(this)
                        Toast.makeText(this, "已暫停計時（上方通知維持顯示暫停）", Toast.LENGTH_SHORT).show()
                        appendLog("［番茄鐘暫停］「${task.title}」")
                    }
                    PomodoroTimerManager.TimerState.PAUSED -> {
                        PomodoroTimerManager.resume(this)
                        Toast.makeText(this, "繼續番茄鐘計時", Toast.LENGTH_SHORT).show()
                        appendLog("［番茄鐘繼續］「${task.title}」")
                    }
                    PomodoroTimerManager.TimerState.WORK_FINISHED_PROMPT -> {
                        showWorkFinishedPromptDialog()
                    }
                }
            },
            onPomodoroStopClicked = { task ->
                PomodoroTimerManager.stop(this)
                Toast.makeText(this, "已結束番茄鐘計時並關閉通知", Toast.LENGTH_SHORT).show()
                appendLog("［番茄鐘結束］「${task.title}」")
            }
        )
        binding.rvScheduledTasks.layoutManager = LinearLayoutManager(this)
        binding.rvScheduledTasks.adapter = scheduledTodoAdapter
        (binding.rvScheduledTasks.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)
            ?.supportsChangeAnimations = false

        // Tab 4: Dedicated Completed Tasks Page
        completedTodoAdapter = TodoTaskAdapter(
            tasks = emptyList(),
            onToggleCompleted = { task, isChecked ->
                TaskRepository.toggleTaskCompleted(task.id, isChecked)
                if (!isChecked) {
                    Toast.makeText(this, "↩️ 已移回待辦清單：「${task.title}」", Toast.LENGTH_SHORT).show()
                    appendLog("［待辦回復］取消完成：「${task.title}」")
                }
            },
            onTaskClicked = { task ->
                openTaskDetail(task.id)
            }
        )
        binding.rvCompletedTasks.layoutManager = LinearLayoutManager(this)
        binding.rvCompletedTasks.adapter = completedTodoAdapter

        binding.btnClearCompleted.setOnClickListener {
            val cleared = TaskRepository.clearCompletedTasks()
            if (cleared > 0) {
                Toast.makeText(this, "🧹 已清空 $cleared 筆已完成紀錄", Toast.LENGTH_SHORT).show()
                appendLog("［清空紀錄］已清空 $cleared 筆已完成行程紀錄")
            } else {
                Toast.makeText(this, "目前沒有已完成紀錄可清空", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openTaskDetail(taskId: String) {
        val intent = Intent(this, TaskDetailActivity::class.java).apply {
            putExtra(TaskDetailActivity.EXTRA_TASK_ID, taskId)
        }
        startActivity(intent)
    }

    private fun setupTabs() {
        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                hideAllTabs()
                when (tab?.position) {
                    0 -> binding.viewTabLiveCards.visibility = View.VISIBLE
                    1 -> binding.viewTabSandbox.visibility = View.VISIBLE
                    2 -> binding.viewTabTodo.visibility = View.VISIBLE
                    3 -> binding.viewTabCompleted.visibility = View.VISIBLE
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
    }

    private fun hideAllTabs() {
        binding.viewTabLiveCards.visibility = View.GONE
        binding.viewTabSandbox.visibility = View.GONE
        binding.viewTabTodo.visibility = View.GONE
        binding.viewTabCompleted.visibility = View.GONE
    }

    private fun setupSandboxUI() {
        binding.tvConsoleLog.movementMethod = ScrollingMovementMethod()

        // Populate preset scenarios chips (minimalist square style)
        binding.chipGroupScenarios.removeAllViews()
        val squareCornerPx = 2f * resources.displayMetrics.density
        for (scenario in SampleData.scenarioList) {
            val chip = Chip(this).apply {
                text = scenario.title
                shapeAppearanceModel = shapeAppearanceModel.toBuilder()
                    .setAllCornerSizes(squareCornerPx)
                    .build()
                isClickable = true
                setOnClickListener {
                    // Populate text boxes so user can inspect and edit freely
                    binding.etSimSender.setText(scenario.sender)
                    binding.etSimText.setText(scenario.messageParts.joinToString(" "))
                    when (scenario.sourceApp.uppercase()) {
                        "LINE" -> binding.chipAppLine.isChecked = true
                        "DISCORD" -> binding.chipAppDiscord.isChecked = true
                        "GMAIL" -> binding.chipAppGmail.isChecked = true
                        "INSTAGRAM" -> binding.chipAppInstagram.isChecked = true
                    }
                    Toast.makeText(this@MainActivity, "已將範例帶入！您可直接修改內容後點擊『發送模擬通知』", Toast.LENGTH_SHORT).show()
                }
            }
            binding.chipGroupScenarios.addView(chip)
        }

        // Custom simulation send button - ALWAYS reads current text from input fields!
        binding.btnSimulateSend.setOnClickListener {
            val sender = binding.etSimSender.text.toString().ifBlank { "專案夥伴" }
            val text = binding.etSimText.text.toString()

            if (text.isBlank()) {
                Toast.makeText(this, "請輸入通知內文！", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val (sourceApp, packageName) = getSelectedSourceApp()

            runSimulation(sender, sourceApp, packageName, listOf(text))
        }
    }

    private fun getSelectedSourceApp(): Pair<String, String> = when {
        binding.chipAppDiscord.isChecked -> "Discord" to "com.discord"
        binding.chipAppGmail.isChecked -> "Gmail" to "com.google.android.gm"
        binding.chipAppInstagram.isChecked -> "Instagram" to "com.instagram.android"
        else -> "LINE" to "jp.naver.line.android"
    }

    private fun runSimulation(
        sender: String,
        sourceApp: String,
        packageName: String,
        parts: List<String>
    ) {
        if (!TaskRepository.isPackageWhitelisted(packageName)) {
            appendLog("\n［白名單未開啟］「$sourceApp」尚未開啟監聽白名單，請先至設定頁勾選。")
            Toast.makeText(
                this,
                "「$sourceApp」白名單尚未開啟，請先至右上角設定開啟",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val initialTaskCount = TaskRepository.getTasks().size
        appendLog("\n=== ▶️ 開始執行通知模擬測試 ===")
        for ((index, part) in parts.withIndex()) {
            val delay = index * 800L
            binding.root.postDelayed({
                TaskRepository.onNotificationReceived(
                    context = this,
                    sender = sender,
                    packageName = packageName,
                    sourceAppName = sourceApp,
                    text = part,
                    debounceMillis = 1000L,
                    isSimulated = true,
                    onLog = { logMsg ->
                        appendLog(logMsg)
                    }
                )
            }, delay)
        }

        // Auto switch to Tab 0 only if a new task card was actually created
        binding.root.postDelayed({
            if (TaskRepository.getTasks().size > initialTaskCount) {
                Toast.makeText(this, "已安靜收納至「待確認」清單", Toast.LENGTH_SHORT).show()
                binding.tabLayout.getTabAt(0)?.select()
            } else {
                Toast.makeText(this, "該訊息已被自動過濾（可查看下方日誌）", Toast.LENGTH_SHORT).show()
            }
        }, (parts.size * 800L) + 1200L)
    }

    private fun appendLog(msg: String) {
        logStringBuilder.append(msg).append("\n")
        binding.tvConsoleLog.text = logStringBuilder.toString()
    }

    private fun updateAllViews() {
        val pendingTasks = TaskRepository.getPendingTasks()
        val scheduledTasks = TaskRepository.getScheduledActiveTasks()
        val completedTasks = TaskRepository.getCompletedTasks()
        val enabledWhitelistCount = TaskRepository.getEnabledWhitelistCount()

        // Update Tab labels cleanly with counts when non-zero
        binding.tabLayout.getTabAt(0)?.text =
            if (pendingTasks.isNotEmpty()) "待確認 (${pendingTasks.size})" else "待確認"
        binding.tabLayout.getTabAt(2)?.text =
            if (scheduledTasks.isNotEmpty()) "待辦清單 (${scheduledTasks.size})" else "待辦清單"

        // Tab 1: Pending Cards (Silent Inbox)
        pendingCardAdapter.updateTasks(pendingTasks)
        binding.tvEmptyPending.visibility = if (pendingTasks.isEmpty()) View.VISIBLE else View.GONE
        if (pendingTasks.isEmpty()) {
            if (enabledWhitelistCount == 0) {
                binding.tvEmptyPendingTitle.text = "尚未開啟 App 白名單"
                binding.tvEmptyPendingSubtitle.text =
                    "為保護隱私，通知讀取預設全部關閉。\n請先勾選欲監聽的 App，新行程將安靜收納於此。"
                binding.btnEmptyOpenWhitelist.visibility = View.VISIBLE
            } else {
                binding.tvEmptyPendingTitle.text = "目前尚無待確認行程"
                binding.tvEmptyPendingSubtitle.text =
                    "已開啟 $enabledWhitelistCount 個 App 白名單，新通知將安靜收納於此，\n不會彈窗或震動打擾。"
                binding.btnEmptyOpenWhitelist.visibility = View.GONE
            }
        }

        // Tab 3: Dedicated To-Do List Page (with optional minimalist category filter)
        binding.scrollCategoryFilter.visibility = if (scheduledTasks.isNotEmpty()) View.VISIBLE else View.GONE
        val filteredScheduledTasks = selectedCategoryFilter?.let { cat ->
            scheduledTasks.filter { it.category == cat }
        } ?: scheduledTasks
        scheduledTodoAdapter.updateTasks(filteredScheduledTasks)
        binding.tvScheduledHeader.text = if (selectedCategoryFilter != null) {
            "待辦清單 · ${selectedCategoryFilter!!.label} (${filteredScheduledTasks.size})"
        } else {
            "待辦清單 (${scheduledTasks.size})"
        }
        binding.tvEmptyScheduled.visibility = if (filteredScheduledTasks.isEmpty()) View.VISIBLE else View.GONE

        // Tab 4: Dedicated Completed Page
        completedTodoAdapter.updateTasks(completedTasks)
        binding.tvCompletedHeader.text = "已完成 (${completedTasks.size})"
        binding.tvEmptyCompleted.visibility = if (completedTasks.isEmpty()) View.VISIBLE else View.GONE
        binding.btnClearCompleted.visibility = if (completedTasks.isEmpty()) View.GONE else View.VISIBLE

        updatePomodoroUI()
    }

    private fun updatePomodoroUI() {
        val activeTask = PomodoroTimerManager.getActiveTask()
        val state = PomodoroTimerManager.timerState
        if (activeTask != null && state != PomodoroTimerManager.TimerState.IDLE && !activeTask.isCompleted) {
            val remaining = PomodoroTimerManager.formatDuration(PomodoroTimerManager.currentRemainingSeconds)
            val isBreak = PomodoroTimerManager.currentPhase == PomodoroTimerManager.PomodoroPhase.BREAK

            val (label, bgColorRes, textColorRes) = when {
                state == PomodoroTimerManager.TimerState.WORK_FINISHED_PROMPT ->
                    Triple("時間到", R.color.pomodoro_soft, R.color.pomodoro_red)
                state == PomodoroTimerManager.TimerState.PAUSED ->
                    Triple("暫停 $remaining", R.color.status_pending_bg, R.color.status_pending_text)
                isBreak ->
                    Triple("休 $remaining", R.color.accent_emerald_soft, R.color.accent_emerald_text)
                else ->
                    Triple(remaining, R.color.pomodoro_soft, R.color.pomodoro_red)
            }

            binding.tvHeaderMiniTimer.visibility = View.VISIBLE
            binding.tvHeaderMiniTimer.text = label
            ViewCompat.setBackgroundTintList(
                binding.tvHeaderMiniTimer,
                android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, bgColorRes))
            )
            binding.tvHeaderMiniTimer.setTextColor(ContextCompat.getColor(this, textColorRes))

            // Automatically prompt user in foreground when work session finishes
            if (state == PomodoroTimerManager.TimerState.WORK_FINISHED_PROMPT) {
                val token = PomodoroTimerManager.promptEventToken
                if (token != lastShownPromptToken && !isFinishing && !isDestroyed) {
                    lastShownPromptToken = token
                    showWorkFinishedPromptDialog()
                }
            } else {
                pomodoroPromptDialog?.dismiss()
                pomodoroPromptDialog = null
            }
        } else {
            binding.tvHeaderMiniTimer.visibility = View.GONE
            pomodoroPromptDialog?.dismiss()
            pomodoroPromptDialog = null
        }
        scheduledTodoAdapter.refreshTimerViews()
    }

    private fun showWorkFinishedPromptDialog() {
        val task = PomodoroTimerManager.getActiveTask() ?: return
        if (isFinishing || isDestroyed) return

        pomodoroPromptDialog?.dismiss()

        val dialogBinding = com.example.finalproject.databinding.DialogPomodoroExtendBinding.inflate(layoutInflater)
        val accumulatedText = PomodoroTimerManager.formatDuration(task.accumulatedWorkSeconds)
        val breakMin = PomodoroTimerManager.breakMinutes

        dialogBinding.tvDialogTaskTitle.text = task.title
        dialogBinding.tvDialogSummary.text =
            "本輪專注已完成，累計工作時間：$accumulatedText\n請選擇進入休息，或是延長再專注 5 分鐘。"
        dialogBinding.btnDialogStartBreak.text = "開始休息 (${breakMin}分)"
        dialogBinding.btnDialogExtend5Min.text = "再五分鐘 (+5:00)"

        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .setCancelable(true)
            .create()

        dialogBinding.btnDialogStartBreak.setOnClickListener {
            dialog.dismiss()
            PomodoroTimerManager.startBreak(this)
            Toast.makeText(this, "開始休息 $breakMin 分鐘", Toast.LENGTH_SHORT).show()
            appendLog("［番茄鐘休息］「${task.title}」進入休息 $breakMin 分鐘")
        }

        dialogBinding.btnDialogExtend5Min.setOnClickListener {
            dialog.dismiss()
            PomodoroTimerManager.extendWorkFiveMinutes(this)
            Toast.makeText(this, "已延長專注 5 分鐘", Toast.LENGTH_SHORT).show()
            appendLog("［番茄鐘延長］「${task.title}」再五分鐘")
        }

        dialogBinding.btnDialogStopPomodoro.setOnClickListener {
            dialog.dismiss()
            PomodoroTimerManager.stop(this)
            Toast.makeText(this, "已結束番茄鐘計時", Toast.LENGTH_SHORT).show()
            appendLog("［番茄鐘結束］「${task.title}」")
        }

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        pomodoroPromptDialog = dialog
        dialog.show()
    }
}
