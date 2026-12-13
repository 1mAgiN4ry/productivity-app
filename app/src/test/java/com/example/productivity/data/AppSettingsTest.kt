package com.example.productivity.data

import com.example.productivity.timer.PomodoroSettings
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppSettingsTest {

    private val settings = AppSettings(prefs = null)

    @Test
    fun `pomodoro choices are kept within the offered ranges`() {
        settings.setPomodoro(PomodoroSettings(focusMinutes = 0, shortBreakMinutes = 99, sessionsPerCycle = 1))
        assertEquals(PomodoroSettings(focusMinutes = 1, shortBreakMinutes = 30, sessionsPerCycle = 2), settings.pomodoro.value)
    }

    @Test
    fun `a chosen week start overrides the phone's`() {
        settings.setWeekStart(DayOfWeek.SATURDAY)
        assertEquals(DayOfWeek.SATURDAY, settings.firstDayOfWeek())
        settings.setWeekStart(null)
        assertNull(settings.weekStart.value)
    }

    @Test
    fun `exporting records when`() {
        assertNull(settings.lastExport.value)
        settings.exported(at = 1_234L)
        assertEquals(1_234L, settings.lastExport.value)
    }

    @Test
    fun `updates apply to the latest settings`() {
        settings.updatePomodoro { it.copy(focusMinutes = 60) }
        settings.updatePomodoro { it.copy(shortBreakMinutes = 10) }
        assertEquals(PomodoroSettings(focusMinutes = 60, shortBreakMinutes = 10), settings.pomodoro.value)
    }
}
