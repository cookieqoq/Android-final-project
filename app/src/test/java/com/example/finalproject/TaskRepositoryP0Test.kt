package com.example.finalproject

import com.example.finalproject.model.SenderFilterRule
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.model.TaskStatus
import com.example.finalproject.repository.TaskJsonCodec
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.repository.TaskStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TaskRepositoryP0Test {

    private class FakeTaskStorage : TaskStorage {
        var tasksJson: String = "[]"
        var enabledPackages: Set<String> = emptySet()
        var senderRulesJson: String = "[]"

        override fun loadTasks(): List<TaskEvent> = TaskJsonCodec.decodeTasks(tasksJson)
        override fun saveTasks(tasks: List<TaskEvent>) {
            tasksJson = TaskJsonCodec.encodeTasks(tasks)
        }

        override fun loadEnabledWhitelistPackages(): Set<String> = enabledPackages.toSet()
        override fun saveEnabledWhitelistPackages(packages: Set<String>) {
            enabledPackages = packages.toSet()
        }

        override fun loadSenderFilterRules(): List<SenderFilterRule> =
            TaskJsonCodec.decodeSenderRules(senderRulesJson)

        override fun saveSenderFilterRules(rules: List<SenderFilterRule>) {
            senderRulesJson = TaskJsonCodec.encodeSenderRules(rules)
        }
    }

    private lateinit var fakeStorage: FakeTaskStorage

    @Before
    fun setUp() {
        fakeStorage = FakeTaskStorage()
        TaskRepository.initForTesting(fakeStorage)
    }

    @Test
    fun whitelistDefaultsToAllOffForPrivacy() {
        assertEquals(0, TaskRepository.getEnabledWhitelistCount())
        assertFalse(TaskRepository.isPackageWhitelisted("jp.naver.line.android"))
        assertFalse(TaskRepository.isPackageWhitelisted("com.google.android.gm"))
        assertFalse(TaskRepository.isPackageWhitelisted("com.instagram.android"))
        assertFalse(TaskRepository.isPackageWhitelisted("com.discord"))
        assertFalse(TaskRepository.isPackageWhitelisted("com.bank.sensitive"))
        assertTrue(TaskRepository.getWhitelistItems().all { !it.isEnabled })
    }

    @Test
    fun nonWhitelistedAppNotificationsAreBlocked() {
        val logs = mutableListOf<String>()
        TaskRepository.onNotificationReceived(
            sender = "網銀通知",
            packageName = "com.bank.app",
            sourceAppName = "網銀",
            text = "明天下午3點扣款提醒",
            debounceMillis = 0L,
            onLog = { logs.add(it) }
        )
        assertTrue(TaskRepository.getPendingTasks().isEmpty())
        assertTrue(logs.any { it.contains("白名單未開啟") })
    }

    @Test
    fun whitelistAndSilentInboxPersistAcrossRestart() {
        // Enable LINE only
        TaskRepository.setPackageWhitelisted("jp.naver.line.android", true)
        assertEquals(1, TaskRepository.getEnabledWhitelistCount())
        assertTrue(TaskRepository.isPackageWhitelisted("jp.naver.line.android"))
        assertFalse(TaskRepository.isPackageWhitelisted("com.google.android.gm"))

        // Receive notification -> silently added to pending inbox
        val logs = mutableListOf<String>()
        TaskRepository.onNotificationReceived(
            sender = "打工排班群",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "明天下午3點臨時調班",
            debounceMillis = 0L,
            onLog = { logs.add(it) }
        )
        assertEquals(1, TaskRepository.getPendingTasks().size)
        assertTrue(logs.any { it.contains("安靜收入待確認清單") })

        // Update status & details
        val taskId = TaskRepository.getPendingTasks().first().id
        TaskRepository.updateTaskStatus(taskId, TaskStatus.TODO_SAVED)
        TaskRepository.updateTaskDetails(
            taskId = taskId,
            title = "文化路打工調班",
            startTimeMillis = 1_700_000_000_000L,
            endTimeMillis = 1_700_003_600_000L,
            formattedTimeText = "2026/12/19 (六) 15:00",
            note = "記得提早10分鐘到\n帶圍裙"
        )

        // Simulate app process restart using the same backing store
        TaskRepository.initForTesting(fakeStorage)

        assertTrue(TaskRepository.isPackageWhitelisted("jp.naver.line.android"))
        assertFalse(TaskRepository.isPackageWhitelisted("com.google.android.gm"))
        val restored = TaskRepository.getScheduledActiveTasks()
        assertEquals(1, restored.size)
        assertEquals("文化路打工調班", restored.first().title)
        assertEquals("記得提早10分鐘到\n帶圍裙", restored.first().note)
        assertEquals(TaskStatus.TODO_SAVED, restored.first().status)
    }

    @Test
    fun senderFilterRulesDefaultEmptyAndPersist() {
        assertTrue(TaskRepository.getSenderFilterRules().isEmpty())

        TaskRepository.setPackageWhitelisted("com.discord", true)
        assertTrue(TaskRepository.isSenderAllowed("com.discord", "專題組員"))

        val rule = SenderFilterRule(
            packageName = "ALL",
            sourceApp = "全部",
            senderKeyword = "專題"
        )
        TaskRepository.addSenderFilterRule(rule)

        // Simulate restart
        TaskRepository.initForTesting(fakeStorage)
        assertEquals(1, TaskRepository.getSenderFilterRules().size)
        assertTrue(TaskRepository.isSenderAllowed("com.discord", "畢業專題群"))
        assertFalse(TaskRepository.isSenderAllowed("com.discord", "閒聊群"))

        TaskRepository.removeSenderFilterRule(rule.id)
        TaskRepository.initForTesting(fakeStorage)
        assertTrue(TaskRepository.getSenderFilterRules().isEmpty())
    }

    @Test
    fun jsonCodecRoundTripsSpecialCharactersAndNullableFields() {
        val original = listOf(
            TaskEvent(
                id = "t-1",
                title = "媽媽 \"慢性處方箋\" 領藥\\回診",
                startTimeMillis = 1_700_000_000_000L,
                endTimeMillis = 1_700_003_600_000L,
                formattedTimeText = "2026/12/20 (日) 09:00",
                sourceApp = "LINE",
                sender = "家庭群組",
                originalText = "明天早上9點\n記得帶健保卡！",
                note = "嘉基藥局",
                hasTimeInfo = true,
                isQuestion = false,
                status = TaskStatus.CALENDAR_ADDED,
                isCompleted = true,
                completedAt = 1_700_005_000_000L,
                accumulatedWorkSeconds = 1500L,
                pomodoroRemainingSeconds = 300L,
                createdAt = 1_699_999_000_000L
            ),
            TaskEvent(
                id = "t-2",
                title = "純待確認卡片",
                startTimeMillis = 1_700_010_000_000L,
                endTimeMillis = 1_700_013_600_000L,
                formattedTimeText = "2026/12/21 (一) 14:00",
                sourceApp = "Discord",
                sender = "專題討論",
                originalText = "下週一下午兩點交初稿",
                completedAt = null
            )
        )

        val encoded = TaskJsonCodec.encodeTasks(original)
        val decoded = TaskJsonCodec.decodeTasks(encoded)

        assertEquals(original, decoded)
    }
}
