package com.zeyad.hyperglass

import com.zeyad.hyperglass.adblock.StealthAdBlockHook
import com.zeyad.hyperglass.faceid.IosFaceIdHook
import com.zeyad.hyperglass.kashi.KashiGlassHook
import com.zeyad.hyperglass.layout.AutoScreenLayoutHook
import com.zeyad.hyperglass.liquidswitch.LiquidSwitchHook
import com.zeyad.hyperglass.notifications.Ios27SystemUiHook
import com.zeyad.hyperglass.notifications.NotificationStyleSettingsHook
import com.zeyad.hyperglass.settings.SettingsHook
import com.zeyad.hyperglass.universal.UniversalAppGlassHook
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Unified LSPosed/Vector entry point for HyperGlass Suite v1.3.
 */
class HyperGlassHookEntry : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        val pkg = lpparam.packageName

        if (pkg == HyperGlassPrefs.PKG) {
            try {
                XposedHelpers.findAndHookMethod(
                    "com.zeyad.hyperglass.MainActivity",
                    lpparam.classLoader,
                    "isModuleActive",
                    XC_MethodReplacement.returnConstant(true)
                )
            } catch (t: Throwable) {
                XposedBridge.log("HyperGlass: self-check hook failed: ${t.message}")
            }
            return
        }

        // 1. Settings Overhaul + 3rd Notification Style Card
        if (pkg == "com.android.settings") {
            SettingsHook.install(lpparam)
            NotificationStyleSettingsHook.install(lpparam)
        } else if (pkg == "com.miui.notification") {
            NotificationStyleSettingsHook.install(lpparam)
        }

        // 2. SystemUI: iOS 27 Notifications + Kashi Glass Details + Face ID HUD
        if (pkg == "com.android.systemui") {
            Ios27SystemUiHook.install(lpparam)
            KashiGlassHook.install(lpparam)
            IosFaceIdHook.install(lpparam)
        } else if (pkg == "miui.systemui.plugin") {
            KashiGlassHook.install(lpparam)
        } else if (pkg == "com.miui.securitycenter") {
            IosFaceIdHook.install(lpparam)
        }

        // 3. System-wide Liquid Switch Suite + Stealth AdBlock + Auto Screen Layout + Universal Per-App Glass
        LiquidSwitchHook.install(lpparam)
        StealthAdBlockHook.install(lpparam)
        AutoScreenLayoutHook.install(lpparam)
        UniversalAppGlassHook.install(lpparam)
    }
}
