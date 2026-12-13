package com.example.productivity.timer

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import com.example.productivity.ui.screens.PomodoroMode
import com.example.productivity.ui.screens.PomodoroState
import com.example.productivity.ui.screens.TimerStatus

class AndroidTimerEffects(
    private val context: Context,
    /** Whether Settings wants the in-app chime. */
    private val chimeOn: () -> Boolean = { true },
) : TimerEffects {

    private val alarms = context.getSystemService(AlarmManager::class.java)

    override fun update(state: PomodoroState, endsAt: Long) {
        if (state.status == TimerStatus.Running) {
            scheduleAlarm(endsAt)
            TimerNotifications.cancelDone(context)
        } else {
            alarms.cancel(alarmIntent())
        }
        if (state.status != TimerStatus.Ready) TimerService.ensureStarted(context)
    }

    override fun finished(ended: PomodoroMode, next: PomodoroState, habitMark: HabitMark?) {
        // In the app, the chime is enough (the Pomodoro screen offers to tick a habit);
        // elsewhere, a notification says what just ended. Without notifications, the chime is
        // the only alert left, so it plays whatever Settings says.
        if (appVisible()) {
            if (chimeOn()) chime()
        } else if (!TimerNotifications.canPost(context)) {
            chime()
        } else {
            TimerNotifications.showDone(context, ended, next, habitMark)
        }
    }

    /**
     * Wakes the device when the session ends, even in Doze: without it the countdown coroutine
     * can sleep along with the CPU and the session would end late.
     */
    private fun scheduleAlarm(endsAt: Long) {
        val type = AlarmManager.ELAPSED_REALTIME_WAKEUP
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(type, endsAt, alarmIntent())
        } else {
            alarms.setAndAllowWhileIdle(type, endsAt, alarmIntent())
        }
    }

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, TimerReceiver::class.java).setAction(TimerReceiver.ACTION_FINISH),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun appVisible(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private fun chime() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
        RingtoneManager.getRingtone(context, uri)?.play()
    }
}
