package com.tourisain.timefan.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.View
import com.tourisain.timefan.TimerMode
import com.tourisain.timefan.TimerPhase
import com.tourisain.timefan.TimerState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A Möbius ribbon timer. The band is a half-twisted strip projected into 2D:
 * one edge turns into the other once per lap, so the ring narrows to an edge at
 * the twist. Motion is driven by a frame clock and critically damped springs;
 * ribbon opacity, halo, head bead and text all use one shared 6.4-second
 * rhythm. Completion is a single low, slow bloom, not a burst.
 */
class TimerRingView(context: Context) : View(context) {
    private val samples = 180
    private val taperSamples = 50
    private val centerX = FloatArray(samples + 1)
    private val centerY = FloatArray(samples + 1)
    private val halfX = FloatArray(samples + 1)
    private val halfY = FloatArray(samples + 1)
    private val trackPath = Path()
    private val progressPath = Path()

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knobGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knobWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val knobInkPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
        typeface = Type.numerals(context)
        fontFeatureSettings = "tnum"
    }

    private var palette: Palette = Palette.of(TimerMode.FOCUS, false)
    private var state: TimerState = TimerState()
    private var mode: TimerMode = TimerMode.FOCUS
    private var phase: TimerPhase = TimerPhase.IDLE
    private var timeText = "25:00"
    private var seconds = 25L * 60L

    private var cx = 0f
    private var cy = 0f
    private var baseRadius = 0f
    private var ribbonHalfWidth = 0f
    private var digitCell = 0f
    private var colonCell = 0f
    private var geometryDirty = true
    private var shaderDirty = true
    private var ribbonShader: SweepGradient? = null
    private var haloShader: RadialGradient? = null
    private var knobGlowShader: RadialGradient? = null

    private var progressPos = 0f
    private var progressVel = 0f
    private var presence = 0f
    private var presenceVel = 0f
    private var timeAlpha = 255f
    private var timeAlphaVel = 0f
    private var ceremony = 1f
    private var ceremonyActive = false
    private var milestonePulse = 0f
    private var motionTime = 0f
    private var lastFrameNanos = 0L
    private var lastSeconds = -1L
    private var largeTime = false
    private var windowVisible = true

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        defaultFocusHighlightEnabled = false
        isFocusable = false
        isFocusableInTouchMode = false
    }

    /** A single extra halo breath when a milestone is quietly unlocked. */
    fun revealMilestone() {
        milestonePulse = 1f
        postInvalidateOnAnimation()
    }

    fun setPalette(next: Palette) {
        if (palette == next) return
        palette = next
        shaderDirty = true
        invalidate()
    }

    fun setState(next: TimerState, palette: Palette) {
        val previousMode = mode
        this.palette = palette
        state = next
        mode = next.mode
        phase = next.phase

        val live = liveDisplaySeconds()
        seconds = live
        timeText = formatClock(live)
        lastSeconds = live

        if (previousMode != mode) {
            ceremony = 0f
            ceremonyActive = true
        }
        updateContentDescription()
        postInvalidateOnAnimation()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        geometryDirty = true
        shaderDirty = true
    }

    private fun buildGeometry() {
        val size = min(width, height).toFloat()
        cx = width / 2f
        cy = height / 2f
        ribbonHalfWidth = size * 0.040f
        baseRadius = size / 2f - ribbonHalfWidth - size * 0.058f
        val yScale = 0.88f
        val zScale = 0.62f
        for (i in 0..samples) {
            val t = (2.0 * PI * i / samples).toFloat()
            val c = cos(t)
            val s = sin(t)
            val half = t / 2f
            centerX[i] = cx + baseRadius * c
            centerY[i] = cy + baseRadius * s * yScale
            halfX[i] = ribbonHalfWidth * cos(half) * c
            halfY[i] = ribbonHalfWidth * (cos(half) * s * yScale + sin(half) * zScale)
        }
        largeTime = seconds >= 6000
        timePaint.textSize = size * if (largeTime) 0.180f else 0.220f
        digitCell = timePaint.measureText("0")
        colonCell = digitCell * 0.54f
        geometryDirty = false
    }

    private fun buildShaders() {
        // The 3 o'clock start is genuinely transparent, so there is no cap,
        // block or needle when a session begins. The fill is born out of paper.
        ribbonShader = SweepGradient(
            cx, cy,
            intArrayOf(
                palette.accentDeep,
                palette.accentDeep,
                palette.accentDeep,
                palette.accent,
                palette.accentSoft,
                palette.accent,
                palette.accentDeep,
            ),
            floatArrayOf(0f, 0.18f, 0.36f, 0.55f, 0.73f, 0.88f, 1f),
        )

        haloShader = RadialGradient(
            cx, cy, baseRadius * 1.9f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
                withAlpha(palette.accent, 16),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.48f, 0.78f, 1f),
            Shader.TileMode.CLAMP,
        )
        val bead = max(context.dp(4.0f).toFloat(), ribbonHalfWidth * 0.42f)
        knobGlowShader = RadialGradient(
            0f, 0f, bead * 5.0f,
            intArrayOf(withAlpha(palette.accent, 58), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        shaderDirty = false
    }

    private fun liveProgress(nowMs: Long): Float {
        if (phase == TimerPhase.RUNNING && state.endAtWall > 0L && state.totalMs > 0L) {
            val remain = (state.endAtWall - nowMs).coerceAtLeast(0L)
            return (1f - remain.toFloat() / state.totalMs.toFloat()).coerceIn(0f, 1f)
        }
        return state.progress.coerceIn(0f, 1f)
    }

    private fun liveDisplaySeconds(): Long {
        if (phase == TimerPhase.RUNNING && state.endAtWall > 0L) {
            val remain = (state.endAtWall - System.currentTimeMillis()).coerceAtLeast(0L)
            return ceil(remain / 1000.0).toLong()
        }
        return state.displaySeconds
    }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        if (geometryDirty) buildGeometry()
        if (shaderDirty) buildShaders()

        val nowNanos = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 1f / 60f else
            ((nowNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
        lastFrameNanos = nowNanos

        val nowMs = System.currentTimeMillis()
        updateAnimation(dt, nowMs)

        val breath = sin(motionTime * (2.0 * PI / 6.4).toFloat())
        drawHalo(canvas, breath)
        drawBloom(canvas)

        // The ribbon itself stays still; it breathes only through opacity,
        // light and the head bead. This keeps the Möbius seam from opening
        // into a faint square as the surface expands and contracts.
        buildTrackPath(1f)
        trackPaint.color = withAlpha(palette.text, 28)
        trackPaint.alpha = (232 + 18 * (0.5f + 0.5f * breath)).toInt().coerceIn(0, 255)
        canvas.drawPath(trackPath, trackPaint)

        if (progressPos > 0.0005f) {
            buildProgressPath(progressPos, 1f)
            ribbonPaint.shader = ribbonShader
            ribbonPaint.alpha = (244 + 11 * (0.5f + 0.5f * breath)).toInt().coerceIn(0, 255)
            canvas.drawPath(progressPath, ribbonPaint)
            drawBead(canvas, progressPos, 1f, breath)
        }

        timePaint.color = palette.text
        timePaint.alpha = (timeAlpha * (0.985f + 0.015f * breath)).toInt().coerceIn(0, 255)
        drawTrackedTime(canvas)
        timePaint.alpha = 255

        if (windowVisible && shouldAnimate(nowMs)) postInvalidateOnAnimation()
    }

    private fun updateAnimation(dt: Float, nowMs: Long) {
        motionTime += dt
        val target = liveProgress(nowMs)
        val steps = 2
        val h = dt / steps
        repeat(steps) {
            val a = (target - progressPos) * 82f - progressVel * 17f
            progressVel += a * h
            progressPos += progressVel * h
        }
        if (progressPos < 0f) { progressPos = 0f; progressVel = 0f }
        if (progressPos > 1f) { progressPos = 1f; progressVel = 0f }

        val presenceTarget = if (phase == TimerPhase.RUNNING) 1f else 0f
        repeat(steps) {
            val a = (presenceTarget - presence) * 82f - presenceVel * 17f
            presenceVel += a * h
            presence += presenceVel * h
        }
        if (presence < 0f) { presence = 0f; presenceVel = 0f }
        if (presence > 1f) { presence = 1f; presenceVel = 0f }

        val alphaTarget = if (phase == TimerPhase.PAUSED) 108f else 255f
        repeat(steps) {
            val a = (alphaTarget - timeAlpha) * 82f - timeAlphaVel * 17f
            timeAlphaVel += a * h
            timeAlpha += timeAlphaVel * h
        }

        val live = liveDisplaySeconds()
        if (live != lastSeconds) {
            lastSeconds = live
            seconds = live
            timeText = formatClock(live)
            val nowLarge = live >= 6000
            if (nowLarge != largeTime) {
                largeTime = nowLarge
                val size = min(width, height).toFloat()
                timePaint.textSize = size * if (largeTime) 0.180f else 0.220f
                digitCell = timePaint.measureText("0")
                colonCell = digitCell * 0.54f
            }
        }

        if (ceremonyActive) {
            ceremony += dt / 1.65f
            if (ceremony >= 1f) {
                ceremony = 1f
                ceremonyActive = false
            }
        }
        if (milestonePulse > 0f) {
            milestonePulse = (milestonePulse - dt / 2.8f).coerceAtLeast(0f)
        }
    }

    private fun drawHalo(canvas: Canvas, breath: Float) {
        if (presence <= 0.002f && !ceremonyActive && milestonePulse <= 0.002f) return
        val glow = 0.5f + 0.5f * breath
        val ceremonyBoost = if (ceremonyActive) {
            val env = sin(PI * ceremony.toDouble()).toFloat()
            env * env
        } else 0f
        val alpha = (
            presence * (34f + 42f * glow) +
                ceremonyBoost * 26f +
                milestonePulse * 34f
            ).toInt().coerceIn(0, 255)
        haloPaint.shader = haloShader
        haloPaint.alpha = alpha
        canvas.drawCircle(cx, cy, baseRadius * 1.9f, haloPaint)
        haloPaint.alpha = 255
    }

    private fun drawBloom(canvas: Canvas) {
        if (!ceremonyActive) return
        val t = ceremony.coerceIn(0f, 1f)
        val raw = sin(PI * t.toDouble()).toFloat()
        val envelope = raw * raw
        val scale = 1f + t * 0.22f
        canvas.save()
        canvas.scale(scale, scale, cx, cy)
        bloomPaint.shader = haloShader
        bloomPaint.alpha = (envelope * 30f).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, baseRadius * 1.9f, bloomPaint)
        bloomPaint.alpha = 255
        canvas.restore()
    }

    private fun buildTrackPath(widthScale: Float) {
        trackPath.reset()
        trackPath.moveTo(
            centerX[0] + halfX[0] * widthScale,
            centerY[0] + halfY[0] * widthScale,
        )
        for (i in 1..samples) {
            trackPath.lineTo(
                centerX[i] + halfX[i] * widthScale,
                centerY[i] + halfY[i] * widthScale,
            )
        }
        for (i in samples downTo 0) {
            trackPath.lineTo(
                centerX[i] - halfX[i] * widthScale,
                centerY[i] - halfY[i] * widthScale,
            )
        }
        trackPath.close()
    }

    private fun buildProgressPath(progress: Float, widthScale: Float) {
        progressPath.reset()
        val head = (progress.coerceIn(0f, 1f) * samples)
        val index = floor(head).toInt().coerceIn(0, samples - 1)
        val frac = (head - index).coerceIn(0f, 1f)

        // The ink leaves the paper from a point, then widens over the first
        // quarter of the loop. No flat cap, no faded rectangle, no needle.
        progressPath.moveTo(centerX[0], centerY[0])
        for (i in 1..index) {
            val f = taperFactor(i) * widthScale
            progressPath.lineTo(
                centerX[i] + halfX[i] * f,
                centerY[i] + halfY[i] * f,
            )
        }
        val next = (index + 1).coerceAtMost(samples)
        val headFactor = lerp(taperFactor(index), taperFactor(next), frac) * widthScale
        val ox = lerp(centerX[index], centerX[next], frac) + lerp(halfX[index], halfX[next], frac) * headFactor
        val oy = lerp(centerY[index], centerY[next], frac) + lerp(halfY[index], halfY[next], frac) * headFactor
        progressPath.lineTo(ox, oy)

        val ix = lerp(centerX[index], centerX[next], frac) - lerp(halfX[index], halfX[next], frac) * headFactor
        val iy = lerp(centerY[index], centerY[next], frac) - lerp(halfY[index], halfY[next], frac) * headFactor
        progressPath.lineTo(ix, iy)
        for (i in index downTo 1) {
            val f = taperFactor(i) * widthScale
            progressPath.lineTo(
                centerX[i] - halfX[i] * f,
                centerY[i] - halfY[i] * f,
            )
        }
        progressPath.lineTo(centerX[0], centerY[0])
        progressPath.close()
    }

    private fun drawBead(canvas: Canvas, progress: Float, widthScale: Float, breath: Float) {
        val head = progress.coerceIn(0f, 1f) * samples
        val index = floor(head).toInt().coerceIn(0, samples - 1)
        val frac = (head - index).coerceIn(0f, 1f)
        val next = (index + 1).coerceAtMost(samples)
        val x = lerp(centerX[index], centerX[next], frac)
        val y = lerp(centerY[index], centerY[next], frac)
        val bead = max(context.dp(4.0f).toFloat(), ribbonHalfWidth * 0.42f)
        val appear = (progress / 0.006f).coerceIn(0f, 1f)
        val pulse = (1f + 0.06f * breath) * appear
        if (pulse <= 0.001f) return

        canvas.save()
        canvas.translate(x, y)
        knobGlowPaint.shader = knobGlowShader
        knobGlowPaint.alpha = if (phase == TimerPhase.RUNNING) 170 else 80
        canvas.drawCircle(0f, 0f, bead * 5.0f, knobGlowPaint)
        knobGlowPaint.alpha = 255
        canvas.restore()

        knobWhitePaint.color = Color.WHITE
        canvas.drawCircle(x, y, bead * 1.05f * pulse, knobWhitePaint)
        knobInkPaint.color = palette.text
        canvas.drawCircle(x, y, bead * 0.44f * pulse, knobInkPaint)
    }

    private fun drawTrackedTime(canvas: Canvas) {
        if (digitCell <= 0f) return
        var total = 0f
        for (i in timeText.indices) total += if (timeText[i] == ':') colonCell else digitCell
        val fm = timePaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        var x = cx - total / 2f
        for (i in timeText.indices) {
            val cell = if (timeText[i] == ':') colonCell else digitCell
            val glyph = timePaint.measureText(timeText, i, i + 1)
            canvas.drawText(timeText, i, i + 1, x + (cell - glyph) / 2f, baseline, timePaint)
            x += cell
        }
    }

    private fun shouldAnimate(nowMs: Long): Boolean {
        if (phase == TimerPhase.RUNNING) return true
        if (ceremonyActive) return true
        if (milestonePulse > 0.004f) return true
        if (abs(liveProgress(nowMs) - progressPos) > 0.0003f) return true
        if (abs(progressVel) > 0.0004f) return true
        if (abs(presence - if (phase == TimerPhase.RUNNING) 1f else 0f) > 0.002f) return true
        if (abs(presenceVel) > 0.0004f) return true
        if (abs(timeAlpha - if (phase == TimerPhase.PAUSED) 108f else 255f) > 0.7f) return true
        return abs(timeAlphaVel) > 0.4f
    }

    private fun updateContentDescription() {
        val status = when (phase) {
            TimerPhase.RUNNING -> "进行中"
            TimerPhase.PAUSED -> "已暂停"
            TimerPhase.IDLE -> "未开始"
        }
        val label = when (mode) {
            TimerMode.FOCUS -> "专注"
            TimerMode.SHORT_BREAK -> "短休息"
            TimerMode.LONG_BREAK -> "长休息"
        }
        contentDescription = "$label，剩余 ${seconds / 60} 分 ${seconds % 60} 秒，$status。轻点开始或暂停，长按重置。"
    }

    override fun getAccessibilityClassName(): CharSequence = "android.widget.Button"

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        windowVisible = visibility == VISIBLE
        if (windowVisible) {
            lastFrameNanos = 0L
            postInvalidateOnAnimation()
        }
    }

    private fun taperFactor(i: Int): Float {
        if (i >= taperSamples) return 1f
        val f = (i.toFloat() / taperSamples).coerceIn(0f, 1f)
        return f * f * (3f - 2f * f)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
