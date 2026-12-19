package com.zeyad.hyperglass.settings

import com.zeyad.hyperglass.HyperGlassPrefs

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Studio-grade iOS 26/27 Squircle Settings icon tile with authentic Apple gradients,
 * top specular rim, and precision 24x24 filled SVG SF-Symbol glyph.
 */
class IosSquircleIconDrawable(
    private val iconKind: SvgPathRenderer.IconKind,
    private val topColor: Int,
    private val bottomColor: Int
) : Drawable() {

    private val rect = RectF()
    private val glyphRect = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return

        val side = minOf(b.width(), b.height()).toFloat()
        val left = b.centerX() - side * 0.5f
        val top = b.centerY() - side * 0.5f
        rect.set(left, top, left + side, top + side)

        val radius = side * 0.245f

        bgPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            topColor, bottomColor, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        // Subtle iOS 26 Liquid Glass inner top specular highlight
        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            Color.argb(140, 255, 255, 255),
            Color.argb(18, 255, 255, 255),
            Shader.TileMode.CLAMP
        )
        val inset = 0.8f
        canvas.drawRoundRect(
            rect.left + inset,
            rect.top + inset,
            rect.right - inset,
            rect.bottom - inset,
            radius - inset,
            radius - inset,
            rimPaint
        )

        val pad = side * 0.19f
        glyphRect.set(rect.left + pad, rect.top + pad, rect.right - pad, rect.bottom - pad)
        SvgPathRenderer.drawIcon(canvas, iconKind, glyphRect)
    }

    override fun setAlpha(alpha: Int) {
        bgPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bgPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
