package com.example.productivity.ui.screens

import com.example.productivity.timer.PomodoroSettings

enum class TimerStatus { Ready, Running, Paused }

data class PomodoroState(
    val mode: PomodoroMode = PomodoroMode.Focus,
    /** 1-based focus session within the current cycle (see [PomodoroSettings.sessionsPerCycle]). */
    val session: Int = 1,
    val status: TimerStatus = TimerStatus.Ready,
    /** This session's full length, fixed when it was set up so a settings change can't skew it. */
    val durationMillis: Long = PomodoroSettings().durationMillis(mode),
    val remainingMillis: Long = durationMillis,
) {
    /** 1.0 when the timer is full, 0.0 when it has run out. */
    val progress: Float
        get() = (remainingMillis.toFloat() / durationMillis).coerceIn(0f, 1f)

    /** Whole seconds left, rounded up so the display shows 25:00 until a full second has passed. */
    val remainingSeconds: Long
        get() = (remainingMillis + 999) / 1000

    /** Whole minutes in the session, for the dial's one-segment-per-minute ring. */
    val durationMinutes: Int
        get() = ((durationMillis + 59_999) / 60_000).toInt().coerceAtLeast(1)

    /**
     * The ready state that follows this interval finishing:
     * focus -> short break (or long break after the last session), break -> next focus.
     */
    fun next(settings: PomodoroSettings = PomodoroSettings()): PomodoroState = when (mode) {
        PomodoroMode.Focus ->
            if (session >= settings.sessionsPerCycle) ready(PomodoroMode.LongBreak, session, settings)
            else ready(PomodoroMode.ShortBreak, session, settings)
        PomodoroMode.ShortBreak -> ready(PomodoroMode.Focus, session + 1, settings)
        PomodoroMode.LongBreak -> ready(PomodoroMode.Focus, 1, settings)
    }

    companion object {
        /** A full, stopped timer for [mode]. */
        fun ready(mode: PomodoroMode, session: Int, settings: PomodoroSettings): PomodoroState =
            PomodoroState(mode, session, durationMillis = settings.durationMillis(mode))
    }
}
