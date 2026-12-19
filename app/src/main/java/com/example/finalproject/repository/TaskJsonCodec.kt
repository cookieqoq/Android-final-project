package com.example.finalproject.repository

import com.example.finalproject.model.FilterRuleMode
import com.example.finalproject.model.SenderFilterRule
import com.example.finalproject.model.TaskCategory
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.model.TaskStatus

/**
 * Pure-Kotlin JSON codec for on-device persistence of tasks and filter rules.
 * Avoids external dependencies and remains fully unit-testable on the JVM.
 */
object TaskJsonCodec {

    fun encodeTasks(tasks: List<TaskEvent>): String {
        val sb = StringBuilder()
        sb.append('[')
        tasks.forEachIndexed { index, task ->
            if (index > 0) sb.append(',')
            sb.append('{')
            appendStringField(sb, "id", task.id, first = true)
            appendStringField(sb, "title", task.title)
            appendLongField(sb, "startTimeMillis", task.startTimeMillis)
            appendLongField(sb, "endTimeMillis", task.endTimeMillis)
            appendStringField(sb, "formattedTimeText", task.formattedTimeText)
            appendStringField(sb, "sourceApp", task.sourceApp)
            appendStringField(sb, "sender", task.sender)
            appendStringField(sb, "originalText", task.originalText)
            appendStringField(sb, "note", task.note)
            appendBooleanField(sb, "hasTimeInfo", task.hasTimeInfo)
            appendBooleanField(sb, "isQuestion", task.isQuestion)
            appendBooleanField(sb, "isNoise", task.isNoise)
            appendStringField(sb, "noiseReason", task.noiseReason)
            appendBooleanField(sb, "isPriority", task.isPriority)
            appendStringField(sb, "category", task.category.name)
            appendStringField(sb, "status", task.status.name)
            appendBooleanField(sb, "isCompleted", task.isCompleted)
            appendNullableLongField(sb, "completedAt", task.completedAt)
            appendLongField(sb, "accumulatedWorkSeconds", task.accumulatedWorkSeconds)
            appendLongField(sb, "pomodoroRemainingSeconds", task.pomodoroRemainingSeconds)
            appendLongField(sb, "createdAt", task.createdAt)
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun decodeTasks(json: String): List<TaskEvent> {
        val parsed = parseArrayOfObjects(json)
        return parsed.mapNotNull { obj ->
            val id = obj["id"] as? String ?: return@mapNotNull null
            val title = obj["title"] as? String ?: return@mapNotNull null
            val startTimeMillis = (obj["startTimeMillis"] as? Long) ?: return@mapNotNull null
            val endTimeMillis = (obj["endTimeMillis"] as? Long) ?: (startTimeMillis + 3600_000L)
            val formattedTimeText = obj["formattedTimeText"] as? String ?: ""
            val sourceApp = obj["sourceApp"] as? String ?: ""
            val sender = obj["sender"] as? String ?: ""
            val originalText = obj["originalText"] as? String ?: ""
            val note = obj["note"] as? String ?: ""
            val hasTimeInfo = (obj["hasTimeInfo"] as? Boolean) ?: true
            val isQuestion = (obj["isQuestion"] as? Boolean) ?: false
            val isNoise = (obj["isNoise"] as? Boolean) ?: false
            val noiseReason = obj["noiseReason"] as? String ?: ""
            val isPriority = (obj["isPriority"] as? Boolean) ?: false
            val category = TaskCategory.fromName(obj["category"] as? String)
            val statusName = obj["status"] as? String ?: TaskStatus.PENDING.name
            val status = runCatching { TaskStatus.valueOf(statusName) }.getOrDefault(TaskStatus.PENDING)
            val isCompleted = (obj["isCompleted"] as? Boolean) ?: false
            val completedAt = obj["completedAt"] as? Long
            val accumulatedWorkSeconds = (obj["accumulatedWorkSeconds"] as? Long) ?: 0L
            val pomodoroRemainingSeconds = (obj["pomodoroRemainingSeconds"] as? Long) ?: (25 * 60L)
            val createdAt = (obj["createdAt"] as? Long) ?: System.currentTimeMillis()

            TaskEvent(
                id = id,
                title = title,
                startTimeMillis = startTimeMillis,
                endTimeMillis = endTimeMillis,
                formattedTimeText = formattedTimeText,
                sourceApp = sourceApp,
                sender = sender,
                originalText = originalText,
                note = note,
                hasTimeInfo = hasTimeInfo,
                isQuestion = isQuestion,
                isNoise = isNoise,
                noiseReason = noiseReason,
                isPriority = isPriority,
                category = category,
                status = status,
                isCompleted = isCompleted,
                completedAt = completedAt,
                accumulatedWorkSeconds = accumulatedWorkSeconds,
                pomodoroRemainingSeconds = pomodoroRemainingSeconds,
                createdAt = createdAt
            )
        }
    }

    fun encodeSenderRules(rules: List<SenderFilterRule>): String {
        val sb = StringBuilder()
        sb.append('[')
        rules.forEachIndexed { index, rule ->
            if (index > 0) sb.append(',')
            sb.append('{')
            appendStringField(sb, "id", rule.id, first = true)
            appendStringField(sb, "packageName", rule.packageName)
            appendStringField(sb, "sourceApp", rule.sourceApp)
            appendStringField(sb, "senderKeyword", rule.senderKeyword)
            appendStringField(sb, "mode", rule.mode.name)
            appendBooleanField(sb, "isEnabled", rule.isEnabled)
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun decodeSenderRules(json: String): List<SenderFilterRule> {
        val parsed = parseArrayOfObjects(json)
        return parsed.mapNotNull { obj ->
            val id = obj["id"] as? String ?: return@mapNotNull null
            val packageName = obj["packageName"] as? String ?: return@mapNotNull null
            val sourceApp = obj["sourceApp"] as? String ?: ""
            val senderKeyword = obj["senderKeyword"] as? String ?: return@mapNotNull null
            val modeName = obj["mode"] as? String ?: FilterRuleMode.ALLOW.name
            val mode = runCatching { FilterRuleMode.valueOf(modeName) }.getOrDefault(FilterRuleMode.ALLOW)
            val isEnabled = (obj["isEnabled"] as? Boolean) ?: true
            SenderFilterRule(
                id = id,
                packageName = packageName,
                sourceApp = sourceApp,
                senderKeyword = senderKeyword,
                mode = mode,
                isEnabled = isEnabled
            )
        }
    }

    private fun appendStringField(sb: StringBuilder, key: String, value: String, first: Boolean = false) {
        if (!first) sb.append(',')
        sb.append('"').append(escapeJson(key)).append("\":\"")
            .append(escapeJson(value)).append('"')
    }

    private fun appendLongField(sb: StringBuilder, key: String, value: Long, first: Boolean = false) {
        if (!first) sb.append(',')
        sb.append('"').append(escapeJson(key)).append("\":").append(value)
    }

    private fun appendNullableLongField(sb: StringBuilder, key: String, value: Long?, first: Boolean = false) {
        if (!first) sb.append(',')
        sb.append('"').append(escapeJson(key)).append("\":").append(value?.toString() ?: "null")
    }

    private fun appendBooleanField(sb: StringBuilder, key: String, value: Boolean, first: Boolean = false) {
        if (!first) sb.append(',')
        sb.append('"').append(escapeJson(key)).append("\":").append(value)
    }

    private fun escapeJson(value: String): String {
        val out = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        out.append(String.format("\\u%04x", ch.code))
                    } else {
                        out.append(ch)
                    }
                }
            }
        }
        return out.toString()
    }

