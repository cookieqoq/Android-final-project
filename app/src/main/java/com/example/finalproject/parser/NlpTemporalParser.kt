package com.example.finalproject.parser

import com.example.finalproject.model.TaskCategory
import com.example.finalproject.model.TaskEvent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.regex.Pattern

object NlpTemporalParser {

    private val englishMonthMap = mapOf(
        "jan" to Calendar.JANUARY, "january" to Calendar.JANUARY,
        "feb" to Calendar.FEBRUARY, "february" to Calendar.FEBRUARY,
        "mar" to Calendar.MARCH, "march" to Calendar.MARCH,
        "apr" to Calendar.APRIL, "april" to Calendar.APRIL,
        "may" to Calendar.MAY,
        "jun" to Calendar.JUNE, "june" to Calendar.JUNE,
        "jul" to Calendar.JULY, "july" to Calendar.JULY,
        "aug" to Calendar.AUGUST, "august" to Calendar.AUGUST,
        "sep" to Calendar.SEPTEMBER, "sept" to Calendar.SEPTEMBER, "september" to Calendar.SEPTEMBER,
        "oct" to Calendar.OCTOBER, "october" to Calendar.OCTOBER,
        "nov" to Calendar.NOVEMBER, "november" to Calendar.NOVEMBER,
        "dec" to Calendar.DECEMBER, "december" to Calendar.DECEMBER
    )

    private val englishWeekdayMap = mapOf(
        "mon" to Calendar.MONDAY, "monday" to Calendar.MONDAY,
        "tue" to Calendar.TUESDAY, "tues" to Calendar.TUESDAY, "tuesday" to Calendar.TUESDAY,
        "wed" to Calendar.WEDNESDAY, "wednesday" to Calendar.WEDNESDAY,
        "thu" to Calendar.THURSDAY, "thur" to Calendar.THURSDAY, "thurs" to Calendar.THURSDAY, "thursday" to Calendar.THURSDAY,
        "fri" to Calendar.FRIDAY, "friday" to Calendar.FRIDAY,
        "sat" to Calendar.SATURDAY, "saturday" to Calendar.SATURDAY,
        "sun" to Calendar.SUNDAY, "sunday" to Calendar.SUNDAY
    )

    // Chinese question / confirmation patterns (even without '?')
    private val chineseQuestionEndingRegex = Regex(
        "(嗎|呢|好嗎|可以嗎|方便嗎|行嗎|好不好|行不行|可不可以|能不能|對不對|是不是|有沒有|要不要|ok嗎)\\s*[!！。.~～]*$",
        RegexOption.IGNORE_CASE
    )
    private val chineseQuestionKeywordRegex = Regex(
        "(可不可以|能不能|行不行|方不方便|有沒有空|有空|有時間嗎|幾點|什麼時候|何時|哪一天|哪天|哪時候|是否|能否|請問|可以.*嗎|方便.*嗎)"
    )

    // English question / confirmation patterns (even without '?')
    private val englishLeadingGreetingRegex = Regex(
        "^(?:hi|hey|hello|dear)(?:\\s+[a-zA-Z]+)?[,!\\s]+",
        RegexOption.IGNORE_CASE
    )
    private val englishQuestionStartRegex = Regex(
        "^(?:(?:are|is|am|do|does|did|can|could|would|will|shall|should|may|might|have|has)\\s+(?:you|we|i|they|he|she|it|there|anyone|everyone|your\\s+\\w+|the\\s+\\w+)|(?:when|what\\s+time|what\\s+day|which\\s+day|where|how\\s+about|what\\s+about))\\b",
        RegexOption.IGNORE_CASE
    )
    private val englishConfirmationPhraseRegex = Regex(
        "\\b(?:are\\s+you\\s+(?:free|available)|do\\s+you\\s+have\\s+time|would\\s+.{1,40}\\s+work|does\\s+.{1,40}\\s+work|work\\s+for\\s+you|sound\\s+good|is\\s+that\\s+ok(?:ay)?|let\\s+me\\s+know\\s+if\\s+(?:you\\s+can|you'?re\\s+free|that\\s+works|it\\s+works))\\b",
        RegexOption.IGNORE_CASE
    )

