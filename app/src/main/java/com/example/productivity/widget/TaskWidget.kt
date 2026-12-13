package com.example.productivity.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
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
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.productivity.MainActivity
import com.example.productivity.ProductivityApp
import com.example.productivity.R
import com.example.productivity.data.tasks.TaskGraph
import com.example.productivity.data.tasks.TaskRepository
import com.example.productivity.data.tasks.TaskState
import com.example.productivity.ui.tasks.TaskFormat
import com.example.productivity.ui.theme.GruvBg0
import com.example.productivity.ui.theme.GruvFg0
import com.example.productivity.ui.theme.GruvFg3
import com.example.productivity.ui.theme.GruvFg4
import com.example.productivity.ui.theme.GruvRed
import com.example.productivity.ui.theme.GruvYellow
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A task as the widget shows it. [done] while it shows being ticked, just before it drops off. */
internal data class DueTask(
    val id: Long,
    val title: String,
    val due: LocalDate,
    val waiting: Boolean,
    val group: String?,
    val createdAt: Instant = Instant.EPOCH,
    val done: Boolean = false,
)

private val listOrder = compareBy<DueTask>({ it.due }, { it.createdAt })

/** The widget's list: open and waiting tasks due today or earlier, not blocked; the oldest due first. */
internal fun TaskGraph.dueBy(today: LocalDate): List<DueTask> =
    tasks.asSequence()
        .filter { it.state.isActive && it.dueDate?.isAfter(today) == false }
        .map { statusOf(it, today) }
        .filter { !it.isBlocked }
        .map { status ->
            val task = status.task
            DueTask(task.id, task.title, task.dueDate!!, task.state == TaskState.Waiting, task.groupId?.let { group(it)?.title }, task.createdAt)
        }
        .sortedWith(listOrder)
        .toList()

/** [due] with the tasks [justDone] back in their places, shown ticked. */
internal fun withJustDone(due: List<DueTask>, justDone: Collection<DueTask>): List<DueTask> {
    val ids = justDone.mapTo(mutableSetOf()) { it.id }
    return (due.filter { it.id !in ids } + justDone.map { it.copy(done = true) }).sortedWith(listOrder)
}

/**
 * Tasks ticked on the widget in the last moment: already done, but still shown, ticked, so the
 * tick can be seen before they drop off. Widgets can't animate; this is the next best thing.
 */
private val justDone = MutableStateFlow<Map<Long, DueTask>>(emptyMap())

/** How long a ticked task stays on the widget. */
private const val TICKED_SHOWN_MILLIS = 700L

/** The widget's state: [today] and what's due by then. */
internal data class DueTasks(val today: LocalDate, val tasks: List<DueTask>)

private fun TaskRepository.dueTasks(): Flow<DueTasks> =
    combine(graph, today, justDone) { graph, today, done -> DueTasks(today, withJustDone(graph.dueBy(today), done.values)) }

/**
 * Tasks due today and overdue, on the home screen. The rounded square marks one done (it shows
 * ticked for a moment, then drops off), ▶ starts a Pomodoro on it, its title opens it, + opens
 * the New sheet, and the header opens the Task List.
 */
class TaskWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val tasks = repo(context).dueTasks()
        val initial = tasks.first()
        provideContent {
            val due by tasks.collectAsState(initial)
            TaskWidgetContent(context, due)
        }
    }

    companion object {
        /** Keeps placed widgets current while the app runs. Cheap when none are placed. */
        fun keepUpdated(context: Context, repo: TaskRepository, scope: CoroutineScope) {
            scope.launch {
                repo.dueTasks().distinctUntilChanged().drop(1).collect {
                    val placed = GlanceAppWidgetManager(context).getGlanceIds(TaskWidget::class.java)
                    if (placed.isNotEmpty()) TaskWidget().updateAll(context)
                }
            }
            scope.launch {
                // The alarm may have been lost (e.g. the app was force-stopped). And after an app
                // update the home screen shows placed widgets as loading until they're redrawn.
                val placed = GlanceAppWidgetManager(context).getGlanceIds(TaskWidget::class.java)
                if (placed.isNotEmpty()) {
                    NewDayAlarm.schedule(context, TaskWidgetReceiver::class.java)
                    TaskWidget().updateAll(context)
                }
            }
        }
    }
}

class TaskWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TaskWidget()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NewDayAlarm.ACTION) return super.onReceive(context, intent)
        val pending = goAsync()
        (context.applicationContext as ProductivityApp).container.appScope.launch {
            try {
                TaskWidget().updateAll(context)
                NewDayAlarm.schedule(context, TaskWidgetReceiver::class.java)
            } finally {
                pending.finish()
            }
        }
    }

    /** Also sent after a reboot, so the alarm survives one. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        NewDayAlarm.schedule(context, TaskWidgetReceiver::class.java)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        NewDayAlarm.cancel(context, TaskWidgetReceiver::class.java)
    }
}

/**
 * Marks a task done, unless it's no longer open or waiting. It's saved at once; the widget shows
 * it ticked for a moment and then drops it.
 */
