package com.example.productivity.data.habits

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.productivity.data.AppDatabase
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HabitRepositoryTest {

    // A Saturday.
    private val now = Instant.parse("2026-12-12T09:00:00Z")
    private val today = LocalDate.of(2026, 12, 12)
    private lateinit var db: AppDatabase
    private lateinit var repo: HabitRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).build()
        repo = HabitRepository(db, Clock.fixed(now, ZoneOffset.UTC), firstDayOfWeek = { DayOfWeek.MONDAY })
    }

    @After
    fun tearDown() = db.close()

    private suspend fun only(habitId: Long) = repo.checkpoints(habitId).single().id

    private suspend fun status(habitId: Long) = repo.habits.first().single { it.habit.id == habitId }

    @Test
    fun tickingAndUntickingTodayUpdatesTheList() = runBlocking<Unit> {
        val id = repo.createHabit("  Stretch ")
        val tick = only(id)
        repo.setTick(tick, today.minusDays(1), true)
        repo.setTick(tick, today, true)

        val ticked = status(id)
        assertEquals("Stretch", ticked.habit.title)
        assertTrue(ticked.doneToday)
        assertEquals(2, ticked.streak)

        repo.setTick(tick, today, false)
        val unticked = status(id)
        assertFalse(unticked.doneToday)
        assertEquals(1, unticked.streak)
    }

    @Test
    fun checkpointsAndAMinimumMakeTheDay() = runBlocking<Unit> {
        val teeth = repo.createHabit("Teeth")
        val morning = only(teeth)
        repo.renameCheckpoint(morning, "Morning brush")
        val evening = repo.addCheckpoint(teeth, "Evening brush")
        val floss = repo.addCheckpoint(teeth, "Floss")
        repo.setMinimum(teeth, 2)

        repo.setTick(morning, today, true)
        var teethToday = status(teeth)
        assertEquals(listOf("Morning brush", "Evening brush", "Floss"), teethToday.checkpoints.map { it.title })
        assertEquals(2, teethToday.minimum)
        assertFalse(teethToday.doneToday)

        repo.setTick(floss, today, true)
        teethToday = status(teeth)
        assertTrue(teethToday.doneToday)
        assertEquals(setOf(morning, floss), teethToday.tickedToday)
        assertFalse(evening in teethToday.tickedToday)
    }

    @Test
    fun changesRewriteEverythingWhileThereIsNoHistory() = runBlocking<Unit> {
        val id = repo.createHabit("Teeth")
        repo.addCheckpoint(id, "Floss")
        repo.setMinimum(id, 2)

        val checkpoints = repo.checkpoints(id)
        assertTrue(checkpoints.all { it.addedOn == HabitRepository.BEGINNING })
        assertEquals(listOf(HabitRepository.BEGINNING), db.habitDao().getSetups(id).map { it.startsOn })
    }

    @Test
    fun changesApplyFromTodayOnceThereIsHistory() = runBlocking<Unit> {
        val id = repo.createHabit("Teeth")
        val brush = only(id)
        for (n in 1L..3L) repo.setTick(brush, today.minusDays(n), true)

        val floss = repo.addCheckpoint(id, "Floss")
        repo.setMinimum(id, 2)

        assertEquals(today, repo.checkpoints(id).single { it.id == floss }.addedOn)
        assertEquals(listOf(HabitRepository.BEGINNING, today), db.habitDao().getSetups(id).map { it.startsOn })
        // The past three days still count with brushing alone.
        val detail = repo.detail(id).first()!!
        assertEquals(3, detail.stats.currentStreak)
        assertFalse(detail.history.isDone(today))
    }

    @Test
    fun removingACheckpointKeepsItForPastDaysButNotOneAddedToday() = runBlocking<Unit> {
        val id = repo.createHabit("Teeth")
        val brush = only(id)
        val floss = repo.addCheckpoint(id, "Floss")
        repo.setTick(floss, today.minusDays(1), true)

        val mouthwash = repo.addCheckpoint(id, "Mouthwash") // Added today, after history began.
        repo.removeCheckpoint(mouthwash)
        assertNull(repo.checkpoints(id).find { it.id == mouthwash })

        repo.removeCheckpoint(floss)
        val kept = repo.checkpoints(id).single { it.id == floss }
        assertEquals(today, kept.removedOn)
        assertEquals(listOf(brush), status(id).checkpoints.map { it.id })

        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.removeCheckpoint(brush) } }
    }

    @Test
    fun weeklyAndChosenDaySchedulesDecideWhatsDue() = runBlocking<Unit> {
        val vacuum = repo.createHabit("Vacuum", Schedule.Weekly)
        val inbox = repo.createHabit("Inbox", Schedule.OnDays(DayOfWeek.entries.take(5).toSet()))
        assertTrue(status(vacuum).isDue)
        assertFalse(status(inbox).isDue) // It's Saturday.

        repo.setTick(only(vacuum), today.minusDays(2), true) // Thursday.
        val done = status(vacuum)
        assertFalse(done.isDue)
        assertEquals(1, done.doneThisWeek)
        assertEquals(1, done.streak)
    }

    @Test
    fun changingTheWeekStartRegroupsTheWeek() = runBlocking<Unit> {
        val weekStart = MutableStateFlow(DayOfWeek.MONDAY)
        val repo = HabitRepository(db, Clock.fixed(now, ZoneOffset.UTC), firstDayOfWeek = { weekStart.value }, weekStartChanges = weekStart)
        val vacuum = repo.createHabit("Vacuum", Schedule.Weekly)
        repo.setTick(repo.checkpoints(vacuum).single().id, today.minusDays(2), true) // Thursday.
        assertEquals(1, repo.habits.first().single().doneThisWeek)

        // From Saturday, today starts a new week and Thursday belongs to the last one.
        weekStart.value = DayOfWeek.SATURDAY
        val regrouped = repo.habits.first().single()
        assertEquals(0, regrouped.doneThisWeek)
        assertTrue(regrouped.isDue)
    }

    @Test
    fun newHabitsGoLastAndReorderingSticks() = runBlocking<Unit> {
        val a = repo.createHabit("A")
        val b = repo.createHabit("B")
        val c = repo.createHabit("C")
        assertEquals(listOf("A", "B", "C"), repo.habits.first().map { it.habit.title })

        repo.reorder(listOf(c, a, b))
        assertEquals(listOf("C", "A", "B"), repo.habits.first().map { it.habit.title })

        repo.createHabit("D")
        assertEquals(listOf("C", "A", "B", "D"), repo.habits.first().map { it.habit.title })
    }

    @Test
    fun renamingTrimsAndRefusesBlankNames() = runBlocking<Unit> {
        val id = repo.createHabit("Stretch")
        repo.renameHabit(id, "  Stretch for 10 minutes ")
        assertEquals("Stretch for 10 minutes", status(id).habit.title)
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.renameHabit(id, "   ") } }
    }

    @Test
    fun deletingAHabitCanBeUndoneWithItsWholeSetup() = runBlocking<Unit> {
        val id = repo.createHabit("Teeth")
        val brush = only(id)
        val floss = repo.addCheckpoint(id, "Floss")
        repo.setMinimum(id, 2)
        repo.setTick(brush, today, true)
        repo.setTick(floss, today, true)

        val deleted = repo.deleteHabit(id)!!
        assertTrue(repo.habits.first().isEmpty())
        assertTrue(db.habitDao().getChecks(id).isEmpty())
        assertNull(repo.detail(id).first())

        repo.restoreHabit(deleted)
        val restored = status(id)
        assertEquals(2, restored.checkpoints.size)
        assertEquals(2, restored.minimum)
        assertTrue(restored.doneToday)
    }

    @Test
    fun removingACheckpointWithoutHistoryCanBeUndoneWithItsTicks() = runBlocking<Unit> {
        val id = repo.createHabit("Teeth")
        val floss = repo.addCheckpoint(id, "Floss")
        repo.setTick(floss, today, true)

        val removed = repo.removeCheckpoint(floss)!!
        assertTrue(removed.deleted)
        assertEquals(1, status(id).checkpoints.size)

        repo.restoreCheckpoint(removed)
        assertEquals(listOf(null, "Floss"), status(id).checkpoints.map { it.title })
        assertTrue(floss in status(id).tickedToday)
    }

    @Test
    fun removingACheckpointWithHistoryEndsItTodayAndUndoBringsItBack() = runBlocking<Unit> {
        val id = repo.createHabit("Teeth")
        val brush = only(id)
        val floss = repo.addCheckpoint(id, "Floss")
        repo.setTick(brush, today.minusDays(1), true)

        val removed = repo.removeCheckpoint(floss)!!
        assertFalse(removed.deleted)
        assertEquals(listOf(brush), status(id).checkpoints.map { it.id })

        repo.restoreCheckpoint(removed)
        assertEquals(listOf(brush, floss), status(id).checkpoints.map { it.id })
    }

    @Test
    fun checkpointsKeepTheOrderTheyAreDraggedInto() = runBlocking<Unit> {
        val id = repo.createHabit("Teeth")
        val brush = only(id)
        val floss = repo.addCheckpoint(id, "Floss")
        val rinse = repo.addCheckpoint(id, "Rinse")
        repo.reorderCheckpoints(listOf(rinse, brush, floss))
        assertEquals(listOf(rinse, brush, floss), status(id).checkpoints.map { it.id })
    }

    @Test
    fun archivedHabitsLeaveTheListAndTheirDaysAwayCountAsSkipped() = runBlocking<Unit> {
        val id = repo.createHabit("Stretch")
        val checkpoint = only(id)
        repo.setTick(checkpoint, today.minusDays(1), true)
        repo.setTick(checkpoint, today, true)
        repo.archiveHabit(id)
        assertTrue(repo.habits.first().isEmpty())
        assertTrue(repo.histories.first().isEmpty())
        assertEquals(listOf(id), repo.archived.first().map { it.id })

        // Three days later it comes back: the days away (from the day it was archived) were
        // skipped, so the streak holds. A skipped day that was done still counts as done.
        val later = HabitRepository(db, Clock.fixed(now.plus(Duration.ofDays(3)), ZoneOffset.UTC), firstDayOfWeek = { DayOfWeek.MONDAY })
        assertEquals(2, later.detail(id).first()!!.stats.currentStreak)
        later.unarchiveHabit(id)
        assertEquals(listOf(today, today.plusDays(1), today.plusDays(2)), db.habitDao().getSkips(id).map { it.date }.sorted())
        val back = later.habits.first().single()
        assertEquals(2, back.streak)
        assertTrue(later.archived.first().isEmpty())
    }

    @Test
    fun unarchivingTheSameDaySkipsNothing() = runBlocking<Unit> {
        val id = repo.createHabit("Stretch")
        repo.archiveHabit(id)
        repo.unarchiveHabit(id)
        assertTrue(db.habitDao().getSkips(id).isEmpty())
        assertEquals(listOf(id), repo.habits.first().map { it.habit.id })
    }

    @Test
    fun archivedHabitsHaveNoRemindersUntilTheyreBack() = runBlocking<Unit> {
        val id = repo.createHabit("Stretch")
        repo.setReminder(only(id), LocalTime.of(23, 59))
        assertNotNull(nextHabitAlertTime(repo.histories.first(), now, ZoneOffset.UTC))
        repo.archiveHabit(id)
        assertNull(nextHabitAlertTime(repo.histories.first(), now, ZoneOffset.UTC))
        repo.unarchiveHabit(id)
        assertNotNull(nextHabitAlertTime(repo.histories.first(), now, ZoneOffset.UTC))
    }

    @Test
    fun markingAFocusSessionDoneSkipsRemovedOrArchivedHabits() = runBlocking<Unit> {
        val teeth = repo.createHabit("Teeth")
        val floss = repo.addCheckpoint(teeth, "Floss")
        repo.removeCheckpoint(floss)
        assertFalse(repo.tickFromFocus(floss, today))

        val read = repo.createHabit("Read")
        repo.archiveHabit(read)
        assertFalse(repo.tickFromFocus(only(read), today))
        assertTrue(db.habitDao().getChecks(read).isEmpty())

        repo.unarchiveHabit(read)
        assertTrue(repo.tickFromFocus(only(read), today))
        assertEquals(listOf(today), db.habitDao().getChecks(read).map { it.date })
        assertFalse(repo.tickFromFocus(12345, today))
    }
}