    // Promotional / marketing spam patterns (must NOT block legitimate pickup or bill reminders)
    private val promoAdRegex = Regex(
        "(限時特賣|限時搶購|限時優惠|快閃特惠|滿千折|滿額折|折扣碼|優惠碼|免運券|免運開搶|領券|全館.*折|下殺|瘋搶|直播抽獎|狂歡購|促銷活動|獨家優惠|早鳥優惠|會員專屬優惠|限時免費|搶先預購|購物節|雙11|雙12|抽獎活動|好禮送|買一送一|\\bflash\\s+sale\\b|\\bpromo\\s+code\\b|\\bcoupon\\b|\\blimited\\s+time\\s+offer\\b|\\bdiscount\\s+up\\s+to\\b|\\bfree\\s+shipping\\b)",
        RegexOption.IGNORE_CASE
    )

    // Senior-group greeting / forwarded image spam patterns
    private val greetingSpamRegex = Regex(
        "(早安|午安|晚安|平安喜樂|順心如意|認同請分享|祝你今天|祝福您|祝大家|天天開心|萬事如意|身體健康|週末愉快|假日愉快|新年快樂|天冷多穿衣|請傳給.*位朋友|\\[貼圖]|\\[圖片])"
    )

    // Casual non-committed chitchat patterns
    private val casualChitchatRegex = Regex(
        "(改天再約|下次再約|有空再約|改天吃飯|有空吃飯|隨便聊聊|開玩笑的|哈哈哈哈|笑死|好累喔|想睡覺|好無聊|今天天氣|今天好熱|今天好冷|明天再說|晚點再說|耍廢)"
    )

    // Concrete schedule / actionable keywords (campus, part-time work, community, healthcare, bills)
    private val actionableScheduleKeywordRegex = Regex(
        "(開會|會議|報告|作業|補交|初稿|排班|調班|代班|打工|上班|下班|回診|看診|領藥|處方箋|門診|接種|疫苗|停課|上課|點名|取貨|領取|包裹|繳費|帳單|團購|分貨|集合|出發|聚餐|預約|截止|期限|死線|交付|對一下|對時|審查|面試|活動|志工|據點|健行|採買|發票|合約|討論|送出|繳交|報名|檢查|稿件|提醒|公告|通知|考|評圖|驗收|繳回|\\b(?:submit|due|deadline|meeting|review|kickoff|invoice|pickup|shift|appointment|deliver|send|call|sync|presentation|exam|quiz|class|clinic)\\b)",
        RegexOption.IGNORE_CASE
    )

    private val medicalCategoryRegex = Regex(
        "(回診|看診|領藥|處方箋|門診|健保|醫院|診所|嘉基|慈濟|疫苗|接種|體檢|藥局|抽血|複診|\\b(?:clinic|hospital|doctor|medicine|pharmacy|vaccine)\\b)",
        RegexOption.IGNORE_CASE
    )
    private val workCategoryRegex = Regex(
        "(排班|調班|代班|打工|餐飲|值班|班表|工讀|上班|下班|薪資|薪水|打工店|\\b(?:shift|part-?time|workplace)\\b)",
        RegexOption.IGNORE_CASE
    )
    private val studyCategoryRegex = Regex(
        "(作業|報告|補交|專題|系學會|社團|課程|考試|評圖|教授|助教|教學平台|期中|期末|簡報|企劃|初稿|學分|\\b(?:assignment|homework|exam|quiz|project|presentation|prototype|class|course)\\b)",
        RegexOption.IGNORE_CASE
    )
    private val communityCategoryRegex = Regex(
        "(據點|志工|長照|停課|里長|健行|廟宇|社區|點名|關懷據點|分貨)",
        RegexOption.IGNORE_CASE
    )
    private val errandCategoryRegex = Regex(
        "(取貨|包裹|蝦皮|超商|繳費|帳單|團購|採買|買菜|轉帳|水電費|電費|信件|發票|郵局|寄件|\\b(?:pickup|parcel|delivery|invoice|bill)\\b)",
        RegexOption.IGNORE_CASE
    )

    // Mask out explicit years / full-year dates before matching compact 4-digit HHmm times (e.g. 0650 -> 06:50)
    private val fullYearDateMaskRegex = Regex(
        "(?:19|20)\\d{2}[/-]\\d{1,2}[/-]\\d{1,2}|(?:19|20)\\d{2}\\s*年"
    )
    private val compactFourDigitTimeRegex = Regex(
        "(?<![\\d\$＄.,:/\\-#幣共約第A-Za-z])([01]\\d|2[0-3])([0-5]\\d)(?![\\d.,:/元塊萬千百年歲人個份件筆張本次天日號月折%％樓室房班路巷弄段坪步卡A-Za-z])"
    )
    private val phoneDashSuffixRegex = Regex("^-\\d{3}(?!\\d)")

