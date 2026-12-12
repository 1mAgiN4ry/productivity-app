package com.example.productivity.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.productivity.AppContainer
import com.example.productivity.ProductivityApp
import java.time.LocalDate
import kotlinx.coroutines.launch

/** The next task alert's alarm, and the notifications' "Mark done" button. */
class TaskAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ALERT -> runAsync(context) { taskNotifier.onAlarm() }
            ACTION_MARK_DONE -> {
                val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                if (taskId >= 0) runAsync(context) { taskNotifier.markDone(taskId) }
            }
        }
    }

    companion object {
        const val ACTION_ALERT = "com.example.productivity.alerts.ALERT"
        const val ACTION_MARK_DONE = "com.example.productivity.alerts.MARK_DONE"
        const val EXTRA_TASK_ID = "task_id"
    }
}

/**
 * After a reboot (which clears alarms) or an app update: starting the app is what matters, since
 * that restores the timer and re-checks task alerts; this just makes sure it starts.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> runAsync(context) {
                taskNotifier.onAlarm()
                habitNotifier.onAlarm()
            }
        }
    }
}

/** The next habit reminder's alarm, and the notifications' "Done" and "Skip" buttons. */
class HabitAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val habitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
        val checkpointId = intent.getLongExtra(EXTRA_CHECKPOINT_ID, -1L)
        val date = intent.getLongExtra(EXTRA_DATE, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let(LocalDate::ofEpochDay)
        when (intent.action) {
            ACTION_ALERT -> runAsync(context) { habitNotifier.onAlarm() }
            ACTION_DONE -> if (checkpointId >= 0 && date != null) runAsync(context) { habitNotifier.markDone(checkpointId, date) }
            ACTION_SKIP -> if (habitId >= 0 && date != null) runAsync(context) { habitNotifier.skip(habitId, date) }
        }
    }

    companion object {
        const val ACTION_ALERT = "com.example.productivity.alerts.HABIT_ALERT"
        const val ACTION_DONE = "com.example.productivity.alerts.HABIT_DONE"
        const val ACTION_SKIP = "com.example.productivity.alerts.HABIT_SKIP"
        const val EXTRA_HABIT_ID = "habit_id"
        const val EXTRA_CHECKPOINT_ID = "checkpoint_id"
        const val EXTRA_DATE = "date"
    }
}

/** Runs [work] on the app's scope, keeping the broadcast alive until it's finished. */
private fun BroadcastReceiver.runAsync(context: Context, work: suspend AppContainer.() -> Unit) {
    val container = (context.applicationContext as ProductivityApp).container
    val pending = goAsync()
    container.appScope.launch {
        try {
            container.work()
        } finally {
            pending.finish()
        }
    }
}
