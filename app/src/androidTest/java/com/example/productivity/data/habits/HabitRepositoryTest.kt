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
    fun tickingAndUntickingTodayUpdatesTheList() = runBlocking {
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
    fun deletingAHabitCanBeUndoneWithItsHistory() = runBlocking {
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
}
