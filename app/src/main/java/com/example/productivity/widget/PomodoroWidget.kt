package com.example.productivity.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.productivity.MainActivity
import com.example.productivity.ProductivityApp
import com.example.productivity.R
import com.example.productivity.timer.PomodoroTimer
import com.example.productivity.timer.TimerReceiver
import com.example.productivity.timer.TimerView
import com.example.productivity.ui.screens.TimerStatus
import com.example.productivity.ui.screens.formatTime
import com.example.productivity.ui.theme.PomodoroInk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the widget shows: the timer, and how many sessions make a cycle. */
internal data class PomodoroWidgetState(val timer: TimerView, val sessionsPerCycle: Int)

private fun PomodoroTimer.widgetState(): Flow<PomodoroWidgetState> =
    combine(published, settings) { timer, settings -> PomodoroWidgetState(timer, settings.sessionsPerCycle) }

/**
 * The Pomodoro timer on the home screen, in its mode's colour: the countdown, the task, the
 * session dots, and Start/Pause and Reset. The rest opens the Pomodoro screen.
 */
class PomodoroWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val states = timer(context).widgetState()
        val initial = states.first()
        provideContent {
            val state by states.collectAsState(initial)
            PomodoroWidgetContent(context, state)
        }
    }

    companion object {
        /** Keeps placed widgets in step with the timer while the app runs. Cheap when none are placed. */
        fun keepUpdated(context: Context, timer: PomodoroTimer, scope: CoroutineScope) {
            scope.launch {
                timer.widgetState().distinctUntilChanged().drop(1).collect {
                    val placed = GlanceAppWidgetManager(context).getGlanceIds(PomodoroWidget::class.java)
                    if (placed.isNotEmpty()) PomodoroWidget().updateAll(context)
                }
            }
            scope.launch {
                // After an app update the home screen shows placed widgets as loading until they're redrawn.
                val placed = GlanceAppWidgetManager(context).getGlanceIds(PomodoroWidget::class.java)
                if (placed.isNotEmpty()) PomodoroWidget().updateAll(context)
            }
        }
    }
}

class PomodoroWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PomodoroWidget()
}

private fun timer(context: Context) = (context.applicationContext as ProductivityApp).container.pomodoroTimer

@Composable
internal fun PomodoroWidgetContent(context: Context, widget: PomodoroWidgetState) {
    val state = widget.timer.state
    val ink = ColorProvider(PomodoroInk)
    val open = actionStartActivity(
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_POMODORO, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    )
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(state.mode.color)
            .cornerRadius(24.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clickable(open),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.mode.label,
                style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight(),
            )
            SessionDots(current = state.session, total = maxOf(widget.sessionsPerCycle, state.session))
        }
        Box(GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) {
            if (state.status == TimerStatus.Running) {
                Countdown(context, widget.timer.endsAt)
            } else {
                Text(
                    formatTime(state.remainingSeconds),
                    style = TextStyle(color = ink, fontSize = 44.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center),
                )
            }
        }
        val task = widget.timer.task.title
        if (task.isNotBlank()) {
            Text(
                task,
                style = TextStyle(color = ink, fontSize = 13.sp, textAlign = TextAlign.Center),
                maxLines = 1,
                modifier = GlanceModifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val running = state.status == TimerStatus.Running
            Box(
                modifier = GlanceModifier
                    .height(40.dp)
                    .width(104.dp)
                    .cornerRadius(20.dp)
                    .background(PomodoroInk)
                    .clickable(actionSendBroadcast(timerAction(context, if (running) TimerReceiver.ACTION_PAUSE else TimerReceiver.ACTION_RESUME))),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when (state.status) {
                        TimerStatus.Running -> "Pause"
                        TimerStatus.Paused -> "Resume"
                        TimerStatus.Ready -> "Start"
                    },
                    style = TextStyle(color = ColorProvider(state.mode.color), fontSize = 16.sp, fontWeight = FontWeight.Bold),
                )
            }
            if (state.status != TimerStatus.Ready) {
                Spacer(GlanceModifier.width(8.dp))
                Box(
                    modifier = GlanceModifier
                        .height(40.dp)
                        .padding(horizontal = 12.dp)
                        .clickable(actionSendBroadcast(timerAction(context, TimerReceiver.ACTION_RESET))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Reset", style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium))
                }
            }
        }
    }
}

/** One dot per focus session in the cycle, filled up to [current], like the Pomodoro screen's. */
@Composable
private fun SessionDots(current: Int, total: Int) {
    Row(
        modifier = GlanceModifier.semantics { contentDescription = "Session $current of $total" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (session in 1..total) {
            if (session > 1) Spacer(GlanceModifier.width(7.dp))
            Image(
                provider = ImageProvider(if (session <= current) R.drawable.widget_dot_on else R.drawable.widget_dot_off),
                contentDescription = null,
                modifier = GlanceModifier.size(12.dp),
            )
        }
    }
}

/**
 * A running countdown. RemoteViews' Chronometer ticks on the home screen by itself, so the widget
 * doesn't need redrawing every second. [endsAt] is on the elapsed-realtime clock, as it uses.
 */
@Composable
private fun Countdown(context: Context, endsAt: Long) {
    val views = RemoteViews(context.packageName, R.layout.pomodoro_widget_countdown).apply {
        setChronometer(R.id.countdown, endsAt, null, true)
        setChronometerCountDown(R.id.countdown, true)
    }
    AndroidRemoteViews(views, GlanceModifier.size(width = 200.dp, height = 56.dp))
}

private fun timerAction(context: Context, action: String) = Intent(context, TimerReceiver::class.java).setAction(action)
