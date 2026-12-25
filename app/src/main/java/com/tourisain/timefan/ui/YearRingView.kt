package com.tourisain.timefan.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.tourisain.timefan.FocusDay
import com.tourisain.timefan.TimerMode
import com.tourisain.timefan.YearSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * A year compressed into hairlines. Geometry is built once and drawn as three
 * cached paths, so the 365 marks animate at display refresh without allocating
 * dates or issuing hundreds of draw calls per frame.
 */
class YearRingView(context: Context) : View(context) {
    private val emptyPath = Path()
    private val lightPath = Path()
    private val darkPath = Path()
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = context.dp(1f).toFloat()
    }
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = context.dp(1.4f).toFloat()
    }
    private val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = context.dp(1.8f).toFloat()
    }
    private val yearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Type.display(context)
        color = 0xFF141412.toInt()
    }
    private val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Type.regular
        textSize = context.sp(10f)
        color = 0xFF767268.toInt()
    }
    private var palette = Palette.of(TimerMode.FOCUS, false)
    private var year = LocalDate.now().year
    private var days: Map<String, FocusDay> = emptyMap()
    private var summary = YearSummary(0L, 0, 0)
    private var reveal = 0f
    private var animator: ValueAnimator? = null
    private var geometryDirty = true
    private var cx = 0f
    private var cy = 0f
    private var outer = 0f
    private val dayFormat = DateTimeFormatter.BASIC_ISO_DATE

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        defaultFocusHighlightEnabled = false
    }

    fun setPalette(next: Palette) {
        palette = next
        geometryDirty = true
        invalidate()
    }

    fun setData(year: Int, days: Map<String, FocusDay>, summary: YearSummary) {
        this.year = year
        this.days = days
        this.summary = summary
        geometryDirty = true
        contentDescription = "专注年轮 $year，共 ${summary.sessions} 个番茄，" +
            "${summary.activeDays} 天有专注"
        animator?.cancel()
        reveal = 0f
        val value = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 880L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                reveal = it.animatedValue as Float
                invalidate()
            }
        }
        animator = value
        value.start()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        geometryDirty = true
    }

    private fun buildGeometry() {
        emptyPath.reset()
        lightPath.reset()
        darkPath.reset()
        if (width <= 0 || height <= 0) {
            geometryDirty = false
            return
        }
        cx = width / 2f
        cy = height / 2f
        outer = min(width, height) * 0.415f
        val inner = outer - context.dp(11f)
        val totalDays = if (java.time.Year.isLeap(year.toLong())) 366 else 365
        val step = 360f / totalDays
        for (i in 0 until totalDays) {
            val date = LocalDate.ofYearDay(year, i + 1)
            val record = days[date.format(dayFormat)]
            val sessions = record?.sessions ?: 0
            val angle = Math.toRadians((-90f + step * i).toDouble())
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            if (sessions <= 0) {
                emptyPath.moveTo(cx + inner * cosA, cy + inner * sinA)
                emptyPath.lineTo(cx + (inner + context.dp(2.2f)) * cosA, cy + (inner + context.dp(2.2f)) * sinA)
            } else {
                val length = context.dp(4.6f) + min(4, sessions) * context.dp(2.1f)
                val path = if (sessions >= 3) darkPath else lightPath
                path.moveTo(cx + inner * cosA, cy + inner * sinA)
                path.lineTo(cx + (inner + length) * cosA, cy + (inner + length) * sinA)
            }
        }
        geometryDirty = false
    }

    override fun onDraw(canvas: Canvas) {
        if (geometryDirty) buildGeometry()
        if (width == 0 || height == 0) return
        val scale = 0.985f + 0.015f * reveal
        canvas.save()
        canvas.scale(scale, scale, cx, cy)

        emptyPaint.color = withAlpha(palette.text, (20f * reveal).toInt().coerceIn(0, 255))
        canvas.drawPath(emptyPath, emptyPaint)

        lightPaint.color = withAlpha(palette.text, (120f * reveal).toInt().coerceIn(0, 255))
        canvas.drawPath(lightPath, lightPaint)

        darkPaint.color = withAlpha(palette.text, (225f * reveal).toInt().coerceIn(0, 255))
        canvas.drawPath(darkPath, darkPaint)
        canvas.restore()

        val alpha = (255f * reveal).toInt().coerceIn(0, 255)
        yearPaint.color = palette.text
        yearPaint.alpha = alpha
        yearPaint.textSize = min(width, height) * 0.125f
        val yearBaseline = cy + yearPaint.textSize * 0.10f
        canvas.drawText(year.toString(), cx, yearBaseline, yearPaint)

        detailPaint.color = palette.textSecondary
        detailPaint.alpha = alpha
        detailPaint.textSize = context.sp(10f)
        canvas.drawText(
            "今年 ${duration(summary.seconds)}",
            cx,
            cy + yearPaint.textSize * 0.52f,
            detailPaint,
        )
        yearPaint.alpha = 255
        detailPaint.alpha = 255
    }

    private fun duration(seconds: Long): String {
        if (seconds < 60) return "不到 1 分钟"
        val totalMinutes = seconds / 60
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours <= 0 -> "$minutes 分钟"
            minutes == 0L -> "$hours 小时"
            else -> "$hours 小时 $minutes 分"
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
