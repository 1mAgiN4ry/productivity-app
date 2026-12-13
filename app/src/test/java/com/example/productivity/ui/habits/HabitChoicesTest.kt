package com.example.productivity.ui.habits

import com.example.productivity.data.habits.HabitCheckpoint
import com.example.productivity.data.habits.HabitEntity
import com.example.productivity.data.habits.HabitStatus
import com.example.productivity.data.habits.Schedule
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class HabitChoicesTest {

    private val day = LocalDate.of(2026, 12, 13)

    private fun status(
        id: Long,
        title: String,
        checkpoints: List<String?>,
        ticked: Set<Int> = emptySet(),
        isDue: Boolean = true,
        skipped: Boolean = false,
    ): HabitStatus {
        val list = checkpoints.mapIndexed { i, name -> HabitCheckpoint(id * 10 + i, id, name, i, day) }
        return HabitStatus(
            habit = HabitEntity(id, title, Instant.EPOCH),
            checkpoints = list,
            tickedToday = ticked.map { list[it].id }.toSet(),
            minimum = list.size,
            doneToday = ticked.size == list.size,
            isDue = isDue,
            schedule = Schedule.Daily,
            streak = 0,
            doneThisWeek = null,
            skipped = skipped,
        )
    }

    @Test
    fun plainHabitsAreOfferedByNameAndCheckpointsWithTheirHabit() {
        val choices = listOf(
            status(1, "Read", listOf(null)),
            status(2, "Teeth", listOf("Morning brush", "Floss")),
        ).focusChoices()
        assertEquals(
            listOf(HabitChoice(10, "Read"), HabitChoice(20, "Teeth · Morning brush"), HabitChoice(21, "Teeth · Floss")),
            choices,
        )
    }

    @Test
    fun tickedSkippedAndNotDueAreLeftOut() {
        val choices = listOf(
            status(1, "Read", listOf(null), ticked = setOf(0)),
            status(2, "Teeth", listOf("Brush", "Floss"), ticked = setOf(0)),
            status(3, "Stretch", listOf(null), skipped = true),
            status(4, "Vacuum", listOf(null), isDue = false),
        ).focusChoices()
        assertEquals(listOf(HabitChoice(21, "Teeth · Floss")), choices)
    }

    @Test
    fun anUnnamedFirstCheckpointIsCalledByItsHabit() {
        val choices = listOf(status(2, "Teeth", listOf(null, "Floss"))).focusChoices()
        assertEquals(listOf("Teeth", "Teeth · Floss"), choices.map { it.title })
    }
}