class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val taskId = parameters[TaskIdKey] ?: return
        val repo = repo(context)
        if (repo.getTask(taskId)?.state?.isActive != true) return
        val shown = repo.dueTasks().first().tasks.find { it.id == taskId }
        if (shown != null) justDone.update { it + (taskId to shown) }
        repo.setState(taskId, TaskState.Done)
        TaskWidget().update(context, glanceId)
        if (shown != null) {
            delay(TICKED_SHOWN_MILLIS)
            justDone.update { it - taskId }
            TaskWidget().update(context, glanceId)
        }
    }
}

private val TaskIdKey = ActionParameters.Key<Long>("task_id")

private fun repo(context: Context) = (context.applicationContext as ProductivityApp).container.taskRepository

private fun color(color: Color) = ColorProvider(color)

@Composable
internal fun TaskWidgetContent(context: Context, due: DueTasks) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GruvBg0)
            .cornerRadius(24.dp)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = GlanceModifier
                    .defaultWeight()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .clickable(actionStartActivity(openApp(context).putExtra(MainActivity.EXTRA_OPEN_TASKS, true))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Tasks",
                    style = TextStyle(color = color(GruvFg0), fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    modifier = GlanceModifier.defaultWeight(),
                )
                val left = due.tasks.count { !it.done }
                if (left > 0) {
                    Text("$left due", style = TextStyle(color = color(GruvFg3), fontSize = 14.sp))
                }
            }
            Image(
                provider = ImageProvider(R.drawable.widget_plus),
                contentDescription = null,
                modifier = GlanceModifier
                    .size(36.dp)
                    .padding(8.dp)
                    .clickable(actionStartActivity(openApp(context).putExtra(MainActivity.EXTRA_NEW_TASK, true)))
                    .semantics { contentDescription = "New task" },
            )
        }
        if (due.tasks.isEmpty()) {
            Text(
                "Nothing due today.",
                style = TextStyle(color = color(GruvFg3), fontSize = 14.sp),
                modifier = GlanceModifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        } else {
            LazyColumn {
                items(due.tasks, itemId = { it.id }) { task -> TaskItem(context, task, due.today) }
            }
        }
    }
}

@Composable
private fun TaskItem(context: Context, task: DueTask, today: LocalDate) {
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        // The habit widget's rounded square. Ticked only for the moment before the task drops off.
        val tick = GlanceModifier.size(44.dp).padding(11.dp)
        Image(
            provider = ImageProvider(if (task.done) R.drawable.widget_tick_on else R.drawable.widget_tick_off),
            contentDescription = null,
            modifier = if (task.done) {
                tick.semantics { contentDescription = "${task.title}, done" }
            } else {
                tick
                    .clickable(actionRunCallback<CompleteTaskAction>(actionParametersOf(TaskIdKey to task.id)))
                    .semantics { contentDescription = "Mark ${task.title} done" }
            },
        )
        Column(
            GlanceModifier
                .defaultWeight()
                .padding(start = 4.dp, end = 4.dp)
                .clickable(actionStartActivity(openApp(context).putExtra(MainActivity.EXTRA_OPEN_TASK, task.id))),
        ) {
            Text(
                task.title,
                style = TextStyle(
                    color = color(if (task.done) GruvFg4 else GruvFg0),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                ),
                maxLines = 1,
            )
            val overdue = task.due.isBefore(today)
            val detail = listOfNotNull(
                if (overdue) "Overdue · ${TaskFormat.date(task.due, today)}" else "Due today",
                "Waiting".takeIf { task.waiting },
                task.group,
            ).joinToString(" · ")
            val detailColor = when {
                task.done -> GruvFg4
                overdue -> GruvRed
                else -> GruvYellow
            }
            Text(detail, style = TextStyle(color = color(detailColor), fontSize = 12.sp), maxLines = 1)
        }
        Box(
            modifier = if (task.done) {
                GlanceModifier.size(44.dp)
            } else {
                GlanceModifier
                    .size(44.dp)
                    .clickable(actionStartActivity(openApp(context).putExtra(MainActivity.EXTRA_START_POMODORO_TASK, task.id)))
                    .semantics { contentDescription = "Start a Pomodoro on ${task.title}" }
            },
            contentAlignment = Alignment.Center,
        ) {
            if (!task.done) Image(ImageProvider(R.drawable.widget_play), contentDescription = null, modifier = GlanceModifier.size(18.dp))
        }
    }
}

private fun openApp(context: Context) = Intent(context, MainActivity::class.java)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
