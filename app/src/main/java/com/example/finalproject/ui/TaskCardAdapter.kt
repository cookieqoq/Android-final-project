package com.example.finalproject.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.finalproject.R
import com.example.finalproject.databinding.ItemMicroCommitCardBinding
import com.example.finalproject.model.TaskCategory
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.model.TaskStatus

class TaskCardAdapter(
    private var tasks: List<TaskEvent>,
    private val onAddCalendarClicked: (TaskEvent) -> Unit,
    private val onSaveTodoClicked: (TaskEvent) -> Unit,
    private val onIgnoreClicked: (TaskEvent) -> Unit,
    private val onCardClicked: (TaskEvent) -> Unit = {}
) : RecyclerView.Adapter<TaskCardAdapter.TaskViewHolder>() {

    fun updateTasks(newTasks: List<TaskEvent>) {
        tasks = newTasks
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskViewHolder {
        val binding = ItemMicroCommitCardBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return TaskViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TaskViewHolder, position: Int) {
        holder.bind(tasks[position])
    }

    override fun getItemCount(): Int = tasks.size

    inner class TaskViewHolder(private val binding: ItemMicroCommitCardBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(task: TaskEvent) {
            val context = binding.root.context
            binding.tvTaskTitle.text = task.title
            binding.tvFormattedTime.text = task.formattedTimeText
            binding.tvSender.text = task.sender
            binding.tvOriginalQuote.text = "原話：「${task.originalText}」"
            binding.chipSourceApp.text = task.sourceApp

            // Branded Source App Pill Styling
            val chipColorRes = when (task.sourceApp.uppercase()) {
                "LINE" -> R.color.app_line
                "DISCORD" -> R.color.brand_primary
                "GMAIL" -> R.color.app_gmail
                "INSTAGRAM" -> R.color.app_instagram
                "簡訊" -> R.color.accent_emerald
                else -> R.color.text_secondary
            }
            binding.chipSourceApp.chipBackgroundColor =
                ColorStateList.valueOf(ContextCompat.getColor(context, chipColorRes))

            // Subtle category tag (only shown when auto-classified into a specific category)
            if (task.category != TaskCategory.GENERAL) {
                binding.tvCategoryBadge.visibility = View.VISIBLE
                binding.tvCategoryBadge.text = task.category.label
                ViewCompat.setBackgroundTintList(
                    binding.tvCategoryBadge,
                    ColorStateList.valueOf(ContextCompat.getColor(context, R.color.surface_card))
                )
            } else {
                binding.tvCategoryBadge.visibility = View.GONE
            }

            // Priority indicator (clean tonal badge + subtle border highlight)
            if (task.isPriority) {
                binding.tvPriorityBadge.visibility = View.VISIBLE
                ViewCompat.setBackgroundTintList(
                    binding.tvPriorityBadge,
                    ColorStateList.valueOf(ContextCompat.getColor(context, R.color.pomodoro_soft))
                )
                binding.cardPendingItem.strokeColor =
                    ContextCompat.getColor(context, R.color.pomodoro_border)
            } else {
                binding.tvPriorityBadge.visibility = View.GONE
                binding.cardPendingItem.strokeColor =
                    ContextCompat.getColor(context, R.color.border_subtle)
            }

            // Soft Tonal Pill Status Badge Styling
            val (badgeText, badgeBgRes, badgeTextRes, showActions) = when (task.status) {
                TaskStatus.PENDING -> Quadruple(
                    "待確認",
                    R.color.status_pending_bg,
                    R.color.status_pending_text,
                    true
                )
                TaskStatus.CALENDAR_ADDED -> Quadruple(
                    "已加入日曆",
                    R.color.status_calendar_bg,
                    R.color.status_calendar_text,
                    false
                )
                TaskStatus.TODO_SAVED -> Quadruple(
                    "已轉待辦",
                    R.color.status_todo_bg,
                    R.color.status_todo_text,
                    false
                )
                TaskStatus.IGNORED -> Quadruple(
                    "已略過",
                    R.color.status_ignored_bg,
                    R.color.status_ignored_text,
                    false
                )
            }

            binding.tvStatusBadge.text = badgeText
            ViewCompat.setBackgroundTintList(
                binding.tvStatusBadge,
                ColorStateList.valueOf(ContextCompat.getColor(context, badgeBgRes))
            )
            binding.tvStatusBadge.setTextColor(ContextCompat.getColor(context, badgeTextRes))
            binding.layoutActions.visibility = if (showActions) View.VISIBLE else View.GONE

            binding.btnAddCalendar.setOnClickListener {
                onAddCalendarClicked(task)
            }

            binding.btnSaveTodo.setOnClickListener {
                onSaveTodoClicked(task)
            }

            binding.btnIgnore.setOnClickListener {
                onIgnoreClicked(task)
            }

            binding.cardPendingItem.setOnClickListener {
                onCardClicked(task)
            }
        }
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )
}
