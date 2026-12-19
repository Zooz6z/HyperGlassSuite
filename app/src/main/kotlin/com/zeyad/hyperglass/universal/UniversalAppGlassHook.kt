package com.zeyad.hyperglass.universal

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import com.zeyad.hyperglass.HyperGlassPrefs
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.ref.WeakReference

/**
 * Universal Per-App Liquid Glass Engine v1.4 (WhatsApp, Telegram, Instagram, or ANY selected app):
 * - Top Toolbars / AppBars: Borderless translucent iOS 27 frost gradient with a hairline bottom
 *   specular divider ONLY (never a 4-sided gray box!).
 * - Bottom Navigation Bars: Detected by real window Y coordinates (getLocationInWindow) so
 *   nested bottom bars (like WhatsApp & Material 3) actually transform into a Floating Liquid Glass Pill.
 * - Dialogs & BottomSheets: Real Android 12+ GPU blur behind + soft rounded specular surface.
 * - Leaves custom FABs & search pills untouched to avoid layout overlaps or clipping.
 */
object UniversalAppGlassHook {

    private const val TAG_GLASS_APPLIED = 0x7F130001

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (!HyperGlassPrefs.isUniversalGlassEnabledFor(lpparam.packageName)) return
        hookActivityGlass()
        hookDialogGlass()
    }

    private fun hookActivityGlass() {
        try {
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onResume",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val act = param.thisObject as? Activity ?: return
                        if (!HyperGlassPrefs.isUniversalGlassEnabledFor(act.packageName)) return
                        val actRef = WeakReference(act)
                        val handler = Handler(Looper.getMainLooper())
                        for (delay in longArrayOf(80L, 320L, 850L)) {
                            handler.postDelayed({
                                val a = actRef.get() ?: return@postDelayed
                                if (!a.isFinishing && !a.isDestroyed) {
                                    applyGlassToActivity(a)
                                }
                            }, delay)
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("HyperGlass UniversalGlass Activity hook: ${t.message}")
        }
    }

    private fun hookDialogGlass() {
        try {
            XposedHelpers.findAndHookMethod(
                Dialog::class.java,
                "show",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val dlg = param.thisObject as? Dialog ?: return
                        val ctx = dlg.context ?: return
                        if (!HyperGlassPrefs.isUniversalGlassEnabledFor(ctx.packageName)) return
                        val w = dlg.window ?: return
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                                w.attributes.blurBehindRadius = 36
                                w.setBackgroundBlurRadius(32)
                            }
                            val decor = w.decorView
                            val d = ctx.resources.displayMetrics.density
                            val isDark = isDarkMode(ctx)
                            val intensity = HyperGlassPrefs.universalGlassIntensity()
                            decor.background = SoftPillGlassDrawable(
                                density = d,
                                cornerDp = 28f,
                                isDark = isDark,
                                intensity = intensity
                            )
                        } catch (_: Throwable) {
                        }
                    }
                }
            )
        } catch (_: Throwable) {
        }
    }

    private fun applyGlassToActivity(activity: Activity) {
        try {
            val decor = activity.window?.decorView as? ViewGroup ?: return
            if (decor.width <= 0 || decor.height <= 0) return
            val d = activity.resources.displayMetrics.density
            val isDark = isDarkMode(activity)
            val intensity = HyperGlassPrefs.universalGlassIntensity()
            val floatingNav = HyperGlassPrefs.universalFloatingNav()
            val loc = IntArray(2)

            val stack = ArrayDeque<View>()
            stack.add(decor)
            while (stack.isNotEmpty()) {
                val v = stack.removeFirst()
                if (v.visibility != View.VISIBLE || v.width <= 0 || v.height <= 0) continue

                val cls = v.javaClass.name
                val simple = v.javaClass.simpleName

                // 1. Top Toolbar / AppBarLayout -> Borderless iOS 27 Frosted Header (NO 4-sided box!)
                if (v.getTag(TAG_GLASS_APPLIED) != true &&
                    !hasGlassAncestor(v) &&
                    (simple.equals("Toolbar", ignoreCase = true) ||
                        simple.contains("AppBarLayout", ignoreCase = true) ||
                        cls.endsWith(".Toolbar")) &&
                    v.width >= (decor.width * 0.90f) &&
                    v.height in (44 * d).toInt()..(132 * d).toInt()
                ) {
                    v.getLocationInWindow(loc)
                    if (loc[1] <= (decor.height * 0.16f)) {
                        v.background = TopFrostChromeDrawable(d, isDark, intensity)
                        v.elevation = 0f
                        v.setTag(TAG_GLASS_APPLIED, true)
                    }
                }

                // 2. Bottom Navigation Bar -> Real Floating iOS 27 Liquid Glass Pill (using window Y!)
                if (floatingNav && v.getTag(TAG_GLASS_APPLIED) != true &&
                    !hasGlassAncestor(v) &&
                    (cls.contains("BottomNavigationView", ignoreCase = true) ||
                        cls.contains("NavigationBarView", ignoreCase = true) ||
                        simple.contains("BottomNav", ignoreCase = true) ||
                        simple.contains("NavigationBar", ignoreCase = true) ||
                        (simple.contains("TabLayout", ignoreCase = true) && v.width >= decor.width * 0.85f)) &&
                    v.width >= (decor.width * 0.82f) &&
                    v.height in (46 * d).toInt()..(112 * d).toInt()
                ) {
                    v.getLocationInWindow(loc)
                    if (loc[1] >= (decor.height * 0.65f)) {
                        // Allow parent to draw floating shadow cleanly without clipping
                        (v.parent as? ViewGroup)?.apply {
                            clipChildren = false
                            clipToPadding = false
                            setBackgroundColor(Color.TRANSPARENT)
                        }
                        val lp = v.layoutParams
                        if (lp is ViewGroup.MarginLayoutParams) {
                            val hMargin = (14 * d).toInt()
                            val bMargin = (10 * d).toInt()
                            if (lp.leftMargin < hMargin) lp.leftMargin = hMargin
                            if (lp.rightMargin < hMargin) lp.rightMargin = hMargin
                            if (lp.bottomMargin < bMargin) lp.bottomMargin = bMargin
                            v.layoutParams = lp
                        }
                        v.background = SoftPillGlassDrawable(
                            density = d,
                            cornerDp = 30f,
                            isDark = isDark,
                            intensity = intensity
                        )
                        v.clipToOutline = true
                        v.outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(view: View, outline: Outline) {
                                outline.setRoundRect(0, 0, view.width, view.height, 30f * d)
                            }
                        }
                        v.elevation = 12f * d
                        v.setTag(TAG_GLASS_APPLIED, true)
                    }
                }

                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) stack.add(v.getChildAt(i))
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun hasGlassAncestor(v: View): Boolean {
        var p = v.parent
        var depth = 0
        while (p is View && depth < 5) {
            if (p.getTag(TAG_GLASS_APPLIED) == true) return true
            p = p.parent
            depth++
        }
        return false
    }

    private fun isDarkMode(ctx: Context): Boolean {
        return (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    /**
     * Borderless iOS 27 top navigation bar frost with ONLY a 0.7dp subtle bottom hairline.
     */
    private class TopFrostChromeDrawable(
        private val d: Float,
        private val isDark: Boolean,
        private val intensity: Int
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.7f * d
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val topAlpha = (185 + (intensity * 0.55f)).toInt().coerceIn(170, 242)
            val botAlpha = (155 + (intensity * 0.55f)).toInt().coerceIn(145, 224)

            fillPaint.shader = LinearGradient(
                0f, b.top.toFloat(), 0f, b.bottom.toFloat(),
                if (isDark) {
                    intArrayOf(Color.argb(topAlpha, 16, 22, 34), Color.argb(botAlpha, 20, 28, 42))
                } else {
                    intArrayOf(Color.argb(topAlpha, 248, 251, 255), Color.argb(botAlpha, 238, 245, 252))
                },
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(b, fillPaint)

            linePaint.color = if (isDark) Color.argb(38, 255, 255, 255) else Color.argb(24, 15, 23, 42)
            val y = b.bottom - 0.5f * d
            canvas.drawLine(b.left.toFloat(), y, b.right.toFloat(), y, linePaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /**
     * Clean iOS 27 Floating Liquid Glass Pill (luminous top specular rim, zero harsh gray box!).
     */
    private class SoftPillGlassDrawable(
        private val density: Float,
        private val cornerDp: Float,
        private val isDark: Boolean,
        private val intensity: Int
    ) : Drawable() {
        private val rect = RectF()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f * density
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val inset = 0.8f * density
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
            val r = (cornerDp * density).coerceAtMost(rect.height() * 0.5f)

            val alpha = (175 + (intensity * 0.62f)).toInt().coerceIn(165, 240)
            fillPaint.color = if (isDark) {
                Color.argb(alpha, 20, 27, 40)
            } else {
                Color.argb(alpha, 246, 250, 255)
            }
            canvas.drawRoundRect(rect, r, r, fillPaint)

            // Soft top-to-bottom optical specular sheen
            sheenPaint.shader = LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                if (isDark) {
                    intArrayOf(Color.argb(46, 255, 255, 255), Color.argb(0, 255, 255, 255))
                } else {
                    intArrayOf(Color.argb(145, 255, 255, 255), Color.argb(18, 224, 242, 254))
                },
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, r, r, sheenPaint)

            // Crisp translucent glass rim (white highlight top -> subtle cool edge bottom)
            rimPaint.shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                if (isDark) {
                    intArrayOf(Color.argb(110, 255, 255, 255), Color.argb(30, 148, 163, 184), Color.argb(72, 125, 211, 252))
                } else {
                    intArrayOf(Color.argb(235, 255, 255, 255), Color.argb(36, 15, 23, 42), Color.argb(175, 255, 255, 255))
                },
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, r, r, rimPaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
