package com.example.finalproject.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.example.finalproject.R
import com.example.finalproject.model.TaskCategory
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.repository.TaskRepository

class TodoWidgetService : RemoteViewsService() {

    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return TodoWidgetItemFactory(applicationContext)
    }
}

private class TodoWidgetItemFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var tasks: List<TaskEvent> = emptyList()

    override fun onCreate() {
        TaskRepository.init(context)
    }

    override fun onDataSetChanged() {
        TaskRepository.init(context)
        tasks = TaskRepository.getScheduledActiveTasks()
    }

    override fun onDestroy() {
        tasks = emptyList()
    }

    override fun getCount(): Int = tasks.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_todo_item)
        val task = tasks.getOrNull(position) ?: return views

        views.setTextViewText(R.id.tvWidgetItemTitle, task.title)
        views.setViewVisibility(
            R.id.tvWidgetItemPriority,
            if (task.isPriority) View.VISIBLE else View.GONE
        )

        val metaText = formatWidgetMeta(task)
        views.setTextViewText(R.id.tvWidgetItemMeta, metaText)

        // Tap checkbox -> mark task complete directly from Home Screen
        val checkFillIn = Intent().apply {
            putExtra(TodoWidgetProvider.EXTRA_ITEM_ACTION, TodoWidgetProvider.ITEM_ACTION_COMPLETE)
            putExtra(TodoWidgetProvider.EXTRA_TASK_ID, task.id)
        }
        views.setOnClickFillInIntent(R.id.btnWidgetCheck, checkFillIn)

        // Tap row content -> open TaskDetailActivity
        val openFillIn = Intent().apply {
            putExtra(TodoWidgetProvider.EXTRA_ITEM_ACTION, TodoWidgetProvider.ITEM_ACTION_OPEN)
            putExtra(TodoWidgetProvider.EXTRA_TASK_ID, task.id)
        }
        views.setOnClickFillInIntent(R.id.layoutWidgetItemContent, openFillIn)

        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long {
        return tasks.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()
    }

    override fun hasStableIds(): Boolean = true

    companion object {
        fun formatWidgetMeta(task: TaskEvent): String {
            // Strip leading "YYYY/" for compact widget readability while keeping date & time clear
            val shortTime = task.formattedTimeText.replace(Regex("^\\d{4}/"), "")
            return if (task.category != TaskCategory.GENERAL) {
                "$shortTime · ${task.category.label}"
            } else {
                shortTime
            }
        }
    }
}
