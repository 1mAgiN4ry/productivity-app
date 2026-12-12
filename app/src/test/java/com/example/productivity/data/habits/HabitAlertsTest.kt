package com.example.productivity.data.habits

import java.time.DayOfWeek.MONDAY
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HabitAlertsTest {

    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 12) // A Saturday.
    private val habit = HabitEntity(id = 1, title = "Teeth", createdAt = Instant.EPOCH)
    private val morning = HabitCheckpoint(1, 1, "Morning brush", 0, HabitRepository.BEGINNING, remindAt = LocalTime.of(8, 0))
    private val evening = HabitCheckpoint(2, 1, "Evening brush", 1, HabitRepository.BEGINNING, remindAt = LocalTime.of(21, 30))

    private fun at(time: String, date: LocalDate = today) = date.atTime(LocalTime.parse(time)).toInstant(zone)

    private fun teeth(
        schedule: Schedule = Schedule.Daily,
        minimum: Int = 2,
        ticks: List<HabitCheck> = emptyList(),
        skips: List<LocalDate> = emptyList(),
    ) = listOf(
        habit to HabitHistory(
            listOf(HabitSetup.of(1, HabitRepository.BEGINNING, schedule, minimum)),
            listOf(morning, evening),
            ticks,
            MONDAY,
            skips,
        ),
    )

    @Test
    fun `a reminder goes off at its time`() {
        val due = habitAlertsDue(teeth(), at("07:59"), at("08:00"), zone)
        assertEquals(listOf(HabitAlert(1, 1, today, at("08:00"))), due)
    }

    @Test
    fun `a missed reminder still goes off later that day`() {
        assertEquals(listOf(1L), habitAlertsDue(teeth(), at("06:00"), at("10:00"), zone).map { it.checkpointId })
    }

    @Test
    fun `but never the next day`() {
        // Phone off from 07:00 yesterday until 07:00 today: yesterday's reminders are gone.
        val due = habitAlertsDue(teeth(), at("07:00", today.minusDays(1)), at("07:00"), zone)
        assertEquals(emptyList<HabitAlert>(), due)
    }

    @Test
    fun `quiet once that checkpoint is ticked`() {
        val due = habitAlertsDue(teeth(ticks = listOf(HabitCheck(1, today))), at("07:00"), at("09:00"), zone)
        assertEquals(emptyList<HabitAlert>(), due)
    }

    @Test
    fun `quiet once the day is done`() {
        // Any 1 of 2: the morning brush covers the evening one too.
        val due = habitAlertsDue(teeth(minimum = 1, ticks = listOf(HabitCheck(1, today))), at("21:00"), at("22:00"), zone)
        assertEquals(emptyList<HabitAlert>(), due)
    }

    @Test
    fun `quiet when skipped`() {
        assertEquals(emptyList<HabitAlert>(), habitAlertsDue(teeth(skips = listOf(today)), at("07:00"), at("09:00"), zone))
    }

    @Test
    fun `quiet on a day off the schedule`() {
        val weekdays = Schedule.OnDays(setOf(MONDAY))
        assertEquals(emptyList<HabitAlert>(), habitAlertsDue(teeth(weekdays), at("07:00"), at("09:00"), zone))
    }

    @Test
    fun `quiet once a weekly target is met`() {
        val weekly = teeth(Schedule.Weekly, minimum = 1, ticks = listOf(HabitCheck(1, today.minusDays(3))))
        assertEquals(emptyList<HabitAlert>(), habitAlertsDue(weekly, at("07:00"), at("09:00"), zone))
    }

    @Test
    fun `the next alarm is today's next wanted reminder, or tomorrow's first`() {
        assertEquals(at("08:00"), nextHabitAlertTime(teeth(), at("07:00"), zone))
        assertEquals(at("21:30"), nextHabitAlertTime(teeth(), at("08:00"), zone))
        assertEquals(at("08:00", today.plusDays(1)), nextHabitAlertTime(teeth(), at("22:00"), zone))
        // The evening checkpoint already ticked: tomorrow's morning is next.
        val ticked = teeth(ticks = listOf(HabitCheck(2, today)))
        assertEquals(at("08:00", today.plusDays(1)), nextHabitAlertTime(ticked, at("09:00"), zone))
    }

    @Test
    fun `no reminders set, no alarm`() {
        val plain = listOf(
            habit to HabitHistory(
                listOf(HabitSetup.of(1, HabitRepository.BEGINNING, Schedule.Daily, 1)),
                listOf(morning.copy(remindAt = null)),
                emptyList(),
                MONDAY,
            ),
        )
        assertNull(nextHabitAlertTime(plain, at("07:00"), zone))
    }
}
