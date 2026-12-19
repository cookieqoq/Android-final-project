package com.example.finalproject.repository

import android.content.Context
import androidx.core.content.edit
import com.example.finalproject.model.SenderFilterRule
import com.example.finalproject.model.TaskEvent
import java.io.File

/**
 * Abstraction for on-device storage of tasks, whitelist packages, and sender filter rules.
 */
interface TaskStorage {
    fun loadTasks(): List<TaskEvent>
    fun saveTasks(tasks: List<TaskEvent>)

    fun loadEnabledWhitelistPackages(): Set<String>
    fun saveEnabledWhitelistPackages(packages: Set<String>)

    fun loadSenderFilterRules(): List<SenderFilterRule>
    fun saveSenderFilterRules(rules: List<SenderFilterRule>)
}

/**
 * On-device persistence backed by private internal app storage (atomic JSON file + SharedPreferences).
 * Never transmits any data off the device.
 */
class AndroidLocalTaskStore(context: Context) : TaskStorage {

    companion object {
        private const val PREFS_NAME = "flowcatch_local_store_prefs"
        private const val KEY_ENABLED_WHITELIST = "enabled_whitelist_packages"
        private const val KEY_SENDER_RULES = "sender_filter_rules_json"
        private const val TASKS_FILE_NAME = "flowcatch_tasks.json"
        private const val TASKS_TEMP_FILE_NAME = "flowcatch_tasks.json.tmp"
    }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val fileLock = Any()

    override fun loadTasks(): List<TaskEvent> = synchronized(fileLock) {
        val file = File(appContext.filesDir, TASKS_FILE_NAME)
        if (!file.exists()) return emptyList()
        return runCatching {
            val content = file.readText(Charsets.UTF_8)
            TaskJsonCodec.decodeTasks(content)
        }.getOrDefault(emptyList())
    }

    override fun saveTasks(tasks: List<TaskEvent>) = synchronized(fileLock) {
        runCatching {
            val json = TaskJsonCodec.encodeTasks(tasks)
            val tempFile = File(appContext.filesDir, TASKS_TEMP_FILE_NAME)
            val targetFile = File(appContext.filesDir, TASKS_FILE_NAME)
            tempFile.writeText(json, Charsets.UTF_8)
            if (!tempFile.renameTo(targetFile)) {
                targetFile.writeText(json, Charsets.UTF_8)
                tempFile.delete()
            }
        }
        Unit
    }

    override fun loadEnabledWhitelistPackages(): Set<String> {
        // Default is ALWAYS emptySet(): all apps are OFF until explicitly enabled by the user.
        val stored = prefs.getStringSet(KEY_ENABLED_WHITELIST, null) ?: return emptySet()
        return stored.toSet()
    }

    override fun saveEnabledWhitelistPackages(packages: Set<String>) {
        // Pass a fresh copy to avoid Android SharedPreferences StringSet mutation pitfalls
        prefs.edit {
            putStringSet(KEY_ENABLED_WHITELIST, HashSet(packages))
        }
    }

    override fun loadSenderFilterRules(): List<SenderFilterRule> {
        val json = prefs.getString(KEY_SENDER_RULES, null) ?: return emptyList()
        return runCatching { TaskJsonCodec.decodeSenderRules(json) }.getOrDefault(emptyList())
    }

    override fun saveSenderFilterRules(rules: List<SenderFilterRule>) {
        val json = TaskJsonCodec.encodeSenderRules(rules)
        prefs.edit {
            putString(KEY_SENDER_RULES, json)
        }
    }
}