    private fun findCompactFourDigitTime(text: String): Pair<Int, Int>? {
        val masked = fullYearDateMaskRegex.replace(text) { match ->
            " ".repeat(match.value.length)
        }
        for (match in compactFourDigitTimeRegex.findAll(masked)) {
            val trailing = masked.substring(match.range.last + 1)
            if (phoneDashSuffixRegex.containsMatchIn(trailing)) {
                continue
            }
            val hour = match.groupValues[1].toIntOrNull() ?: continue
            val minute = match.groupValues[2].toIntOrNull() ?: continue
            if (hour in 0..23 && minute in 0..59) {
                return hour to minute
            }
        }
        return null
    }

    fun classifyCategory(sender: String, text: String): TaskCategory {
        val combined = "$sender $text"
        return when {
            medicalCategoryRegex.containsMatchIn(combined) -> TaskCategory.MEDICAL
            workCategoryRegex.containsMatchIn(combined) -> TaskCategory.WORK
            communityCategoryRegex.containsMatchIn(combined) -> TaskCategory.COMMUNITY
            errandCategoryRegex.containsMatchIn(combined) -> TaskCategory.ERRAND
            studyCategoryRegex.containsMatchIn(combined) -> TaskCategory.STUDY
            else -> TaskCategory.GENERAL
        }
    }

    fun isAdOrPromoMessage(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return promoAdRegex.containsMatchIn(trimmed)
    }

    fun hasActionableScheduleKeyword(text: String): Boolean {
        return actionableScheduleKeywordRegex.containsMatchIn(text)
    }

    /**
     * Detects Chinese and English questions or confirmation inquiries (e.g. "明天三點可以開會嗎？",
     * "Can we meet tomorrow at 3pm?", "Are you free next Friday") so they are excluded from tasks.
     */
    fun isQuestionSentence(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false

        // 1. Explicit question mark
        if (trimmed.contains("?") || trimmed.contains("？")) {
            return true
        }

        // 2. Chinese question / confirmation endings or keywords
        if (chineseQuestionEndingRegex.containsMatchIn(trimmed) ||
            chineseQuestionKeywordRegex.containsMatchIn(trimmed)
        ) {
            return true
        }

        // 3. English confirmation phrases anywhere in the message
        if (englishConfirmationPhraseRegex.containsMatchIn(trimmed)) {
            return true
        }

        // 4. English interrogative clause starts (strip greeting prefix like "Hi Alex, ")
        val withoutGreeting = trimmed.replace(englishLeadingGreetingRegex, "").trim()
        if (englishQuestionStartRegex.containsMatchIn(withoutGreeting)) {
            return true
        }

        // Also check clauses separated by punctuation (e.g. "Quick check, can we meet at 3pm")
        val clauses = withoutGreeting.split(Regex("[,;.!]+"))
        if (clauses.any { englishQuestionStartRegex.containsMatchIn(it.trim()) }) {
            return true
        }

        return false
    }

