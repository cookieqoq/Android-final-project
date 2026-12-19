package com.example.finalproject.model

enum class TaskCategory(val label: String) {
    GENERAL("一般"),
    WORK("打工排班"),
    STUDY("學業專題"),
    MEDICAL("醫療領藥"),
    COMMUNITY("社區志工"),
    ERRAND("生活取貨");

    companion object {
        fun fromName(name: String?): TaskCategory {
            if (name.isNullOrBlank()) return GENERAL
            return entries.firstOrNull { it.name == name } ?: GENERAL
        }
    }
}
