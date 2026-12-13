package com.example.productivity.timer

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import java.time.LocalDate
import com.example.productivity.ui.screens.PomodoroMode
import com.example.productivity.ui.screens.PomodoroState
import com.example.productivity.ui.screens.TimerStatus

/** Keeps the timer across process death, so a session survives Android killing the app. */
interface TimerStore {
    fun load(): Saved?
    fun save(saved: Saved)

    /** [endsAt] is on the [SystemClock.elapsedRealtime] clock. */
    data class Saved(val state: PomodoroState, val endsAt: Long, val task: PomodoroTask, val habitMark: HabitMark? = null)

    object None : TimerStore {
        override fun load(): Saved? = null
        override fun save(saved: Saved) {}
    }
}

class PrefsTimerStore(private val context: Context) : TimerStore {

    private val prefs = context.getSharedPreferences("timer", Context.MODE_PRIVATE)

    override fun save(saved: TimerStore.Saved) {
        val untilEnd = saved.endsAt - SystemClock.elapsedRealtime()
        prefs.edit {
            putString(MODE, saved.state.mode.name)
            putInt(SESSION, saved.state.session)
            putString(STATUS, saved.state.status.name)
            putLong(DURATION, saved.state.durationMillis)
            putLong(REMAINING, saved.state.remainingMillis)
            putLong(ENDS_AT, saved.endsAt)
            // elapsedRealtime restarts at boot; the wall clock is the fallback across a reboot.
            putLong(ENDS_AT_WALL, System.currentTimeMillis() + untilEnd)
            putInt(BOOT, bootCount())
            putString(TASK_TITLE, saved.task.title)
            if (saved.task.taskId != null) putLong(TASK_ID, saved.task.taskId) else remove(TASK_ID)
            if (saved.task.checkpointId != null) putLong(CHECKPOINT_ID, saved.task.checkpointId) else remove(CHECKPOINT_ID)
            val mark = saved.habitMark
            if (mark != null) {
                putLong(MARK_CHECKPOINT, mark.checkpointId)
                putString(MARK_TITLE, mark.title)
                putLong(MARK_DATE, mark.date.toEpochDay())
            } else {
                remove(MARK_CHECKPOINT)
                remove(MARK_TITLE)
                remove(MARK_DATE)
            }
        }
    }

    override fun load(): TimerStore.Saved? {
        val mode = enumOrNull<PomodoroMode>(prefs.getString(MODE, null)) ?: return null
        val status = enumOrNull<TimerStatus>(prefs.getString(STATUS, null)) ?: return null
        val boot = bootCount()
        val endsAt = if (boot != -1 && prefs.getInt(BOOT, -1) == boot) {
            prefs.getLong(ENDS_AT, 0)
        } else {
            prefs.getLong(ENDS_AT_WALL, 0) - System.currentTimeMillis() + SystemClock.elapsedRealtime()
        }
        val state = PomodoroState(
            mode = mode,
            session = prefs.getInt(SESSION, 1),
            status = status,
            // Saved before session lengths could be changed: the length was the default.
            durationMillis = prefs.getLong(DURATION, PomodoroSettings().durationMillis(mode)),
        ).let { it.copy(remainingMillis = prefs.getLong(REMAINING, it.durationMillis)) }
        val task = PomodoroTask(
            title = prefs.getString(TASK_TITLE, "").orEmpty(),
            taskId = if (prefs.contains(TASK_ID)) prefs.getLong(TASK_ID, 0) else null,
            checkpointId = if (prefs.contains(CHECKPOINT_ID)) prefs.getLong(CHECKPOINT_ID, 0) else null,
        )
        val mark = if (prefs.contains(MARK_CHECKPOINT)) {
            HabitMark(
                checkpointId = prefs.getLong(MARK_CHECKPOINT, 0),
                title = prefs.getString(MARK_TITLE, "").orEmpty(),
                date = LocalDate.ofEpochDay(prefs.getLong(MARK_DATE, 0)),
            )
        } else {
            null
        }
        return TimerStore.Saved(state, endsAt, task, mark)
    }

    private fun bootCount(): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
        enumValues<T>().firstOrNull { it.name == name }

    private companion object {
        const val MODE = "mode"
        const val SESSION = "session"
        const val STATUS = "status"
        const val DURATION = "duration"
        const val REMAINING = "remaining"
        const val ENDS_AT = "ends_at"
        const val ENDS_AT_WALL = "ends_at_wall"
        const val BOOT = "boot"
        const val TASK_TITLE = "task_title"
        const val TASK_ID = "task_id"
        const val CHECKPOINT_ID = "checkpoint_id"
        const val MARK_CHECKPOINT = "habit_mark_checkpoint"
        const val MARK_TITLE = "habit_mark_title"
        const val MARK_DATE = "habit_mark_date"
    }
}
