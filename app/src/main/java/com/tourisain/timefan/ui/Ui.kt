package com.tourisain.timefan.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.TextView
import java.util.Locale

fun Context.dp(value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

fun Context.sp(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

object Type {
    val regular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    val medium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val light: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
    val bold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    private var displaySemi: Typeface? = null
    private var displayBlack: Typeface? = null
    private var monoSerif: Typeface? = null

    /** Playfair Display, the editorial voice of the wordmark and dial. */
    fun display(context: Context): Typeface {
        displaySemi?.let { return it }
        val face = runCatching {
            Typeface.createFromAsset(context.assets, "fonts/PlayfairDisplay-SemiBold.ttf")
        }.getOrDefault(Typeface.create("serif", Typeface.NORMAL))
        displaySemi = face
        return face
    }

    fun displayBlack(context: Context): Typeface {
        displayBlack?.let { return it }
        val face = runCatching {
            Typeface.createFromAsset(context.assets, "fonts/PlayfairDisplay-Black.ttf")
        }.getOrDefault(Typeface.create("serif", Typeface.BOLD))
        displayBlack = face
        return face
    }

    /** Playfair's numerals are lining figures; used for the large countdown. */
    fun numerals(context: Context): Typeface {
        monoSerif?.let { return it }
        val face = runCatching {
            Typeface.createFromAsset(context.assets, "fonts/PlayfairDisplay-SemiBold.ttf")
        }.getOrDefault(Typeface.create("serif", Typeface.NORMAL))
        monoSerif = face
        return face
    }

    fun weight(value: Int): Typeface = when {
        value >= 700 -> bold
        value >= 500 -> medium
        value <= 300 -> light
        else -> regular
    }
}

fun roundedBackground(
    color: Int,
    radiusPx: Float,
    strokeColor: Int? = null,
    strokeWidthPx: Int = 0,
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    setColor(color)
    cornerRadius = radiusPx
    if (strokeColor != null && strokeWidthPx > 0) {
        setStroke(strokeWidthPx, strokeColor)
    }
}


fun textView(
    context: Context,
    value: String,
    sizeSp: Float,
    color: Int,
    weight: Int = 400,
): TextView = TextView(context).apply {
    text = value
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    setTextColor(color)
    typeface = Type.weight(weight)
    includeFontPadding = false
}

fun formatClock(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val minutes = safe / 60
    val seconds = safe % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

fun withAlpha(color: Int, alpha: Int): Int =
    Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
