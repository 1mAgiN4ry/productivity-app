package com.example.productivity.data.tasks

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskAlertsTest {

    private val zone = ZoneId.of("Europe/London")
    private fun at(text: String): Instant = Instant.parse(text)

    private val due = TODAY.plusDays(2) // 2026-11-07
    private val withReminder = task(1, due = due).copy(reminder = Reminder(1, LocalTime.of(18, 30)))
    private val waiting = task(2, TaskState.Waiting).copy(waitingNote = "Sam", checkBackDate = TODAY.plusDays(1))

    @Test
    fun `a reminder is the due date minus its days, at its time, in local time`() {
        assertEquals(
            listOf(TaskAlert(1, TaskAlert.Kind.Reminder, at("2026-11-06T18:30:00Z"))),
            alertsOf(withReminder, zone),
        )
    }

    @Test
    fun `a waiting task's check-back comes at nine on that day`() {
        assertEquals(
            listOf(TaskAlert(2, TaskAlert.Kind.CheckBack, at("2026-11-06T09:00:00Z"))),
            alertsOf(waiting, zone),
        )
    }

    @Test
    fun `finished tasks, and check-backs no longer waiting, want nothing`() {
        assertEquals(emptyList<TaskAlert>(), alertsOf(withReminder.copy(state = TaskState.Done), zone))
        assertEquals(emptyList<TaskAlert>(), alertsOf(waiting.copy(state = TaskState.Open), zone))
    }

    @Test
    fun `a reminder needs a due date`() {
        assertEquals(emptyList<TaskAlert>(), alertsOf(withReminder.copy(dueDate = null), zone))
    }

    @Test
    fun `the window includes its end but not its start, so nothing fires twice`() {
        val tasks = listOf(withReminder, waiting)
        val checkBack = at("2026-11-06T09:00:00Z")

        assertEquals(listOf(2L), alertsDue(tasks, checkBack.minusSeconds(60), checkBack, zone).map { it.taskId })
        assertEquals(emptyList<TaskAlert>(), alertsDue(tasks, checkBack, checkBack.plusSeconds(60), zone))
    }

    @Test
    fun `the next alert is the earliest one still to come`() {
        val tasks = listOf(withReminder, waiting)
        assertEquals(at("2026-11-06T09:00:00Z"), nextAlertTime(tasks, at("2026-11-05T12:00:00Z"), zone))
        assertEquals(at("2026-11-06T18:30:00Z"), nextAlertTime(tasks, at("2026-11-06T09:00:00Z"), zone))
        assertNull(nextAlertTime(tasks, at("2026-11-06T18:30:00Z"), zone))
    }
}
