package com.example.productivity.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.productivity.ProductivityApp
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The end-of-session alarm and the notification's buttons. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val timer = (context.applicationContext as ProductivityApp).container.pomodoroTimer
        when (intent.action) {
            ACTION_FINISH -> timer.checkFinished()
            ACTION_PAUSE -> timer.pause()
            ACTION_RESUME -> timer.start()
            ACTION_RESET -> timer.reset()
            ACTION_MARK_HABIT -> {
                val checkpointId = intent.getLongExtra(EXTRA_CHECKPOINT_ID, -1)
                val date = LocalDate.ofEpochDay(intent.getLongExtra(EXTRA_DATE, 0))
                TimerNotifications.cancelDone(context)
                val container = (context.applicationContext as ProductivityApp).container
                val pending = goAsync()
                container.appScope.launch {
                    try {
                        if (checkpointId >= 0) container.habitRepository.setTick(checkpointId, date, true)
                        withContext(Dispatchers.Main) { timer.clearHabitMark() }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_FINISH = "com.example.productivity.timer.FINISH"
        const val ACTION_PAUSE = "com.example.productivity.timer.PAUSE"
        const val ACTION_RESUME = "com.example.productivity.timer.RESUME"
        const val ACTION_RESET = "com.example.productivity.timer.RESET"
        const val ACTION_MARK_HABIT = "com.example.productivity.timer.MARK_HABIT"
        const val EXTRA_CHECKPOINT_ID = "checkpoint_id"
        const val EXTRA_DATE = "date"
    }
}
