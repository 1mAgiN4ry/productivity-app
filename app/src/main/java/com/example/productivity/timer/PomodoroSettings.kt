package com.example.productivity.timer

import com.example.productivity.ui.screens.PomodoroMode

/** The user's Pomodoro choices, from Settings. */
data class PomodoroSettings(
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    /** Focus sessions before a long break. */
    val sessionsPerCycle: Int = 4,
    /** Start the next session as soon as one ends, rather than waiting for Start. */
    val autoStart: Boolean = false,
    /** Play a sound when a session ends while the app is open. */
    val chime: Boolean = true,
) {
    fun minutes(mode: PomodoroMode): Int = when (mode) {
        PomodoroMode.Focus -> focusMinutes
        PomodoroMode.ShortBreak -> shortBreakMinutes
        PomodoroMode.LongBreak -> longBreakMinutes
    }

    fun durationMillis(mode: PomodoroMode): Long = minutes(mode) * 60_000L

    /** Within the ranges Settings offers, whatever was stored. */
    fun clamped(): PomodoroSettings = copy(
        focusMinutes = focusMinutes.coerceIn(FOCUS_MINUTES),
        shortBreakMinutes = shortBreakMinutes.coerceIn(BREAK_MINUTES),
        longBreakMinutes = longBreakMinutes.coerceIn(BREAK_MINUTES),
        sessionsPerCycle = sessionsPerCycle.coerceIn(SESSIONS),
    )

    companion object {
        val FOCUS_MINUTES = 1..60
        val BREAK_MINUTES = 1..30
        val SESSIONS = 2..8
    }
}
