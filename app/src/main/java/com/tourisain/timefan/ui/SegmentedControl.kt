package com.tourisain.timefan.ui

import android.content.Context
import android.graphics.Canvas
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.tourisain.timefan.Haptics
import com.tourisain.timefan.TimerMode

/**
 * A single liquid-glass bar with three quiet labels. Selection is expressed by
 * ink weight and colour only, so the glass surface stays uninterrupted.
 */
class SegmentedControl(context: Context, glassSource: GlassSource? = null) : FrameLayout(context) {
    private val modes = listOf(TimerMode.FOCUS, TimerMode.SHORT_BREAK, TimerMode.LONG_BREAK)
    private val labels = listOf("专注", "短休息", "长休息")
    private val row = LinearLayout(context)
    private val textViews = mutableListOf<TextView>()
    private val glass = LiquidGlassRenderer(glassSource)
    private var palette = Palette.of(TimerMode.FOCUS, false)
    private var selected = 0
    private var onSelected: ((TimerMode) -> Unit)? = null

    init {
        setWillNotDraw(false)
        clipToPadding = false
        setPadding(context.dp(7f), context.dp(4f), context.dp(7f), context.dp(4f))
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        for (i in modes.indices) {
            val label = TextView(context).apply {
                text = labels[i]
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                includeFontPadding = false
                letterSpacing = 0.08f
                typeface = Type.weight(400)
                isClickable = true
                isFocusable = true
                defaultFocusHighlightEnabled = false
                contentDescription = "${labels[i]}模式"
                setOnClickListener {
                    Haptics.tap(this)
                    select(i, notify = true)
                }
            }
            textViews.add(label)
            row.addView(label, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        applyPalette()
    }

    fun setOnSelectedListener(listener: (TimerMode) -> Unit) {
        onSelected = listener
    }

    fun setPalette(next: Palette) {
        if (palette == next) return
        palette = next
        applyPalette()
    }

    fun setMode(mode: TimerMode) {
        val index = modes.indexOf(mode).coerceAtLeast(0)
        select(index, notify = false)
    }

    private fun select(index: Int, notify: Boolean) {
        val changed = selected != index
        selected = index
        for (i in textViews.indices) {
            val tv = textViews[i]
            tv.setTextColor(if (i == selected) palette.text else palette.textSecondary)
            tv.typeface = Type.weight(if (i == selected) 500 else 400)
            tv.isSelected = i == selected
        }
        if (changed) invalidate()
        if (notify && changed) onSelected?.invoke(modes[selected])
    }

    private fun applyPalette() {
        for (i in textViews.indices) {
            val tv = textViews[i]
            tv.setTextColor(if (i == selected) palette.text else palette.textSecondary)
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = context.dp(46f)
        super.onMeasure(
            widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY),
        )
    }

    override fun dispatchDraw(canvas: Canvas) {
        glass.draw(canvas, this, height / 2f, tint = 0x24FFFFFF)
        super.dispatchDraw(canvas)
    }
}