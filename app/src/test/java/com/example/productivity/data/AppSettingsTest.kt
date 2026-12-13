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

    @Test
    fun `settings round-trip through a backup`() {
        settings.setPomodoro(PomodoroSettings(focusMinutes = 48, chime = false))
        settings.setWeekStart(DayOfWeek.SUNDAY)
        val saved = settings.toBackup()

        val other = AppSettings(prefs = null)
        other.restoreBackup(saved)
        assertEquals(PomodoroSettings(focusMinutes = 48, chime = false), other.pomodoro.value)
        assertEquals(DayOfWeek.SUNDAY, other.weekStart.value)
    }

    @Test
    fun `a backup's missing or unreadable values keep the current ones, and are kept in range`() {
        settings.setPomodoro(PomodoroSettings(focusMinutes = 40))
        settings.setWeekStart(DayOfWeek.MONDAY)
        settings.restoreBackup(mapOf("pomodoro_short_break_minutes" to "999", "pomodoro_chime" to "maybe"))
        assertEquals(PomodoroSettings(focusMinutes = 40, shortBreakMinutes = 30), settings.pomodoro.value)
        assertEquals(DayOfWeek.MONDAY, settings.weekStart.value)

        settings.restoreBackup(mapOf("week_start" to "0"))
        assertNull(settings.weekStart.value)
    }
}
