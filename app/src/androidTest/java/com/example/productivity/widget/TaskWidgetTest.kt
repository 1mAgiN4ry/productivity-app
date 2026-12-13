package com.example.productivity.widget

import android.content.Context
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.productivity.ui.tasks.TaskFormat
import java.time.LocalDate
import org.junit.Test
import org.junit.runner.RunWith

/** What the task widget shows, rendered without placing it on a home screen. */
@RunWith(AndroidJUnit4::class)
class TaskWidgetTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.of(2026, 12, 13)

    @Test
    fun showsWhatsDueWithItsDatesAndActions() = runGlanceAppWidgetUnitTest {
        val tasks = listOf(
            DueTask(1, "Send the invoice", today.minusDays(2), waiting = false, group = null),
            DueTask(2, "Draft the report", today, waiting = true, group = "Work"),
        )
        provideComposable { TaskWidgetContent(context, DueTasks(today, tasks)) }

        onNode(hasText("2 due")).assertExists()
        onNode(hasText("Overdue · ${TaskFormat.date(today.minusDays(2), today)}")).assertExists()
        onNode(hasText("Due today · Waiting · Work")).assertExists()
        onNode(hasContentDescriptionEqualTo("Mark Send the invoice done")).assertExists()
        onNode(hasContentDescriptionEqualTo("Start a Pomodoro on Draft the report")).assertExists()
        onNode(hasContentDescriptionEqualTo("New task")).assertExists()
    }

    @Test
    fun aJustTickedTaskShowsDoneAndIsntCounted() = runGlanceAppWidgetUnitTest {
        val tasks = listOf(
            DueTask(1, "Send the invoice", today, waiting = false, group = null, done = true),
            DueTask(2, "Draft the report", today, waiting = false, group = null),
        )
        provideComposable { TaskWidgetContent(context, DueTasks(today, tasks)) }

        onNode(hasText("1 due")).assertExists()
        onNode(hasContentDescriptionEqualTo("Send the invoice, done")).assertExists()
        onNode(hasContentDescriptionEqualTo("Start a Pomodoro on Send the invoice")).assertDoesNotExist()
    }

    @Test
    fun saysWhenNothingIsDue() = runGlanceAppWidgetUnitTest {
        provideComposable { TaskWidgetContent(context, DueTasks(today, emptyList())) }
        onNode(hasText("Nothing due today.")).assertExists()
    }
}
