package com.tourisain.timefan.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import com.tourisain.timefan.Haptics

/** One clear glass pill for the only remaining action. */
class LiquidGlassButton(context: Context, glassSource: GlassSource?) : View(context) {
    private val glass = LiquidGlassRenderer(glassSource)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Type.weight(500)
        textSize = context.sp(15f)
        letterSpacing = 0.08f
        color = 0xFF141412.toInt()
    }
    private var palette = Palette.of(com.tourisain.timefan.TimerMode.FOCUS, false)
    private var label = "开始"
    private var onAction: (() -> Unit)? = null
    private var down = false

    init {
        isClickable = true
        isFocusable = true
        defaultFocusHighlightEnabled = false
        setLayerType(LAYER_TYPE_HARDWARE, null)
        setOnClickListener {
            Haptics.tap(this)
            onAction?.invoke()
        }
        contentDescription = label
    }

    fun setOnAction(listener: () -> Unit) {
        onAction = listener
    }

    fun setPalette(next: Palette) {
        palette = next
        invalidate()
    }

    fun setLabel(next: String) {
        if (label != next) {
            label = next
            contentDescription = next
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        glass.draw(canvas, this, height / 2f, tint = if (down) 0x3AFFFFFF else 0x2AFFFFFF)
        textPaint.color = palette.text
        val baseline = height / 2f - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(label, width / 2f, baseline, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                down = true
                animate().scaleX(0.97f).scaleY(0.97f).setDuration(100L).start()
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                down = false
                animate().scaleX(1f).scaleY(1f).setDuration(180L).start()
                invalidate()
                if (event.x >= 0 && event.x <= width && event.y >= 0 && event.y <= height) {
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                down = false
                animate().scaleX(1f).scaleY(1f).setDuration(180L).start()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun getAccessibilityClassName(): CharSequence = "android.widget.Button"
}

/** Frosted circle holding the only chrome icon left: settings. */
class LiquidGlassIconButton(context: Context, glassSource: GlassSource?) : View(context) {
    private val glass = LiquidGlassRenderer(glassSource)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0xFF141412.toInt()
        strokeWidth = context.dp(1.6f).toFloat()
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFF141412.toInt()
    }
    private var palette = Palette.of(com.tourisain.timefan.TimerMode.FOCUS, false)
    private var onAction: (() -> Unit)? = null
    private var down = false

    init {
        isClickable = true
        isFocusable = true
        defaultFocusHighlightEnabled = false
        setLayerType(LAYER_TYPE_HARDWARE, null)
        contentDescription = "打开设置"
        setOnClickListener {
            Haptics.tap(this)
            onAction?.invoke()
        }
    }

    fun setOnAction(listener: () -> Unit) {
        onAction = listener
    }

    fun setPalette(next: Palette) {
        palette = next
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        glass.draw(canvas, this, width / 2f, tint = if (down) 0x3AFFFFFF else 0x2AFFFFFF)
        val cx = width / 2f
        val cy = height / 2f
        val s = width.toFloat()
        stroke.color = palette.text
        dot.color = palette.text
        val left = cx - s * 0.15f
        val right = cx + s * 0.15f
        val ys = floatArrayOf(cy - s * 0.115f, cy, cy + s * 0.115f)
        val knobs = floatArrayOf(cx + s * 0.035f, cx - s * 0.055f, cx + s * 0.065f)
        for (i in 0 until 3) {
            canvas.drawLine(left, ys[i], right, ys[i], stroke)
            dot.color = palette.glassSolid
            canvas.drawCircle(knobs[i], ys[i], s * 0.055f, dot)
            dot.color = palette.text
            canvas.drawCircle(knobs[i], ys[i], s * 0.030f, dot)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                down = true
                animate().scaleX(0.93f).scaleY(0.93f).setDuration(90L).start()
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                down = false
                animate().scaleX(1f).scaleY(1f).setDuration(170L).start()
                invalidate()
                if (event.x >= 0 && event.x <= width && event.y >= 0 && event.y <= height) {
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                down = false
                animate().scaleX(1f).scaleY(1f).setDuration(170L).start()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun getAccessibilityClassName(): CharSequence = "android.widget.Button"
}