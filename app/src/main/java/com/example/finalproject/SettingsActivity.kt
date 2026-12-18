package com.example.finalproject

import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.finalproject.databinding.ActivitySettingsBinding
import com.example.finalproject.model.SenderFilterRule
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.ui.WhitelistAdapter
import com.example.finalproject.util.PomodoroTimerManager
import com.google.android.material.chip.Chip

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var whitelistAdapter: WhitelistAdapter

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

        PomodoroTimerManager.init(this)

        binding.btnBack.setOnClickListener {
            finish()
        }

        setupPomodoroSettingsUI()
        setupWhitelistRecyclerView()
        setupSenderFilterUI()

        TaskRepository.registerListener(repoListener)
        updateSettingsViews()
    }

    override fun onDestroy() {
        TaskRepository.unregisterListener(repoListener)
        super.onDestroy()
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
            items = TaskRepository.getWhitelistItems(),
            onToggleChanged = { item, isChecked ->
                TaskRepository.setPackageWhitelisted(item.packageName, isChecked)
                val statusText = if (isChecked) "已開啟" else "已關閉"
                Toast.makeText(this, "${item.appName} 通知監聽$statusText", Toast.LENGTH_SHORT).show()
            }
        )
        binding.rvWhitelist.layoutManager = LinearLayoutManager(this)
        binding.rvWhitelist.adapter = whitelistAdapter
    }

    private fun setupSenderFilterUI() {
        binding.btnAddSenderRule.setOnClickListener {
            val keyword = binding.etNewSenderKeyword.text.toString().trim()
            if (keyword.isEmpty()) {
                Toast.makeText(this, "請輸入關鍵字！", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val (sourceApp, packageName) = when {
                binding.chipRuleAppGmail.isChecked -> "Gmail" to "com.google.android.gm"
                binding.chipRuleAppInstagram.isChecked -> "Instagram" to "com.instagram.android"
                else -> "LINE" to "jp.naver.line.android"
            }

            val rule = SenderFilterRule(
                packageName = packageName,
                sourceApp = sourceApp,
                senderKeyword = keyword
            )
            TaskRepository.addSenderFilterRule(rule)
            binding.etNewSenderKeyword.setText("")
            Toast.makeText(this, "已新增發送者過濾：$sourceApp - $keyword", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateSettingsViews() {
        whitelistAdapter.updateItems(TaskRepository.getWhitelistItems())

        binding.chipGroupSenderRules.removeAllViews()
        val squareCornerPx = 2f * resources.displayMetrics.density
        val senderRules = TaskRepository.getSenderFilterRules()
        for (rule in senderRules) {
            val chip = Chip(this).apply {
                text = "${rule.sourceApp}: ${rule.senderKeyword}"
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
}
