package com.example.finalproject.model

import java.util.UUID

data class TaskEvent(
    val id: String = UUID.randomUUID().toString(),
    var title: String,
    var startTimeMillis: Long,
    var endTimeMillis: Long,
    var formattedTimeText: String,
    val sourceApp: String,
    val sender: String,
    val originalText: String,
    var note: String = "",
    val hasTimeInfo: Boolean = true,
    val isQuestion: Boolean = false,
    val isNoise: Boolean = false,
    val noiseReason: String = "",
    var isPriority: Boolean = false,
    var category: TaskCategory = TaskCategory.GENERAL,
    var status: TaskStatus = TaskStatus.PENDING,
    var isCompleted: Boolean = false,
    var completedAt: Long? = null,
    var accumulatedWorkSeconds: Long = 0L,
    var pomodoroRemainingSeconds: Long = 25 * 60L,
    val createdAt: Long = System.currentTimeMillis()
)
