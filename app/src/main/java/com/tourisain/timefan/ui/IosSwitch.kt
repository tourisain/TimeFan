package com.tourisain.timefan.ui

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import com.tourisain.timefan.Haptics
import com.tourisain.timefan.TimerMode

/** Compact iOS-style toggle. */
class IosSwitch(context: Context) : View(context) {
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbShadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val evaluator = ArgbEvaluator()
    private var palette = Palette.of(TimerMode.FOCUS, false)
    private var checked = false
    private var position = 0f
    private var animator: ValueAnimator? = null
    private var onCheckedChange: ((Boolean) -> Unit)? = null

    init {
        isClickable = true
        isFocusable = true
        defaultFocusHighlightEnabled = false
        setLayerType(LAYER_TYPE_HARDWARE, null)
        accessibilityDelegate = object : AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Switch"
                info.isCheckable = true
                info.isChecked = checked
            }
        }
        setOnClickListener {
            Haptics.tap(this)
            setChecked(!checked, true)
        }
    }

    fun setPalette(next: Palette) {
        palette = next
        invalidate()
    }

    fun setOnCheckedChangeListener(listener: (Boolean) -> Unit) {
        onCheckedChange = listener
    }

    fun setChecked(value: Boolean, animate: Boolean) {
        val changed = checked != value
        checked = value
        if (changed) onCheckedChange?.invoke(value)
        animator?.cancel()
        if (!animate) {
            position = if (checked) 1f else 0f
            invalidate()
            return
        }
        val animator = ValueAnimator.ofFloat(position, if (checked) 1f else 0f).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                position = it.animatedValue as Float
                invalidate()
            }
        }
        this.animator = animator
        animator.start()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(context.dp(51f), context.dp(31f))
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val w = width.toFloat()
        val radius = h / 2f
        val offColor = if (palette.night) 0xFF3A3A3D.toInt() else 0xFFE7E7EA.toInt()
        trackPaint.color = evaluator.evaluate(position, offColor, palette.accent) as Int
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, trackPaint)

        val thumbRadius = h / 2f - context.dp(2.5f)
        val travel = w - h
        val cx = h / 2f + travel * position
        thumbShadow.color = 0x24000000
        canvas.drawCircle(cx, h / 2f + context.dp(1.2f), thumbRadius, thumbShadow)
        thumbPaint.color = Color.WHITE
        canvas.drawCircle(cx, h / 2f, thumbRadius, thumbPaint)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}