package com.example.finalproject

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.finalproject.databinding.ActivityTaskDetailBinding
import com.example.finalproject.model.TaskCategory
import com.example.finalproject.model.TaskStatus
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.util.CalendarHelper
import com.example.finalproject.util.PomodoroTimerManager
import com.example.finalproject.util.TaskShareHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class TaskDetailActivity : BaseFontScaleActivity() {

    companion object {
        const val EXTRA_TASK_ID = "extra_task_id"
    }

    private lateinit var binding: ActivityTaskDetailBinding
    private lateinit var taskId: String
    private val selectedCal: Calendar = Calendar.getInstance()

    private val dateDisplayFormat = SimpleDateFormat("yyyy/MM/dd E", Locale.TAIWAN)
    private val timeDisplayFormat = SimpleDateFormat("HH:mm", Locale.TAIWAN)
    private val fullDisplayFormat = SimpleDateFormat("yyyy/MM/dd (E) HH:mm", Locale.TAIWAN)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        binding = ActivityTaskDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val initialHeaderTopPadding = binding.detailHeader.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(binding.detailRoot) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.detailHeader.setPadding(
                binding.detailHeader.paddingLeft,
                initialHeaderTopPadding + systemBars.top,
                binding.detailHeader.paddingRight,
                binding.detailHeader.paddingBottom
            )
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            insets
        }

        TaskRepository.init(this)
        val id = intent.getStringExtra(EXTRA_TASK_ID)
        val task = id?.let { TaskRepository.getTaskById(it) }
        if (id == null || task == null) {
            Toast.makeText(this, "找不到該任務資料", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        taskId = id

        // Populate initial task details
        binding.etDetailTitle.setText(task.title)
        binding.etDetailNote.setText(task.note)
        binding.tvDetailSourceInfo.text = "${task.sourceApp} · ${task.sender}"
        binding.tvDetailOriginalQuote.text = "「${task.originalText}」"
        selectCategoryChip(task.category)

        selectedCal.timeInMillis = task.startTimeMillis
        selectedCal.set(Calendar.SECOND, 0)
        selectedCal.set(Calendar.MILLISECOND, 0)
        refreshDateTimeButtons()

        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.btnPickDate.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    selectedCal.set(Calendar.YEAR, year)
                    selectedCal.set(Calendar.MONTH, month)
                    selectedCal.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    refreshDateTimeButtons()
                },
                selectedCal.get(Calendar.YEAR),
                selectedCal.get(Calendar.MONTH),
                selectedCal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        binding.btnPickTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hourOfDay, minute ->
                    selectedCal.set(Calendar.HOUR_OF_DAY, hourOfDay)
                    selectedCal.set(Calendar.MINUTE, minute)
                    selectedCal.set(Calendar.SECOND, 0)
                    selectedCal.set(Calendar.MILLISECOND, 0)
                    refreshDateTimeButtons()
                },
                selectedCal.get(Calendar.HOUR_OF_DAY),
                selectedCal.get(Calendar.MINUTE),
                true
            ).show()
        }

        binding.btnSaveDetail.setOnClickListener {
            if (saveCurrentChanges()) {
                Toast.makeText(this, "✅ 已儲存任務設定", Toast.LENGTH_SHORT).show()
                finish()
            }
        }

        binding.btnSyncCalendar.setOnClickListener {
            if (saveCurrentChanges()) {
                TaskRepository.getTaskById(taskId)?.let { updated ->
                    when (CalendarHelper.addEventToCalendar(this, updated)) {
                        is CalendarHelper.CalendarAddResult.DirectInserted,
                        CalendarHelper.CalendarAddResult.OpenedCalendarIntent -> {
                            TaskRepository.updateTaskStatus(updated.id, TaskStatus.CALENDAR_ADDED)
                        }
                        CalendarHelper.CalendarAddResult.NoWritableCalendar,
                        is CalendarHelper.CalendarAddResult.Failed -> {
                            // Keep task status unchanged when calendar write cannot proceed
                        }
                    }
                }
            }
        }

        binding.btnShareTask.setOnClickListener {
            if (saveCurrentChanges()) {
                TaskRepository.getTaskById(taskId)?.let { updated ->
                    TaskShareHelper.shareTask(this, updated)
                }
            }
        }

        binding.btnDeleteTask.setOnClickListener {
            PomodoroTimerManager.stopIfActive(this, taskId)
            TaskRepository.deleteTask(taskId)
            Toast.makeText(this, "已刪除此任務", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun refreshDateTimeButtons() {
        val formattedDate = dateDisplayFormat.format(selectedCal.time)
        val formattedTime = timeDisplayFormat.format(selectedCal.time)
        binding.tvDetailDateValue.text = formattedDate
        binding.tvDetailTimeValue.text = formattedTime
        binding.btnPickDate.contentDescription = "選擇到期日期：$formattedDate"
        binding.btnPickTime.contentDescription = "選擇到期時間：$formattedTime"
    }

    private fun saveCurrentChanges(): Boolean {
        val newTitle = binding.etDetailTitle.text.toString().trim()
        if (newTitle.isEmpty()) {
            Toast.makeText(this, "任務名稱不可為空", Toast.LENGTH_SHORT).show()
            return false
        }
        val newNote = binding.etDetailNote.text.toString().trim()
        val startMillis = selectedCal.timeInMillis
        val endMillis = startMillis + 3600_000L
        val formattedTime = fullDisplayFormat.format(selectedCal.time)

        TaskRepository.updateTaskDetails(
            taskId = taskId,
            title = newTitle,
            startTimeMillis = startMillis,
            endTimeMillis = endMillis,
            formattedTimeText = formattedTime,
            note = newNote,
            category = getSelectedCategory()
        )
        return true
    }

    private fun selectCategoryChip(category: TaskCategory) {
        when (category) {
            TaskCategory.WORK -> binding.chipCatWork.isChecked = true
            TaskCategory.STUDY -> binding.chipCatStudy.isChecked = true
            TaskCategory.MEDICAL -> binding.chipCatMedical.isChecked = true
            TaskCategory.COMMUNITY -> binding.chipCatCommunity.isChecked = true
            TaskCategory.ERRAND -> binding.chipCatErrand.isChecked = true
            TaskCategory.GENERAL -> binding.chipCatGeneral.isChecked = true
        }
    }

    private fun getSelectedCategory(): TaskCategory = when {
        binding.chipCatWork.isChecked -> TaskCategory.WORK
        binding.chipCatStudy.isChecked -> TaskCategory.STUDY
        binding.chipCatMedical.isChecked -> TaskCategory.MEDICAL
        binding.chipCatCommunity.isChecked -> TaskCategory.COMMUNITY
        binding.chipCatErrand.isChecked -> TaskCategory.ERRAND
        else -> TaskCategory.GENERAL
    }
}
