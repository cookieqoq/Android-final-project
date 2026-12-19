package com.example.finalproject.util

import android.content.Context
import android.content.Intent
import com.example.finalproject.model.TaskCategory
import com.example.finalproject.model.TaskEvent

/**
 * Formats a clear, elder-friendly schedule summary and opens the Android share sheet
 * so caregivers or elders can share itineraries to LINE or family chats in one tap.
 */
object TaskShareHelper {

    fun formatShareText(task: TaskEvent): String {
        val sb = StringBuilder()
        sb.append("【行程提醒】").append(task.title).append("\n")
        sb.append("時間：").append(task.formattedTimeText)
        if (task.category != TaskCategory.GENERAL) {
            sb.append("\n分類：").append(task.category.label)
        }
        if (task.note.isNotBlank()) {
            sb.append("\n備註：").append(task.note.trim())
        }
        val sourceLine = buildString {
            append(task.sourceApp)
            if (task.sender.isNotBlank() && task.sender != task.sourceApp) {
                append("（").append(task.sender).append("）")
            }
        }
        if (sourceLine.isNotBlank()) {
            sb.append("\n來源：").append(sourceLine)
        }
        return sb.toString()
    }

    fun shareTask(context: Context, task: TaskEvent) {
        val shareText = formatShareText(task)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "行程提醒：${task.title}")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooser = Intent.createChooser(sendIntent, "分享行程給家人")
        context.startActivity(chooser)
    }
}
