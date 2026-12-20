package com.example.finalproject

import android.app.Notification
import com.example.finalproject.model.SenderFilterRule
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.model.TaskStatus
import com.example.finalproject.repository.TaskJsonCodec
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.repository.TaskStorage
import com.example.finalproject.service.FlowCatchNotificationService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NotificationDedupTest {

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

    @Before
    fun setUp() {
        TaskRepository.initForTesting(FakeTaskStorage())
        TaskRepository.setPackageWhitelisted("jp.naver.line.android", true)
    }

    @Test
    fun groupSummaryAndOngoingFlagsAreIgnored() {
        assertTrue(
            FlowCatchNotificationService.shouldIgnoreNotificationFlags(
                flags = Notification.FLAG_GROUP_SUMMARY,
                isOngoing = false
            )
        )
        assertTrue(
            FlowCatchNotificationService.shouldIgnoreNotificationFlags(
                flags = Notification.FLAG_ONGOING_EVENT,
                isOngoing = false
            )
        )
        assertTrue(
            FlowCatchNotificationService.shouldIgnoreNotificationFlags(
                flags = Notification.FLAG_FOREGROUND_SERVICE,
                isOngoing = false
            )
        )
        assertTrue(
            FlowCatchNotificationService.shouldIgnoreNotificationFlags(
                flags = 0,
                isOngoing = true
            )
        )
        assertFalse(
            FlowCatchNotificationService.shouldIgnoreNotificationFlags(
                flags = Notification.FLAG_AUTO_CANCEL,
                isOngoing = false
            )
        )
    }

    @Test
    fun resolveNotificationTextHandlesTruncationAndBlankText() {
        assertEquals(
            "明天下午3點開會討論專題進度",
            FlowCatchNotificationService.resolveNotificationText(
                text = "明天下午3點開會...",
                bigText = "明天下午3點開會討論專題進度"
            )
        )
        assertEquals(
            "後天上午9點回診",
            FlowCatchNotificationService.resolveNotificationText(
                text = "",
                bigText = "後天上午9點回診"
            )
        )
        assertEquals(
            "明天下午3點開會",
            FlowCatchNotificationService.resolveNotificationText(
                text = "明天下午3點開會",
                bigText = "舊訊息1\n明天下午3點開會"
            )
        )
    }

    @Test
    fun repostedIdenticalNotificationProducesOnlyOnePendingTask() {
        val logs = mutableListOf<String>()

        TaskRepository.onNotificationReceived(
            sender = "王小明",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "明天下午3點開會討論專題",
            debounceMillis = 0L,
            notificationKey = "0|jp.naver.line.android|1001|null|10234",
            notificationTimestamp = 1_700_000_000_000L,
            onLog = { logs.add(it) }
        )
        // App updates the same notification (e.g., after loading avatar)
        TaskRepository.onNotificationReceived(
            sender = "王小明",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "明天下午3點開會討論專題",
            debounceMillis = 0L,
            notificationKey = "0|jp.naver.line.android|1001|null|10234",
            notificationTimestamp = 1_700_000_000_000L,
            onLog = { logs.add(it) }
        )

        assertEquals(1, TaskRepository.getPendingTasks().size)
        assertTrue(logs.any { it.contains("重複通知略過") })
    }

    @Test
    fun unflaggedSummaryWithSenderPrefixFromSameAppIsDeduplicated() {
        // Child notification
        TaskRepository.onNotificationReceived(
            sender = "王小明",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "明天晚上6點半要來支援外場",
            debounceMillis = 0L,
            notificationKey = "0|jp.naver.line.android|1001|null|10234",
            notificationTimestamp = 1_700_000_000_000L
        )
        // Second notification from same app with different sender title and "sender：" prefix
        TaskRepository.onNotificationReceived(
            sender = "文化路餐飲打工排班群",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "王小明：明天晚上6點半要來支援外場",
            debounceMillis = 0L,
            notificationKey = "0|jp.naver.line.android|2002|null|10234",
            notificationTimestamp = 1_700_000_000_050L
        )

        assertEquals(1, TaskRepository.getPendingTasks().size)
    }

    @Test
    fun distinctMessagesFromSameSenderStillCreateSeparatePendingTasks() {
        TaskRepository.onNotificationReceived(
            sender = "王小明",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "明天下午3點開會討論專題",
            debounceMillis = 0L,
            notificationKey = "0|jp.naver.line.android|1001|null|10234",
            notificationTimestamp = 1_700_000_000_000L
        )
        TaskRepository.onNotificationReceived(
            sender = "王小明",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "後天上午10點繳交實驗報告",
            debounceMillis = 0L,
            notificationKey = "0|jp.naver.line.android|1001|null|10234",
            notificationTimestamp = 1_700_000_010_000L
        )

        assertEquals(2, TaskRepository.getPendingTasks().size)
    }

    @Test
    fun repostAfterUserIgnoredDoesNotRecreateDuplicateImmediately() {
        TaskRepository.onNotificationReceived(
            sender = "家庭群組",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "明天上午9點帶媽媽回診",
            debounceMillis = 0L,
            notificationKey = "0|jp.naver.line.android|3001|null|10234",
            notificationTimestamp = 1_700_000_000_000L
        )
        val firstTask = TaskRepository.getPendingTasks().single()
        TaskRepository.updateTaskStatus(firstTask.id, TaskStatus.IGNORED)
        assertEquals(0, TaskRepository.getPendingTasks().size)

        // Same message reposted by messaging app seconds later
        TaskRepository.onNotificationReceived(
            sender = "家庭群組",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "明天上午9點帶媽媽回診",
            debounceMillis = 0L,
            notificationKey = "0|jp.naver.line.android|3001|null|10234",
            notificationTimestamp = 1_700_000_001_000L
        )

        assertEquals(0, TaskRepository.getPendingTasks().size)
    }
}
