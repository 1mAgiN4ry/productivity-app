package com.example.productivity.widget

import android.content.Context
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescriptionEqualTo
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.productivity.timer.PomodoroTask
import com.example.productivity.timer.TimerView
import com.example.productivity.ui.screens.PomodoroMode
import com.example.productivity.ui.screens.PomodoroState
import com.example.productivity.ui.screens.TimerStatus
import org.junit.Test
import org.junit.runner.RunWith

/** What the Pomodoro widget shows, rendered without placing it on a home screen. */
@RunWith(AndroidJUnit4::class)
class PomodoroWidgetTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aReadyTimerOffersStartAndNoReset() = runGlanceAppWidgetUnitTest {
        val timer = TimerView(PomodoroState(), PomodoroTask(), endsAt = 0)
        provideComposable { PomodoroWidgetContent(context, PomodoroWidgetState(timer, sessionsPerCycle = 4)) }

        onNode(hasText("Focus")).assertExists()
        onNode(hasText("25:00")).assertExists()
        onNode(hasText("Start")).assertExists()
        onNode(hasText("Reset")).assertDoesNotExist()
        onNode(hasContentDescriptionEqualTo("Session 1 of 4")).assertExists()
    }

    @Test
    fun aPausedTimerShowsWhatsLeftItsTaskAndReset() = runGlanceAppWidgetUnitTest {
        val state = PomodoroState(PomodoroMode.ShortBreak, session = 2, status = TimerStatus.Paused, remainingMillis = 61_000)
        val timer = TimerView(state, PomodoroTask("Essay", taskId = 7), endsAt = 0)
        provideComposable { PomodoroWidgetContent(context, PomodoroWidgetState(timer, sessionsPerCycle = 3)) }

        onNode(hasText("Short break")).assertExists()
        onNode(hasText("1:01")).assertExists()
        onNode(hasText("Essay")).assertExists()
        onNode(hasText("Resume")).assertExists()
        onNode(hasText("Reset")).assertExists()
        onNode(hasContentDescriptionEqualTo("Session 2 of 3")).assertExists()
    }
}
