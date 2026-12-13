package com.example.productivity.widget

import android.content.Context
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.productivity.data.habits.HabitCheckpoint
import com.example.productivity.data.habits.HabitEntity
import com.example.productivity.data.habits.HabitStatus
import com.example.productivity.data.habits.Schedule
import java.time.Instant
import java.time.LocalDate
import org.junit.Test
import org.junit.runner.RunWith

/** What the widget shows, rendered without placing it on a home screen. */
@RunWith(AndroidJUnit4::class)
class HabitWidgetTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val day = LocalDate.of(2026, 12, 13)

    private fun status(
        id: Long,
        title: String,
        checkpoints: List<String?> = listOf(null),
        ticked: Int = 0,
        streak: Int = 0,
        isDue: Boolean = true,
        skipped: Boolean = false,
    ): HabitStatus {
        val list = checkpoints.mapIndexed { i, name -> HabitCheckpoint(id * 10 + i, id, name, i, day) }
        return HabitStatus(
            habit = HabitEntity(id, title, Instant.EPOCH),
            checkpoints = list,
            tickedToday = list.take(ticked).map { it.id }.toSet(),
            minimum = list.size,
            doneToday = ticked == list.size,
            isDue = isDue,
            schedule = Schedule.Daily,
            streak = streak,
            doneThisWeek = null,
            skipped = skipped,
        )
    }

    @Test
    fun showsTodaysHabitsWithTheirTicksStreaksAndCount() = runGlanceAppWidgetUnitTest {
        val habits = listOf(
            status(1, "Read", ticked = 1, streak = 4),
            status(2, "Teeth", listOf("Morning brush", "Evening brush", "Floss"), ticked = 1),
            status(3, "Vacuum", isDue = false),
            status(4, "Stretch", skipped = true),
        ).dueToday()
        provideComposable { WidgetContent(context, habits) }

        onNode(hasText("1/2")).assertExists() // Of the two due, Read is done; Teeth isn't yet.
        onNode(hasText("1/3")).assertExists() // Teeth's checkpoints.
        onNode(hasText("4-day streak")).assertExists()
        onNode(hasContentDescriptionEqualTo("Read, ticked")).assertExists()
        onNode(hasContentDescriptionEqualTo("Morning brush, ticked")).assertExists()
        onNode(hasContentDescriptionEqualTo("Floss, not ticked")).assertExists()
        onNode(hasText("Vacuum")).assertDoesNotExist()
        onNode(hasText("Stretch")).assertDoesNotExist()
    }

    @Test
    fun saysWhenNothingIsDue() = runGlanceAppWidgetUnitTest {
        provideComposable { WidgetContent(context, emptyList()) }
        onNode(hasText("Nothing due today.")).assertExists()
    }
}
