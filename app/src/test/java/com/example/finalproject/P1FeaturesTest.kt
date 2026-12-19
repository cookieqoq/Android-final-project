package com.example.finalproject

import com.example.finalproject.model.FilterRuleMode
import com.example.finalproject.model.SenderFilterRule
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.parser.NlpTemporalParser
import com.example.finalproject.repository.TaskJsonCodec
import com.example.finalproject.repository.TaskRepository
import com.example.finalproject.repository.TaskStorage
import com.example.finalproject.util.DailyDigestScheduler
import com.example.finalproject.util.FontScalePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar

class P1FeaturesTest {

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
    fun promoAndAdMessagesAreFilteredAsNoise() {
        val ads = listOf(
            "今晚8點限時特賣全館5折起！",
            "明天12點免運開搶，快來領券",
            "Flash sale tomorrow at 10am with promo code SAVE20"
        )
        for (ad in ads) {
            val event = NlpTemporalParser.parse("購物通知", ad, "蝦皮購物")
            assertTrue("應該過濾廣告: $ad", event.isNoise)
            assertFalse("廣告不應視為有效行程: $ad", event.hasTimeInfo)
        }
    }

    @Test
    fun legitimatePickupAndMedicalRemindersArePreserved() {
        val pickup = NlpTemporalParser.parse(
            "蝦皮取貨通知",
            "超商包裹已到店，請於明天下午5點前取貨",
            "蝦皮購物"
        )
        assertFalse(pickup.isNoise)
        assertTrue(pickup.hasTimeInfo)
        assertTrue(pickup.formattedTimeText.contains("17:00"))

        val medicine = NlpTemporalParser.parse(
            "家庭群組",
            "15號前領藥，記得帶慢性處方箋",
            "LINE"
        )
        assertFalse(medicine.isNoise)
        assertTrue(medicine.hasTimeInfo)
        assertTrue(medicine.title.contains("領藥"))

        val clinic = NlpTemporalParser.parse(
            "嘉基提醒",
            "2026/12/25 上午10點帶媽媽回診",
            "LINE"
        )
        assertFalse(clinic.isNoise)
        assertTrue(clinic.hasTimeInfo)
        assertTrue(clinic.formattedTimeText.contains("2026/12/25"))
        assertTrue(clinic.formattedTimeText.contains("10:00"))
    }

    @Test
    fun morningGreetingsAndVagueChitchatAreFilteredWhileRealNoticeKept() {
        val noiseSamples = listOf(
            "早安！今天天氣真好，祝大家平安喜樂順心如意",
            "今天好累喔，想回家躺平",
            "改天有空吃飯再約啦，明天再說"
        )
        for (msg in noiseSamples) {
            val event = NlpTemporalParser.parse("社區群組", msg, "LINE")
            assertTrue("應該過濾閒聊／早安圖: $msg", event.isNoise)
            assertFalse(event.hasTimeInfo)
        }

        // Greeting prefix + real actionable schedule + specific time must NOT be dropped
        val realNotice = NlpTemporalParser.parse(
            "社區據點群組",
            "早安，提醒今天上午9點社區據點臨時停課",
            "LINE"
        )
        assertFalse(realNotice.isNoise)
        assertTrue(realNotice.hasTimeInfo)
        assertTrue(realNotice.formattedTimeText.contains("09:00"))
    }

    @Test
    fun excludeBlacklistBlocksMatchingSenderOrTextWithoutBlockingOthers() {
        TaskRepository.setPackageWhitelisted("jp.naver.line.android", true)
        TaskRepository.addSenderFilterRule(
            SenderFilterRule(
                packageName = "ALL",
                sourceApp = "全部",
                senderKeyword = "早安群",
                mode = FilterRuleMode.EXCLUDE
            )
        )

        // Blocked by EXCLUDE rule on sender
        TaskRepository.onNotificationReceived(
            sender = "長輩早安群",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "明天早上9點聚餐",
            debounceMillis = 0L
        )
        assertEquals(0, TaskRepository.getPendingTasks().size)

        // Unrelated sender is still allowed because rule mode is EXCLUDE (not ALLOW)
        TaskRepository.onNotificationReceived(
            sender = "打工排班群",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "明天下午3點調班",
            debounceMillis = 0L
        )
        assertEquals(1, TaskRepository.getPendingTasks().size)
    }

    @Test
    fun priorityRuleTagsAndPinsItemsToTopAndPersists() {
        TaskRepository.setPackageWhitelisted("jp.naver.line.android", true)
        TaskRepository.addSenderFilterRule(
            SenderFilterRule(
                packageName = "ALL",
                sourceApp = "全部",
                senderKeyword = "領藥",
                mode = FilterRuleMode.PRIORITY
            )
        )

        // First add a normal task
        TaskRepository.onNotificationReceived(
            sender = "社團群",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "明天下午4點開會討論活動",
            debounceMillis = 0L
        )
        // Then add a priority task
        TaskRepository.onNotificationReceived(
            sender = "家庭群",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "後天上午9點帶媽媽領藥",
            debounceMillis = 0L
        )
        // Add another normal task later — priority task must still stay pinned first!
        TaskRepository.onNotificationReceived(
            sender = "同學群",
            packageName = "jp.naver.line.android",
            sourceAppName = "LINE",
            text = "下週一上午10點繳交作業",
            debounceMillis = 0L
        )

        val pending = TaskRepository.getPendingTasks()
        assertEquals(3, pending.size)
        assertTrue(pending.first().isPriority)
        assertTrue(pending.first().title.contains("領藥"))
        assertEquals(1, TaskRepository.getPriorityPendingCount())

        // Simulate restart -> priority flag & rule mode persist
        TaskRepository.initForTesting(fakeStorage)
        val restored = TaskRepository.getPendingTasks()
        assertEquals(3, restored.size)
        assertTrue(restored.first().isPriority)
        assertEquals(FilterRuleMode.PRIORITY, TaskRepository.getSenderFilterRules().first().mode)
    }

    @Test
    fun dailyDigestComputesNextTriggerCorrectly() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 19, 18, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = baseCal.timeInMillis

        // 21:00 is later today -> should fire on Dec 19 21:00
        val sameDayTrigger = DailyDigestScheduler.computeNextTriggerMillis(nowMillis, 21, 0)
        val sameDayCal = Calendar.getInstance().apply { timeInMillis = sameDayTrigger }
        assertEquals(19, sameDayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(21, sameDayCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, sameDayCal.get(Calendar.MINUTE))

        // 08:00 already passed today -> should fire on Dec 20 08:00
        val nextDayTrigger = DailyDigestScheduler.computeNextTriggerMillis(nowMillis, 8, 0)
        val nextDayCal = Calendar.getInstance().apply { timeInMillis = nextDayTrigger }
        assertEquals(20, nextDayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, nextDayCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, nextDayCal.get(Calendar.MINUTE))
    }

    @Test
    fun fontScalePresetResolvesKeysSafely() {
        assertEquals(FontScalePreset.STANDARD, FontScalePreset.fromKey("standard"))
        assertEquals(FontScalePreset.LARGE, FontScalePreset.fromKey("large"))
        assertEquals(FontScalePreset.EXTRA_LARGE, FontScalePreset.fromKey("extra_large"))
        assertEquals(FontScalePreset.STANDARD, FontScalePreset.fromKey(null))
        assertEquals(FontScalePreset.STANDARD, FontScalePreset.fromKey("unknown"))
    }
}
