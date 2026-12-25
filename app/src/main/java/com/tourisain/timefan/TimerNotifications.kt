package com.tourisain.timefan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import com.tourisain.timefan.ui.formatClock

object TimerNotifications {
    const val CHANNEL_RUNNING = "timefan_running"
    const val CHANNEL_DONE = "timefan_done_v2"
    const val CHANNEL_DONE_SILENT = "timefan_done_silent_v2"
    const val RUNNING_ID = 1001
    private const val DONE_ID = 1002

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val running = NotificationChannel(
            CHANNEL_RUNNING,
            "计时进行中",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "显示正在进行的专注或休息倒计时"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        val done = NotificationChannel(
            CHANNEL_DONE,
            "完成提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "一段专注或休息结束时的提醒"
            setShowBadge(true)
            val sound = completionSound(context)
            if (sound != null) {
                setSound(
                    sound,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            } else {
                setSound(null, null)
            }
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val doneSilent = NotificationChannel(
            CHANNEL_DONE_SILENT,
            "前台完成提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "应用在前台时由应用自身播放完成音效"
            setShowBadge(true)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannels(listOf(running, done, doneSilent))
    }

    fun notificationsEnabled(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            manager.areNotificationsEnabled()
        } else {
            true
        }
    }

    fun buildRunning(context: Context, state: TimerState): Notification {
        val title = when (state.mode) {
            TimerMode.FOCUS -> "专注中"
            TimerMode.SHORT_BREAK -> "短休息"
            TimerMode.LONG_BREAK -> "长休息"
        }
        val hint = if (state.mode == TimerMode.FOCUS) "保持专注，一次只做一件事" else "放松一下，让大脑呼吸"
        val builder = Notification.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(smallIcon(context))
            .setColor(accent(state.mode))
            .setContentTitle(title)
            .setContentText("${formatClock(state.displaySeconds)} · $hint")
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_pause,
                    "暂停",
                    serviceAction(context, TimerService.ACTION_PAUSE, 11),
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_revert,
                    "结束",
                    serviceAction(context, TimerService.ACTION_RESET, 12),
                ).build()
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    fun showCompletion(
        context: Context,
        completedMode: TimerMode,
        nextMode: TimerMode,
        autoStarted: Boolean,
        silent: Boolean,
    ) {
        val title = if (completedMode == TimerMode.FOCUS) "专注完成" else "休息结束"
        val text = when {
            completedMode == TimerMode.FOCUS && autoStarted -> "干得漂亮，${nextMode.modeLabel()}已自动开始"
            completedMode == TimerMode.FOCUS && nextMode == TimerMode.LONG_BREAK ->
                "干得漂亮，完成一轮，好好休息一下"
            completedMode == TimerMode.FOCUS -> "干得漂亮，休息一下吧"
            autoStarted -> "状态不错，下一轮专注已自动开始"
            else -> "准备好后，开始下一轮专注"
        }
        val notification = Notification.Builder(
            context,
            if (silent) CHANNEL_DONE_SILENT else CHANNEL_DONE,
        )
            .setSmallIcon(smallIcon(context))
            .setColor(accent(completedMode))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(DONE_ID, notification)
    }

    fun cancelCompletion(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(DONE_ID)
    }

    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun serviceAction(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, TimerService::class.java).setAction(action)
        return PendingIntent.getService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun completionSound(context: Context): Uri? {
        val id = context.resources.getIdentifier("chime", "raw", context.packageName)
        if (id == 0) return null
        return Uri.parse("android.resource://${context.packageName}/$id")
    }

    private fun smallIcon(context: Context): Int {
        val id = context.resources.getIdentifier("ic_stat_timer", "drawable", context.packageName)
        return if (id != 0) id else android.R.drawable.ic_lock_idle_alarm
    }

    private fun accent(mode: TimerMode): Int = 0xFF141412.toInt()

    private fun TimerMode.modeLabel(): String = when (this) {
        TimerMode.FOCUS -> "专注"
        TimerMode.SHORT_BREAK -> "短休息"
        TimerMode.LONG_BREAK -> "长休息"
    }
}