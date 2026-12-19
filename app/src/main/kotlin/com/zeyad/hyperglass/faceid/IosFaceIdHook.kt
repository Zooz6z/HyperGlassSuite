package com.zeyad.hyperglass.faceid

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import com.zeyad.hyperglass.HyperGlassPrefs
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Authentic iOS 27 Liquid Glass Face ID HUD for HyperOS 4 App Lock (com.miui.securitycenter)
 * and System Biometric Auth prompts.
 */
object IosFaceIdHook {

    private const val TAG_HUD = "hyperglass_ios_faceid_hud"

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (!HyperGlassPrefs.enableFaceId()) return
        val pkg = lpparam.packageName
        if (pkg != "com.miui.securitycenter" && pkg != "com.android.systemui") return

        try {
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onResume",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (!HyperGlassPrefs.enableFaceId()) return
                        val act = param.thisObject as? Activity ?: return
                        val name = act.javaClass.name.lowercase()
                        val isAppLock = name.contains("confirmaccesscontrol") ||
                            name.contains("applock") ||
                            name.contains("biometric") ||
                            name.contains("authactivity")
                        if (!isAppLock) return
                        showFaceIdHud(act)
                    }
                }
            )
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "finish",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val act = param.thisObject as? Activity ?: return
                        val decor = act.window?.decorView as? ViewGroup ?: return
                        val hud = decor.findViewWithTag<IosFaceIdHudView>(TAG_HUD) ?: return
                        hud.markSuccess()
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("HyperGlass FaceID hook error: ${t.message}")
        }
    }

    private fun showFaceIdHud(activity: Activity) {
        try {
            val decor = activity.window?.decorView as? ViewGroup ?: return
            if (decor.findViewWithTag<View>(TAG_HUD) != null) return

            val d = activity.resources.displayMetrics.density
            val sizePx = (144 * d).toInt()
            val hud = IosFaceIdHudView(activity).apply {
                tag = TAG_HUD
                alpha = 0f
                scaleX = 0.84f
                scaleY = 0.84f
            }

            val lp = FrameLayout.LayoutParams(sizePx, sizePx).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                topMargin = (92 * d).toInt()
            }
            decor.addView(hud, lp)
            hud.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            hud.startScanning()

            // Auto-hide gracefully after 4.5s if user switches to PIN/pattern
            Handler(Looper.getMainLooper()).postDelayed({
                if (hud.parent != null) {
                    hud.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(220L)
                        .withEndAction { (hud.parent as? ViewGroup)?.removeView(hud) }
                        .start()
                }
            }, 4500L)
        } catch (_: Throwable) {
        }
    }

    private class IosFaceIdHudView(context: Context) : View(context) {
        private val d = context.resources.displayMetrics.density
        private val cardRect = RectF()
        private var pulse = 0f
        private var success = false
        private var animator: ValueAnimator? = null

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * d
        }
        private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 3.2f * d
            color = Color.WHITE
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            textSize = 13f * d
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }

        fun startScanning() {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1100L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener {
                    pulse = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun markSuccess() {
            success = true
            animator?.cancel()
            invalidate()
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            animator?.cancel()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val inset = 2f * d
            cardRect.set(inset, inset, w - inset, h - inset)
            val corner = 30f * d

            // iOS 27 Dark Liquid Glass Surface
            bgPaint.color = Color.argb(205, 18, 22, 32)
            canvas.drawRoundRect(cardRect, corner, corner, bgPaint)

            rimPaint.shader = LinearGradient(
                cardRect.left, cardRect.top, cardRect.right, cardRect.bottom,
                intArrayOf(
                    Color.argb(170, 255, 255, 255),
                    Color.argb(40, 255, 255, 255),
                    Color.argb(110, 255, 255, 255)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(cardRect, corner, corner, rimPaint)

            val cx = w * 0.5f
            val cy = h * 0.43f
            val box = 26f * d

            if (success) {
                glyphPaint.color = Color.parseColor("#30D158")
                canvas.drawCircle(cx, cy, box * 0.95f, glyphPaint)
                val check = Path().apply {
                    moveTo(cx - 11f * d, cy + 1f * d)
                    lineTo(cx - 3f * d, cy + 9f * d)
                    lineTo(cx + 12f * d, cy - 8f * d)
                }
                canvas.drawPath(check, glyphPaint)
                canvas.drawText("Face ID", cx, h - 18f * d, labelPaint)
                return
            }

            // Animated iOS Face ID Scanning Brackets + Face Glyph
            val scale = 0.94f + (pulse * 0.08f)
            canvas.save()
            canvas.scale(scale, scale, cx, cy)
            glyphPaint.color = Color.argb((200 + pulse * 55).toInt(), 255, 255, 255)

            val arm = 10f * d
            val l = cx - box
            val t = cy - box
            val r = cx + box
            val b = cy + box
            // 4 rounded corner brackets
            drawCorner(canvas, l, t, arm, 1f, 1f)
            drawCorner(canvas, r, t, arm, -1f, 1f)
            drawCorner(canvas, l, b, arm, 1f, -1f)
            drawCorner(canvas, r, b, arm, -1f, -1f)

            // Eyes
            canvas.drawLine(cx - 9f * d, cy - 6f * d, cx - 9f * d, cy - 1f * d, glyphPaint)
            canvas.drawLine(cx + 9f * d, cy - 6f * d, cx + 9f * d, cy - 1f * d, glyphPaint)
            // Nose
            val nose = Path().apply {
                moveTo(cx + 1f * d, cy - 6f * d)
                lineTo(cx + 1f * d, cy + 3f * d)
                lineTo(cx - 2f * d, cy + 3f * d)
            }
            canvas.drawPath(nose, glyphPaint)
            // Smile arc
            val smile = RectF(cx - 10f * d, cy + 2f * d, cx + 10f * d, cy + 14f * d)
            canvas.drawArc(smile, 20f, 140f, false, glyphPaint)
            canvas.restore()

            canvas.drawText("Face ID", cx, h - 18f * d, labelPaint)
        }

        private fun drawCorner(canvas: Canvas, x: Float, y: Float, arm: Float, dx: Float, dy: Float) {
            val p = Path().apply {
                moveTo(x, y + dy * arm)
                lineTo(x, y)
                lineTo(x + dx * arm, y)
            }
            canvas.drawPath(p, glyphPaint)
        }
    }
}
