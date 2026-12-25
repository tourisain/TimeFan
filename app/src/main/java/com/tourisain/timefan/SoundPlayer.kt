package com.tourisain.timefan

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

/** Tiny SoundPool wrapper for the single completion chime shipped with the app. */
object SoundPlayer {
    private var soundPool: SoundPool? = null
    private var sampleId = 0
    private var ready = false

    fun init(context: Context) {
        if (soundPool != null) return
        val pool = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        soundPool = pool
        pool.setOnLoadCompleteListener { _, _, status ->
            ready = status == 0
        }
        val resId = context.resources.getIdentifier("chime", "raw", context.packageName)
        if (resId != 0) {
            sampleId = pool.load(context, resId, 1)
        }
    }

    fun play() {
        val pool = soundPool ?: return
        if (!ready || sampleId == 0) return
        runCatching {
            pool.play(sampleId, 0.82f, 0.82f, 1, 0, 1f)
        }
    }
}