package com.example.productivity.alerts

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.example.productivity.MainActivity
import com.example.productivity.R
import com.example.productivity.data.tasks.TaskAlert
import com.example.productivity.data.tasks.TaskEntity
import com.example.productivity.data.tasks.TaskRepository
import com.example.productivity.data.tasks.TaskState
import com.example.productivity.data.tasks.alertsDue
import com.example.productivity.data.tasks.nextAlertTime
import com.example.productivity.timer.TimerNotifications
import com.example.productivity.ui.tasks.TaskFormat
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Posts task reminders and check-backs when they fall due.
 *
 * One exact alarm is kept set for the next alert. Each check posts everything due since the
 * previous check (saved, so nothing fires twice, even across process death), then sets the
 * alarm for the next one. Checks run on that alarm, at startup (including after a reboot, which
 * clears alarms), on any task change, and when the clock or time zone changes.
 */
class TaskNotifier(
    private val context: Context,
    private val repo: TaskRepository,
    private val dateChanges: Flow<Unit>,
    private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("task_alerts", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val mutex = Mutex()

    fun start() {
        scope.launch {
            var first = true
            repo.graph.map { it.tasks }.distinctUntilChanged().collect { tasks ->
                // At startup, catch up on what was missed while the app wasn't running. After an
                // edit, only fire what's just due: a reminder set for an hour ago shouldn't go off.
                check(tasks, lookback = if (first) MISSED_LIMIT else EDIT_GRACE)
                first = false
            }
        }
        scope.launch { dateChanges.collect { check(repo.allTasks(), MISSED_LIMIT) } }
    }

    /** From the alarm, or after a reboot. */
    suspend fun onAlarm() = check(repo.allTasks(), MISSED_LIMIT)

    private suspend fun check(tasks: List<TaskEntity>, lookback: Duration) = mutex.withLock {
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val last = prefs.getLong(LAST_CHECK, -1).takeIf { it >= 0 }?.let(Instant::ofEpochMilli) ?: now
        // The first check ever (last == now) fires nothing old. If the clock went back, don't
        // re-fire what already went off.
        val since = maxOf(minOf(last, now), now.minus(lookback))
        val byId = tasks.associateBy { it.id }
        for (alert in alertsDue(tasks, since, now, zone)) {
            byId[alert.taskId]?.let { post(alert, it) }
        }
        prefs.edit(commit = true) { putLong(LAST_CHECK, now.toEpochMilli()) }
        schedule(nextAlertTime(tasks, now, zone))
        cancelStale(byId)
    }

    private fun post(alert: TaskAlert, task: TaskEntity) {
        if (!TimerNotifications.canPost(context)) return
        val today = LocalDate.now()
        val text = when (alert.kind) {
            TaskAlert.Kind.Reminder -> when (val due = task.dueDate) {
                null -> null
                today -> "Due today"
                today.plusDays(1) -> "Due tomorrow"
                else -> "Due ${TaskFormat.date(due, today)}"
            }
            TaskAlert.Kind.CheckBack -> "Time to check back · waiting on ${task.waitingNote.orEmpty()}"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_task_alert)
            .setContentTitle(task.title)
            .setContentText(text)
            .setContentIntent(openTask(task.id))
            .addAction(0, "Mark done", markDoneIntent(task.id))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setWhen(alert.at.toEpochMilli())
            .setShowWhen(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(tagOf(alert.kind), task.id.toInt(), notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post.
        }
    }

    /** The notification's "Mark done" button: finishes the task without opening the app. */
    suspend fun markDone(taskId: Long) {
        val task = repo.getTask(taskId)
        if (task != null && task.state.isActive) repo.setState(taskId, TaskState.Done)
        // Straight away; the next check would also clear it, as the task is no longer active.
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(TAG_REMINDER, taskId.toInt())
        manager.cancel(TAG_CHECK_BACK, taskId.toInt())
    }

    /** Takes down notifications for tasks since finished, deleted, or no longer waiting. */
    private fun cancelStale(tasks: Map<Long, TaskEntity>) {
        val manager = context.getSystemService(NotificationManager::class.java)
        for (shown in manager.activeNotifications) {
            if (shown.tag != TAG_REMINDER && shown.tag != TAG_CHECK_BACK) continue
            val task = tasks[shown.id.toLong()]
            val stale = task == null || !task.state.isActive ||
                (shown.tag == TAG_CHECK_BACK && task.state != TaskState.Waiting)
            if (stale) manager.cancel(shown.tag, shown.id)
        }
    }

    private fun schedule(next: Instant?) {
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, TaskAlertReceiver::class.java).setAction(TaskAlertReceiver.ACTION_ALERT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        when {
            next == null -> alarms.cancel(intent)
            Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms() ->
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), intent)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), intent)
        }
    }

    private fun openTask(taskId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_TASK, taskId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // One per task, so each notification opens its own task.
        return PendingIntent.getActivity(context, taskId.toInt(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun markDoneIntent(taskId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        taskId.toInt(),
        Intent(context, TaskAlertReceiver::class.java)
            .setAction(TaskAlertReceiver.ACTION_MARK_DONE)
            .putExtra(TaskAlertReceiver.EXTRA_TASK_ID, taskId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun tagOf(kind: TaskAlert.Kind) = when (kind) {
        TaskAlert.Kind.Reminder -> TAG_REMINDER
        TaskAlert.Kind.CheckBack -> TAG_CHECK_BACK
    }

    companion object {
        private const val CHANNEL = "task_alerts"
        private const val TAG_REMINDER = "task_reminder"
        private const val TAG_CHECK_BACK = "task_check_back"
        private const val LAST_CHECK = "last_check"

        /** Alerts missed while the app wasn't running are still shown if at most this late. */
        private val MISSED_LIMIT: Duration = Duration.ofHours(24)

        /** After an edit, an alert this recently due still fires (e.g. set for 09:00 at 09:02). */
        private val EDIT_GRACE: Duration = Duration.ofMinutes(5)

        fun createChannel(context: Context) {
            NotificationManagerCompat.from(context).createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName("Task reminders")
                    .setDescription("Reminders before a task is due, and check-back dates for waiting tasks")
                    .build()
            )
        }
    }
}
