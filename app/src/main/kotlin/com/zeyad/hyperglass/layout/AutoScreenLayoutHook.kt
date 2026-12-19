package com.zeyad.hyperglass.layout

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import com.zeyad.hyperglass.HyperGlassPrefs
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Auto Screen Layout Hook:
 * Enforces seamless edge-to-edge display cutout layout (no black letterbox bars)
 * and smooth adaptive layout alignment across scoped apps.
 */
object AutoScreenLayoutHook {

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (!HyperGlassPrefs.enableAutoLayout()) return
        if (lpparam.packageName == HyperGlassPrefs.PKG) return

        try {
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onResume",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (!HyperGlassPrefs.enableAutoLayout()) return
                        val act = param.thisObject as? Activity ?: return
                        val w = act.window ?: return
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                val lp = w.attributes
                                if (lp.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
                                    lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                                    w.attributes = lp
                                }
                            }
                        } catch (_: Throwable) {
                        }
                    }
                }
            )
        } catch (_: Throwable) {
        }
    }
}
