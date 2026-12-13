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

    /**
     * The settings a backup carries, as text: the Pomodoro's lengths and switches, and the week
     * start (0 to follow the phone). Not when data was last exported, which is about this phone.
     */
    fun toBackup(): Map<String, String> {
        val pomodoro = _pomodoro.value
        return mapOf(
            FOCUS to pomodoro.focusMinutes.toString(),
            SHORT_BREAK to pomodoro.shortBreakMinutes.toString(),
            LONG_BREAK to pomodoro.longBreakMinutes.toString(),
            SESSIONS to pomodoro.sessionsPerCycle.toString(),
            AUTO_START to pomodoro.autoStart.toString(),
            CHIME to pomodoro.chime.toString(),
            WEEK_START to (_weekStart.value?.value ?: 0).toString(),
        )
    }

    /**
     * Puts back settings from [toBackup]. A value that is missing or unreadable keeps the current
     * one. Written to disk before returning, since an import restarts the app straight after.
     */
    fun restoreBackup(values: Map<String, String>) {
        fun int(key: String, current: Int) = values[key]?.toIntOrNull() ?: current
        fun bool(key: String, current: Boolean) = values[key]?.toBooleanStrictOrNull() ?: current
        val pomodoro = _pomodoro.value.let {
            PomodoroSettings(
                focusMinutes = int(FOCUS, it.focusMinutes),
                shortBreakMinutes = int(SHORT_BREAK, it.shortBreakMinutes),
                longBreakMinutes = int(LONG_BREAK, it.longBreakMinutes),
                sessionsPerCycle = int(SESSIONS, it.sessionsPerCycle),
                autoStart = bool(AUTO_START, it.autoStart),
                chime = bool(CHIME, it.chime),
            ).clamped()
        }
        val weekStart = when (val day = values[WEEK_START]?.toIntOrNull()) {
            null -> _weekStart.value
            in 1..7 -> DayOfWeek.of(day)
            else -> null
        }
        _pomodoro.value = pomodoro
        _weekStart.value = weekStart
        prefs?.edit(commit = true) {
            putInt(FOCUS, pomodoro.focusMinutes)
            putInt(SHORT_BREAK, pomodoro.shortBreakMinutes)
            putInt(LONG_BREAK, pomodoro.longBreakMinutes)
            putInt(SESSIONS, pomodoro.sessionsPerCycle)
            putBoolean(AUTO_START, pomodoro.autoStart)
            putBoolean(CHIME, pomodoro.chime)
            if (weekStart == null) remove(WEEK_START) else putInt(WEEK_START, weekStart.value)
        }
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
