package com.example.finalproject

import android.provider.CalendarContract
import com.example.finalproject.model.TaskEvent
import com.example.finalproject.util.CalendarHelper
import com.example.finalproject.util.CalendarHelper.CalendarCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarHelperTest {

    @Test
    fun selectBestCalendarPrefersWritablePrimaryGoogleCalendarOverIdOne() {
        val candidates = listOf(
            CalendarCandidate(
                id = 1L,
                displayName = "Phone Local",
                accountName = "local",
                accountType = "LOCAL",
                accessLevel = CalendarContract.Calendars.CAL_ACCESS_OWNER,
                isVisible = true,
                isPrimary = true
            ),
            CalendarCandidate(
                id = 2L,
                displayName = "Holidays",
                accountName = "user@gmail.com",
                accountType = "com.google",
                accessLevel = CalendarContract.Calendars.CAL_ACCESS_READ,
                isVisible = true,
                isPrimary = false
            ),
            CalendarCandidate(
                id = 3L,
                displayName = "user@gmail.com",
                accountName = "user@gmail.com",
                accountType = "com.google",
                accessLevel = CalendarContract.Calendars.CAL_ACCESS_OWNER,
                isVisible = true,
                isPrimary = true
            )
        )

        val selected = CalendarHelper.selectBestCalendar(candidates)
        assertEquals(3L, selected?.id)
    }

    @Test
    fun selectBestCalendarReturnsNullWhenOnlyReadOnlyOrEmpty() {
        assertNull(CalendarHelper.selectBestCalendar(emptyList()))

        val readOnly = listOf(
            CalendarCandidate(
                id = 1L,
                displayName = "Taiwan Holidays",
                accountName = "holiday",
                accountType = "com.google",
                accessLevel = CalendarContract.Calendars.CAL_ACCESS_READ,
                isVisible = true,
                isPrimary = false
            )
        )
        assertNull(CalendarHelper.selectBestCalendar(readOnly))
    }

    @Test
    fun buildEventDescriptionIncludesNoteOnlyWhenNonBlank() {
        val baseEvent = TaskEvent(
            title = "回診",
            startTimeMillis = 1_700_000_000_000L,
            endTimeMillis = 1_700_003_600_000L,
            formattedTimeText = "2026/12/23 (三) 15:00",
            sourceApp = "LINE",
            sender = "家庭群",
            originalText = "記得下午3點回診",
            note = "帶健保卡與處方箋"
        )

        val withNote = CalendarHelper.buildEventDescription(baseEvent)
        assertTrue(withNote.contains("來源：LINE (家庭群)"))
        assertTrue(withNote.contains("原話：\"記得下午3點回診\""))
        assertTrue(withNote.contains("備註：帶健保卡與處方箋"))

        val withoutNote = CalendarHelper.buildEventDescription(baseEvent.copy(note = "   "))
        assertFalse(withoutNote.contains("備註："))
    }
}
