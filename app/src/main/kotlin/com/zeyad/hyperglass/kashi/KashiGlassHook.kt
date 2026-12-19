package com.zeyad.hyperglass.kashi

import com.zeyad.hyperglass.HyperGlassPrefs

import android.graphics.RectF
import android.view.View
import dalvik.system.BaseDexClassLoader
import dalvik.system.PathClassLoader
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

object KashiGlassHook {

        private const val TAG = "KashiGlassDetail"
        private const val CLS_CONN_VIEW = "com.kashi.ios.IosConnView"
        private const val CLS_EXPAND = "com.kashi.ios.IosExpand"
        private const val CLS_DETAIL = "com.kashi.ios.IosDetail"

        private val hookedLoaders = Collections.newSetFromMap(WeakHashMap<ClassLoader, Boolean>())

        // Tracks an IosExpand$Host that we auto-expanded from the collapsed Control Center page
        // so dismissing IosDetail cleanly returns the user straight back to the main page.
        @Volatile
        private var autoExpandedHostRef: WeakReference<Any>? = null

        @Volatile
        private var detailOpenedForAutoHost: Boolean = false

        private val KNOWN_DETAIL_SPECS = setOf(
            "wifi", "bt", "bluetooth", "cell", "cellular", "mobile", "data",
            "hotspot", "ap", "dnd", "sound", "volume", "miplay"
        )

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        val pkg = lpparam.packageName
        if (!HyperGlassPrefs.enableKashiGlass()) return
        if (pkg != "com.android.systemui" && pkg != "miui.systemui.plugin") return

        // 1. Try direct hook in case classes are already in this ClassLoader
        tryHookPluginClassLoader(lpparam.classLoader)

