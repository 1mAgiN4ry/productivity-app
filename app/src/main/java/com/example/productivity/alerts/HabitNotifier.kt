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
import com.example.productivity.data.habits.HabitAlert
import com.example.productivity.data.habits.HabitEntity
import com.example.productivity.data.habits.HabitHistory
import com.example.productivity.data.habits.HabitRepository
import com.example.productivity.data.habits.Schedule
import com.example.productivity.data.habits.StreakUnit
import com.example.productivity.data.habits.habitAlertsDue
import com.example.productivity.data.habits.nextHabitAlertTime
import com.example.productivity.data.habits.wantsReminder
import com.example.productivity.timer.TimerNotifications
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Posts habit checkpoint reminders, as [TaskNotifier] does for tasks: one exact alarm for the next
 * reminder, and a check (posting what's due since the last) on that alarm, at startup, on any habit
 * change, and when the date, clock or time zone changes. A reminder stays quiet when its habit
 * isn't due, is skipped, or is already done; a missed one is posted later the same day only.
 */
class HabitNotifier(
    private val context: Context,
    private val repo: HabitRepository,
    private val dateChanges: Flow<Unit>,
    private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("habit_alerts", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val mutex = Mutex()

    fun start() {
        scope.launch {
            var first = true
            repo.histories.distinctUntilChanged().collect { habits ->
                // At startup, catch up on today's missed reminders. After an edit, only fire
                // what's just due: setting 08:00 at 10:00 shouldn't go off at once.
                check(habits, lookback = if (first) MISSED_LIMIT else EDIT_GRACE)
                first = false
            }
        }
        scope.launch { dateChanges.collect { check(repo.histories.first(), MISSED_LIMIT) } }
    }

    /** From the alarm, or after a reboot. */
    suspend fun onAlarm() = check(repo.histories.first(), MISSED_LIMIT)

    private suspend fun check(habits: List<Pair<HabitEntity, HabitHistory>>, lookback: Duration) = mutex.withLock {
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val last = prefs.getLong(LAST_CHECK, -1).takeIf { it >= 0 }?.let(Instant::ofEpochMilli) ?: now
        val since = maxOf(minOf(last, now), now.minus(lookback))
        val byId = habits.associateBy { it.first.id }
        for (alert in habitAlertsDue(habits, since, now, zone)) {
            byId[alert.habitId]?.let { (habit, history) -> post(alert, habit, history) }
        }
        prefs.edit(commit = true) { putLong(LAST_CHECK, now.toEpochMilli()) }
        schedule(nextHabitAlertTime(habits, now, zone))
        cancelStale(habits, now.atZone(zone).toLocalDate(), zone)
    }

    private fun post(alert: HabitAlert, habit: HabitEntity, history: HabitHistory) {
        if (!TimerNotifications.canPost(context)) return
        val checkpoints = history.checkpointsOn(alert.date)
        val checkpoint = checkpoints.find { it.id == alert.checkpointId } ?: return
        val streak = history.currentStreak(alert.date).takeIf { it > 0 }?.let {
            if (history.setupOn(alert.date).schedule.unit == StreakUnit.Weeks) "$it-week streak" else "$it-day streak"
        }
        val text = listOfNotNull(checkpoint.title.takeIf { checkpoints.size > 1 }, streak).joinToString(" · ")
        val weekly = history.setupOn(alert.date).schedule is Schedule.PerWeek
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_task_alert)
            .setContentTitle(habit.title)
            .apply { if (text.isNotEmpty()) setContentText(text) }
            .setContentIntent(openHabit(habit.id))
            .addAction(0, "Done", actionIntent(HabitAlertReceiver.ACTION_DONE, alert))
            .addAction(0, if (weekly) "Skip this week" else "Skip today", actionIntent(HabitAlertReceiver.ACTION_SKIP, alert))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setWhen(alert.at.toEpochMilli())
            .setShowWhen(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(TAG, checkpoint.id.toInt(), notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the post.
        }
    }

    /** The notification's "Done": ticks the checkpoint without opening the app. */
    suspend fun markDone(checkpointId: Long, date: LocalDate) {
        repo.setTick(checkpointId, date, true)
        NotificationManagerCompat.from(context).cancel(TAG, checkpointId.toInt())
    }

    /** The notification's "Skip": sets the day (or week) aside, and takes down the habit's other reminders. */
    suspend fun skip(habitId: Long, date: LocalDate) {
        repo.setSkip(habitId, date, true)
        val manager = NotificationManagerCompat.from(context)
        for (checkpoint in repo.checkpoints(habitId)) manager.cancel(TAG, checkpoint.id.toInt())
    }

    /** Takes down reminders no longer wanted: ticked, done, skipped, deleted, or from an earlier day. */
    private fun cancelStale(habits: List<Pair<HabitEntity, HabitHistory>>, today: LocalDate, zone: ZoneId) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val checkpoints = habits.flatMap { (_, history) -> history.checkpoints.map { it.id to (it to history) } }.toMap()
        for (shown in manager.activeNotifications) {
            if (shown.tag != TAG) continue
            val entry = checkpoints[shown.id.toLong()]
            if (entry == null) {
                manager.cancel(TAG, shown.id)
                continue
            }
            val (checkpoint, history) = entry
            val postedOn = Instant.ofEpochMilli(shown.notification.`when`).atZone(zone).toLocalDate()
            if (postedOn != today || !history.wantsReminder(checkpoint, today)) manager.cancel(TAG, shown.id)
        }
    }

    private fun schedule(next: Instant?) {
        val intent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, HabitAlertReceiver::class.java).setAction(HabitAlertReceiver.ACTION_ALERT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        when {
            next == null -> alarms.cancel(intent)
            Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms() ->
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), intent)
            else -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toEpochMilli(), intent)
        }
    }

    private fun openHabit(habitId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_HABIT, habitId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            // Apart from tasks' request codes, so each notification opens its own habit.
            OPEN_REQUEST_BASE + habitId.toInt(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun actionIntent(action: String, alert: HabitAlert): PendingIntent = PendingIntent.getBroadcast(
        context,
        alert.checkpointId.toInt(),
        Intent(context, HabitAlertReceiver::class.java)
            .setAction(action)
            .putExtra(HabitAlertReceiver.EXTRA_HABIT_ID, alert.habitId)
            .putExtra(HabitAlertReceiver.EXTRA_CHECKPOINT_ID, alert.checkpointId)
            .putExtra(HabitAlertReceiver.EXTRA_DATE, alert.date.toEpochDay()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val CHANNEL = "habit_reminders"
        private const val TAG = "habit_reminder"
        private const val LAST_CHECK = "last_check"
        private const val OPEN_REQUEST_BASE = 1 shl 30

        /** How far back a check looks at startup; [habitAlertsDue] then keeps only today's. */
        private val MISSED_LIMIT: Duration = Duration.ofHours(24)

        /** After an edit, a reminder this recently due still goes off (e.g. set for 08:00 at 08:02). */
        private val EDIT_GRACE: Duration = Duration.ofMinutes(5)

        fun createChannel(context: Context) {
            NotificationManagerCompat.from(context).createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName("Habit reminders")
                    .setDescription("Reminders for habit checkpoints on the days they're due")
                    .build()
            )
        }
    }
}
