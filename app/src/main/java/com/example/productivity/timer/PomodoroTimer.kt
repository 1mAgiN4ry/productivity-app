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
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * The timer's task field: typed text, a task from the Task List ([taskId] set), or a habit's
 * checkpoint ([checkpointId] set; a plain habit has just the one).
 */
data class PomodoroTask(val title: String = "", val taskId: Long? = null, val checkpointId: Long? = null)

/** A focus session on a habit has ended: offer to tick [checkpointId] for [date]. */
data class HabitMark(val checkpointId: Long, val title: String, val date: LocalDate)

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
    private val today: () -> LocalDate = LocalDate::now,
    /** A habit checkpoint's current label (e.g. "Teeth · Floss"), or null once it's gone. */
    private val habitTitle: (Long) -> Flow<String?> = { flowOf(null) },
    /**
     * Session lengths and the rest, from Settings. A change reaches a timer that's ready; one
     * running or paused keeps its length, and the change applies from the next session.
     */
    val settings: StateFlow<PomodoroSettings> = MutableStateFlow(PomodoroSettings()),
) {
    var state by mutableStateOf(PomodoroState.ready(PomodoroMode.Focus, 1, settings.value))
        private set

    var task by mutableStateOf(PomodoroTask())
        private set

    /** Set when a focus session on a habit ends, until it's ticked or dismissed. */
    var habitMark by mutableStateOf<HabitMark?>(null)
        private set

    /** When the running session ends, on the [now] clock. Only meaningful while running. */
    var endsAt by mutableLongStateOf(0L)
        private set

    private val _published = MutableStateFlow(TimerView(state, task, endsAt))

    /**
     * The timer as of its last change of mode, session, status or task, for views that can't
     * read Compose state (the home-screen widget). The per-second ticks aren't published: while
     * running, [TimerView.endsAt] says when it ends.
     */
    val published: StateFlow<TimerView> = _published

    private var ticker: Job? = null

    /** Keeps a linked task's title up to date. */
    private var following: Job? = null

    init {
        restore()
        scope.launch {
            settings.collect { new ->
                if (state.status != TimerStatus.Ready) return@collect
                val session = state.session.coerceAtMost(new.sessionsPerCycle)
                if (state.durationMillis != new.durationMillis(state.mode) || session != state.session) {
                    change(PomodoroState.ready(state.mode, session, new))
                }
            }
        }
    }

    /** Switching to a different mode resets the timer; re-picking the current one does nothing. */
    fun selectMode(mode: PomodoroMode) {
        if (mode == state.mode) return
        change(PomodoroState.ready(mode, state.session, settings.value))
    }

    /** Back to a full, stopped timer for the current mode and session. */
    fun reset() = change(PomodoroState.ready(state.mode, state.session, settings.value))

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

    fun pickTask(taskId: Long, title: String) = link(PomodoroTask(title, taskId = taskId))

    fun pickHabit(checkpointId: Long, title: String) = link(PomodoroTask(title, checkpointId = checkpointId))

    /** From a ▶ on the habit list: like [startOn], for a habit's checkpoint. */
    fun startOnHabit(checkpointId: Long) {
        link(PomodoroTask(if (task.checkpointId == checkpointId) task.title else "", checkpointId = checkpointId))
        if (state.status == TimerStatus.Ready) {
            selectMode(PomodoroMode.Focus)
            start()
        }
    }

    /** The habit was ticked, or the offer turned down. */
    fun clearHabitMark() {
        habitMark = null
        save()
    }

    /**
     * From a ▶ in the Task List: links the task and, if the timer is idle, starts a focus
     * session on it. A session already running or paused is left alone; only the task changes.
     */
    fun startOn(taskId: Long) {
        link(PomodoroTask(if (task.taskId == taskId) task.title else "", taskId = taskId))
        if (state.status == TimerStatus.Ready) {
            selectMode(PomodoroMode.Focus)
            start()
        }
    }

    private fun link(linked: PomodoroTask) {
        task = linked
        save()
        follow(linked)
    }

    /** Keeps a linked task's or habit's title current. */
    private fun follow(linked: PomodoroTask) {
        following?.cancel()
        val titles = linked.taskId?.let(taskTitle) ?: linked.checkpointId?.let(habitTitle) ?: return
        following = scope.launch {
            titles.collect { title ->
                // Deleted: keep the words, drop the link, and stop offering to tick it.
                task = if (title == null) task.copy(taskId = null, checkpointId = null) else task.copy(title = title)
                if (title == null && linked.checkpointId != null && habitMark?.checkpointId == linked.checkpointId) habitMark = null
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
        val checkpointId = task.checkpointId
        if (ended == PomodoroMode.Focus && checkpointId != null) habitMark = HabitMark(checkpointId, task.title, today())
        change(state.next(settings.value))
        // Not after a session that ran out long ago while the process was dead: that one
        // would start a break nobody is around for.
        if (alert && settings.value.autoStart) start()
        if (alert) effects.finished(ended, state, habitMark.takeIf { ended == PomodoroMode.Focus })
    }

    private fun save() {
        store.save(TimerStore.Saved(state, endsAt, task, habitMark))
        publish()
    }

    private fun publish() {
        _published.value = TimerView(state, task, endsAt)
    }

    private fun restore() {
        val saved = store.load() ?: return
        state = saved.state
        endsAt = saved.endsAt
        task = saved.task
        habitMark = saved.habitMark
        publish()
        follow(saved.task)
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

/** The timer for display: [endsAt] is on the elapsed-realtime clock, meaningful only while running. */
data class TimerView(val state: PomodoroState, val task: PomodoroTask, val endsAt: Long)

/** What the timer does to the outside world: notifications, alarms, sound. */
interface TimerEffects {
    /** The mode, session or status changed. [endsAt] is meaningful only while running. */
    fun update(state: PomodoroState, endsAt: Long) {}

    /**
     * A session ran out; [next] is the ready state that follows it. [habitMark] is set when a
     * focus session on a habit ended, to offer ticking it.
     */
    fun finished(ended: PomodoroMode, next: PomodoroState, habitMark: HabitMark? = null) {}

    object None : TimerEffects
}