    fun parse(sender: String, originalText: String, sourceApp: String): TaskEvent {
        val nowCal = Calendar.getInstance()
        val sdf = SimpleDateFormat("yyyy/MM/dd (E) HH:mm", Locale.TAIWAN)

        // 0a. Exclude promotional / advertising spam immediately
        if (isAdOrPromoMessage(originalText)) {
            return buildFilteredEvent(
                nowCal = nowCal,
                sdf = sdf,
                sender = sender,
                originalText = originalText,
                sourceApp = sourceApp,
                isQuestion = false,
                isNoise = true,
                noiseReason = "廣告／促銷推播"
            )
        }

        // 0b. Exclude casual non-committed chitchat before question heuristics
        if (casualChitchatRegex.containsMatchIn(originalText) &&
            !originalText.contains("?") &&
            !originalText.contains("？") &&
            !hasActionableScheduleKeyword(originalText)
        ) {
            return buildFilteredEvent(
                nowCal = nowCal,
                sdf = sdf,
                sender = sender,
                originalText = originalText,
                sourceApp = sourceApp,
                isQuestion = false,
                isNoise = true,
                noiseReason = "日常閒聊／隨口邀約"
            )
        }

        // 0c. Exclude questions & confirmation inquiries immediately
        if (isQuestionSentence(originalText)) {
            return buildFilteredEvent(
                nowCal = nowCal,
                sdf = sdf,
                sender = sender,
                originalText = originalText,
                sourceApp = sourceApp,
                isQuestion = true,
                isNoise = false,
                noiseReason = ""
            )
        }

        val targetCal = Calendar.getInstance()
        val currentDayOfWeek = targetCal.get(Calendar.DAY_OF_WEEK) // Sun = 1, Mon = 2, ..., Sat = 7
        val lowerText = originalText.lowercase(Locale.ENGLISH)

        var hasTimeMatched = false
        var hasExplicitClockTime = false
        var hasSpecificDateOrWeekday = false
        var targetHour = 15
        var targetMinute = 0

        // 1. Check relative day words (Chinese + English)
        if (originalText.contains("明天") || originalText.contains("明早") || originalText.contains("明晚") ||
            Regex("\\b(?:tomorrow|tmrw|tmr)\\b").containsMatchIn(lowerText)
        ) {
            targetCal.add(Calendar.DAY_OF_YEAR, 1)
            hasTimeMatched = true
        } else if (originalText.contains("後天") ||
            Regex("\\bday\\s+after\\s+tomorrow\\b").containsMatchIn(lowerText)
        ) {
            targetCal.add(Calendar.DAY_OF_YEAR, 2)
            hasTimeMatched = true
        } else if (originalText.contains("大後天")) {
            targetCal.add(Calendar.DAY_OF_YEAR, 3)
            hasTimeMatched = true
        } else if (originalText.contains("今天") || originalText.contains("今晚") ||
            Regex("\\b(?:today|tonight)\\b").containsMatchIn(lowerText)
        ) {
            hasTimeMatched = true
        } else {
            // Check Chinese relative weekday: 下下週X, 下週X, 這週X
            val isNextNextWeek = originalText.contains("下下週") || originalText.contains("下下禮拜")
            val isNextWeek = originalText.contains("下週") || originalText.contains("下禮拜")

            val weekdayMap = mapOf(
                "一" to Calendar.MONDAY, "1" to Calendar.MONDAY,
                "二" to Calendar.TUESDAY, "2" to Calendar.TUESDAY,
                "三" to Calendar.WEDNESDAY, "3" to Calendar.WEDNESDAY,
                "四" to Calendar.THURSDAY, "4" to Calendar.THURSDAY,
                "五" to Calendar.FRIDAY, "5" to Calendar.FRIDAY,
                "六" to Calendar.SATURDAY, "6" to Calendar.SATURDAY,
                "日" to Calendar.SUNDAY, "天" to Calendar.SUNDAY, "7" to Calendar.SUNDAY
            )

            var matchedWeekday = false
            for ((charStr, dayConst) in weekdayMap) {
                if (originalText.contains("週$charStr") || originalText.contains("禮拜$charStr") || originalText.contains("星期$charStr")) {
                    hasTimeMatched = true
                    hasSpecificDateOrWeekday = true
                    matchedWeekday = true
                    var daysDiff = dayConst - currentDayOfWeek
                    if (daysDiff <= 0) {
                        daysDiff += 7
                    }
                    if (isNextWeek) {
                        if (dayConst > currentDayOfWeek) {
                            daysDiff += 7
                        }
                    } else if (isNextNextWeek) {
                        daysDiff += 14
                    }
                    targetCal.add(Calendar.DAY_OF_YEAR, daysDiff)
                    break
                }
            }

            // Check English weekday: (next|this)? Monday..Sunday
            if (!matchedWeekday) {
                val enWeekdayRegex = Regex(
                    "\\b(?:(next|this)\\s+)?(monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thur|thu|friday|fri|saturday|sat|sunday|sun)\\b"
                )
                val enWeekdayMatch = enWeekdayRegex.find(lowerText)
                if (enWeekdayMatch != null) {
                    val modifier = enWeekdayMatch.groupValues[1]
                    val dayToken = enWeekdayMatch.groupValues[2]
                    val dayConst = englishWeekdayMap[dayToken]
                    if (dayConst != null) {
                        hasTimeMatched = true
                        hasSpecificDateOrWeekday = true
                        var daysDiff = dayConst - currentDayOfWeek
                        if (daysDiff <= 0) {
                            daysDiff += 7
                        }
                        if (modifier == "next" && dayConst > currentDayOfWeek) {
                            daysDiff += 7
                        }
                        targetCal.add(Calendar.DAY_OF_YEAR, daysDiff)
                    }
                }
            }
        }

        // 1b. Check explicit numeric dates: YYYY/MM/DD, YYYY-MM-DD, MM/DD, MM-DD, M月D日/號, standalone D號/日
        val fullYearDatePattern = Pattern.compile("(20\\d{2})[/-](\\d{1,2})[/-](\\d{1,2})")
        val fullYearMatcher = fullYearDatePattern.matcher(originalText)
        if (fullYearMatcher.find()) {
            val year = fullYearMatcher.group(1)?.toIntOrNull()
            val month = fullYearMatcher.group(2)?.toIntOrNull()
            val day = fullYearMatcher.group(3)?.toIntOrNull()
            if (year != null && month != null && day != null && month in 1..12 && day in 1..31) {
                targetCal.set(Calendar.YEAR, year)
                targetCal.set(Calendar.MONTH, month - 1)
                targetCal.set(Calendar.DAY_OF_MONTH, day)
                hasTimeMatched = true
                hasSpecificDateOrWeekday = true
            }
        } else {
            val datePattern = Pattern.compile("(\\d{1,2})[月/\\-](\\d{1,2})")
            val dateMatcher = datePattern.matcher(originalText)
            if (dateMatcher.find()) {
                val month = dateMatcher.group(1)?.toIntOrNull()
                val day = dateMatcher.group(2)?.toIntOrNull()
                if (month != null && day != null && month in 1..12 && day in 1..31) {
                    targetCal.set(Calendar.MONTH, month - 1)
                    targetCal.set(Calendar.DAY_OF_MONTH, day)
                    hasTimeMatched = true
                    hasSpecificDateOrWeekday = true
                }
            } else {
                // Check English month date: "Dec 25", "December 25th", "25 Dec", "25th of December"
                val enMonthDayRegex = Regex(
                    "\\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b"
                )
                val enDayMonthRegex = Regex(
                    "\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\.?\\b"
                )
                val m1 = enMonthDayRegex.find(lowerText)
                val m2 = if (m1 == null) enDayMonthRegex.find(lowerText) else null

                val monthToken = m1?.groupValues?.get(1) ?: m2?.groupValues?.get(2)
                val dayValue = (m1?.groupValues?.get(2) ?: m2?.groupValues?.get(1))?.toIntOrNull()
                val monthConst = monthToken?.let { englishMonthMap[it] }
                if (monthConst != null && dayValue != null && dayValue in 1..31) {
                    targetCal.set(Calendar.MONTH, monthConst)
                    targetCal.set(Calendar.DAY_OF_MONTH, dayValue)
                    if (targetCal.before(nowCal)) {
                        targetCal.add(Calendar.YEAR, 1)
                    }
                    hasTimeMatched = true
                    hasSpecificDateOrWeekday = true
                } else {
                    // Check standalone day-of-month e.g. "15號前領藥", "20日前繳費", "每月10號"
                    val dayOnlyMatch = Regex("(?<!\\d)(\\d{1,2})[號日](?!\\d)").find(originalText)
                    val dayOnly = dayOnlyMatch?.groupValues?.get(1)?.toIntOrNull()
                    if (dayOnly != null && dayOnly in 1..31) {
                        val todayDay = nowCal.get(Calendar.DAY_OF_MONTH)
                        if (dayOnly < todayDay) {
                            targetCal.add(Calendar.MONTH, 1)
                        }
                        val maxDayInMonth = targetCal.getActualMaximum(Calendar.DAY_OF_MONTH)
                        targetCal.set(Calendar.DAY_OF_MONTH, dayOnly.coerceAtMost(maxDayInMonth))
                        hasTimeMatched = true
                        hasSpecificDateOrWeekday = true
                    }
                }
            }
        }

        // 2. Check time of day keywords (Chinese + English)
        val isAfternoon = originalText.contains("下午") || originalText.contains("過午") ||
            Regex("\\bafternoon\\b").containsMatchIn(lowerText)
        val isNight = originalText.contains("晚上") || originalText.contains("今晚") || originalText.contains("夜間") ||
            Regex("\\b(?:evening|night|tonight)\\b").containsMatchIn(lowerText)
        val isMorning = originalText.contains("早上") || originalText.contains("上午") || originalText.contains("清晨") || originalText.contains("一早") ||
            Regex("\\bmorning\\b").containsMatchIn(lowerText)
        val isNoon = originalText.contains("中午") ||
            Regex("\\b(?:noon|midday)\\b").containsMatchIn(lowerText)
        val isEndOfDay = originalText.contains("下班前") || originalText.contains("傍晚") ||
            Regex("\\b(?:eod|cob|end\\s+of\\s+day)\\b").containsMatchIn(lowerText)

        if (isMorning) {
            targetHour = 9
            if (originalText.contains("一早")) hasExplicitClockTime = true
        }
        if (isNoon) {
            targetHour = 12
            hasExplicitClockTime = true
            if (Regex("\\b(?:noon|midday)\\b").containsMatchIn(lowerText)) {
                hasTimeMatched = true
            }
        }
        if (isAfternoon) targetHour = 15
        if (isEndOfDay) {
            targetHour = 17
            targetMinute = 30
            hasExplicitClockTime = true
            if (Regex("\\b(?:eod|cob|end\\s+of\\s+day)\\b").containsMatchIn(lowerText)) {
                hasTimeMatched = true
            }
        }
        if (isNight) targetHour = 20

        // 3. Check specific hour
        // 3a. English AM/PM format first (e.g. "3pm", "3:30 PM", "10:00 a.m.")
        val enAmPmRegex = Regex("\\b(\\d{1,2})(?::(\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?)\\b")
        val enAmPmMatch = enAmPmRegex.find(lowerText)
        if (enAmPmMatch != null) {
            var h = enAmPmMatch.groupValues[1].toIntOrNull() ?: targetHour
            val m = enAmPmMatch.groupValues[2].toIntOrNull() ?: 0
            val period = enAmPmMatch.groupValues[3]
            val isPm = period.startsWith("p")
            if (h in 1..12 && m in 0..59) {
                if (isPm && h < 12) {
                    h += 12
                } else if (!isPm && h == 12) {
                    h = 0
                }
                targetHour = h
                targetMinute = m
                hasTimeMatched = true
                hasExplicitClockTime = true
            }
        } else {
            // 3b. Chinese / 24h colon time format: 3點, 5點, 15:00, 3點半, 18點前, 五點前
            val hourPattern = Pattern.compile("([0-9一二三四五六七八九十兩]{1,2})[點:|時]([0-9一二三四五六七八九十]{1,2}|半)?")
            val hourMatcher = hourPattern.matcher(originalText)
            if (hourMatcher.find()) {
                val rawHStr = hourMatcher.group(1) ?: ""
                var h = parseHourNumber(rawHStr) ?: targetHour
                val minStr = hourMatcher.group(2)
                var m = 0
                if (minStr == "半") {
                    m = 30
                } else if (!minStr.isNullOrEmpty()) {
                    m = parseHourNumber(minStr) ?: minStr.toIntOrNull() ?: 0
                }

                if ((isAfternoon || isNight) && h < 12) {
                    h += 12
                }
                targetHour = h
                targetMinute = m
                hasTimeMatched = true
                hasExplicitClockTime = true
            } else {
                // 3c. English "o'clock" or "at 10"
                val enOClockMatch = Regex("\\b(?:at\\s+)?(\\d{1,2})\\s*o'?clock\\b").find(lowerText)
                    ?: Regex("\\bat\\s+(\\d{1,2})\\b").find(lowerText)
                if (enOClockMatch != null) {
                    var h = enOClockMatch.groupValues[1].toIntOrNull() ?: targetHour
                    if (h in 0..23) {
                        if ((isAfternoon || isNight) && h < 12) {
                            h += 12
                        }
                        targetHour = h
                        targetMinute = 0
                        hasTimeMatched = true
                        hasExplicitClockTime = true
                    }
                } else {
                    // 3d. Compact 4-digit HHmm format: 0650 -> 06:50, 1430 -> 14:30, 2359 -> 23:59
                    val compactTime = findCompactFourDigitTime(originalText)
                    if (compactTime != null) {
                        var (h, m) = compactTime
                        if ((isAfternoon || isNight) && h in 1..11) {
                            h += 12
                        }
                        targetHour = h
                        targetMinute = m
                        hasTimeMatched = true
                        hasExplicitClockTime = true
                    }
                }
            }
        }

        // 4. Post-extraction chitchat & greeting spam guard (reduces false positives!)
        if (hasTimeMatched) {
            val hasAction = hasActionableScheduleKeyword(originalText)
            if (greetingSpamRegex.containsMatchIn(originalText) && !(hasAction && (hasExplicitClockTime || hasSpecificDateOrWeekday))) {
                return buildFilteredEvent(
                    nowCal = nowCal,
                    sdf = sdf,
                    sender = sender,
                    originalText = originalText,
                    sourceApp = sourceApp,
                    isQuestion = false,
                    isNoise = true,
                    noiseReason = "早安問候／長輩圖雜訊"
                )
            }
            if (casualChitchatRegex.containsMatchIn(originalText) && !(hasAction && hasExplicitClockTime)) {
                return buildFilteredEvent(
                    nowCal = nowCal,
                    sdf = sdf,
                    sender = sender,
                    originalText = originalText,
                    sourceApp = sourceApp,
                    isQuestion = false,
                    isNoise = true,
                    noiseReason = "日常閒聊／隨口邀約"
                )
            }
            // Vague relative-day word alone (e.g. "今天好累喔") with no specific date/clock time and no action keyword
            if (!hasExplicitClockTime && !hasSpecificDateOrWeekday && !hasAction) {
                return buildFilteredEvent(
                    nowCal = nowCal,
                    sdf = sdf,
                    sender = sender,
                    originalText = originalText,
                    sourceApp = sourceApp,
                    isQuestion = false,
                    isNoise = true,
                    noiseReason = "一般日常閒聊（無明確行程動作）"
                )
            }
        }

        targetCal.set(Calendar.HOUR_OF_DAY, targetHour)
        targetCal.set(Calendar.MINUTE, targetMinute)
        targetCal.set(Calendar.SECOND, 0)
        targetCal.set(Calendar.MILLISECOND, 0)

        // If no relative day matched and target date is earlier than now today, push to tomorrow
        if (!hasTimeMatched && targetCal.timeInMillis < System.currentTimeMillis()) {
            targetCal.add(Calendar.DAY_OF_YEAR, 1)
        }

        val startMillis = targetCal.timeInMillis
        val endCal = targetCal.clone() as Calendar
        endCal.add(Calendar.HOUR_OF_DAY, 1)
        val endMillis = endCal.timeInMillis

        val formattedTimeText = sdf.format(targetCal.time)
        val extractedTitle = cleanTaskTitle(originalText)

        return TaskEvent(
            title = extractedTitle,
            startTimeMillis = startMillis,
            endTimeMillis = endMillis,
            formattedTimeText = formattedTimeText,
            sourceApp = sourceApp,
            sender = sender,
            originalText = originalText,
            hasTimeInfo = hasTimeMatched,
            isQuestion = false,
            isNoise = false,
            noiseReason = "",
            category = classifyCategory(sender, originalText)
        )
    }

