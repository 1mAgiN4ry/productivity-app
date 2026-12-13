package com.example.productivity.ui.screens

import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.example.productivity.timer.TimerNotifications

/** What Android lets the app do, for the Settings screen's warnings, and the system pages that change it. */
internal object SystemSettings {

    /** Allowed to post notifications at all (the permission, and not blocked for the whole app). */
    fun notificationsAllowed(context: Context): Boolean = TimerNotifications.canPost(context)

    /** A channel the user hasn't turned off. Before channels (Android 7), the app-wide switch. */
    fun channelOn(context: Context, channelId: String): Boolean {
        if (Build.VERSION.SDK_INT < 26) return true
        val channel = NotificationManagerCompat.from(context).getNotificationChannelCompat(channelId) ?: return true
        return channel.importance != NotificationManagerCompat.IMPORTANCE_NONE
    }

    /** Alarms ring on the minute. Without this they still go off, but may be several minutes late. */
    fun exactAlarmsAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun openAppNotifications(context: Context) = open(
        context,
        if (Build.VERSION.SDK_INT >= 26) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            appDetails(context)
        },
    )

    fun openChannel(context: Context, channelId: String) {
        if (Build.VERSION.SDK_INT < 26) return openAppNotifications(context)
        open(
            context,
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, channelId),
        )
    }

    fun openExactAlarms(context: Context) {
        if (Build.VERSION.SDK_INT < 31) return
        open(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
    }

    private fun appDetails(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    /** Some phones lack a page; the app's details page is the fallback that always exists. */
    private fun open(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            context.startActivity(appDetails(context))
        }
    }
}
