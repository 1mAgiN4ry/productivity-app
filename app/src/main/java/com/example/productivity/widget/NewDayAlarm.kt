package com.example.productivity.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.ZonedDateTime

/**
 * Wakes a widget's receiver just after midnight with [ACTION], so it shows the new day even when
 * the app isn't running. The receiver updates its widget and sets the next one.
 */
internal object NewDayAlarm {
    const val ACTION = "com.example.productivity.widget.NEW_DAY"

    fun schedule(context: Context, receiver: Class<out BroadcastReceiver>, now: ZonedDateTime = ZonedDateTime.now()) {
        val next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).plusSeconds(5).toInstant().toEpochMilli()
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = intent(context, receiver)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, intent)
        }
    }

    fun cancel(context: Context, receiver: Class<out BroadcastReceiver>) {
        context.getSystemService(AlarmManager::class.java).cancel(intent(context, receiver))
    }

    /** One per receiver: the explicit component keeps the habit and task alarms apart. */
    private fun intent(context: Context, receiver: Class<out BroadcastReceiver>): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, receiver).setAction(ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
