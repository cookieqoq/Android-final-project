package com.example.finalproject

import com.example.finalproject.parser.NlpTemporalParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NlpTemporalParserTest {

    @Test
    fun testScenario1_LineClientDeadline() {
        val input = "雨晴，剛剛確定的主視覺下週三下午三點前要初稿喔！"
        val event = NlpTemporalParser.parse("LINE 雅婷", input, "LINE")

        assertEquals("主視覺初稿", event.title)
        assertTrue(event.formattedTimeText.contains("15:00"))
        assertTrue(event.hasTimeInfo)
        assertFalse(event.isQuestion)
    }

    @Test
    fun testScenario2_InstagramContract() {
        val input = "合約下週五對一下"
        val event = NlpTemporalParser.parse("Instagram @design_studio", input, "Instagram")

        assertEquals("合約對一下", event.title)
        assertTrue(event.formattedTimeText.contains("15:00"))
        assertTrue(event.hasTimeInfo)
    }

    @Test
    fun testScenario3_GmailMeeting() {
        val input = "明天下午五點前開會討論展覽海報配色方案"
        val event = NlpTemporalParser.parse("Gmail", input, "Gmail")

        assertTrue(event.title.contains("展覽海報配色方案"))
        assertTrue(event.formattedTimeText.contains("17:00"))
        assertTrue(event.hasTimeInfo)
    }

    @Test
    fun testScenario4_InstagramNoon() {
        val input = "後天中午12點交付 UI 設計規範文檔"
        val event = NlpTemporalParser.parse("Instagram Alex", input, "Instagram")

        assertTrue(event.title.contains("UI 設計規範文檔"))
        assertTrue(event.formattedTimeText.contains("12:00"))
        assertTrue(event.hasTimeInfo)
    }

    @Test
    fun testScenario5_MorningUrgent() {
        val input = "下週二一早要看修改版稿件"
        val event = NlpTemporalParser.parse("LINE 品牌長", input, "LINE")

        assertTrue(event.title.contains("修改版稿件"))
        assertTrue(event.formattedTimeText.contains("09:00"))
        assertTrue(event.hasTimeInfo)
    }

    @Test
    fun testGeneralChatWithoutTimeInfo() {
        val input = "哈囉雨晴最近設計圖畫得如何，這張圖配色蠻好看的！"
        val event = NlpTemporalParser.parse("LINE 雅婷", input, "LINE")

        assertFalse(event.hasTimeInfo)
        assertFalse(event.isQuestion)
    }

    // --- English Temporal Parsing Tests ---

    @Test
    fun testEnglishTomorrowWithPmTime() {
        val input = "Please submit the UI prototype by tomorrow 3:30 PM."
        val event = NlpTemporalParser.parse("Gmail Sarah", input, "Gmail")

        assertTrue(event.hasTimeInfo)
        assertFalse(event.isQuestion)
        assertTrue(event.formattedTimeText.contains("15:30"))
        assertEquals("Submit the UI prototype", event.title)
    }

    @Test
    fun testEnglishNextWeekdayWithAmTime() {
        val input = "Client design review next Friday at 10am"
        val event = NlpTemporalParser.parse("Gmail Sarah", input, "Gmail")

        assertTrue(event.hasTimeInfo)
        assertFalse(event.isQuestion)
        assertTrue(event.formattedTimeText.contains("10:00"))
        assertEquals("Client design review", event.title)
    }

    @Test
    fun testEnglishMonthDayAndTime() {
        val input = "Project kickoff on Dec 25 at 2pm"
        val event = NlpTemporalParser.parse("Gmail Sarah", input, "Gmail")

        assertTrue(event.hasTimeInfo)
        assertFalse(event.isQuestion)
        assertTrue(event.formattedTimeText.contains("/12/25"))
        assertTrue(event.formattedTimeText.contains("14:00"))
        assertEquals("Project kickoff", event.title)
    }

    @Test
    fun testEnglishEodToday() {
        val input = "Hi Alex, please send the final invoice before EOD today."
        val event = NlpTemporalParser.parse("Gmail Sarah", input, "Gmail")

        assertTrue(event.hasTimeInfo)
        assertFalse(event.isQuestion)
        assertTrue(event.formattedTimeText.contains("17:30"))
        assertEquals("Send the final invoice", event.title)
    }

    // --- Chinese & English Question Filtering Tests ---

    @Test
    fun testChineseQuestionWithMarkExcluded() {
        val event = NlpTemporalParser.parse("LINE 雅婷", "明天下午三點可以開會嗎？", "LINE")

        assertTrue(event.isQuestion)
        assertFalse(event.hasTimeInfo)
    }

    @Test
    fun testChineseConfirmationWithoutMarkExcluded() {
        val inputs = listOf(
            "下週三下午三點可以開會嗎",
            "這週五有空討論合約嗎",
            "明天方便對一下主視覺嗎",
            "後天下午兩點可不可以開會",
            "下週二幾點要交初稿"
        )
        for (input in inputs) {
            val event = NlpTemporalParser.parse("LINE 雅婷", input, "LINE")
            assertTrue("應該排除問句: $input", event.isQuestion)
            assertFalse("問句不應標記有效時間: $input", event.hasTimeInfo)
        }
    }

    @Test
    fun testEnglishQuestionsAndConfirmationsExcluded() {
        val inputs = listOf(
            "Can we meet tomorrow at 3pm?",
            "Are you free next Friday afternoon",
            "Hi Sarah, could we reschedule the meeting to 4pm",
            "Would tomorrow 2pm work for you",
            "What time is the meeting tomorrow"
        )
        for (input in inputs) {
            val event = NlpTemporalParser.parse("Gmail Sarah", input, "Gmail")
            assertTrue("Should exclude English question: $input", event.isQuestion)
            assertFalse("English question should not haveTimeInfo: $input", event.hasTimeInfo)
        }
    }

    // --- Compact 4-digit HHmm Time Format Tests ---

    @Test
    fun testCompactFourDigitMorningTime0650() {
        val event = NlpTemporalParser.parse("LINE 排班群", "明天0650集合準備開店", "LINE")

        assertTrue(event.hasTimeInfo)
        assertFalse(event.isNoise)
        assertTrue(event.formattedTimeText.contains("06:50"))
        assertEquals("集合準備開店", event.title)
    }

    @Test
    fun testCompactFourDigitAfternoonAndRangeAndEvening() {
        val afternoon = NlpTemporalParser.parse("LINE 專題群", "下週三 1430 開會討論專題", "LINE")
        assertTrue(afternoon.hasTimeInfo)
        assertTrue(afternoon.formattedTimeText.contains("14:30"))
        assertEquals("開會討論專題", afternoon.title)

        val range = NlpTemporalParser.parse("LINE 社團", "明天0650-0800晨跑集合", "LINE")
        assertTrue(range.hasTimeInfo)
        assertTrue(range.formattedTimeText.contains("06:50"))
        assertEquals("晨跑集合", range.title)

        val evening = NlpTemporalParser.parse("LINE 排班群", "明天晚上0650支援外場", "LINE")
        assertTrue(evening.hasTimeInfo)
        assertTrue(evening.formattedTimeText.contains("18:50"))
    }

    @Test
    fun testCompactFourDigitDoesNotMisparseYearMoneyOrPhone() {
        val yearDate = NlpTemporalParser.parse("LINE 家庭群", "2026/12/25 帶媽媽回診", "LINE")
        assertTrue(yearDate.hasTimeInfo)
        assertTrue(yearDate.formattedTimeText.contains("2026/12/25"))
        assertFalse("不應把年份 2026 誤判為 20:26", yearDate.formattedTimeText.contains("20:26"))

        val money = NlpTemporalParser.parse("LINE 團購群", "明天繳費1500元給班長", "LINE")
        assertTrue(money.hasTimeInfo)
        assertTrue("金額 1500元 應保留於標題", money.title.contains("1500元"))

        val phone = NlpTemporalParser.parse("LINE 聯絡", "聯絡電話 0912-345-678 謝謝", "LINE")
        assertFalse("電話號碼不應被誤判為時間", phone.hasTimeInfo)
    }
}
