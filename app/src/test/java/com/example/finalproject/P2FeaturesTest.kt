package com.example.finalproject

import com.example.finalproject.model.FilterRuleMode
import com.example.finalproject.model.SenderFilterRule
import com.example.finalproject.model.TaskCategory
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.parser.NlpTemporalParser
import com.example.finalproject.repository.TaskJsonCodec
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.repository.TaskStorage
import com.example.finalproject.util.TaskShareHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class P2FeaturesTest {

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
    fun autoClassificationDetectsAllPersonaCategories() {
        assertEquals(
            TaskCategory.MEDICAL,
            NlpTemporalParser.classifyCategory("家庭群", "15號前領藥，帶慢性處方箋去嘉基回診")
        )
        assertEquals(
            TaskCategory.WORK,
            NlpTemporalParser.classifyCategory("文化路餐飲打工排班群", "明天晚上6點半臨時調班")
        )
        assertEquals(
            TaskCategory.STUDY,
            NlpTemporalParser.classifyCategory("畢業專題討論組", "下週三下午3點繳交企劃初稿")
        )
        assertEquals(
            TaskCategory.COMMUNITY,
            NlpTemporalParser.classifyCategory("西區關懷據點", "明天上午9點長照課程停課")
        )
        assertEquals(
            TaskCategory.ERRAND,
            NlpTemporalParser.classifyCategory("超商通知", "蝦皮包裹已到店，請於明天前取貨")
        )
        assertEquals(
            TaskCategory.GENERAL,
            NlpTemporalParser.classifyCategory("朋友", "明天晚上7點吃晚餐")
        )
    }

    @Test
    fun manualTextImportHandlesTimedAndUntimedInputsAndPersistsCategory() {
        TaskRepository.addSenderFilterRule(
            SenderFilterRule(
                packageName = "ALL",
                sourceApp = "全部",
                senderKeyword = "領藥",
                mode = FilterRuleMode.PRIORITY
            )
        )

        val timed = TaskRepository.importManualText(
            rawText = "明天早上9點去藥局領藥",
            sourceAppName = "截圖辨識",
            senderName = "截圖辨識"
        )
        assertNotNull(timed)
        assertTrue(timed!!.hasTimeInfo)
        assertEquals(TaskCategory.MEDICAL, timed.category)
        assertTrue(timed.isPriority)

        // Manual text without explicit time is still preserved for user adjustment
        val untimed = TaskRepository.importManualText(
            rawText = "記得買水果給媽媽",
            sourceAppName = "手動匯入",
            senderName = "手動匯入"
        )
        assertNotNull(untimed)
        assertFalse(untimed!!.hasTimeInfo)
        assertTrue(untimed.note.contains("未偵測到明確時間"))

        // Update category and simulate restart
        TaskRepository.updateTaskDetails(
            taskId = untimed.id,
            title = untimed.title,
            startTimeMillis = untimed.startTimeMillis,
            endTimeMillis = untimed.endTimeMillis,
            formattedTimeText = untimed.formattedTimeText,
            note = "去文化路買",
            category = TaskCategory.ERRAND
        )

        TaskRepository.initForTesting(fakeStorage)
        val restoredTimed = TaskRepository.getTaskById(timed.id)
        val restoredUntimed = TaskRepository.getTaskById(untimed.id)
        assertEquals(TaskCategory.MEDICAL, restoredTimed?.category)
        assertEquals(TaskCategory.ERRAND, restoredUntimed?.category)
    }

    @Test
    fun familyShareFormatsReadableSummary() {
        val medicalTask = TaskEvent(
            title = "慢性處方箋領藥",
            startTimeMillis = 1_700_000_000_000L,
            endTimeMillis = 1_700_003_600_000L,
            formattedTimeText = "2026/12/20 (日) 09:00",
            sourceApp = "LINE",
            sender = "家庭聯絡群",
            originalText = "明天早上9點領藥",
            note = "記得帶健保卡",
            category = TaskCategory.MEDICAL
        )

        val formatted = TaskShareHelper.formatShareText(medicalTask)
        assertTrue(formatted.contains("【行程提醒】慢性處方箋領藥"))
        assertTrue(formatted.contains("時間：2026/12/20 (日) 09:00"))
        assertTrue(formatted.contains("分類：醫療領藥"))
        assertTrue(formatted.contains("備註：記得帶健保卡"))
        assertTrue(formatted.contains("來源：LINE（家庭聯絡群）"))

        // General category & empty note should stay concise without extra lines
        val simpleTask = medicalTask.copy(note = "", category = TaskCategory.GENERAL)
        val simpleFormatted = TaskShareHelper.formatShareText(simpleTask)
        assertFalse(simpleFormatted.contains("分類："))
        assertFalse(simpleFormatted.contains("備註："))
    }
}
