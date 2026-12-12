package com.example.productivity.timer

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.snapshotFlow
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.productivity.ProductivityApp
import com.example.productivity.ui.screens.TimerStatus
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Runs while a session is running or paused. Its notification shows the countdown, and being a
 * foreground service keeps Android from killing the app mid-session. It follows the timer and
 * stops itself once the timer is back to ready.
 */
class TimerService : Service() {

    private val scope = MainScope()
    private val timer get() = (application as ProductivityApp).container.pomodoroTimer

    override fun onCreate() {
        super.onCreate()
        active = true
        scope.launch {
            snapshotFlow { TimerNotifications.content(timer) }.collect { content ->
                if (content.status == TimerStatus.Ready) {
                    ServiceCompat.stopForeground(this@TimerService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    TimerNotifications.updateOngoing(this@TimerService, TimerNotifications.ongoing(this@TimerService, content))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Required after every startForegroundService(), even if the timer has since gone back to
        // ready; the collector above then stops the service straight away.
        ServiceCompat.startForeground(
            this,
            TimerNotifications.ONGOING_ID,
            TimerNotifications.ongoing(this, TimerNotifications.content(timer)),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        return START_STICKY
    }

    override fun onDestroy() {
        active = false
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        /** Started (or starting) and not yet destroyed. */
        private var active = false

        fun ensureStarted(context: Context) {
            if (active) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, TimerService::class.java))
                active = true
            } catch (_: IllegalStateException) {
                // Not allowed from the background (Android 12+). Only happens when restoring after
                // the process was killed; the alarm still ends the session on time.
            }
        }
    }
}