    private fun buildFilteredEvent(
        nowCal: Calendar,
        sdf: SimpleDateFormat,
        sender: String,
        originalText: String,
        sourceApp: String,
        isQuestion: Boolean,
        isNoise: Boolean,
        noiseReason: String
    ): TaskEvent {
        val startMillis = nowCal.timeInMillis
        return TaskEvent(
            title = cleanTaskTitle(originalText),
            startTimeMillis = startMillis,
            endTimeMillis = startMillis + 3600_000L,
            formattedTimeText = sdf.format(nowCal.time),
            sourceApp = sourceApp,
            sender = sender,
            originalText = originalText,
            hasTimeInfo = false,
            isQuestion = isQuestion,
            isNoise = isNoise,
            noiseReason = noiseReason
        )
    }

    private fun parseHourNumber(str: String): Int? {
        str.toIntOrNull()?.let { return it }
        return when (str) {
            "一", "1" -> 1
            "二", "兩", "2" -> 2
            "三", "3" -> 3
            "四", "4" -> 4
            "五", "5" -> 5
            "六", "6" -> 6
            "七", "7" -> 7
            "八", "8" -> 8
            "九", "9" -> 9
            "十", "10" -> 10
            "十一", "11" -> 11
            "十二", "12" -> 12
            else -> null
        }
    }

