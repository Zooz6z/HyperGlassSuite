package com.zeyad.hyperglass

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator

/**
 * Pure Native 120Hz Optical Liquid Glass UI Kit for HyperGlass v1.2 (ZERO WebView!):
 * - Atmospheric animated Ocean-Sapphire-Ice ambient light backdrop (no generic purple!)
 * - Real optical Liquid Glass surfaces: layered frost, diagonal refraction sheen,
 *   darkened outer separation edge, and bright specular inner rim highlight
 * - Spring micro-bounce touch feedback & native iOS 27 optical Liquid Glass toggle switch
 */
object LiquidGlassUiKit {

    fun attachSpringTouch(view: View, onClick: (() -> Unit)? = null) {
        view.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.965f).scaleY(0.965f).setDuration(90L).start()
                }
                MotionEvent.ACTION_UP -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(220L)
                        .setInterpolator(OvershootInterpolator(1.6f)).start()
                    onClick?.invoke()
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(180L).start()
                }
            }
            onClick != null
        }
    }

    /**
     * Animated atmospheric ambient background canvas blurred with Android RenderEffect
     * so every foreground Liquid Glass card floats over genuine luminous depth.
     */
    class AmbientBackdropView(context: Context) : View(context) {
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var phase = 0f
        private var anim: ValueAnimator? = null

        init {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRenderEffect(RenderEffect.createBlurEffect(90f, 90f, Shader.TileMode.CLAMP))
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            anim?.cancel()
            anim = ValueAnimator.ofFloat(0f, (Math.PI * 2.0).toFloat()).apply {
                duration = 16000L
                repeatCount = ValueAnimator.INFINITE
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            anim?.cancel()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            bgPaint.shader = LinearGradient(
                0f, 0f, w * 0.4f, h,
                intArrayOf(
                    Color.parseColor("#07152B"),
                    Color.parseColor("#0B2347"),
                    Color.parseColor("#061121")
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, bgPaint)

            val dx = kotlin.math.cos(phase.toDouble()).toFloat() * w * 0.08f
            val dy = kotlin.math.sin(phase.toDouble()).toFloat() * h * 0.05f

            // Top-right Ocean Sky Refraction Orb
            drawOrb(canvas, w * 0.82f + dx, h * 0.14f + dy, w * 0.56f, Color.argb(128, 14, 165, 233))
            // Mid-left Sapphire Depth Orb
            drawOrb(canvas, w * 0.16f - dx, h * 0.44f - dy, w * 0.52f, Color.argb(110, 37, 99, 235))
            // Bottom-right Ice Mint Specular Orb
            drawOrb(canvas, w * 0.76f - dx * 0.6f, h * 0.82f + dy, w * 0.48f, Color.argb(72, 56, 189, 248))
        }

        private fun drawOrb(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
            orbPaint.shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(color, Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radius, orbPaint)
        }
    }

    /**
     * Optical Liquid Glass surface drawable for cards, pills, and floating bottom bar.
     */
    class OpticalGlassDrawable(
        private val density: Float,
        private val cornerDp: Float = 24f,
        private val baseColor: Int = Color.argb(42, 235, 245, 255),
        private val rimAlpha: Int = 148,
        private val accentTint: Int = Color.TRANSPARENT
    ) : Drawable() {

        private val rect = RectF()
        private val innerRect = RectF()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val outerEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.9f * density
            color = Color.argb(90, 0, 8, 22)
        }
        private val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.15f * density
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return

            val inset = 0.6f * density
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
            val r = (cornerDp * density).coerceAtMost(rect.height() * 0.5f)

            // Frosted optical base
            fillPaint.color = baseColor
            canvas.drawRoundRect(rect, r, r, fillPaint)

            // Optional domain accent tint (e.g. primary sapphire CTA button)
            if (accentTint != Color.TRANSPARENT) {
                fillPaint.color = accentTint
                canvas.drawRoundRect(rect, r, r, fillPaint)
            }

            // Diagonal optical refraction sheen
            sheenPaint.shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    Color.argb(56, 255, 255, 255),
                    Color.argb(8, 255, 255, 255),
                    Color.argb(22, 125, 211, 252)
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, r, r, sheenPaint)

            // Darkened outer edge + luminous specular inner rim
            canvas.drawRoundRect(rect, r, r, outerEdgePaint)

            val inInset = 1.3f * density
            innerRect.set(b.left + inInset, b.top + inInset, b.right - inInset, b.bottom - inInset)
            val ir = (r - 0.8f * density).coerceAtLeast(4f)
            innerRimPaint.shader = LinearGradient(
                innerRect.left, innerRect.top, innerRect.right, innerRect.bottom,
                intArrayOf(
                    Color.argb(rimAlpha, 255, 255, 255),
                    Color.argb((rimAlpha * 0.22f).toInt(), 255, 255, 255),
                    Color.argb((rimAlpha * 0.65f).toInt(), 255, 255, 255)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(innerRect, ir, ir, innerRimPaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /**
     * Native iOS 27 Liquid Glass animated toggle switch (60/120Hz smooth knob slide + jelly stretch).
     */
    class IosGlassToggle(context: Context) : View(context) {
        private val d = context.resources.displayMetrics.density
        private val trackRect = RectF()
        private val knobRect = RectF()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
        }

        private var progress = 0f
        private var checked = false
        private var onChanged: ((Boolean) -> Unit)? = null
        private var anim: ValueAnimator? = null

        init {
            isClickable = true
            setOnClickListener {
                setChecked(!checked, animate = true, notify = true)
            }
        }

        fun setOnCheckedChangeListener(cb: (Boolean) -> Unit) {
            onChanged = cb
        }

        fun isChecked(): Boolean = checked

        fun setChecked(value: Boolean, animate: Boolean = false, notify: Boolean = false) {
            checked = value
            val target = if (value) 1f else 0f
            anim?.cancel()
            if (animate) {
                anim = ValueAnimator.ofFloat(progress, target).apply {
                    duration = 230L
                    interpolator = OvershootInterpolator(1.1f)
                    addUpdateListener {
                        progress = (it.animatedValue as Float).coerceIn(0f, 1f)
                        invalidate()
                    }
                    start()
                }
            } else {
                progress = target
                invalidate()
            }
            if (notify) onChanged?.invoke(checked)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension((52 * d).toInt(), (30 * d).toInt())
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val pad = 1.5f * d
            trackRect.set(pad, pad, w - pad, h - pad)
            val r = trackRect.height() * 0.5f

            // Interpolate off frosted glass -> iOS Emerald Green
            val bgR = (255 + (48 - 255) * progress).toInt()
            val bgG = (255 + (209 - 255) * progress).toInt()
            val bgB = (255 + (88 - 255) * progress).toInt()
            val bgA = (56 + (235 - 56) * progress).toInt()
            paint.color = Color.argb(bgA, bgR, bgG, bgB)
            canvas.drawRoundRect(trackRect, r, r, paint)

            rimPaint.color = Color.argb(if (checked) 120 else 95, 255, 255, 255)
            canvas.drawRoundRect(trackRect, r, r, rimPaint)

            // Glossy white pill knob
            val knobPad = 3.2f * d
            val knobSize = trackRect.height() - knobPad * 2f
            val travel = trackRect.width() - knobSize - knobPad * 2f
            val left = trackRect.left + knobPad + travel * progress
            val top = trackRect.top + knobPad
            knobRect.set(left, top, left + knobSize, top + knobSize)

            paint.color = Color.WHITE
            paint.setShadowLayer(4f * d, 0f, 1.5f * d, Color.argb(70, 0, 0, 0))
            canvas.drawRoundRect(knobRect, knobSize * 0.5f, knobSize * 0.5f, paint)
            paint.clearShadowLayer()
        }
    }
}
