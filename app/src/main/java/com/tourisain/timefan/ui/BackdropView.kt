package com.tourisain.timefan.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import com.tourisain.timefan.TimerMode
import kotlin.random.Random

/**
 * Lime-washed paper with a faint oversized serif letter, soft light and grain.
 * The texture is not decoration for its own sake: it is the optic that the
 * liquid-glass buttons refract. It is also drawn into cropped bitmaps through
 * [renderCrop] for those buttons.
 */
class BackdropView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var palette: Palette = Palette.of(TimerMode.FOCUS, false)
    private var needsShaders = true
    private var baseShader: LinearGradient? = null
    private var glowTop: RadialGradient? = null
    private var glowBottom: RadialGradient? = null

    private val grainBitmap: Bitmap by lazy {
        val size = 128
        val pixels = IntArray(size * size)
        val random = Random(73)
        for (i in pixels.indices) {
            val v = if (random.nextBoolean()) 20 else 0
            pixels[i] = Color.argb(random.nextInt(7, 17), v, v, v)
        }
        Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = BitmapShader(grainBitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        alpha = 150
    }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setPalette(next: Palette) {
        if (next == palette) return
        palette = next
        needsShaders = true
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        needsShaders = true
    }

    private fun buildShaders(w: Int, h: Int) {
        baseShader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            palette.bgTop, palette.bgBottom,
            Shader.TileMode.CLAMP,
        )
        glowTop = RadialGradient(
            w * 0.88f, -h * 0.04f, w * 0.90f,
            intArrayOf(palette.glowA, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        glowBottom = RadialGradient(
            -w * 0.08f, h * 0.82f, w * 0.92f,
            intArrayOf(palette.glowB, Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        needsShaders = false
    }

    /**
     * Draw the whole page scene into a crop. [left]/[top] are absolute screen
     * coordinates; the glass surface has already allocated a width x height
     * bitmap, so the scene is translated into the crop's local space.
     */
    fun renderCrop(canvas: Canvas, left: Int, top: Int, width: Int, height: Int) {
        canvas.save()
        canvas.translate(-left.toFloat(), -top.toFloat())
        drawScene(canvas, this.width.toFloat(), this.height.toFloat())
        canvas.restore()
    }

    private fun drawScene(canvas: Canvas, w: Float, h: Float) {
        if (w <= 0f || h <= 0f) return
        if (needsShaders) buildShaders(w.toInt(), h.toInt())

        paint.shader = baseShader
        paint.alpha = 255
        canvas.drawRect(0f, 0f, w, h, paint)

        paint.shader = glowTop
        canvas.drawCircle(w * 0.88f, -h * 0.04f, w * 0.90f, paint)

        paint.shader = glowBottom
        canvas.drawCircle(-w * 0.08f, h * 0.82f, w * 0.92f, paint)
        paint.shader = null

        paint.shader = null
        paint.alpha = 255
        canvas.drawRect(0f, 0f, w, h, grainPaint)
    }

    override fun onDraw(canvas: Canvas) {
        drawScene(canvas, width.toFloat(), height.toFloat())
    }
}