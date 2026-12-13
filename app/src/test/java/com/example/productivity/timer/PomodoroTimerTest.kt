package com.example.productivity.timer

import com.example.productivity.ui.screens.PomodoroMode
import com.example.productivity.ui.screens.PomodoroState
import com.example.productivity.ui.screens.TimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PomodoroTimerTest {

    private var clock = 1_000_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val store = FakeStore()
    private val effects = FakeEffects()

    @After
    fun tearDown() = scope.cancel()

    private val day = LocalDate.of(2026, 12, 12)

    private fun timer(habitTitle: (Long) -> Flow<String?> = { emptyFlow() }) =
        PomodoroTimer(scope, { emptyFlow() }, store, effects, now = { clock }, habitTitle = habitTitle, today = { day })

    private fun running(mode: PomodoroMode, endsAt: Long) = TimerStore.Saved(
        PomodoroState(mode, session = 2, status = TimerStatus.Running),
        endsAt,
        PomodoroTask("Essay", 7),
    )

    @Test
    fun `a session still running when the process died carries on`() {
        store.saved = running(PomodoroMode.Focus, endsAt = clock + 60_000)
        val timer = timer()

        assertEquals(TimerStatus.Running, timer.state.status)
        assertEquals(60_000L, timer.state.remainingMillis)
        assertEquals(PomodoroTask("Essay", 7), timer.task)
        assertEquals(TimerStatus.Running, effects.updates.last().status) // Notification and alarm back.
    }

    @Test
    fun `a session that just ran out while the process was dead finishes with an alert`() {
        store.saved = running(PomodoroMode.Focus, endsAt = clock - 1_000)
        val timer = timer()

        assertEquals(PomodoroState(PomodoroMode.ShortBreak, session = 2), timer.state)
        assertEquals(listOf(PomodoroMode.Focus), effects.finished)
        assertEquals(timer.state, store.saved!!.state)
    }

    @Test
    fun `a session that ran out long ago finishes silently`() {
        store.saved = running(PomodoroMode.ShortBreak, endsAt = clock - 3_600_000)
        val timer = timer()

        assertEquals(PomodoroState(PomodoroMode.Focus, session = 3), timer.state)
        assertEquals(emptyList<PomodoroMode>(), effects.finished)
    }

    @Test
    fun `pausing saves what's left`() {
        val timer = timer()
        timer.start()
        clock += 10_000
        timer.pause()

        val saved = store.saved!!.state
        assertEquals(TimerStatus.Paused, saved.status)
        assertEquals(PomodoroMode.Focus.durationMillis - 10_000, saved.remainingMillis)
        assertEquals(TimerStatus.Paused, effects.updates.last().status)
    }

    @Test
    fun `the alarm finishes the session only once it's due`() {
        val timer = timer()
        timer.start()

        clock += PomodoroMode.Focus.durationMillis - 1
        timer.checkFinished()
        assertEquals(TimerStatus.Running, timer.state.status)

        clock += 1
        timer.checkFinished()
        assertEquals(PomodoroMode.ShortBreak, timer.state.mode)
        assertEquals(TimerStatus.Ready, timer.state.status)
        assertEquals(listOf(PomodoroMode.Focus), effects.finished)

        timer.checkFinished() // A late duplicate does nothing.
        assertEquals(listOf(PomodoroMode.Focus), effects.finished)
    }

    @Test
    fun `nothing saved starts a fresh timer`() {
        val timer = timer()
        assertEquals(PomodoroState(), timer.state)
        assertNull(timer.task.taskId)
    }

    @Test
    fun `a focus session on a habit offers to tick it when it ends`() {
        val timer = timer(habitTitle = { flowOf("Teeth · Floss") })
        timer.startOnHabit(42)
        assertEquals(PomodoroTask("Teeth · Floss", checkpointId = 42), timer.task)
        assertEquals(PomodoroMode.Focus, timer.state.mode)

        clock += PomodoroMode.Focus.durationMillis
        timer.checkFinished()

        val mark = HabitMark(42, "Teeth · Floss", day)
        assertEquals(mark, timer.habitMark)
        assertEquals(listOf<HabitMark?>(mark), effects.marks)
        assertEquals(mark, store.saved!!.habitMark)

        timer.clearHabitMark()
        assertNull(timer.habitMark)
        assertNull(store.saved!!.habitMark)
    }

    @Test
    fun `a break ending or a task session ending offers no habit`() {
        val timer = timer()
        timer.startOn(7)
        clock += PomodoroMode.Focus.durationMillis
        timer.checkFinished()
        assertNull(timer.habitMark)
        assertEquals(listOf<HabitMark?>(null), effects.marks)
    }

    @Test
    fun `a pending habit offer survives the process dying`() {
        store.saved = TimerStore.Saved(PomodoroState(PomodoroMode.ShortBreak), 0, PomodoroTask(), HabitMark(3, "Read", day))
        assertEquals(HabitMark(3, "Read", day), timer().habitMark)
    }

    @Test
    fun `a removed habit checkpoint keeps its words but drops the link`() {
        val titles = MutableStateFlow<String?>("Read")
        val timer = timer(habitTitle = { titles })
        timer.pickHabit(3, "Read")
        titles.value = null
        assertEquals(PomodoroTask("Read"), timer.task)
    }

    @Test
    fun `the offer to tick a habit goes once its checkpoint is gone`() {
        val titles = MutableStateFlow<String?>("Read")
        val timer = timer(habitTitle = { titles })
        timer.startOnHabit(3)
        clock += PomodoroMode.Focus.durationMillis
        timer.checkFinished()
        assertEquals(3L, timer.habitMark?.checkpointId)
        titles.value = null
        assertNull(timer.habitMark)
        assertNull(store.saved!!.habitMark)
    }

    private class FakeStore : TimerStore {
        var saved: TimerStore.Saved? = null
        override fun load() = saved
        override fun save(saved: TimerStore.Saved) {
            this.saved = saved
        }
    }

    private class FakeEffects : TimerEffects {
        val updates = mutableListOf<PomodoroState>()
        val finished = mutableListOf<PomodoroMode>()
        override fun update(state: PomodoroState, endsAt: Long) {
            updates += state
        }
        val marks = mutableListOf<HabitMark?>()
        override fun finished(ended: PomodoroMode, next: PomodoroState, habitMark: HabitMark?) {
            finished += ended
            marks += habitMark
        }
    }
}
