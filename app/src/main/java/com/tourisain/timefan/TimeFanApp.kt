package com.tourisain.timefan

import android.app.Application

class TimeFanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AchievementStore.init(this)
        PianoCatalog.load(this)
        TimerEngine.init(this)
        TimerNotifications.createChannels(this)
        SoundPlayer.init(this)
        AmbientSound.init(this)
    }
}