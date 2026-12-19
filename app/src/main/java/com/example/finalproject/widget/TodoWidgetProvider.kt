package com.example.finalproject.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.example.finalproject.MainActivity
import com.example.finalproject.R
import com.example.finalproject.TaskDetailActivity
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.util.PomodoroTimerManager

/**
 * Minimalist Home Screen AppWidget displaying active FlowCatch To-Do tasks.
 * Supports one-tap completion from the home screen, tapping a task to open details,
 * and automatic real-time sync whenever tasks change inside the app.
 */
class TodoWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_ITEM_CLICK = "com.example.finalproject.widget.ACTION_ITEM_CLICK"
        const val EXTRA_ITEM_ACTION = "extra_widget_item_action"
        const val EXTRA_TASK_ID = "extra_widget_task_id"
        const val ITEM_ACTION_COMPLETE = "complete"
        const val ITEM_ACTION_OPEN = "open"

        fun requestWidgetUpdate(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, TodoWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            for (appWidgetId in ids) {
                updateSingleWidget(appContext, manager, appWidgetId)
            }
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(ids, R.id.lvWidgetTasks)
        }

        internal fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            TaskRepository.init(context)
            val activeTasks = TaskRepository.getScheduledActiveTasks()
            val pendingCount = TaskRepository.getPendingTasks().size

            val views = RemoteViews(context.packageName, R.layout.widget_todo_list)

            // Header counts
            views.setTextViewText(R.id.tvWidgetCountBadge, activeTasks.size.toString())
            if (pendingCount > 0) {
                views.setViewVisibility(R.id.tvWidgetPendingBadge, View.VISIBLE)
                views.setTextViewText(R.id.tvWidgetPendingBadge, "待確認 $pendingCount")
            } else {
                views.setViewVisibility(R.id.tvWidgetPendingBadge, View.GONE)
            }

            // Header click -> open MainActivity on To-Do tab (index 2)
            val openTodoIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_TARGET_TAB, 2)
            }
            val openTodoPendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 1,
                openTodoIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.layoutWidgetHeader, openTodoPendingIntent)
            views.setOnClickPendingIntent(R.id.tvWidgetEmpty, openTodoPendingIntent)

            // Pending badge click -> open MainActivity on Pending tab (index 0)
            val openPendingIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_TARGET_TAB, 0)
            }
            val openPendingPendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId * 10 + 2,
                openPendingIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.tvWidgetPendingBadge, openPendingPendingIntent)

            // Bind scrollable ListView adapter
            val serviceIntent = Intent(context, TodoWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.lvWidgetTasks, serviceIntent)
            views.setEmptyView(R.id.lvWidgetTasks, R.id.tvWidgetEmpty)

            // Explicit mutable PendingIntent template for per-item fillInIntent (Android 14+ safe)
            val itemClickTemplate = Intent(context, TodoWidgetProvider::class.java).apply {
                action = ACTION_ITEM_CLICK
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val templateFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val templatePendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId * 10 + 3,
                itemClickTemplate,
                templateFlags
            )
            views.setPendingIntentTemplate(R.id.lvWidgetTasks, templatePendingIntent)

            // Always call full updateAppWidget (never partiallyUpdateAppWidget)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
        @Suppress("DEPRECATION")
        appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.lvWidgetTasks)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_ITEM_CLICK) {
            TaskRepository.init(context.applicationContext)
            val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
            when (intent.getStringExtra(EXTRA_ITEM_ACTION)) {
                ITEM_ACTION_COMPLETE -> {
                    PomodoroTimerManager.stopIfActive(context.applicationContext, taskId)
                    TaskRepository.toggleTaskCompleted(taskId, true)
                    requestWidgetUpdate(context.applicationContext)
                }
                ITEM_ACTION_OPEN -> {
                    val detailIntent = Intent(context, TaskDetailActivity::class.java).apply {
                        putExtra(TaskDetailActivity.EXTRA_TASK_ID, taskId)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(detailIntent)
                }
            }
        }
    }
}
