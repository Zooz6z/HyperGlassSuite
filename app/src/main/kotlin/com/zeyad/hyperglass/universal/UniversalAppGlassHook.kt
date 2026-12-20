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
 * Universal Per-App Liquid Glass Engine v1.5:
 * - Defeats R8/ProGuard obfuscation (WhatsApp, Telegram, Instagram, etc.) using 3-layer detection:
 *   1) Full superclass hierarchy walk (Toolbar, AppBarLayout, NavigationBarView, BottomNavigationView)
 *   2) Resource ID entry-name matching (toolbar, action_bar, bottom_bar, bottom_nav, tabs)
 *   3) Geometry + tab-count detection for custom obfuscated bottom navigation bars
 * - Hooks both Activity.onResume and Activity.onWindowFocusChanged so lazily inflated bars are caught.
 * - Renders high-contrast Glacier Liquid Glass frost (clearly visible on both Light & Dark apps)
 *   with borderless top chrome (hairline divider only) and a true floating 30dp bottom glass pill.
 */
object UniversalAppGlassHook {

    private const val TAG_GLASS_APPLIED = 0x7F130001

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (!HyperGlassPrefs.isUniversalGlassEnabledFor(lpparam.packageName)) return
        XposedBridge.log("HyperGlass UniversalGlass v1.5 active for ${lpparam.packageName}")
        hookActivityGlass()
        hookDialogGlass()
    }

    private fun hookActivityGlass() {
        val triggerHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val act = param.thisObject as? Activity ?: return
                if (!HyperGlassPrefs.isUniversalGlassEnabledFor(act.packageName)) return
                if (param.method.name == "onWindowFocusChanged" && param.args.firstOrNull() != true) return
                schedulePass(act)
            }
        }
        try {
            XposedHelpers.findAndHookMethod(Activity::class.java, "onResume", triggerHook)
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onWindowFocusChanged",
                Boolean::class.javaPrimitiveType,
                triggerHook
            )
        } catch (t: Throwable) {
            XposedBridge.log("HyperGlass UniversalGlass Activity hook: ${t.message}")
        }
    }

    private fun schedulePass(act: Activity) {
        val actRef = WeakReference(act)
        val handler = Handler(Looper.getMainLooper())
        for (delay in longArrayOf(60L, 260L, 700L)) {
            handler.postDelayed({
                val a = actRef.get() ?: return@postDelayed
                if (!a.isFinishing && !a.isDestroyed) {
                    applyGlassToActivity(a)
                }
            }, delay)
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
                                w.attributes.blurBehindRadius = 38
                                w.setBackgroundBlurRadius(34)
                            }
                            val decor = w.decorView
                            val d = ctx.resources.displayMetrics.density
                            val isDark = isDarkMode(ctx)
                            val intensity = HyperGlassPrefs.universalGlassIntensity()
                            decor.background = GlacierPillGlassDrawable(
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

            var topStyled = false
            var bottomStyled = false

            val stack = ArrayDeque<View>()
            stack.add(decor)
            while (stack.isNotEmpty()) {
                val v = stack.removeFirst()
                if (v.visibility != View.VISIBLE || v.width <= 0 || v.height <= 0) continue

                val resName = safeResName(activity, v.id)
                val isAlready = v.getTag(TAG_GLASS_APPLIED) == true

                // 1. Top Toolbar / Header Bar (class hierarchy OR resName) -> Borderless Glacier Frost
                if (!topStyled && !isAlready && !hasGlassAncestor(v) &&
                    v.width >= (decor.width * 0.88f) &&
                    v.height in (44 * d).toInt()..(125 * d).toInt() &&
                    (matchesSuperclass(v.javaClass, "Toolbar", "AppBarLayout", "ActionBarContainer") ||
                        resName.contains("toolbar", ignoreCase = true) ||
                        resName.contains("action_bar", ignoreCase = true) ||
                        resName == "header")
                ) {
                    v.getLocationInWindow(loc)
                    if (loc[1] <= (decor.height * 0.16f)) {
                        v.background = TopFrostChromeDrawable(d, isDark, intensity)
                        v.elevation = 2f * d
                        v.setTag(TAG_GLASS_APPLIED, true)
                        topStyled = true
                    }
                }

                // 2. Bottom Navigation Bar -> Real Floating iOS 27 Glacier Liquid Glass Pill
                if (floatingNav && !bottomStyled && !isAlready && !hasGlassAncestor(v) &&
                    v is ViewGroup &&
                    v.width >= (decor.width * 0.82f) &&
                    v.height in (46 * d).toInt()..(110 * d).toInt()
                ) {
                    v.getLocationInWindow(loc)
                    val isAtBottom = loc[1] >= (decor.height * 0.72f) &&
                        (loc[1] + v.height) >= (decor.height * 0.86f)
                    if (isAtBottom) {
                        val isKnownBottomNav =
                            matchesSuperclass(
                                v.javaClass,
                                "BottomNavigationView",
                                "NavigationBarView",
                                "TabLayout"
                            ) ||
                                resName.contains("bottom_nav", ignoreCase = true) ||
                                resName.contains("bottom_bar", ignoreCase = true) ||
                                resName.contains("navigation_bar", ignoreCase = true) ||
                                resName.contains("tab_bar", ignoreCase = true) ||
                                resName == "tabs" ||
                                looksLikeHorizontalTabBar(v)

                        if (isKnownBottomNav) {
                            styleAsFloatingPill(v, d, isDark, intensity)
                            bottomStyled = true
                        }
                    }
                }

                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) stack.add(v.getChildAt(i))
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun styleAsFloatingPill(v: ViewGroup, d: Float, isDark: Boolean, intensity: Int) {
        // Walk up 2 parents to prevent shadow / pill clipping
        var p = v.parent
        var hops = 0
        while (p is ViewGroup && hops < 2) {
            p.clipChildren = false
            p.clipToPadding = false
            hops++
            p = p.parent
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

        v.background = GlacierPillGlassDrawable(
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
        v.elevation = 14f * d
        v.setTag(TAG_GLASS_APPLIED, true)
    }

    /**
     * Detects obfuscated bottom tab bars (like WhatsApp's 4-tab bar: Chats | Updates | Communities | Calls)
     * by verifying 3..6 horizontally distributed equal-ish clickable child items.
     */
    private fun looksLikeHorizontalTabBar(vg: ViewGroup): Boolean {
        val count = vg.childCount
        if (count in 3..6) {
            var visibleCount = 0
            for (i in 0 until count) {
                val c = vg.getChildAt(i)
                if (c.visibility == View.VISIBLE && c.width > 0) visibleCount++
            }
            if (visibleCount in 3..6) {
                val first = vg.getChildAt(0)
                val last = vg.getChildAt(count - 1)
                // Horizontal spread: last child is noticeably to the right of first child
                if (last.left > first.right - 8) return true
            }
        }
        // Sometimes BottomNavigationView wraps a single inner MenuView with 3..6 children
        if (count == 1) {
            val inner = vg.getChildAt(0) as? ViewGroup ?: return false
            if (inner.childCount in 3..6) {
                val first = inner.getChildAt(0)
                val last = inner.getChildAt(inner.childCount - 1)
                if (last.left > first.right - 8) return true
            }
        }
        return false
    }

    private fun matchesSuperclass(clazz: Class<*>, vararg tokens: String): Boolean {
        var cur: Class<*>? = clazz
        var depth = 0
        while (cur != null && depth < 7) {
            val name = cur.name
            for (t in tokens) {
                if (name.contains(t, ignoreCase = true)) return true
            }
            cur = cur.superclass
            depth++
        }
        return false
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

    private fun safeResName(ctx: Context, id: Int): String {
        if (id == View.NO_ID || id == 0) return ""
        return try {
            ctx.resources.getResourceEntryName(id)
        } catch (_: Throwable) {
            ""
        }
    }

    private fun isDarkMode(ctx: Context): Boolean {
        return (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    /**
     * Borderless iOS 27 Glacier Top Chrome (visible cool frost + subtle 0.8dp bottom hairline only).
     */
    private class TopFrostChromeDrawable(
        private val d: Float,
        private val isDark: Boolean,
        private val intensity: Int
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.85f * d
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val topAlpha = (205 + (intensity * 0.42f)).toInt().coerceIn(190, 246)
            val botAlpha = (182 + (intensity * 0.42f)).toInt().coerceIn(168, 234)

            fillPaint.shader = LinearGradient(
                0f, b.top.toFloat(), 0f, b.bottom.toFloat(),
                if (isDark) {
                    intArrayOf(Color.argb(topAlpha, 15, 24, 38), Color.argb(botAlpha, 22, 34, 54))
                } else {
                    intArrayOf(Color.argb(topAlpha, 232, 242, 255), Color.argb(botAlpha, 220, 236, 254))
                },
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(b, fillPaint)

            linePaint.color = if (isDark) Color.argb(56, 186, 230, 253) else Color.argb(42, 30, 64, 175)
            val y = b.bottom - 0.5f * d
            canvas.drawLine(b.left.toFloat(), y, b.right.toFloat(), y, linePaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    /**
     * Clearly visible iOS 27 Floating Glacier Liquid Glass Pill (high-contrast specular rim + cool frost).
     */
    private class GlacierPillGlassDrawable(
        private val density: Float,
        private val cornerDp: Float,
        private val isDark: Boolean,
        private val intensity: Int
    ) : Drawable() {
        private val rect = RectF()
        private val innerRect = RectF()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.9f * density
        }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.25f * density
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val inset = 0.7f * density
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
            val r = (cornerDp * density).coerceAtMost(rect.height() * 0.5f)

            val alpha = (200 + (intensity * 0.45f)).toInt().coerceIn(188, 245)
            fillPaint.color = if (isDark) {
                Color.argb(alpha, 19, 29, 46)
            } else {
                Color.argb(alpha, 232, 242, 255)
            }
            canvas.drawRoundRect(rect, r, r, fillPaint)

            // Diagonal optical refraction sheen
            sheenPaint.shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                if (isDark) {
                    intArrayOf(Color.argb(62, 255, 255, 255), Color.argb(10, 255, 255, 255), Color.argb(38, 56, 189, 248))
                } else {
                    intArrayOf(Color.argb(190, 255, 255, 255), Color.argb(30, 255, 255, 255), Color.argb(65, 186, 230, 253))
                },
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, r, r, sheenPaint)

            // Soft outer separation hairline
            outerPaint.color = if (isDark) Color.argb(85, 0, 0, 0) else Color.argb(38, 15, 23, 42)
            canvas.drawRoundRect(rect, r, r, outerPaint)

            // Bright inner specular glass rim
            val inInset = 1.4f * density
            innerRect.set(b.left + inInset, b.top + inInset, b.right - inInset, b.bottom - inInset)
            val ir = (r - 0.8f * density).coerceAtLeast(4f)
            rimPaint.shader = LinearGradient(
                innerRect.left, innerRect.top, innerRect.right, innerRect.bottom,
                if (isDark) {
                    intArrayOf(Color.argb(150, 255, 255, 255), Color.argb(38, 148, 163, 184), Color.argb(105, 125, 211, 252))
                } else {
                    intArrayOf(Color.argb(245, 255, 255, 255), Color.argb(85, 147, 197, 253), Color.argb(220, 255, 255, 255))
                },
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(innerRect, ir, ir, rimPaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
