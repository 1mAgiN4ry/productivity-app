package com.example.productivity.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.productivity.ProductivityApp
import kotlinx.coroutines.launch

/** The next-alert alarm. */
class TaskAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = checkNow(context)

    companion object {
        const val ACTION_ALERT = "com.example.productivity.alerts.ALERT"
    }
}

/**
 * After a reboot (which clears alarms) or an app update: starting the app is what matters, since
 * that restores the timer and re-checks task alerts; this just makes sure it starts.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> checkNow(context)
        }
    }
}

private fun BroadcastReceiver.checkNow(context: Context) {
    val container = (context.applicationContext as ProductivityApp).container
    val pending = goAsync()
    container.appScope.launch {
        try {
            container.taskNotifier.onAlarm()
        } finally {
            pending.finish()
        }
    }
}
