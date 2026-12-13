package com.example.productivity.data

import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.productivity.timer.PomodoroSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * The choices made in Settings, remembered across app restarts. Pass null [prefs] to keep them in
 * memory only (tests).
 */
class AppSettings(private val prefs: SharedPreferences?) {

    private val _pomodoro = MutableStateFlow(loadPomodoro())
    val pomodoro: StateFlow<PomodoroSettings> = _pomodoro.asStateFlow()

    fun setPomodoro(settings: PomodoroSettings) = updatePomodoro { settings }

    /**
     * Changes the Pomodoro settings as they are now, not as some screen last saw them: two quick
     * edits (a typed length saved as − is tapped) must not undo each other.
     */
    fun updatePomodoro(change: (PomodoroSettings) -> PomodoroSettings) {
        val new = _pomodoro.updateAndGet { change(it).clamped() }
        prefs?.edit {
            putInt(FOCUS, new.focusMinutes)
            putInt(SHORT_BREAK, new.shortBreakMinutes)
            putInt(LONG_BREAK, new.longBreakMinutes)
            putInt(SESSIONS, new.sessionsPerCycle)
            putBoolean(AUTO_START, new.autoStart)
            putBoolean(CHIME, new.chime)
        }
    }

    private val _weekStart = MutableStateFlow(prefs?.getInt(WEEK_START, 0)?.takeIf { it in 1..7 }?.let(DayOfWeek::of))

    /** The first day of the week for habits, or null to follow the phone's language and region. */
    val weekStart: StateFlow<DayOfWeek?> = _weekStart.asStateFlow()

    fun setWeekStart(day: DayOfWeek?) {
        _weekStart.value = day
        prefs?.edit { if (day == null) remove(WEEK_START) else putInt(WEEK_START, day.value) }
    }

    /** The week start in force: the chosen one, or else the phone's, read afresh as it can change. */
    fun firstDayOfWeek(): DayOfWeek = _weekStart.value ?: WeekFields.of(Locale.getDefault()).firstDayOfWeek

    private val _lastExport = MutableStateFlow(prefs?.getLong(LAST_EXPORT, 0)?.takeIf { it > 0 })

    /** When the data was last exported (epoch millis), or null if never. */
    val lastExport: StateFlow<Long?> = _lastExport.asStateFlow()

    fun exported(at: Long = System.currentTimeMillis()) {
        _lastExport.value = at
        prefs?.edit { putLong(LAST_EXPORT, at) }
    }

    private fun loadPomodoro(): PomodoroSettings {
        val defaults = PomodoroSettings()
        val prefs = prefs ?: return defaults
        return PomodoroSettings(
            focusMinutes = prefs.getInt(FOCUS, defaults.focusMinutes),
            shortBreakMinutes = prefs.getInt(SHORT_BREAK, defaults.shortBreakMinutes),
            longBreakMinutes = prefs.getInt(LONG_BREAK, defaults.longBreakMinutes),
            sessionsPerCycle = prefs.getInt(SESSIONS, defaults.sessionsPerCycle),
            autoStart = prefs.getBoolean(AUTO_START, defaults.autoStart),
            chime = prefs.getBoolean(CHIME, defaults.chime),
        ).clamped()
    }

    private companion object {
        const val FOCUS = "pomodoro_focus_minutes"
        const val SHORT_BREAK = "pomodoro_short_break_minutes"
        const val LONG_BREAK = "pomodoro_long_break_minutes"
        const val SESSIONS = "pomodoro_sessions_per_cycle"
        const val AUTO_START = "pomodoro_auto_start"
        const val CHIME = "pomodoro_chime"
        const val WEEK_START = "week_start"
        const val LAST_EXPORT = "last_export"
    }
}
