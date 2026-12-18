package com.example.finalproject

import com.example.finalproject.util.PomodoroTimerManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PomodoroSettingsTest {

    @Test
    fun testValidWorkGreaterThanBreak() {
        assertNull(PomodoroTimerManager.validateSettings(25, 5))
        assertNull(PomodoroTimerManager.validateSettings(50, 10))
    }

    @Test
    fun testValidWorkEqualToBreak() {
        assertNull(PomodoroTimerManager.validateSettings(15, 15))
    }

    @Test
    fun testInvalidWorkLessThanBreak() {
        val error = PomodoroTimerManager.validateSettings(5, 10)
        assertNotNull(error)
        assertEquals("工作時間不可小於休息時間", error)
    }

    @Test
    fun testInvalidZeroOrNegativeMinutes() {
        assertNotNull(PomodoroTimerManager.validateSettings(0, 5))
        assertNotNull(PomodoroTimerManager.validateSettings(25, 0))
        assertNotNull(PomodoroTimerManager.validateSettings(-5, 5))
    }

    @Test
    fun testFormatDuration() {
        assertEquals("00:00", PomodoroTimerManager.formatDuration(0))
        assertEquals("25:00", PomodoroTimerManager.formatDuration(1500))
        assertEquals("1:05:09", PomodoroTimerManager.formatDuration(3909))
    }

    @Test
    fun testExtendDurationIsFiveMinutes() {
        assertEquals(5, PomodoroTimerManager.EXTEND_WORK_MINUTES)
        assertEquals(300L, PomodoroTimerManager.EXTEND_WORK_SECONDS)
    }
}
