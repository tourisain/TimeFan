package com.tourisain.timefan.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.View
import kotlin.math.max

/**
 * A small Android View port of the liquid-glass effect from
 * https://github.com/Kyant0/AndroidLiquidGlass (Apache-2.0).
 *
 * The original library is Compose Multiplatform. The important pieces are kept
 * here: the rounded-rect SDF refraction shader, the directional edge highlight
 * shader, a blurred backdrop source, and a translucent specular tint. It falls
 * back to a softly blurred translucent surface on devices without RuntimeShader.
 */
fun interface GlassSource {
    /**
     * Draw the page backdrop cropped to the given screen-space rectangle. The
     * canvas origin is the crop's top-left; [left]/[top] are absolute screen
     * coordinates so the source can translate its own scene accordingly.
     */
    fun draw(canvas: Canvas, left: Int, top: Int, width: Int, height: Int)
}

class LiquidGlassRenderer(private val source: GlassSource?) {
    private var cachedWidth = 0
    private var cachedHeight = 0
    private var cachedLeft = Int.MIN_VALUE
    private var cachedTop = Int.MIN_VALUE
    private var blurred: Bitmap? = null
    private var refractionShader: RuntimeShader? = null
    private var shadersFailed = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun invalidate() {
        cachedLeft = Int.MIN_VALUE
    }

    fun draw(
        canvas: Canvas,
        view: View,
        cornerRadiusPx: Float,
        tint: Int = 0x30FFFFFF,
    ) {
        val w = view.width
        val h = view.height
        if (w <= 0 || h <= 0) return

        val location = IntArray(2)
        view.getLocationInWindow(location)
        ensureBackdrop(location[0], location[1], w, h)

        path.reset()
        path.addRoundRect(
            0f, 0f, w.toFloat(), h.toFloat(),
            cornerRadiusPx, cornerRadiusPx,
            Path.Direction.CW,
        )

        canvas.save()
        canvas.clipPath(path)

        val bitmap = blurred
        if (bitmap != null) {
            val refracted = canvas.isHardwareAccelerated &&
                obtainRefractionShader() != null &&
                drawRefraction(canvas, w, h, cornerRadiusPx, bitmap)
            if (!refracted) {
                paint.reset()
                paint.isAntiAlias = true
                paint.alpha = 235
                paint.shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            }
        } else {
            paint.reset()
            paint.color = 0xEAF7F5EE.toInt()
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        }

        // A smoky-white tint gives the glass its milky, high-end surface.
        paint.reset()
        paint.isAntiAlias = true
        paint.color = tint
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)

        // Large, soft specular sweep from the upper-left.
        paint.shader = LinearGradient(
            0f, 0f, w * 0.72f, h * 0.78f,
            intArrayOf(0x58FFFFFF, 0x10FFFFFF, 0x00FFFFFF),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)


        canvas.restore()
    }

    private fun ensureBackdrop(left: Int, top: Int, width: Int, height: Int) {
        if (width == cachedWidth && height == cachedHeight &&
            left == cachedLeft && top == cachedTop && blurred != null
        ) return

        cachedWidth = width
        cachedHeight = height
        cachedLeft = left
        cachedTop = top

        val raw = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val rawCanvas = Canvas(raw)
        val glassSource = source
        if (glassSource != null) {
            runCatching { glassSource.draw(rawCanvas, left, top, width, height) }
                .onFailure { rawCanvas.drawColor(0xFFF3F1EA.toInt()) }
        } else {
            rawCanvas.drawColor(0xFFF3F1EA.toInt())
        }

        // A two-step downsample is a cheap, stable gaussian-ish blur. It also
        // removes single-pixel paper grain before the shader refracts it.
        val small = Bitmap.createScaledBitmap(
            raw,
            max(1, width / 7),
            max(1, height / 7),
            true,
        )
        val soft = Bitmap.createScaledBitmap(small, width, height, true)
        if (soft !== raw) raw.recycle()
        if (small !== soft) small.recycle()
        blurred?.recycle()
        blurred = soft
    }

    private fun obtainRefractionShader(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < 33 || shadersFailed) return null
        refractionShader?.let { return it }
        return runCatching { RuntimeShader(REFRACTION_SHADER) }
            .onFailure { shadersFailed = true }
            .getOrNull()
            ?.also { refractionShader = it }
    }

    private fun drawRefraction(canvas: Canvas, w: Int, h: Int, radius: Float, bitmap: Bitmap): Boolean {
        val shader = obtainRefractionShader() ?: return false
        return runCatching {
            shader.setFloatUniform("size", w.toFloat(), h.toFloat())
            shader.setFloatUniform("offset", 0f, 0f)
            shader.setFloatUniform("cornerRadii", radius, radius, radius, radius)
            shader.setFloatUniform("refractionHeight", max(h * 0.72f, 18f))
            shader.setFloatUniform("refractionAmount", -max(h * 0.15f, 4f))
            shader.setFloatUniform("depthEffect", 1f)
            shader.setInputShader(
                "content",
                BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP),
            )
            paint.reset()
            paint.isAntiAlias = true
            paint.shader = shader
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            true
        }.getOrElse {
            shadersFailed = true
            false
        }
    }

    private companion object {
        // Apache-2.0, adapted from com.kyant.backdrop.internal.Shaders.
        const val SDF = """
float radiusAt(float2 centeredCoord, float4 radii) {
    if (centeredCoord.x >= 0.0) {
        if (centeredCoord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (centeredCoord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}
"""

        const val REFRACTION_SHADER = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;

$SDF

float circleMap(float x) {
    return 1.0 - sqrt(1.0 - x * x);
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centeredCoord = (coord + offset) - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float d = circleMap(1.0 - -sd / refractionHeight) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = normalize(
        gradSdRoundedRect(centeredCoord, halfSize, gradRadius) +
        depthEffect * normalize(centeredCoord)
    );

    float2 refractedCoord = coord + d * grad;
    return content.eval(refractedCoord);
}
"""

    }
}