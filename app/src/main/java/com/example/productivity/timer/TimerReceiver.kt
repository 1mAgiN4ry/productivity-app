package com.example.productivity.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.productivity.ProductivityApp

/** The end-of-session alarm and the notification's buttons. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val timer = (context.applicationContext as ProductivityApp).container.pomodoroTimer
        when (intent.action) {
            ACTION_FINISH -> timer.checkFinished()
            ACTION_PAUSE -> timer.pause()
            ACTION_RESUME -> timer.start()
            ACTION_RESET -> timer.reset()
        }
    }

    companion object {
        const val ACTION_FINISH = "com.example.productivity.timer.FINISH"
        const val ACTION_PAUSE = "com.example.productivity.timer.PAUSE"
        const val ACTION_RESUME = "com.example.productivity.timer.RESUME"
        const val ACTION_RESET = "com.example.productivity.timer.RESET"
    }
}
