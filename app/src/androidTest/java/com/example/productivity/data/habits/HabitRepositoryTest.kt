package com.example.productivity.data.habits

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.productivity.data.AppDatabase
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HabitRepositoryTest {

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
        repo = HabitRepository(db, Clock.fixed(now, ZoneOffset.UTC))
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun tickingAndUntickingTodayUpdatesTheList() = runBlocking<Unit> {
        val id = repo.createHabit("  Stretch ")
        repo.setDone(id, today.minusDays(1), true)
        repo.setDone(id, today, true)

        val ticked = repo.habits.first().single()
        assertEquals("Stretch", ticked.habit.title)
        assertTrue(ticked.doneToday)
        assertEquals(2, ticked.streak)

        repo.setDone(id, today, false)
        val unticked = repo.habits.first().single()
        assertFalse(unticked.doneToday)
        assertEquals(1, unticked.streak)
    }

    @Test
    fun deletingAHabitCanBeUndoneWithItsHistory() = runBlocking<Unit> {
        val id = repo.createHabit("Read")
        repo.setDone(id, today.minusDays(1), true)
        repo.setDone(id, today, true)

        val deleted = repo.deleteHabit(id)!!
        assertTrue(repo.habits.first().isEmpty())
        assertTrue(db.habitDao().getChecks(id).isEmpty())

        repo.restoreHabit(deleted)
        val restored = repo.habits.first().single()
        assertEquals(id, restored.habit.id)
        assertEquals(2, restored.streak)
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
        assertEquals("Stretch for 10 minutes", repo.habits.first().single().habit.title)
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.renameHabit(id, "   ") } }
    }

    @Test
    fun detailShowsBackfilledDaysAndStatsUntilDeleted() = runBlocking<Unit> {
        val id = repo.createHabit("Read")
        // Ticked before the habit existed: backfilling is allowed.
        for (n in listOf(10L, 9L, 8L, 1L, 0L)) repo.setDone(id, today.minusDays(n), true)

        val detail = repo.detail(id).first()!!
        assertEquals(today, detail.today)
        assertEquals(5, detail.doneDates.size)
        assertEquals(HabitStats(currentStreak = 2, bestStreak = 3, last30Days = 5, totalDays = 5), detail.stats)

        repo.deleteHabit(id)
        assertNull(repo.detail(id).first())
    }
}