    private fun parseArrayOfObjects(json: String): List<Map<String, Any?>> {
        val parser = SimpleJsonParser(json)
        return runCatching { parser.parseArray() }.getOrDefault(emptyList())
    }

    private class SimpleJsonParser(private val input: String) {
        private var pos = 0

        fun parseArray(): List<Map<String, Any?>> {
            skipWhitespace()
            if (pos >= input.length || input[pos] != '[') return emptyList()
            pos++ // '['
            val result = mutableListOf<Map<String, Any?>>()
            skipWhitespace()
            if (pos < input.length && input[pos] == ']') {
                pos++
                return result
            }
            while (pos < input.length) {
                skipWhitespace()
                result.add(parseObject())
                skipWhitespace()
                if (pos < input.length && input[pos] == ',') {
                    pos++
                } else if (pos < input.length && input[pos] == ']') {
                    pos++
                    break
                } else {
                    break
                }
            }
            return result
        }

        private fun parseObject(): Map<String, Any?> {
            skipWhitespace()
            if (pos >= input.length || input[pos] != '{') return emptyMap()
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            }
            while (pos < input.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                if (pos < input.length && input[pos] == ':') pos++
                skipWhitespace()
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos < input.length && input[pos] == ',') {
                    pos++
                } else if (pos < input.length && input[pos] == '}') {
                    pos++
                    break
                } else {
                    break
                }
            }
            return map
        }

        private fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) return null
            return when (input[pos]) {
                '"' -> parseString()
                't' -> {
                    if (input.startsWith("true", pos)) {
                        pos += 4
                        true
                    } else null
                }
                'f' -> {
                    if (input.startsWith("false", pos)) {
                        pos += 5
                        false
                    } else null
                }
                'n' -> {
                    if (input.startsWith("null", pos)) {
                        pos += 4
                        null
                    } else null
                }
                else -> parseNumber()
            }
        }

        private fun parseString(): String {
            if (pos >= input.length || input[pos] != '"') return ""
            pos++ // opening '"'
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                if (ch == '"') break
                if (ch == '\\' && pos < input.length) {
                    val esc = input[pos++]
                    when (esc) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= input.length) {
                                val hex = input.substring(pos, pos + 4)
                                hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun parseNumber(): Long? {
            val start = pos
            if (pos < input.length && input[pos] == '-') pos++
            while (pos < input.length && input[pos].isDigit()) pos++
            return input.substring(start, pos).toLongOrNull()
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }
}
