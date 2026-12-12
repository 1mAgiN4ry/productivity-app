package com.example.productivity.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.productivity.ProductivityApp
import kotlinx.coroutines.launch

/** The next-alert alarm, and the notifications' "Mark done" button. */
class TaskAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ALERT -> runAsync(context) { onAlarm() }
            ACTION_MARK_DONE -> {
                val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                if (taskId >= 0) runAsync(context) { markDone(taskId) }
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
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> runAsync(context) { onAlarm() }
        }
    }
}

/** Runs [work] on the app's scope, keeping the broadcast alive until it's finished. */
private fun BroadcastReceiver.runAsync(context: Context, work: suspend TaskNotifier.() -> Unit) {
    val container = (context.applicationContext as ProductivityApp).container
    val pending = goAsync()
    container.appScope.launch {
        try {
            container.taskNotifier.work()
        } finally {
            pending.finish()
        }
    }
}
