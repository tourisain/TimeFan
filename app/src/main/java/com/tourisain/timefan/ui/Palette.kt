package com.tourisain.timefan.ui

import android.animation.ArgbEvaluator
import com.tourisain.timefan.TimerMode

/**
 * One material for the whole app: lime-washed paper, deep ink, and clear glass.
 * Keeping a single palette is deliberate; the mode is expressed through motion
 * and words rather than colour, which gives the interface its quiet, luxury feel.
 */
data class Palette(
    val night: Boolean,
    val accent: Int,
    val accentSoft: Int,
    val accentDeep: Int,
    val bgTop: Int,
    val bgBottom: Int,
    val glowA: Int,
    val glowB: Int,
    val text: Int,
    val textSecondary: Int,
    val textTertiary: Int,
    val glass: Int,
    val glassBorder: Int,
    val glassSolid: Int,
    val track: Int,
    val divider: Int,
    val chip: Int,
    val chipSelected: Int,
    val chipSelectedText: Int,
    val scrim: Int,
) {
    fun lerp(other: Palette, fraction: Float): Palette {
        val f = fraction.coerceIn(0f, 1f)
        fun c(a: Int, b: Int): Int = evaluator.evaluate(f, a, b) as Int
        return Palette(
            night = false,
            accent = c(accent, other.accent),
            accentSoft = c(accentSoft, other.accentSoft),
            accentDeep = c(accentDeep, other.accentDeep),
            bgTop = c(bgTop, other.bgTop),
            bgBottom = c(bgBottom, other.bgBottom),
            glowA = c(glowA, other.glowA),
            glowB = c(glowB, other.glowB),
            text = c(text, other.text),
            textSecondary = c(textSecondary, other.textSecondary),
            textTertiary = c(textTertiary, other.textTertiary),
            glass = c(glass, other.glass),
            glassBorder = c(glassBorder, other.glassBorder),
            glassSolid = c(glassSolid, other.glassSolid),
            track = c(track, other.track),
            divider = c(divider, other.divider),
            chip = c(chip, other.chip),
            chipSelected = c(chipSelected, other.chipSelected),
            chipSelectedText = c(chipSelectedText, other.chipSelectedText),
            scrim = c(scrim, other.scrim),
        )
    }

    companion object {
        private val evaluator = ArgbEvaluator()

        private val MONO = Palette(
            night = false,
            accent = 0xFF151513.toInt(),
            accentSoft = 0xFF4C4942.toInt(),
            accentDeep = 0xFF000000.toInt(),
            bgTop = 0xFFF7F5EE.toInt(),
            bgBottom = 0xFFE9E6DD.toInt(),
            glowA = 0x24B9B2A2,
            glowB = 0x16B9B2A2,
            text = 0xFF141412.toInt(),
            textSecondary = 0xFF767268.toInt(),
            textTertiary = 0xFFA6A195.toInt(),
            glass = 0xA8FFFFFF.toInt(),
            glassBorder = 0xD9FFFFFF.toInt(),
            glassSolid = 0xFFF3F1E9.toInt(),
            track = 0x1F141412,
            divider = 0x14141412,
            chip = 0x66FFFFFF,
            chipSelected = 0xFF141412.toInt(),
            chipSelectedText = 0xFFF7F5EE.toInt(),
            scrim = 0x7A000000,
        )

        fun of(@Suppress("UNUSED_PARAMETER") mode: TimerMode, night: Boolean): Palette = MONO
    }
}