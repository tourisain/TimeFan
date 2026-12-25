package com.tourisain.timefan

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Deliberately small haptic vocabulary: a dry clock tick for controls and a
 * soft two-stage thud for completion. On Android 11+ the completion uses the
 * system's primitive composition instead of an arbitrary waveform.
 */
object Haptics {
    fun success(context: Context) {
        val vibrator = vibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                VibrationEffect.startComposition()
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.62f, 0)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.34f, 95)
                    .compose()
            }.getOrNull()
        } else {
            null
        }
        vibrate(
            vibrator,
            effect ?: VibrationEffect.createWaveform(
                longArrayOf(0L, 26L, 78L, 30L),
                intArrayOf(0, 64, 0, 118),
                -1,
            ),
            VibrationAttributes.USAGE_NOTIFICATION,
        )
    }

    fun tap(view: View) {
        val ticked = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if (!ticked) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    fun reset(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    private fun vibrate(vibrator: Vibrator, effect: VibrationEffect, usage: Int) {
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(usage))
            } else {
                vibrator.vibrate(effect)
            }
        }
    }

    private fun vibrator(context: Context): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()
}