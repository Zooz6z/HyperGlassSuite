package com.zeyad.hyperglass.notifications

import com.zeyad.hyperglass.HyperGlassPrefs

import android.content.Context
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Clean HyperOS 4 + HyperLight-native iOS 27 Notification Styler (v1.2):
 * - NEVER sets row.foreground or overrides row.outlineProvider on ExpandableNotificationRow
 *   (completely eliminates middle overlap lines & restores 100% smooth native bottom collapse!)
 * - Compact iPhone-style Heads-Up Banner: when pinned/heads-up, shrinks to sleek 2-line iOS
 *   floating pill (hides action buttons while floating, 94% compact width, tight padding)
 * - Clean iOS 27 typography, squircle primary app icon, hidden expand chevron, adaptive glass pills
 */
object Ios27SystemUiHook {

    @Volatile
    private var observerRegistered = false

    @Volatile
    private var cachedEnabled: Boolean? = null

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        hookExpandableNotificationRow(lpparam.classLoader)
    }

    private fun ensureObserver(context: Context) {
        if (observerRegistered) return
        synchronized(this) {
            if (observerRegistered) return
            try {
                val appCtx = context.applicationContext ?: context
                cachedEnabled = HyperGlassPrefs.isIos27StyleActive(appCtx)
                appCtx.contentResolver.registerContentObserver(
                    Settings.Global.getUriFor(HyperGlassPrefs.GLOBAL_KEY_IOS27_STYLE),
                    false,
                    object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            cachedEnabled = HyperGlassPrefs.isIos27StyleActive(appCtx)
                        }
                    }
                )
                observerRegistered = true
            } catch (_: Throwable) {
            }
        }
    }

    private fun isActive(context: Context): Boolean {
        ensureObserver(context)
        return cachedEnabled ?: HyperGlassPrefs.isIos27StyleActive(context)
    }

    private fun hookExpandableNotificationRow(cl: ClassLoader) {
        val rowClass = XposedHelpers.findClassIfExists(
            "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow",
            cl
        ) ?: return

        val restyleHook = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val row = param.thisObject as? ViewGroup ?: return
                val ctx = row.context ?: return
                if (!isActive(ctx)) return
                styleNotificationRow(row, ctx)
            }
        }

        for (method in listOf("onFinishInflate", "onNotificationUpdated", "setPinned", "setHeadsUp")) {
            try {
                XposedBridge.hookAllMethods(rowClass, method, restyleHook)
            } catch (_: Throwable) {
            }
        }
    }

    private fun isRowHeadsUpPinned(row: ViewGroup): Boolean {
        return try {
            val pinned = (XposedHelpers.callMethod(row, "isPinned") as? Boolean) == true
            val headsUp = (XposedHelpers.callMethod(row, "isHeadsUp") as? Boolean) == true
            pinned || headsUp
        } catch (_: Throwable) {
            false
        }
    }

    private fun styleNotificationRow(row: ViewGroup, ctx: Context) {
        try {
            val density = ctx.resources.displayMetrics.density
            val squircleIcons = HyperGlassPrefs.squircleIcons()
            val hideChevron = HyperGlassPrefs.hideChevron()
            val pillActions = HyperGlassPrefs.pillActions()
            val isHeadsUp = HyperGlassPrefs.compactHeadsUp() && isRowHeadsUpPinned(row)

            // Compact iPhone floating banner sizing ONLY while heads-up pinned;
            // keep 1.0x full native geometry inside Lock Screen & Notification Shade so collapse works 100%!
            if (isHeadsUp) {
                if (row.scaleX != 0.94f) row.scaleX = 0.94f
                if (row.scaleY != 0.94f) row.scaleY = 0.94f
            } else {
                if (row.scaleX != 1f) row.scaleX = 1f
                if (row.scaleY != 1f) row.scaleY = 1f
            }

            val candidateIcons = mutableListOf<Pair<ImageView, String>>()

            val stack = ArrayDeque<View>()
            stack.add(row)
            while (stack.isNotEmpty()) {
                val v = stack.removeFirst()
                val resName = safeResName(ctx, v.id)

                // 1. Keep expand button clickable at all times so manual notification expand ALWAYS works
                if (resName.contains("expand_button") || resName == "expand_button_icon") {
                    if (v.visibility == View.GONE) v.visibility = View.VISIBLE
                    v.alpha = if (hideChevron) 0f else 1f
                }

                // 2. Hide redundant Android header bullet separator ("•")
                if (resName.contains("header_text_divider") || resName.contains("time_divider")) {
                    v.visibility = View.GONE
                }

                // 3. Compact iPhone Heads-Up: hide action button bar while floating, show normally in shade
                if (resName == "actions_container" || resName == "actions") {
                    if (isHeadsUp) {
                        v.visibility = View.GONE
                    } else if (v.visibility == View.GONE) {
                        v.visibility = View.VISIBLE
                    }
                }

                // 4. Collect primary app icons for smart single-icon squircle framing
                if (squircleIcons && v is ImageView && v.visibility == View.VISIBLE &&
                    (resName == "icon" || resName == "app_icon" || resName == "miui_app_icon")
                ) {
                    candidateIcons.add(v to resName)
                }

                // 5. Clean iOS 27 typography (preserving HyperLight's adaptive text colors!)
                if (v is TextView) {
                    when (resName) {
                        "title", "header_title" -> {
                            v.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                            v.textSize = if (isHeadsUp) 14f else 14.5f
                            v.maxLines = 1
                            v.ellipsize = TextUtils.TruncateAt.END
                        }
                        "text", "big_text", "inbox_text0", "inbox_text1" -> {
                            v.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                            v.textSize = if (isHeadsUp) 13f else 13.5f
                            v.setLineSpacing(1.0f * density, 1.04f)
                            if (isHeadsUp) {
                                v.maxLines = 2
                                v.ellipsize = TextUtils.TruncateAt.END
                            } else {
                                v.maxLines = Integer.MAX_VALUE
                            }
                        }
                        "time", "chronometer" -> {
                            v.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                            v.textSize = 11.5f
                            v.gravity = Gravity.END or Gravity.CENTER_VERTICAL
                        }
                        "app_name_text" -> {
                            v.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                            v.textSize = 11.5f
                        }
                    }
                }

                // 6. Adaptive translucent iOS 27 pill action buttons (checks actual text luminance)
                if (pillActions && v is Button && resName.startsWith("action")) {
                    val isLightText = isColorLight(v.currentTextColor)
                    v.background = Ios27ActionPillDrawable(density, lightTextOnDarkPill = isLightText)
                    v.isAllCaps = false
                    v.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    val hPad = (14 * density).toInt()
                    val vPad = (5 * density).toInt()
                    v.setPadding(hPad, vPad, hPad, vPad)
                }

                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        stack.add(v.getChildAt(i))
                    }
                }
            }

            // Smart squircle icon framing: only clip primary icons (>= 24dp), never small badges
            if (squircleIcons && candidateIcons.isNotEmpty()) {
                val minAppIconPx = (24 * density).toInt()
                for ((iv, _) in candidateIcons) {
                    val w = iv.layoutParams?.width ?: iv.width
                    val h = iv.layoutParams?.height ?: iv.height
                    if (w >= minAppIconPx && h >= minAppIconPx) {
                        clipSquircle(iv, density)
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun clipSquircle(iv: ImageView, density: Float) {
        try {
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.clipToOutline = true
            iv.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, outline: Outline) {
                    val r = (v.width.coerceAtMost(v.height) * 0.26f).coerceAtLeast(8f * density)
                    outline.setRoundRect(0, 0, v.width, v.height, r)
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun isColorLight(color: Int): Boolean {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        val luma = (0.299 * r + 0.587 * g + 0.114 * b)
        return luma > 150.0
    }

    private fun safeResName(ctx: Context, id: Int): String {
        if (id == View.NO_ID || id == 0) return ""
        return try {
            ctx.resources.getResourceEntryName(id)
        } catch (_: Throwable) {
            ""
        }
    }
}