        // 2. In HyperOS, MIUISystemUIPlugin.apk is dynamically loaded by com.android.systemui
        //    via PathClassLoader. Intercept PathClassLoader creation once per plugin load
        //    (zero per-frame / runtime overhead).
        if (pkg == "com.android.systemui") {
            hookPluginPathClassLoader()
        }
    }

    private fun hookPluginPathClassLoader() {
        val hook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val dexPath = param.args.firstOrNull() as? String ?: return
                if (!dexPath.contains("SystemUIPlugin", ignoreCase = true) &&
                    !dexPath.contains("systemui.plugin", ignoreCase = true)
                ) {
                    return
                }
                val loader = param.thisObject as? ClassLoader ?: return
                tryHookPluginClassLoader(loader)
            }
        }

        try {
            XposedBridge.hookAllConstructors(BaseDexClassLoader::class.java, hook)
            XposedBridge.hookAllConstructors(PathClassLoader::class.java, hook)
            val loadedApk = XposedHelpers.findClassIfExists("android.app.LoadedApk", null)
            if (loadedApk != null) {
                XposedHelpers.findAndHookMethod(loadedApk, "getClassLoader", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val pkgName = runCatching { XposedHelpers.getObjectField(param.thisObject, "mPackageName") as? String }.getOrNull() ?: return
                        if (pkgName.contains("systemui.plugin", ignoreCase = true)) {
                            val cl = param.result as? ClassLoader ?: return
                            tryHookPluginClassLoader(cl)
                        }
                    }
                })
            }
        } catch (t: Throwable) {
            XposedBridge.log("[$TAG] ClassLoader hook failed: $t")
        }
    }

    @Synchronized
    private fun tryHookPluginClassLoader(loader: ClassLoader) {
        if (hookedLoaders.contains(loader)) return

        val connViewClass = XposedHelpers.findClassIfExists(CLS_CONN_VIEW, loader) ?: return
        val expandClass = XposedHelpers.findClassIfExists(CLS_EXPAND, loader) ?: return
        val detailClass = XposedHelpers.findClassIfExists(CLS_DETAIL, loader) ?: return

        hookedLoaders.add(loader)
        XposedBridge.log("[$TAG] Found Kashi iOS plugin classes in $loader")

        hookConnViewLongPress(connViewClass, expandClass, detailClass)
        hookDetailRemove(expandClass, detailClass)
    }

    private fun hookConnViewLongPress(
        connViewClass: Class<*>,
        expandClass: Class<*>,
        detailClass: Class<*>
    ) {
        try {
            XposedHelpers.findAndHookMethod(
                connViewClass,
                "longPress",
                String::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val connView = param.thisObject as? View ?: return
                            val spec = param.args[0] as? String ?: return

                            // Only intercept collapsed main Control Center page (mExpanded == false)
                            val isExpanded = XposedHelpers.getBooleanField(connView, "mExpanded")
                            if (isExpanded) return

                            // Verify tile exists and supports a detail panel; otherwise let stock
                            // longPress run (e.g., opens Settings for tiles without a detail popup).
                            val tile = XposedHelpers.callMethod(connView, "tile", spec) ?: return
                            if (!supportsDetailPopup(tile, spec)) return

                            // Cancel stock secondary dialog and smoothly open Kashi's authentic
                            // Liquid Glass IosDetail via IosExpand.
                            param.result = null
                            openGlassDetailFromCollapsed(connView, spec, expandClass, detailClass)
                        } catch (t: Throwable) {
                            // Fail-safe: never crash SystemUI, let original method run
                            XposedBridge.log("[$TAG] longPress hook fallback: $t")
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("[$TAG] Failed to hook IosConnView.longPress: $t")
        }
    }

    private fun supportsDetailPopup(tile: Any, spec: String): Boolean {
        try {
            val adapter = XposedHelpers.callMethod(tile, "getDetailAdapter")
            if (adapter != null) return true
        } catch (_: Throwable) {
        }
        try {
            val state = XposedHelpers.callMethod(tile, "getState")
            if (state != null) {
                val dual = XposedHelpers.getBooleanField(state, "dualTarget")
                if (dual) return true
            }
        } catch (_: Throwable) {
        }
        return KNOWN_DETAIL_SPECS.contains(spec.lowercase())
    }

    private fun openGlassDetailFromCollapsed(
        collapsedConnView: View,
        spec: String,
        expandClass: Class<*>,
        detailClass: Class<*>
    ) {
        // Trigger Kashi's native IosExpand.conn(IosConnView)
        XposedHelpers.callStaticMethod(expandClass, "conn", collapsedConnView)

        var attempts = 0
        val maxAttempts = 30 // ~480ms max wait

        val pollTask = object : Runnable {
            override fun run() {
                attempts++
                try {
                    val host = XposedHelpers.callStaticMethod(expandClass, "current")
                    if (host != null) {
                        val closing = runCatching {
                            XposedHelpers.getBooleanField(host, "closing")
                        }.getOrDefault(false)
                        if (closing) return

                        val expandedCard = XposedHelpers.getObjectField(host, "card") as? View
                        if (expandedCard != null && expandedCard.width > 0 && expandedCard.height > 0) {
                            val rect = runCatching {
                                XposedHelpers.callMethod(expandedCard, "cardOf", spec) as? RectF
                            }.getOrNull()

                            if (rect != null && !rect.isEmpty) {
                                autoExpandedHostRef = WeakReference(host)
                                detailOpenedForAutoHost = false

                                // Post 1 frame so the expanded card layout & blur shell are ready
                                expandedCard.post {
                                    try {
                                        XposedHelpers.callMethod(expandedCard, "longPress", spec)
                                        // Mark detail as opened once IosDetail attaches
                                        expandedCard.postDelayed({
                                            val showing = runCatching {
                                                XposedHelpers.callStaticMethod(
                                                    detailClass,
                                                    "showing"
                                                ) as Boolean
                                            }.getOrDefault(false)
                                            if (showing) {
                                                detailOpenedForAutoHost = true
                                            }
                                        }, 80L)
                                    } catch (t: Throwable) {
                                        XposedBridge.log("[$TAG] expanded longPress failed: $t")
                                        autoExpandedHostRef = null
                                    }
                                }
                                return
                            }
                        }
                    }
                } catch (t: Throwable) {
                    XposedBridge.log("[$TAG] poll error: $t")
                    return
                }

                if (attempts < maxAttempts) {
                    collapsedConnView.postDelayed(this, 16L)
                }
            }
        }

        collapsedConnView.postDelayed(pollTask, 16L)
    }

    private fun hookDetailRemove(expandClass: Class<*>, detailClass: Class<*>) {
        try {
            XposedHelpers.findAndHookMethod(
                detailClass,
                "remove",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val targetHost = autoExpandedHostRef?.get() ?: return
                            val detailHost = XposedHelpers.getObjectField(param.thisObject, "host")
                            if (detailHost === targetHost) {
                                autoExpandedHostRef = null
                                detailOpenedForAutoHost = false
                                // Smoothly dismiss the auto-expanded overlay right back to main CC
                                XposedHelpers.callStaticMethod(expandClass, "dismiss", arrayOf<Class<*>>(Runnable::class.java), null)
                            }
                        } catch (t: Throwable) {
                            XposedBridge.log("[$TAG] detail remove auto-dismiss error: $t")
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("[$TAG] Failed to hook IosDetail.remove: $t")
        }
    }
}