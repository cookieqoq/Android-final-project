package com.example.finalproject

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.text.method.ScrollingMovementMethod
import android.view.View
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.finalproject.databinding.ActivityMainBinding
import com.example.finalproject.model.TaskStatus
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.ui.TaskCardAdapter
import com.example.finalproject.ui.TodoTaskAdapter
import com.example.finalproject.util.CalendarHelper
import com.example.finalproject.util.NotificationPermissionHelper
import com.example.finalproject.util.PomodoroTimerManager
import com.example.finalproject.util.SampleData
import com.google.android.material.chip.Chip
import com.google.android.material.tabs.TabLayout

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private lateinit var pendingCardAdapter: TaskCardAdapter
    private lateinit var scheduledTodoAdapter: TodoTaskAdapter
    private lateinit var completedTodoAdapter: TodoTaskAdapter

    private var pomodoroPromptDialog: androidx.appcompat.app.AlertDialog? = null
    private var lastShownPromptToken: Long = -1L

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

        // Create Notification Channel & Load Pomodoro Settings
        com.example.finalproject.util.NotificationHelper.createNotificationChannel(this)
        PomodoroTimerManager.init(this)

        // Request Permissions if needed
        requestRequiredPermissions()

        setupRecyclerViews()
        setupTabs()
        setupSandboxUI()
        setupPermissionBanner()
        setupSettingsButton()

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
    }

    override fun onResume() {
        super.onResume()
        checkPermissionState()
        updatePomodoroUI()
    }

    override fun onDestroy() {
        pomodoroPromptDialog?.dismiss()
        pomodoroPromptDialog = null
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
            NotificationPermissionHelper.openNotificationListenerSettings(this)
        }
        binding.viewPermissionDot.setOnClickListener {
            Toast.makeText(this, "🟢 系統通知監聽服務：已啟用", Toast.LENGTH_SHORT).show()
        }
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
                CalendarHelper.addEventToCalendar(this, task)
                TaskRepository.updateTaskStatus(task.id, TaskStatus.CALENDAR_ADDED)
                appendLog("［使用者動作］一鍵加入日曆成功：標題「${task.title}」")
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
                    onLog = { logMsg ->
                        appendLog(logMsg)
                    }
                )
            }, delay)
        }

        // Auto switch to Tab 0 only if a new task card was actually created
        binding.root.postDelayed({
            if (TaskRepository.getTasks().size > initialTaskCount) {
                Toast.makeText(this, "🎯 語意解析完成！已為您產出一鍵微確認卡片", Toast.LENGTH_SHORT).show()
                binding.tabLayout.getTabAt(0)?.select()
            } else {
                Toast.makeText(this, "🛡️ 該訊息已被自動過濾，未納入行程（可查看下方日誌）", Toast.LENGTH_SHORT).show()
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

        // Tab 1: Pending Cards
        pendingCardAdapter.updateTasks(pendingTasks)
        binding.tvEmptyPending.visibility = if (pendingTasks.isEmpty()) View.VISIBLE else View.GONE

        // Tab 3: Dedicated To-Do List Page
        scheduledTodoAdapter.updateTasks(scheduledTasks)
        binding.tvScheduledHeader.text = "待辦清單 (${scheduledTasks.size})"
        binding.tvEmptyScheduled.visibility = if (scheduledTasks.isEmpty()) View.VISIBLE else View.GONE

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