    private fun cleanTaskTitle(originalText: String): String {
        var text = originalText

        // Strip Chinese greetings / names / announcement prefixes
        text = text.replace(Regex("^(雨晴|小明|各位長輩|各位同學|各位|大家|同學|哈囉|早安|午安)[，,！!：:\\s]*"), "")
        text = text.replace(Regex("^(剛剛確定的|提醒您|公告|通知|關於|請|記得|幫忙|麻煩)[：:\\s]*"), "")

        // Strip English greetings & polite prefixes
        text = text.replace(
            Regex("^(?:hi|hey|hello|dear)(?:\\s+[a-zA-Z]+)?[,!\\s]+", RegexOption.IGNORE_CASE),
            ""
        )
        text = text.replace(
            Regex("^(?:reminder|fyi|note)[:\\s-]+", RegexOption.IGNORE_CASE),
            ""
        )
        text = text.replace(
            Regex("^(?:please|pls|plz|kindly|remember\\s+to|don'?t\\s+forget\\s+to|make\\s+sure\\s+to)\\s+", RegexOption.IGNORE_CASE),
            ""
        )

        // Remove English AM/PM & o'clock times BEFORE generic colon time removal so "3:30 PM" is stripped cleanly
        text = text.replace(
            Regex("\\b(?:by|before|at|around|until)?\\s*\\d{1,2}(?::\\d{2})?\\s*(?:a\\.?m\\.?|p\\.?m\\.?)\\b", RegexOption.IGNORE_CASE),
            " "
        )
        text = text.replace(
            Regex("\\b(?:by|before|at|around|until)?\\s*\\d{1,2}\\s*o'?clock\\b", RegexOption.IGNORE_CASE),
            " "
        )

        // Remove Chinese temporal expressions
        text = text.replace(Regex("20\\d{2}[/-]\\d{1,2}[/-]\\d{1,2}"), "")
        text = text.replace(Regex("(下下週|下下禮拜|下週|下禮拜|這週|本週|這禮拜|星期|週|禮拜)[一二三四五六日天1-7]"), "")
        text = text.replace(Regex("(明天|後天|大後天|今天|今晚|明早|明晚|昨天)"), "")
        text = text.replace(Regex("(早上|上午|中午|下午|晚上|一早|下班前|傍晚|清晨|夜間)"), "")
        text = text.replace(Regex("[0-9一二三四五六七八九十]{1,2}[點:|時]([0-9一二三四五六七八九十]{1,2}|半)?(前|號|日)?"), "")
        text = text.replace(
            Regex(
                "(?:\\b(?:by|before|at|around|until)\\s+)?(?<![\\d\$＄.,:/\\-#幣共約第A-Za-z])(?:[01]\\d|2[0-3])[0-5]\\d(?:\\s*[~～\\-]\\s*(?:[01]\\d|2[0-3])[0-5]\\d)?(?!\\s*-\\d{3}(?!\\d))(?![\\d.,:/元塊萬千百年歲人個份件筆張本次天日號月折%％樓室房班路巷弄段坪步卡A-Za-z])前?",
                RegexOption.IGNORE_CASE
            ),
            " "
        )
        text = text.replace(Regex("[0-9一二三四五六七八九十]{1,2}月[0-9一二三四五六七八九十]{1,2}[日號]?(前)?"), "")
        text = text.replace(Regex("(每月)?\\d{1,2}[號日](前)?"), "")

        // Remove remaining English temporal expressions
        text = text.replace(
            Regex("\\b(?:by|before|on|at|until|due|for)?\\s*(?:the\\s+)?day\\s+after\\s+tomorrow\\b", RegexOption.IGNORE_CASE),
            " "
        )
        text = text.replace(
            Regex("\\b(?:by|before|on|at|until|due|for)?\\s*(?:(?:next|this)\\s+)?(?:monday|mon|tuesday|tues|tue|wednesday|wed|thursday|thurs|thur|thu|friday|fri|saturday|sat|sunday|sun)\\b", RegexOption.IGNORE_CASE),
            " "
        )
        text = text.replace(
            Regex("\\b(?:by|before|on|at|until|due|for)?\\s*(?:tomorrow|tmrw|tmr|today|tonight)\\b", RegexOption.IGNORE_CASE),
            " "
        )
        text = text.replace(
            Regex("\\b(?:by|before|on|at|until|due|for)?\\s*(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\.?\\s+\\d{1,2}(?:st|nd|rd|th)?\\b", RegexOption.IGNORE_CASE),
            " "
        )
        text = text.replace(
            Regex("\\b(?:by|before|on|at|until|due|for)?\\s*\\d{1,2}(?:st|nd|rd|th)?\\s+(?:of\\s+)?(?:jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\\.?\\b", RegexOption.IGNORE_CASE),
            " "
        )
        text = text.replace(
            Regex("\\b(?:by|before|at|in\\s+the)?\\s*(?:this\\s+)?(?:morning|afternoon|evening|night|noon|midday|midnight|eod|cob|end\\s+of\\s+day)\\b", RegexOption.IGNORE_CASE),
            " "
        )
        text = text.replace(Regex("\\b\\d{1,2}[/\\-]\\d{1,2}\\b"), " ")

        // Remove Chinese filler verbs and modal particles
        text = text.replace(Regex("(前要|要看|給我們|發給|幫我|記得|交付|請看|前|要|喔|啊|吧)"), "")

        // Clean punctuation & trailing dangling English prepositions
        text = text.replace(Regex("[，。！!？?~～.]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .replace(Regex("\\s+\\b(?:by|before|at|on|until|due|for)$", RegexOption.IGNORE_CASE), "")
            .trim()

        if (text.isBlank()) {
            return "待辦工作事項"
        }

        // Capitalize first letter if title starts with lowercase English letter
        return if (text.first() in 'a'..'z') {
            text.replaceFirstChar { it.uppercase(Locale.ENGLISH) }
        } else {
            text
        }
    }
}
