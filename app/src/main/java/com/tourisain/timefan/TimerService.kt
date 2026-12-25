package com.tourisain.timefan

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

/**
 * Keeps a running pomodoro alive when the activity goes away and owns the
 * ongoing notification. The engine remains the source of truth.
 */
class TimerService : Service(), TimerEngine.Listener {
    private var foreground = false
    private var notificationKey = ""
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        TimerEngine.init(this)
        TimerNotifications.createChannels(this)
        TimerEngine.addListener(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> TimerEngine.pause()
            ACTION_RESET -> TimerEngine.reset()
        }
        updateForeground(force = true)
        return if (TimerEngine.state.isRunning) START_STICKY else START_NOT_STICKY
    }

    override fun onTimerStateChanged(state: TimerState) {
        updateForeground(force = false)
    }

    private fun updateForeground(force: Boolean) {
        val state = TimerEngine.state
        if (!state.isRunning) {
            if (foreground) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
                foreground = false
            }
            releaseWakeLock()
            notificationKey = ""
            stopSelf()
            return
        }

        acquireWakeLock()
        val key = "${state.mode.name}:${state.phase.name}:${state.displaySeconds}"
        if (!foreground) {
            val notification = TimerNotifications.buildRunning(this, state)
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(
                    TimerNotifications.RUNNING_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(TimerNotifications.RUNNING_ID, notification)
            }
            foreground = true
            notificationKey = key
        } else if (force || key != notificationKey) {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(
                TimerNotifications.RUNNING_ID,
                TimerNotifications.buildRunning(this, state),
            )
            notificationKey = key
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(PowerManager::class.java) ?: return
        val lock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "TimeFan:activeTimer",
        )
        lock.setReferenceCounted(false)
        runCatching { lock.acquire() }
        wakeLock = lock
    }

    private fun releaseWakeLock() {
        val lock = wakeLock ?: return
        runCatching { if (lock.isHeld) lock.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        TimerEngine.removeListener(this)
        releaseWakeLock()
        if (foreground) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_PAUSE = "com.tourisain.timefan.action.PAUSE"
        const val ACTION_RESET = "com.tourisain.timefan.action.RESET"

        fun start(context: Context) {
            val intent = Intent(context, TimerService::class.java).setAction("start")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}