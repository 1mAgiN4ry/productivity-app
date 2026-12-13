package com.example.productivity.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.productivity.MainActivity
import com.example.productivity.ProductivityApp
import com.example.productivity.R
import com.example.productivity.data.habits.HabitCheckpoint
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.habits.HabitStatus
import com.example.productivity.data.habits.Schedule
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvYellow
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Today's habits on the home screen, like the habit list: the squircles tick, the names open
 * the habit, the header opens the Habits tab. Habits not due today or skipped aren't shown.
 */
class HabitWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = repo(context)
        val initial = repo.habits.first().dueToday()
        provideContent {
            val habits by repo.habits.map { it.dueToday() }.collectAsState(initial)
            WidgetContent(context, habits)
        }
    }

    companion object {
        /** Keeps placed widgets current while the app runs. Cheap when none are placed. */
        fun keepUpdated(context: Context, repo: HabitRepository, scope: CoroutineScope) {
            scope.launch {
                repo.habits.map { it.dueToday() }.distinctUntilChanged().drop(1).collect {
                    val placed = GlanceAppWidgetManager(context).getGlanceIds(HabitWidget::class.java)
                    if (placed.isNotEmpty()) HabitWidget().updateAll(context)
                }
            }
            scope.launch {
                // Placed before this version, or the alarm was lost (e.g. the app was force-stopped).
                val placed = GlanceAppWidgetManager(context).getGlanceIds(HabitWidget::class.java)
                if (placed.isNotEmpty()) HabitWidgetReceiver.scheduleNewDay(context)
            }
        }
    }
}

class HabitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HabitWidget()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_NEW_DAY) return super.onReceive(context, intent)
        val pending = goAsync()
        (context.applicationContext as ProductivityApp).container.appScope.launch {
            try {
                HabitWidget().updateAll(context)
                scheduleNewDay(context)
            } finally {
                pending.finish()
            }
        }
    }

    /** Also sent after a reboot, so the alarm survives one. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        scheduleNewDay(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        context.getSystemService(AlarmManager::class.java).cancel(newDayIntent(context))
    }

    companion object {
        private const val ACTION_NEW_DAY = "com.example.productivity.widget.NEW_DAY"

        /**
         * Wakes the widget just after midnight, so it shows the new day's habits even when the
         * app isn't running. Each one sets the next.
         */
        fun scheduleNewDay(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
            val next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusSeconds(5).toInstant().toEpochMilli()
            val alarms = context.getSystemService(AlarmManager::class.java)
            val intent = newDayIntent(context)
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent)
            }
        }

        private fun newDayIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, HabitWidgetReceiver::class.java).setAction(ACTION_NEW_DAY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/** Ticks or unticks a checkpoint for today. */
class TickHabitAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val checkpointId = parameters[CheckpointKey] ?: return
        val done = parameters[DoneKey] ?: return
        val repo = repo(context)
        repo.setTick(checkpointId, repo.today.first(), done)
        HabitWidget().update(context, glanceId)
    }
}

private val CheckpointKey = ActionParameters.Key<Long>("checkpoint_id")
private val DoneKey = ActionParameters.Key<Boolean>("done")

private fun repo(context: Context) = (context.applicationContext as ProductivityApp).container.habitRepository

internal fun List<HabitStatus>.dueToday() = filter { it.isDue && !it.skipped }

private fun color(color: Color) = ColorProvider(color)

@Composable
internal fun WidgetContent(context: Context, habits: List<HabitStatus>) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GruvBg0)
            .cornerRadius(24.dp)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .clickable(actionStartActivity(openApp(context))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Habits",
                style = TextStyle(color = color(GruvFg0), fontSize = 18.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight(),
            )
            if (habits.isNotEmpty()) {
                Text(
                    "${habits.count { it.doneToday }}/${habits.size}",
                    style = TextStyle(color = color(if (habits.all { it.doneToday }) GruvYellow else GruvFg3), fontSize = 14.sp),
                )
            }
        }
        if (habits.isEmpty()) {
            Text(
                "Nothing due today.",
                style = TextStyle(color = color(GruvFg3), fontSize = 14.sp),
                modifier = GlanceModifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        } else {
            LazyColumn {
                items(habits, itemId = { it.habit.id }) { status -> HabitItem(context, status) }
            }
        }
    }
}

@Composable
private fun HabitItem(context: Context, status: HabitStatus) {
    val open = actionStartActivity(openApp(context).putExtra(MainActivity.EXTRA_OPEN_HABIT, status.habit.id))
    val single = status.checkpoints.singleOrNull()
    Column(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(GlanceModifier.size(44.dp), contentAlignment = Alignment.Center) {
                if (single != null) {
                    Tick(single, status, label = status.habit.title)
                } else {
                    Text(
                        "${status.tickedToday.size}/${status.checkpoints.size}",
                        style = TextStyle(color = color(if (status.doneToday) GruvYellow else GruvFg3), fontSize = 13.sp),
                    )
                }
            }
            Column(GlanceModifier.defaultWeight().padding(start = 4.dp, end = 8.dp).clickable(open)) {
                Text(
                    status.habit.title,
                    style = TextStyle(color = color(GruvFg0), fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
                streakText(status)?.let {
                    Text(it, style = TextStyle(color = color(GruvYellow), fontSize = 12.sp), maxLines = 1)
                }
            }
        }
        if (single == null) {
            for (checkpoint in status.checkpoints) {
                Row(GlanceModifier.fillMaxWidth().padding(start = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                    val label = checkpoint.title ?: status.habit.title
                    Box(GlanceModifier.size(40.dp), contentAlignment = Alignment.Center) { Tick(checkpoint, status, label) }
                    Text(
                        label,
                        style = TextStyle(color = color(GruvFg0), fontSize = 14.sp),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight(),
                    )
                }
            }
        }
    }
}

/** A squircle that ticks [checkpoint] for today, or unticks it. */
@Composable
private fun Tick(checkpoint: HabitCheckpoint, status: HabitStatus, label: String) {
    val done = checkpoint.id in status.tickedToday
    Image(
        provider = ImageProvider(if (done) R.drawable.widget_tick_on else R.drawable.widget_tick_off),
        contentDescription = null,
        modifier = GlanceModifier
            .size(40.dp)
            .padding(9.dp)
            .clickable(actionRunCallback<TickHabitAction>(actionParametersOf(CheckpointKey to checkpoint.id, DoneKey to !done)))
            .semantics { contentDescription = "$label, ${if (done) "ticked" else "not ticked"}" },
    )
}

private fun streakText(status: HabitStatus): String? = when {
    status.streak == 0 -> null
    status.schedule is Schedule.PerWeek -> "${status.streak}-week streak"
    else -> "${status.streak}-day streak"
}

/** Opens the app on the Habits tab; [MainActivity.EXTRA_OPEN_HABIT] goes on to one habit. */
private fun openApp(context: Context) = Intent(context, MainActivity::class.java)
    .putExtra(MainActivity.EXTRA_OPEN_HABITS, true)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
