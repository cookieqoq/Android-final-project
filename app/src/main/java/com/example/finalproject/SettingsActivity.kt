package com.example.finalproject

import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.finalproject.databinding.ActivitySettingsBinding
import com.example.finalproject.databinding.DialogAllAppsWhitelistBinding
import com.example.finalproject.model.FilterRuleMode
import com.example.finalproject.model.SenderFilterRule
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.ui.WhitelistAdapter
import com.example.finalproject.util.DailyDigestScheduler
import com.example.finalproject.util.DisplayPreferences
import com.example.finalproject.util.FontScalePreset
import com.example.finalproject.util.NotificationHelper
import com.example.finalproject.util.PomodoroTimerManager
import com.google.android.material.chip.Chip

class SettingsActivity : BaseFontScaleActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var whitelistAdapter: WhitelistAdapter

    private var whitelistSearchQuery: String = ""
    private var allAppsDialog: androidx.appcompat.app.AlertDialog? = null

    private val repoListener: () -> Unit = {
        updateSettingsViews()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val initialHeaderTopPadding = binding.settingsHeader.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(binding.settingsRoot) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.settingsHeader.setPadding(
                binding.settingsHeader.paddingLeft,
                initialHeaderTopPadding + systemBars.top,
                binding.settingsHeader.paddingRight,
                binding.settingsHeader.paddingBottom
            )
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            insets
        }

        TaskRepository.init(this)
        PomodoroTimerManager.init(this)

        binding.btnBack.setOnClickListener {
            finish()
        }

        setupDigestAndDisplayUI()
        setupPomodoroSettingsUI()
        setupWhitelistRecyclerView()
        setupSenderFilterUI()

        TaskRepository.registerListener(repoListener)
        updateSettingsViews()
    }

    override fun onResume() {
        super.onResume()
        refreshExactAlarmHint()
        if (DailyDigestScheduler.isEnabled(this)) {
            DailyDigestScheduler.rescheduleIfEnabled(this)
        }
    }

    override fun onDestroy() {
        allAppsDialog?.dismiss()
        allAppsDialog = null
        TaskRepository.unregisterListener(repoListener)
        super.onDestroy()
    }

    private fun setupDigestAndDisplayUI() {
        // 1. Daily Digest Toggle & Time Picker
        val digestEnabled = DailyDigestScheduler.isEnabled(this)
        val digestHour = DailyDigestScheduler.getHour(this)
        val digestMinute = DailyDigestScheduler.getMinute(this)

        binding.switchDailyDigest.isChecked = digestEnabled
        binding.layoutDigestTimeRow.visibility = if (digestEnabled) View.VISIBLE else View.GONE
        binding.btnPickDigestTime.text = DailyDigestScheduler.formatTime(digestHour, digestMinute)
        refreshExactAlarmHint()

        binding.switchDailyDigest.setOnCheckedChangeListener { _, isChecked ->
            val hour = DailyDigestScheduler.getHour(this)
            val minute = DailyDigestScheduler.getMinute(this)
            if (isChecked) {
                ensureNotificationPermissionForDigest()
            }
            DailyDigestScheduler.updateSettings(this, isChecked, hour, minute)
            binding.layoutDigestTimeRow.visibility = if (isChecked) View.VISIBLE else View.GONE
            refreshExactAlarmHint()
            val timeText = DailyDigestScheduler.formatTime(hour, minute)
            Toast.makeText(
                this,
                if (isChecked) "已開啟每日 $timeText 彙整提醒" else "已關閉每日彙整提醒",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.btnGrantExactAlarm.setOnClickListener {
            DailyDigestScheduler.buildExactAlarmSettingsIntent(this)?.let { intent ->
                runCatching { startActivity(intent) }
            }
        }

        binding.btnTestDigestNow.setOnClickListener {
            if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
                ensureNotificationPermissionForDigest()
                Toast.makeText(this, "請先允許本 App 發送通知", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val pendingCount = TaskRepository.getPendingTasks().size
            if (pendingCount == 0) {
                Toast.makeText(this, "目前待確認清單為空（無待確認項目時不會打擾您）", Toast.LENGTH_SHORT).show()
            } else {
                NotificationHelper.showDailyDigestNotification(
                    context = this,
                    pendingCount = pendingCount,
                    priorityCount = TaskRepository.getPriorityPendingCount()
                )
                Toast.makeText(this, "已發送彙整通知預覽，請查看上方通知欄", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnPickDigestTime.setOnClickListener {
            val currentHour = DailyDigestScheduler.getHour(this)
            val currentMinute = DailyDigestScheduler.getMinute(this)
            TimePickerDialog(
                this,
                { _, hourOfDay, minute ->
                    DailyDigestScheduler.updateSettings(
                        context = this,
                        enabled = binding.switchDailyDigest.isChecked,
                        hour = hourOfDay,
                        minute = minute
                    )
                    val formatted = DailyDigestScheduler.formatTime(hourOfDay, minute)
                    binding.btnPickDigestTime.text = formatted
                    refreshExactAlarmHint()
                    Toast.makeText(this, "已設定每日 $formatted 彙整提醒", Toast.LENGTH_SHORT).show()
                },
                currentHour,
                currentMinute,
                true
            ).show()
        }

        // 2. Font Scale Selector
        val currentPreset = DisplayPreferences.getFontScalePreset(this)
        when (currentPreset) {
            FontScalePreset.STANDARD -> binding.chipFontStandard.isChecked = true
            FontScalePreset.LARGE -> binding.chipFontLarge.isChecked = true
            FontScalePreset.EXTRA_LARGE -> binding.chipFontExtraLarge.isChecked = true
        }

        binding.chipGroupFontScale.setOnCheckedStateChangeListener { _, checkedIds ->
            val selectedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            val newPreset = when (selectedId) {
                R.id.chipFontLarge -> FontScalePreset.LARGE
                R.id.chipFontExtraLarge -> FontScalePreset.EXTRA_LARGE
                else -> FontScalePreset.STANDARD
            }
            if (newPreset != DisplayPreferences.getFontScalePreset(this)) {
                DisplayPreferences.setFontScalePreset(this, newPreset)
                Toast.makeText(this, "字體已切換為「${newPreset.label}」", Toast.LENGTH_SHORT).show()
                recreate()
            }
        }
    }

    private fun refreshExactAlarmHint() {
        val showHint = DailyDigestScheduler.isEnabled(this) &&
            !DailyDigestScheduler.canScheduleExactAlarms(this)
        binding.btnGrantExactAlarm.visibility = if (showHint) View.VISIBLE else View.GONE
    }

    private fun ensureNotificationPermissionForDigest() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                    201
                )
            }
        }
    }

    private fun setupPomodoroSettingsUI() {
        binding.etWorkMinutes.setText(PomodoroTimerManager.workMinutes.toString())
        binding.etBreakMinutes.setText(PomodoroTimerManager.breakMinutes.toString())
        refreshPomodoroSummary()

        val liveValidator = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                validatePomodoroInputsLive()
            }
        }
        binding.etWorkMinutes.addTextChangedListener(liveValidator)
        binding.etBreakMinutes.addTextChangedListener(liveValidator)

        binding.btnSavePomodoroSettings.setOnClickListener {
            val work = binding.etWorkMinutes.text.toString().trim().toIntOrNull()
            val rest = binding.etBreakMinutes.text.toString().trim().toIntOrNull()
            if (work == null || rest == null) {
                showPomodoroError("請輸入有效的工作與休息分鐘數")
                return@setOnClickListener
            }

            val error = PomodoroTimerManager.updateSettings(this, work, rest)
            if (error != null) {
                showPomodoroError(error)
                Toast.makeText(this, error, Toast.LENGTH_SHORT).show()
            } else {
                binding.tvPomodoroError.visibility = View.GONE
                refreshPomodoroSummary()
                Toast.makeText(
                    this,
                    "已儲存番茄鐘設定：工作 $work 分鐘 ／ 休息 $rest 分鐘",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        // Ringtone & Vibration alert switches
        binding.switchPomodoroRingtone.isChecked = PomodoroTimerManager.ringtoneEnabled
        binding.switchPomodoroVibration.isChecked = PomodoroTimerManager.vibrationEnabled

        binding.switchPomodoroRingtone.setOnCheckedChangeListener { _, isChecked ->
            PomodoroTimerManager.updateAlertSettings(
                context = this,
                ringtone = isChecked,
                vibration = binding.switchPomodoroVibration.isChecked
            )
            Toast.makeText(
                this,
                if (isChecked) "已開啟番茄鐘提示響鈴" else "已關閉番茄鐘提示響鈴",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.switchPomodoroVibration.setOnCheckedChangeListener { _, isChecked ->
            PomodoroTimerManager.updateAlertSettings(
                context = this,
                ringtone = binding.switchPomodoroRingtone.isChecked,
                vibration = isChecked
            )
            Toast.makeText(
                this,
                if (isChecked) "已開啟番茄鐘震動提醒" else "已關閉番茄鐘震動提醒",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun validatePomodoroInputsLive() {
        val work = binding.etWorkMinutes.text.toString().trim().toIntOrNull()
        val rest = binding.etBreakMinutes.text.toString().trim().toIntOrNull()
        if (work == null || rest == null) {
            binding.tvPomodoroError.visibility = View.GONE
            return
        }
        val error = PomodoroTimerManager.validateSettings(work, rest)
        if (error != null) {
            showPomodoroError(error)
        } else {
            binding.tvPomodoroError.visibility = View.GONE
        }
    }

    private fun showPomodoroError(message: String) {
        binding.tvPomodoroError.text = message
        binding.tvPomodoroError.visibility = View.VISIBLE
    }

    private fun refreshPomodoroSummary() {
        binding.tvPomodoroSettingSummary.text =
            "目前：工作 ${PomodoroTimerManager.workMinutes} 分鐘 ／ 休息 ${PomodoroTimerManager.breakMinutes} 分鐘（工作時間不可小於休息時間）"
    }

    private fun setupWhitelistRecyclerView() {
        whitelistAdapter = WhitelistAdapter(
            items = emptyList(),
            onToggleChanged = { item, isChecked ->
                TaskRepository.setPackageWhitelisted(item.packageName, isChecked)
                val statusText = if (isChecked) "已開啟" else "已關閉"
                Toast.makeText(this, "${item.appName} 白名單$statusText", Toast.LENGTH_SHORT).show()
            }
        )
        binding.rvWhitelist.layoutManager = LinearLayoutManager(this)
        binding.rvWhitelist.adapter = whitelistAdapter

        binding.etWhitelistSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                whitelistSearchQuery = s?.toString()?.trim().orEmpty()
                updateWhitelistSection()
            }
        })

        binding.btnToggleAllApps.setOnClickListener {
            showAllInstalledAppsDialog()
        }
    }

    private fun showAllInstalledAppsDialog() {
        if (isFinishing || isDestroyed) return
        allAppsDialog?.dismiss()

        TaskRepository.refreshInstalledApps(this)
        val dialogBinding = DialogAllAppsWhitelistBinding.inflate(layoutInflater)
        var dialogQuery = ""

        // Snapshot initial ordering so toggling switches doesn't jump items around under the user's finger
        val baseItems = TaskRepository.getWhitelistItems().toMutableList()

        fun refreshDialogBadge() {
            val count = TaskRepository.getEnabledWhitelistCount()
            dialogBinding.tvDialogWhitelistCount.text = "已開 $count 個"
        }

        val dialogAdapter = WhitelistAdapter(
            items = emptyList(),
            onToggleChanged = { item, isChecked ->
                TaskRepository.setPackageWhitelisted(item.packageName, isChecked)
                baseItems.find { it.packageName == item.packageName }?.isEnabled = isChecked
                refreshDialogBadge()
                val statusText = if (isChecked) "已開啟" else "已關閉"
                Toast.makeText(this, "${item.appName} 白名單$statusText", Toast.LENGTH_SHORT).show()
            }
        )

        fun applyDialogFilter() {
            val filtered = if (dialogQuery.isEmpty()) {
                baseItems.toList()
            } else {
                baseItems.filter {
                    it.appName.contains(dialogQuery, ignoreCase = true) ||
                        it.packageName.contains(dialogQuery, ignoreCase = true)
                }
            }
            dialogAdapter.updateItems(filtered)
            val empty = filtered.isEmpty()
            dialogBinding.rvAllInstalledApps.visibility = if (empty) View.GONE else View.VISIBLE
            dialogBinding.tvDialogNoApps.visibility = if (empty) View.VISIBLE else View.GONE
        }

        dialogBinding.rvAllInstalledApps.layoutManager = LinearLayoutManager(this)
        dialogBinding.rvAllInstalledApps.adapter = dialogAdapter
        refreshDialogBadge()
        applyDialogFilter()

        dialogBinding.etDialogAppSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                dialogQuery = s?.toString()?.trim().orEmpty()
                applyDialogFilter()
            }
        })

        val dialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .setCancelable(true)
            .create()

        dialogBinding.btnCloseAllApps.setOnClickListener {
            dialog.dismiss()
        }

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        allAppsDialog = dialog
        dialog.show()
    }

    private fun setupSenderFilterUI() {
        binding.chipGroupRuleMode.setOnCheckedStateChangeListener { _, _ ->
            binding.tvRuleModeHint.text = when (getSelectedRuleMode()) {
                FilterRuleMode.PRIORITY ->
                    "命中關鍵字的發送者或內容會標記「重要」並置頂（例：媽媽、領藥、排班）。"
                FilterRuleMode.EXCLUDE ->
                    "命中排除關鍵字的群組或內容將直接略過（例：早安群、特賣、閒聊）。"
                FilterRuleMode.ALLOW ->
                    "僅收取符合關鍵字的發送者；未設定此項時預設接收白名單 App 的所有對話。"
            }
        }

        binding.btnAddSenderRule.setOnClickListener {
            val keyword = binding.etNewSenderKeyword.text.toString().trim()
            if (keyword.isEmpty()) {
                Toast.makeText(this, "請輸入關鍵字！", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val (sourceApp, packageName) = when {
                binding.chipRuleAppLine.isChecked -> "LINE" to "jp.naver.line.android"
                binding.chipRuleAppGmail.isChecked -> "Gmail" to "com.google.android.gm"
                binding.chipRuleAppInstagram.isChecked -> "Instagram" to "com.instagram.android"
                else -> "全部" to "ALL"
            }

            val mode = getSelectedRuleMode()
            val rule = SenderFilterRule(
                packageName = packageName,
                sourceApp = sourceApp,
                senderKeyword = keyword,
                mode = mode
            )
            TaskRepository.addSenderFilterRule(rule)
            binding.etNewSenderKeyword.setText("")

            val modeLabel = when (mode) {
                FilterRuleMode.PRIORITY -> "優先標記"
                FilterRuleMode.EXCLUDE -> "排除規則"
                FilterRuleMode.ALLOW -> "僅收發送者"
            }
            Toast.makeText(this, "已新增$modeLabel：$sourceApp - $keyword", Toast.LENGTH_SHORT).show()
        }
    }

    private fun getSelectedRuleMode(): FilterRuleMode = when {
        binding.chipRuleModeExclude.isChecked -> FilterRuleMode.EXCLUDE
        binding.chipRuleModeAllow.isChecked -> FilterRuleMode.ALLOW
        else -> FilterRuleMode.PRIORITY
    }

    private fun updateSettingsViews() {
        updateWhitelistSection()

        binding.chipGroupSenderRules.removeAllViews()
        val squareCornerPx = 2f * resources.displayMetrics.density
        val senderRules = TaskRepository.getSenderFilterRules()
        binding.chipGroupSenderRules.visibility = if (senderRules.isEmpty()) View.GONE else View.VISIBLE
        for (rule in senderRules) {
            val (prefix, bgColorRes, textColorRes) = when (rule.mode) {
                FilterRuleMode.PRIORITY -> Triple("★ 優先", R.color.pomodoro_soft, R.color.pomodoro_red)
                FilterRuleMode.EXCLUDE -> Triple("✕ 排除", R.color.surface_subtle, R.color.text_secondary)
                FilterRuleMode.ALLOW -> Triple("◎ 僅收", R.color.status_todo_bg, R.color.status_todo_text)
            }
            val scopeText = if (rule.packageName == "ALL") "" else " (${rule.sourceApp})"
            val chip = Chip(this).apply {
                text = "$prefix｜${rule.senderKeyword}$scopeText"
                chipBackgroundColor = ColorStateList.valueOf(ContextCompat.getColor(context, bgColorRes))
                setTextColor(ContextCompat.getColor(context, textColorRes))
                closeIconTint = ColorStateList.valueOf(ContextCompat.getColor(context, textColorRes))
                chipStrokeWidth = 0f
                shapeAppearanceModel = shapeAppearanceModel.toBuilder()
                    .setAllCornerSizes(squareCornerPx)
                    .build()
                isCloseIconVisible = true
                setOnCloseIconClickListener {
                    TaskRepository.removeSenderFilterRule(rule.id)
                }
            }
            binding.chipGroupSenderRules.addView(chip)
        }
    }

    private fun updateWhitelistSection() {
        val allItems = TaskRepository.getWhitelistItems()
        val enabledCount = TaskRepository.getEnabledWhitelistCount()

        binding.tvWhitelistCount.text = "已開 $enabledCount 個"
        val (badgeBgRes, badgeTextRes) = if (enabledCount > 0) {
            R.color.status_todo_bg to R.color.status_todo_text
        } else {
            R.color.surface_subtle to R.color.text_muted
        }
        ViewCompat.setBackgroundTintList(
            binding.tvWhitelistCount,
            ColorStateList.valueOf(ContextCompat.getColor(this, badgeBgRes))
        )
        binding.tvWhitelistCount.setTextColor(ContextCompat.getColor(this, badgeTextRes))

        val query = whitelistSearchQuery
        val displayedItems = if (query.isNotEmpty()) {
            binding.btnToggleAllApps.visibility = View.GONE
            allItems.filter {
                it.appName.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
        } else {
            val extraCount = allItems.count { !it.isEnabled && !it.isCommonApp }
            if (extraCount > 0) {
                binding.btnToggleAllApps.visibility = View.VISIBLE
                binding.btnToggleAllApps.text = "顯示其他已安裝 App ($extraCount)"
            } else {
                binding.btnToggleAllApps.visibility = View.GONE
            }
            allItems.filter { it.isEnabled || it.isCommonApp }
        }

        whitelistAdapter.updateItems(displayedItems)
    }
}
