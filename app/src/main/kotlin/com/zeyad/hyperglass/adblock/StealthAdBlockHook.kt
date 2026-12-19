package com.zeyad.hyperglass.adblock

import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import com.zeyad.hyperglass.HyperGlassPrefs
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.net.InetAddress

/**
 * Multi-Layer Smart Stealth Ad-Blocker (NOT limited to WebView!):
 * 1. Network-Level DNS Hook (InetAddress.getAllByName / getByName) — silently sinkholes
 *    ad & Xiaomi/MIUI tracking hosts across ALL native HTTP clients (OkHttp, Cronet, HttpURLConnection).
 * 2. Native Ad SDK Collapse (AdMob, AppLovin, Unity, IronSource) — collapses banners cleanly to 0px
 *    without crashing or triggering anti-adblock dialogs.
 * 3. WebView Cosmetic & Anti-Adblock Bypass (bonus layer for embedded web views).
 */
object StealthAdBlockHook {

    private val BLOCKED_HOST_SUFFIXES = arrayOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "app-measurement.com",
        "applovin.com",
        "applvn.com",
        "unityads.unity3d.com",
        "vungle.com",
        "ironsrc.com",
        "supersonicads.com",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "criteo.net",
        "adcolony.com",
        "inmobi.com",
        "mopub.com",
        "chartboost.com",
        "startappservice.com",
        "pangle.io",
        "pangolin-sdk-toutiao.com",
        // Xiaomi / HyperOS system ad & telemetry hosts
        "api.ad.xiaomi.com",
        "sdkconfig.ad.xiaomi.com",
        "sdkconfig.ad.intl.xiaomi.com",
        "tracking.intl.miui.com",
        "data.mistat.xiaomi.com",
        "data.mistat.intl.xiaomi.com",
        "globalapi.ad.xiaomi.com"
    )

    private const val STEALTH_JS = """
        (function(){
          if (window.__hgStealthApplied) return;
          window.__hgStealthApplied = true;
          try {
            window.canRunAds = true;
            window.isAdBlockActive = false;
            window.adBlockDetected = false;
            window.google_ad_status = 1;
            window.adsbygoogle = window.adsbygoogle || { loaded: true, push: function(){} };
            var noop = function(){ return { onDetected:function(){return this;}, onNotDetected:function(cb){try{cb();}catch(e){} return this;}, check:function(){return false;}, setOption:function(){return this;} }; };
            window.fuckAdBlock = noop();
            window.blockAdBlock = noop();
            window.sniffAdBlock = noop();
            var css = 'ins.adsbygoogle, [id^="google_ads_iframe"], [id^="div-gpt-ad"], .ad-container, .ad-banner, .sponsored-ad, .taboola-container, iframe[src*="doubleclick.net"], iframe[src*="googlesyndication.com"] { display:none !important; height:0 !important; min-height:0 !important; opacity:0 !important; pointer-events:none !important; }';
            var st = document.createElement('style');
            st.type = 'text/css';
            st.appendChild(document.createTextNode(css));
            (document.head || document.documentElement).appendChild(st);
          } catch(e) {}
        })();
    """

    private val AD_VIEW_CLASSES = listOf(
        "com.google.android.gms.ads.BaseAdView",
        "com.google.android.gms.ads.AdView",
        "com.applovin.mediation.ads.MaxAdView",
        "com.unity3d.services.banners.BannerView",
        "com.ironsource.mediationsdk.IronSourceBannerLayout"
    )

    private val LOOPBACK: InetAddress by lazy { InetAddress.getByAddress(byteArrayOf(0, 0, 0, 0)) }

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (!HyperGlassPrefs.enableStealthAdBlock()) return
        hookDnsResolution()
        hookNativeAdViews(lpparam.classLoader)
        hookWebViewStealth()
    }

    private fun isAdHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val h = host.lowercase()
        for (suffix in BLOCKED_HOST_SUFFIXES) {
            if (h == suffix || h.endsWith(".$suffix")) return true
        }
        return false
    }

    private fun hookDnsResolution() {
        try {
            XposedHelpers.findAndHookMethod(
                InetAddress::class.java,
                "getAllByName",
                String::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (!HyperGlassPrefs.enableStealthAdBlock()) return
                        val host = param.args[0] as? String ?: return
                        if (isAdHost(host)) {
                            param.result = arrayOf(LOOPBACK)
                        }
                    }
                }
            )
            XposedHelpers.findAndHookMethod(
                InetAddress::class.java,
                "getByName",
                String::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (!HyperGlassPrefs.enableStealthAdBlock()) return
                        val host = param.args[0] as? String ?: return
                        if (isAdHost(host)) {
                            param.result = LOOPBACK
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("HyperGlass StealthAdBlock DNS hook: ${t.message}")
        }
    }

    private fun hookWebViewStealth() {
        try {
            XposedHelpers.findAndHookMethod(
                WebViewClient::class.java,
                "onPageFinished",
                WebView::class.java,
                String::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (!HyperGlassPrefs.enableStealthAdBlock()) return
                        val webView = param.args[0] as? WebView ?: return
                        try {
                            webView.evaluateJavascript(STEALTH_JS, null)
                        } catch (_: Throwable) {
                        }
                    }
                }
            )
        } catch (_: Throwable) {
        }
    }

    private fun hookNativeAdViews(cl: ClassLoader) {
        for (clsName in AD_VIEW_CLASSES) {
            val clazz = XposedHelpers.findClassIfExists(clsName, cl) ?: continue
            try {
                XposedBridge.hookAllMethods(clazz, "loadAd", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (!HyperGlassPrefs.enableStealthAdBlock()) return
                        val view = param.thisObject as? View
                        view?.post {
                            try {
                                view.visibility = View.GONE
                                view.layoutParams?.let {
                                    it.height = 0
                                    view.layoutParams = it
                                }
                            } catch (_: Throwable) {
                            }
                        }
                        param.result = null
                    }
                })
            } catch (_: Throwable) {
            }
        }
    }
}
