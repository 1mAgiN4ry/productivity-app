package com.example.productivity.timer

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.productivity.MainActivity
import com.example.productivity.R
import com.example.productivity.ui.screens.PomodoroMode
import com.example.productivity.ui.screens.PomodoroState
import com.example.productivity.ui.screens.TimerStatus
import com.example.productivity.ui.screens.formatTime

/** The timer's two notifications: the ongoing countdown and the "session over" alert. */
object TimerNotifications {
    const val ONGOING_ID = 1
    private const val DONE_ID = 2
    private const val CHANNEL_ONGOING = "timer_ongoing"
    private const val CHANNEL_DONE = "timer_done"

    fun createChannels(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            // Default importance so its icon shows in the status bar (low would file it under
            // "Silent" and hide it there), but without sound or vibration.
            NotificationChannelCompat.Builder(CHANNEL_ONGOING, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("Running timer")
                .setDescription("The countdown while a Pomodoro session is running or paused")
                .setSound(null, null)
                .setVibrationEnabled(false)
                .setShowBadge(false)
                .build()
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_DONE, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName("Session finished")
                .setDescription("Alerts you when a focus session or break ends")
                .build()
        )
    }

    /** What the ongoing notification shows. Deliberately leaves out the per-second countdown. */
    data class Content(
        val mode: PomodoroMode,
        val session: Int,
        val status: TimerStatus,
        val endsAt: Long,
        val pausedMillis: Long,
        val task: String,
        val sessionsPerCycle: Int,
    )

    fun content(timer: PomodoroTimer): Content {
        val running = timer.state.status == TimerStatus.Running
        return Content(
            mode = timer.state.mode,
            session = timer.state.session,
            status = timer.state.status,
            endsAt = if (running) timer.endsAt else 0,
            pausedMillis = if (running) 0 else timer.state.remainingMillis,
            task = timer.task.title,
            sessionsPerCycle = timer.settings.value.sessionsPerCycle,
        )
    }

    fun ongoing(context: Context, content: Content): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_timer)
            .setColor(content.mode.color.toArgb())
            .setContentTitle(
                if (content.task.isBlank()) content.mode.label else "${content.mode.label} · ${content.task}"
            )
            .setContentIntent(openApp(context))
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
        if (content.status == TimerStatus.Running) {
            // The system counts down by itself; no need to repost every second.
            val untilEnd = content.endsAt - SystemClock.elapsedRealtime()
            builder
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setShowWhen(true)
                .setWhen(System.currentTimeMillis() + untilEnd)
                .setContentText("Session ${content.session} of ${content.sessionsPerCycle}")
                .addAction(0, "Pause", action(context, TimerReceiver.ACTION_PAUSE))
        } else {
            val seconds = (content.pausedMillis + 999) / 1000
            builder
                .setShowWhen(false)
                .setContentText("Paused · ${formatTime(seconds)} left")
                .addAction(0, "Resume", action(context, TimerReceiver.ACTION_RESUME))
        }
        return builder.addAction(0, "Reset", action(context, TimerReceiver.ACTION_RESET)).build()
    }

    fun canPost(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showDone(context: Context, ended: PomodoroMode, next: PomodoroState, habitMark: HabitMark? = null) {
        val title = if (ended == PomodoroMode.Focus) "Focus session complete" else "Break's over"
        val text = when {
            habitMark != null -> "Mark “${habitMark.title}” done?"
            next.status == TimerStatus.Running && next.mode == PomodoroMode.Focus -> "Focus session ${next.session} has started"
            next.status == TimerStatus.Running -> "Your ${next.durationMinutes}-minute ${next.mode.label.lowercase()} has started"
            next.mode == PomodoroMode.Focus -> "Ready for focus session ${next.session}"
            else -> "Time for a ${next.durationMinutes}-minute ${next.mode.label.lowercase()}"
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_timer)
            .setColor(next.mode.color.toArgb())
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp(context))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH) // Heads-up before Android 8.
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
        if (habitMark != null) {
            val mark = Intent(context, TimerReceiver::class.java)
                .setAction(TimerReceiver.ACTION_MARK_HABIT)
                .putExtra(TimerReceiver.EXTRA_CHECKPOINT_ID, habitMark.checkpointId)
                .putExtra(TimerReceiver.EXTRA_DATE, habitMark.date.toEpochDay())
            val pending = PendingIntent.getBroadcast(
                context,
                TimerReceiver.ACTION_MARK_HABIT.hashCode(),
                mark,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(0, "Mark done", pending)
        }
        val notification = builder.build()
        if (canPost(context)) {
            try {
                NotificationManagerCompat.from(context).notify(DONE_ID, notification)
            } catch (_: SecurityException) {
                // Permission revoked between the check and the post.
            }
        }
    }

    fun cancelDone(context: Context) = NotificationManagerCompat.from(context).cancel(DONE_ID)

    fun updateOngoing(context: Context, notification: Notification) {
        if (!canPost(context)) return
        try {
            NotificationManagerCompat.from(context).notify(ONGOING_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    /**
     * Opens the app on the Pomodoro tab. CLEAR_TOP + SINGLE_TOP hand the intent to the running
     * activity (onNewIntent) instead of starting a second one.
     */
    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_POMODORO, true)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(context: Context, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            action.hashCode(),
            Intent(context, TimerReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
