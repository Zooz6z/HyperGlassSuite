package com.zeyad.hyperglass.universal

import android.app.Activity
import android.app.Dialog
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import com.zeyad.hyperglass.HyperGlassPrefs
import com.zeyad.hyperglass.LiquidGlassUiKit
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.ref.WeakReference

/**
 * Universal Per-App Liquid Glass Engine (WhatsApp, Telegram, Instagram, or ANY selected app!):
 * Transforms:
 * - Top AppBars / Toolbars into translucent optical Liquid Glass chrome
 * - Bottom Navigation Bars into floating iOS 27 Liquid Glass Pill Bars
 * - Dialogs & BottomSheets into GPU-blurred Liquid Glass surfaces (Android 12+ setBackgroundBlurRadius)
 * - Floating Action Buttons (FABs) into optical specular glass buttons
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
                        for (delay in longArrayOf(60L, 280L, 750L)) {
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
                                w.attributes.blurBehindRadius = 38
                                w.setBackgroundBlurRadius(34)
                            }
                            val decor = w.decorView
                            val d = ctx.resources.displayMetrics.density
                            val isDark = isDarkMode(ctx)
                            val intensity = HyperGlassPrefs.universalGlassIntensity()
                            val alpha = (150 + (intensity * 0.7f)).toInt().coerceIn(135, 228)
                            val base = if (isDark) Color.argb(alpha, 20, 26, 38) else Color.argb(alpha, 245, 249, 255)
                            decor.background = LiquidGlassUiKit.OpticalGlassDrawable(
                                density = d,
                                cornerDp = 28f,
                                baseColor = base,
                                rimAlpha = if (isDark) 150 else 210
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
            val d = activity.resources.displayMetrics.density
            val isDark = isDarkMode(activity)
            val intensity = HyperGlassPrefs.universalGlassIntensity()
            val floatingNav = HyperGlassPrefs.universalFloatingNav()

            val barAlpha = (135 + (intensity * 0.85f)).toInt().coerceIn(120, 228)
            val barBase = if (isDark) Color.argb(barAlpha, 18, 24, 36) else Color.argb(barAlpha, 244, 248, 254)
            val rimAlpha = if (isDark) 135 else 195

            val stack = ArrayDeque<View>()
            stack.add(decor)
            while (stack.isNotEmpty()) {
                val v = stack.removeFirst()
                val cls = v.javaClass.name
                val simple = v.javaClass.simpleName

                // 1. Top Toolbar / AppBarLayout
                if (v.getTag(TAG_GLASS_APPLIED) != true &&
                    (simple.contains("Toolbar", ignoreCase = true) ||
                        simple.contains("AppBarLayout", ignoreCase = true)) &&
                    v.height in (44 * d).toInt()..(130 * d).toInt()
                ) {
                    v.background = LiquidGlassUiKit.OpticalGlassDrawable(
                        density = d,
                        cornerDp = 0f,
                        baseColor = barBase,
                        rimAlpha = rimAlpha / 2
                    )
                    v.elevation = 0f
                    v.setTag(TAG_GLASS_APPLIED, true)
                }

                // 2. Bottom Navigation Bar -> Floating iOS 27 Liquid Glass Pill!
                if (floatingNav && v.getTag(TAG_GLASS_APPLIED) != true &&
                    (cls.contains("BottomNavigationView", ignoreCase = true) ||
                        cls.contains("NavigationBarView", ignoreCase = true) ||
                        simple.contains("BottomNav", ignoreCase = true) ||
                        simple.contains("TabLayout", ignoreCase = true)) &&
                    v.height in (46 * d).toInt()..(105 * d).toInt() &&
                    v.top > (decor.height * 0.65f)
                ) {
                    val lp = v.layoutParams
                    if (lp is ViewGroup.MarginLayoutParams) {
                        val hMargin = (14 * d).toInt()
                        val bMargin = (10 * d).toInt()
                        lp.leftMargin = hMargin
                        lp.rightMargin = hMargin
                        lp.bottomMargin = maxOf(lp.bottomMargin, bMargin)
                        v.layoutParams = lp
                    }
                    v.background = LiquidGlassUiKit.OpticalGlassDrawable(
                        density = d,
                        cornerDp = 28f,
                        baseColor = barBase,
                        rimAlpha = rimAlpha
                    )
                    v.clipToOutline = true
                    v.outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            outline.setRoundRect(0, 0, view.width, view.height, 28f * d)
                        }
                    }
                    v.elevation = 10f * d
                    v.setTag(TAG_GLASS_APPLIED, true)
                }

                // 3. Floating Action Buttons -> Optical Liquid Glass Pill
                if (v.getTag(TAG_GLASS_APPLIED) != true &&
                    simple.contains("FloatingActionButton", ignoreCase = true)
                ) {
                    v.clipToOutline = true
                    v.outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            val r = minOf(view.width, view.height) * 0.34f
                            outline.setRoundRect(0, 0, view.width, view.height, r)
                        }
                    }
                    v.setTag(TAG_GLASS_APPLIED, true)
                }

                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) stack.add(v.getChildAt(i))
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun isDarkMode(ctx: android.content.Context): Boolean {
        return (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }
}
