package com.example.productivity.timer

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.productivity.ui.screens.PomodoroMode
import com.example.productivity.ui.screens.PomodoroState
import com.example.productivity.ui.screens.TimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** The timer's task field: typed text, or a task from the Task List ([taskId] set). */
data class PomodoroTask(val title: String = "", val taskId: Long? = null)

/**
 * The Pomodoro timer. It lives for the whole process rather than with a screen, so a session
 * keeps going while the app is in the background. [effects] keep the notification and the
 * end-of-session alarm in step with it, and [store] brings it back if the process is killed.
 *
 * Use from the main thread.
 */
class PomodoroTimer(
    private val scope: CoroutineScope,
    /** A task's current title, or null once it's deleted. */
    private val taskTitle: (Long) -> Flow<String?>,
    private val store: TimerStore = TimerStore.None,
    private val effects: TimerEffects = TimerEffects.None,
    /** Monotonic, so the countdown can't drift or be skewed by clock changes. */
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {
    var state by mutableStateOf(PomodoroState())
        private set

    var task by mutableStateOf(PomodoroTask())
        private set

    /** When the running session ends, on the [now] clock. Only meaningful while running. */
    var endsAt by mutableLongStateOf(0L)
        private set

    private var ticker: Job? = null

    /** Keeps a linked task's title up to date. */
    private var following: Job? = null

    init {
        restore()
    }

    /** Switching to a different mode resets the timer; re-picking the current one does nothing. */
    fun selectMode(mode: PomodoroMode) {
        if (mode == state.mode) return
        change(PomodoroState(mode = mode, session = state.session))
    }

    /** Back to a full, stopped timer for the current mode and session. */
    fun reset() = change(PomodoroState(mode = state.mode, session = state.session))

    fun toggle() = if (state.status == TimerStatus.Running) pause() else start()

    fun start() {
        if (state.status == TimerStatus.Running) return
        endsAt = now() + state.remainingMillis
        change(state.copy(status = TimerStatus.Running))
        tick()
    }

    fun pause() {
        if (state.status != TimerStatus.Running) return
        change(state.copy(status = TimerStatus.Paused, remainingMillis = (endsAt - now()).coerceAtLeast(0)))
    }

    /** From the end-of-session alarm: the ticker may not have run while the device slept. */
    fun checkFinished() {
        if (state.status == TimerStatus.Running && now() >= endsAt) finish(alert = true)
    }

    /** Typing in the field makes it plain text again, no longer linked to a task. */
    fun typeTask(text: String) {
        following?.cancel()
        task = PomodoroTask(text)
        save()
    }

    fun pickTask(taskId: Long, title: String) = link(taskId, title)

    /**
     * From a ▶ in the Task List: links the task and, if the timer is idle, starts a focus
     * session on it. A session already running or paused is left alone; only the task changes.
     */
    fun startOn(taskId: Long) {
        link(taskId, title = if (task.taskId == taskId) task.title else "")
        if (state.status == TimerStatus.Ready) {
            selectMode(PomodoroMode.Focus)
            start()
        }
    }

    private fun link(taskId: Long, title: String) {
        task = PomodoroTask(title, taskId)
        save()
        follow(taskId)
    }

    private fun follow(taskId: Long) {
        following?.cancel()
        following = scope.launch {
            taskTitle(taskId).collect { title ->
                // Deleted: keep the words, drop the link.
                task = if (title == null) task.copy(taskId = null) else task.copy(title = title)
                save()
                if (title == null) following?.cancel()
            }
        }
    }

    /** Every change of mode, session or status goes through here; the per-second ticks don't. */
    private fun change(new: PomodoroState) {
        if (new.status != TimerStatus.Running) ticker?.cancel()
        state = new
        save()
        effects.update(state, endsAt)
    }

    private fun tick() {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                val remaining = endsAt - now()
                if (remaining <= 0) {
                    finish(alert = true)
                    break
                }
                state = state.copy(remainingMillis = remaining)
                // Wake up exactly when the displayed second changes.
                delay((remaining - 1) % 1000 + 1)
            }
        }
    }

    private fun finish(alert: Boolean) {
        val ended = state.mode
        change(state.next())
        if (alert) effects.finished(ended, state)
    }

    private fun save() = store.save(TimerStore.Saved(state, endsAt, task))

    private fun restore() {
        val saved = store.load() ?: return
        state = saved.state
        endsAt = saved.endsAt
        task = saved.task
        saved.task.taskId?.let(::follow)
        when {
            state.status != TimerStatus.Running -> effects.update(state, endsAt)
            // Ran out while the process was dead. Only sound it if that just happened (e.g. the
            // alarm restarted the process), not when the app is next opened hours later.
            now() >= endsAt -> finish(alert = now() - endsAt < LATE_ALERT_LIMIT_MILLIS)
            else -> {
                state = state.copy(remainingMillis = endsAt - now())
                effects.update(state, endsAt)
                tick()
            }
        }
    }

    private companion object {
        const val LATE_ALERT_LIMIT_MILLIS = 60_000L
    }
}

/** What the timer does to the outside world: notifications, alarms, sound. */
interface TimerEffects {
    /** The mode, session or status changed. [endsAt] is meaningful only while running. */
    fun update(state: PomodoroState, endsAt: Long) {}

    /** A session ran out; [next] is the ready state that follows it. */
    fun finished(ended: PomodoroMode, next: PomodoroState) {}

    object None : TimerEffects
}
