package com.example.finalproject.ui

import android.content.res.ColorStateList
import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.finalproject.R
import com.example.finalproject.databinding.ItemTodoTaskBinding
import com.example.finalproject.model.TaskCategory
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.model.TaskStatus
import com.example.finalproject.util.PomodoroTimerManager
import com.example.finalproject.util.PomodoroTimerManager.TimerState

class TodoTaskAdapter(
    private var tasks: List<TaskEvent>,
    private val onToggleCompleted: (TaskEvent, Boolean) -> Unit,
    private val onTaskClicked: (TaskEvent) -> Unit,
    private val onPomodoroPrimaryClicked: (TaskEvent) -> Unit = {},
    private val onPomodoroStopClicked: (TaskEvent) -> Unit = {}
) : RecyclerView.Adapter<TodoTaskAdapter.TodoViewHolder>() {

    fun updateTasks(newTasks: List<TaskEvent>) {
        tasks = newTasks
        notifyDataSetChanged()
    }

    fun refreshTimerViews() {
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TodoViewHolder {
        val binding = ItemTodoTaskBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return TodoViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TodoViewHolder, position: Int) {
        holder.bind(tasks[position])
    }

    override fun getItemCount(): Int = tasks.size

    inner class TodoViewHolder(private val binding: ItemTodoTaskBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(task: TaskEvent) {
            val context = binding.root.context
            val completed = task.isCompleted
            val state = if (completed) TimerState.IDLE else PomodoroTimerManager.getTaskState(task.id)

            binding.tvTodoTitle.text = task.title
            binding.tvTodoTime.text = task.formattedTimeText
            binding.tvTodoSourceApp.text = task.sourceApp

            // Show user note as subtle small text below the task when present
            if (task.note.isNotBlank()) {
                binding.tvTodoNote.text = "備註：${task.note}"
                binding.tvTodoNote.visibility = View.VISIBLE
            } else {
                binding.tvTodoNote.visibility = View.GONE
            }

            // Branded mini square app tag
            val appColorRes = when (task.sourceApp.uppercase()) {
                "LINE" -> R.color.app_line
                "DISCORD" -> R.color.brand_primary
                "GMAIL" -> R.color.app_gmail
                "INSTAGRAM" -> R.color.app_instagram
                "簡訊" -> R.color.accent_emerald
                else -> R.color.text_secondary
            }
            ViewCompat.setBackgroundTintList(
                binding.tvTodoSourceApp,
                ColorStateList.valueOf(ContextCompat.getColor(context, appColorRes))
            )

            // Subtle category badge when categorized
            if (task.category != TaskCategory.GENERAL) {
                binding.tvTodoCategoryBadge.visibility = View.VISIBLE
                binding.tvTodoCategoryBadge.text = task.category.label
                ViewCompat.setBackgroundTintList(
                    binding.tvTodoCategoryBadge,
                    ColorStateList.valueOf(ContextCompat.getColor(context, R.color.surface_subtle))
                )
            } else {
                binding.tvTodoCategoryBadge.visibility = View.GONE
            }

            // Priority badge when tagged important
            if (task.isPriority && !completed) {
                binding.tvTodoPriorityBadge.visibility = View.VISIBLE
                ViewCompat.setBackgroundTintList(
                    binding.tvTodoPriorityBadge,
                    ColorStateList.valueOf(ContextCompat.getColor(context, R.color.pomodoro_soft))
                )
            } else {
                binding.tvTodoPriorityBadge.visibility = View.GONE
            }

            // Type badge (Calendar vs To-Do)
            val (typeText, typeBgRes, typeTextRes) = if (task.status == TaskStatus.CALENDAR_ADDED) {
                Triple("日曆", R.color.status_calendar_bg, R.color.status_calendar_text)
            } else {
                Triple("待辦", R.color.status_todo_bg, R.color.status_todo_text)
            }
            binding.tvTodoTypeBadge.text = typeText
            ViewCompat.setBackgroundTintList(
                binding.tvTodoTypeBadge,
                ColorStateList.valueOf(ContextCompat.getColor(context, typeBgRes))
            )
            binding.tvTodoTypeBadge.setTextColor(ContextCompat.getColor(context, typeTextRes))

            // Accumulated work time (left of Start button) + 3-step Pomodoro controls (開始 / 暫停 / 結束)
            val workTimeText = PomodoroTimerManager.formatDuration(task.accumulatedWorkSeconds)
            if (completed) {
                binding.btnPomodoroPrimary.visibility = View.GONE
                binding.btnPomodoroStop.visibility = View.GONE
                if (task.accumulatedWorkSeconds > 0L) {
                    binding.tvWorkTime.visibility = View.VISIBLE
                    binding.tvWorkTime.text = workTimeText
                    ViewCompat.setBackgroundTintList(
                        binding.tvWorkTime,
                        ColorStateList.valueOf(ContextCompat.getColor(context, R.color.surface_subtle))
                    )
                    binding.tvWorkTime.setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                } else {
                    binding.tvWorkTime.visibility = View.GONE
                }
            } else {
                binding.btnPomodoroPrimary.visibility = View.VISIBLE
                binding.tvWorkTime.visibility = View.VISIBLE
                binding.tvWorkTime.text = workTimeText

                when (state) {
                    TimerState.RUNNING -> {
                        ViewCompat.setBackgroundTintList(
                            binding.tvWorkTime,
                            ColorStateList.valueOf(ContextCompat.getColor(context, R.color.pomodoro_soft))
                        )
                        binding.tvWorkTime.setTextColor(ContextCompat.getColor(context, R.color.pomodoro_red))
                        binding.btnPomodoroPrimary.text = "暫停"
                        binding.btnPomodoroPrimary.backgroundTintList = ColorStateList.valueOf(
                            ContextCompat.getColor(context, R.color.pomodoro_red)
                        )
                        binding.btnPomodoroStop.visibility = View.VISIBLE
                    }
                    TimerState.PAUSED -> {
                        ViewCompat.setBackgroundTintList(
                            binding.tvWorkTime,
                            ColorStateList.valueOf(ContextCompat.getColor(context, R.color.status_pending_bg))
                        )
                        binding.tvWorkTime.setTextColor(ContextCompat.getColor(context, R.color.status_pending_text))
                        binding.btnPomodoroPrimary.text = "繼續"
                        binding.btnPomodoroPrimary.backgroundTintList = ColorStateList.valueOf(
                            ContextCompat.getColor(context, R.color.accent_amber)
                        )
                        binding.btnPomodoroStop.visibility = View.VISIBLE
                    }
                    TimerState.WORK_FINISHED_PROMPT -> {
                        ViewCompat.setBackgroundTintList(
                            binding.tvWorkTime,
                            ColorStateList.valueOf(ContextCompat.getColor(context, R.color.pomodoro_soft))
                        )
                        binding.tvWorkTime.setTextColor(ContextCompat.getColor(context, R.color.pomodoro_red))
                        binding.btnPomodoroPrimary.text = "休息/+5分"
                        binding.btnPomodoroPrimary.backgroundTintList = ColorStateList.valueOf(
                            ContextCompat.getColor(context, R.color.pomodoro_red)
                        )
                        binding.btnPomodoroStop.visibility = View.VISIBLE
                    }
                    TimerState.IDLE -> {
                        ViewCompat.setBackgroundTintList(
                            binding.tvWorkTime,
                            ColorStateList.valueOf(ContextCompat.getColor(context, R.color.surface_subtle))
                        )
                        binding.tvWorkTime.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                        binding.btnPomodoroPrimary.text = "開始"
                        binding.btnPomodoroPrimary.backgroundTintList = ColorStateList.valueOf(
                            ContextCompat.getColor(context, R.color.brand_primary)
                        )
                        binding.btnPomodoroStop.visibility = View.GONE
                    }
                }

                binding.btnPomodoroPrimary.setOnClickListener {
                    onPomodoroPrimaryClicked(task)
                }
                binding.btnPomodoroStop.setOnClickListener {
                    onPomodoroStopClicked(task)
                }
            }

            // Completed vs Active visual styling
            if (completed) {
                binding.tvTodoTitle.paintFlags =
                    binding.tvTodoTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                binding.tvTodoTitle.setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                binding.tvTodoTime.setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                binding.cardTodoItem.setCardBackgroundColor(
                    ContextCompat.getColor(context, R.color.surface_canvas)
                )
                binding.cardTodoItem.strokeColor = ContextCompat.getColor(context, R.color.border_subtle)
                binding.cbTaskDone.buttonTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.accent_emerald)
                )
            } else {
                binding.tvTodoTitle.paintFlags =
                    binding.tvTodoTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                binding.tvTodoTitle.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                binding.tvTodoTime.setTextColor(ContextCompat.getColor(context, R.color.brand_primary_dark))
                binding.cardTodoItem.setCardBackgroundColor(
                    ContextCompat.getColor(context, R.color.surface_card)
                )
                binding.cardTodoItem.strokeColor = ContextCompat.getColor(
                    context,
                    when (state) {
                        TimerState.RUNNING, TimerState.WORK_FINISHED_PROMPT -> R.color.pomodoro_border
                        TimerState.PAUSED -> R.color.accent_amber
                        TimerState.IDLE -> R.color.border_subtle
                    }
                )
                binding.cbTaskDone.buttonTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.brand_primary)
                )
            }

            // Checkbox toggles completion status
            binding.cbTaskDone.setOnCheckedChangeListener(null)
            binding.cbTaskDone.isChecked = completed
            binding.cbTaskDone.setOnCheckedChangeListener { _, isChecked ->
                onToggleCompleted(task, isChecked)
            }

            // Clicking the task card opens detailed settings
            binding.cardTodoItem.setOnClickListener {
                onTaskClicked(task)
            }
        }
    }
}
