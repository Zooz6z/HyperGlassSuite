package com.zeyad.hyperglass.notifications

import com.zeyad.hyperglass.HyperGlassPrefs

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.ref.WeakReference

/**
 * Injects a native-feeling 3rd option ("iOS 27") right next to "Classic" and "Android"
 * inside HyperOS 4 Settings -> Notifications & status bar -> Notification shade.
 */
object NotificationStyleSettingsHook {

    private const val TAG_INJECTED_CARD = "zeyad_ios27_notif_style_card"
    private const val TAG_HOOKED_SIBLING = "zeyad_ios27_sibling_hooked"
    private const val TAG_OBSERVER_ATTACHED = 0x7F122701

    private val CLASSIC_LABELS = setOf("classic", "كلاسيكي", "التقليدي", "miui", "经典")
    private val ANDROID_LABELS = setOf("android", "أندرويد", "اندرويد", "原生")

    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        try {
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onResume",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        attachWatcher(activity)
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("IosLiquidNotifications: Settings hook error: ${t.message}")
        }
    }

    private fun attachWatcher(activity: Activity) {
        val decor = activity.window?.decorView ?: return
        if (decor.getTag(TAG_OBSERVER_ATTACHED) == true) {
            scanAndInject(activity, decor)
            return
        }
        decor.setTag(TAG_OBSERVER_ATTACHED, true)

        val actRef = WeakReference(activity)
        val decorRef = WeakReference(decor)
        val handler = Handler(Looper.getMainLooper())

        // Fast multi-pass check after resume (HyperOS PreferenceFragment inflates asynchronously)
        for (delay in longArrayOf(60L, 220L, 550L, 1100L)) {
            handler.postDelayed({
                val a = actRef.get() ?: return@postDelayed
                val d = decorRef.get() ?: return@postDelayed
                if (!a.isFinishing && !a.isDestroyed) {
                    scanAndInject(a, d)
                }
            }, delay)
        }

        decor.viewTreeObserver.addOnGlobalLayoutListener(
            ViewTreeObserver.OnGlobalLayoutListener {
                val a = actRef.get() ?: return@OnGlobalLayoutListener
                val d = decorRef.get() ?: return@OnGlobalLayoutListener
                if (!a.isFinishing && !a.isDestroyed) {
                    scanAndInject(a, d)
                }
            }
        )
    }

    private fun scanAndInject(activity: Activity, root: View) {
        try {
            if (root.findViewWithTag<View>(TAG_INJECTED_CARD) != null) {
                refreshSelectionVisuals(activity, root)
                return
            }

            var classicText: TextView? = null
            var androidText: TextView? = null

            val stack = ArrayDeque<View>()
            stack.add(root)
            while (stack.isNotEmpty()) {
                val v = stack.removeFirst()
                if (v is TextView) {
                    val txt = v.text?.toString()?.trim()?.lowercase() ?: ""
                    if (classicText == null && txt in CLASSIC_LABELS) {
                        classicText = v
                    } else if (androidText == null && txt in ANDROID_LABELS) {
                        androidText = v
                    }
                } else if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        stack.add(v.getChildAt(i))
                    }
                }
            }

            val cTv = classicText ?: return
            val aTv = androidText ?: return

            // Find lowest common ViewGroup holding Classic card and Android card
            val classicAncestors = collectAncestors(cTv)
            var commonParent: ViewGroup? = null
            var cur: View? = aTv
            while (cur != null) {
                val p = cur.parent as? ViewGroup ?: break
                if (p in classicAncestors) {
                    commonParent = p
                    break
                }
                cur = p
            }
            val row = commonParent ?: return

            val classicCard = findDirectChildContaining(row, cTv) ?: return
            val androidCard = findDirectChildContaining(row, aTv) ?: return
            if (classicCard === androidCard) return

            injectIos27Card(activity, row, classicCard, androidCard, cTv, aTv)
        } catch (t: Throwable) {
            XposedBridge.log("IosLiquidNotifications: scanAndInject error: ${t.message}")
        }
    }

    private fun injectIos27Card(
        activity: Activity,
        row: ViewGroup,
        classicCard: View,
        androidCard: View,
        classicLabel: TextView,
        androidLabel: TextView
    ) {
        val density = activity.resources.displayMetrics.density
        val isDark = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val iosActive = HyperGlassPrefs.isIos27StyleActive(activity)

        // Make Classic and Android share width cleanly with the 3rd card when inside a horizontal LinearLayout
        if (row is LinearLayout && row.orientation == LinearLayout.HORIZONTAL) {
            val spacing = (6 * density).toInt()
            listOf(classicCard, androidCard).forEach { sibling ->
                val lp = sibling.layoutParams
                if (lp is LinearLayout.LayoutParams) {
                    lp.width = 0
                    lp.weight = 1f
                    lp.marginStart = spacing / 2
                    lp.marginEnd = spacing / 2
                    sibling.layoutParams = lp
                }
            }
        }

        // Measure reference height of the preview graphic inside Classic card
        val sampleImage = findLargestImageOrGraphic(classicCard)
        val previewHeight = (sampleImage?.height?.takeIf { it > (80 * density) }
            ?: (156 * density).toInt())

        val cardContainer = LinearLayout(activity).apply {
            tag = TAG_INJECTED_CARD
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true
            isFocusable = true
            layoutParams = if (row is LinearLayout && row.orientation == LinearLayout.HORIZONTAL) {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (3 * density).toInt()
                    marginEnd = (3 * density).toInt()
                }
            } else {
                ViewGroup.MarginLayoutParams(
                    (110 * density).toInt(),
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = (8 * density).toInt()
                }
            }
        }

        val previewDrawable = Ios27SettingsPreviewDrawable(density, iosActive)
        val previewView = View(activity).apply {
            background = previewDrawable
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                previewHeight
            )
        }

        val labelView = TextView(activity).apply {
            text = "iOS 27"
            gravity = Gravity.CENTER
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(
                if (iosActive) Color.parseColor("#0D84FF")
                else if (isDark) Color.parseColor("#E5E5EA")
                else Color.parseColor("#1C1C1E")
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (10 * density).toInt()
            }
        }

        cardContainer.addView(previewView)
        cardContainer.addView(labelView)
        cardContainer.setTag(0x7F122702, previewDrawable)
        cardContainer.setTag(0x7F122703, labelView)

        cardContainer.setOnClickListener {
            HyperGlassPrefs.setIos27StyleGlobal(activity, true)
            previewDrawable.selected = true
            previewView.invalidate()
            labelView.setTextColor(Color.parseColor("#0D84FF"))
            dimSiblingSelection(classicCard, classicLabel, isDark)
            dimSiblingSelection(androidCard, androidLabel, isDark)
            Toast.makeText(activity, "iOS 27 Notification Style enabled", Toast.LENGTH_SHORT).show()
        }

        hookSiblingDeactivate(activity, classicCard, cardContainer, isDark)
        hookSiblingDeactivate(activity, androidCard, cardContainer, isDark)

        row.addView(cardContainer)

        if (iosActive) {
            dimSiblingSelection(classicCard, classicLabel, isDark)
            dimSiblingSelection(androidCard, androidLabel, isDark)
        }
    }

    private fun hookSiblingDeactivate(
        activity: Activity,
        sibling: View,
        iosCard: View,
        isDark: Boolean
    ) {
        if (sibling.getTag(0x7F122704) == TAG_HOOKED_SIBLING) return
        sibling.setTag(0x7F122704, TAG_HOOKED_SIBLING)

        // Wrap touch/click non-destructively so HyperOS's native Classic/Android selection still runs
        val existing = getExistingClickListener(sibling)
        if (existing != null) {
            sibling.setOnClickListener { v ->
                deactivateIosCard(activity, iosCard, isDark)
                restoreSiblingAlpha(sibling)
                existing.onClick(v)
            }
        } else {
            sibling.setOnTouchListener { _, _ ->
                deactivateIosCard(activity, iosCard, isDark)
                restoreSiblingAlpha(sibling)
                false
            }
        }
    }

    private fun deactivateIosCard(activity: Activity, iosCard: View, isDark: Boolean) {
        HyperGlassPrefs.setIos27StyleGlobal(activity, false)
        val preview = iosCard.getTag(0x7F122702) as? Ios27SettingsPreviewDrawable
        val label = iosCard.getTag(0x7F122703) as? TextView
        preview?.selected = false
        iosCard.invalidate()
        (iosCard as? ViewGroup)?.getChildAt(0)?.invalidate()
        label?.setTextColor(
            if (isDark) Color.parseColor("#E5E5EA") else Color.parseColor("#1C1C1E")
        )
    }

    private fun refreshSelectionVisuals(activity: Activity, root: View) {
        val iosCard = root.findViewWithTag<View>(TAG_INJECTED_CARD) ?: return
        val iosActive = HyperGlassPrefs.isIos27StyleActive(activity)
        val isDark = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val preview = iosCard.getTag(0x7F122702) as? Ios27SettingsPreviewDrawable
        val label = iosCard.getTag(0x7F122703) as? TextView
        if (preview != null && preview.selected != iosActive) {
            preview.selected = iosActive
            (iosCard as? ViewGroup)?.getChildAt(0)?.invalidate()
        }
        label?.setTextColor(
            if (iosActive) Color.parseColor("#0D84FF")
            else if (isDark) Color.parseColor("#E5E5EA")
            else Color.parseColor("#1C1C1E")
        )
    }

    private fun dimSiblingSelection(card: View, label: TextView, isDark: Boolean) {
        try {
            card.isSelected = false
            label.setTextColor(
                if (isDark) Color.parseColor("#E5E5EA") else Color.parseColor("#1C1C1E")
            )
            // Clear HyperOS selected state on nested image/container views
            if (card is ViewGroup) {
                for (i in 0 until card.childCount) {
                    card.getChildAt(i).isSelected = false
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun restoreSiblingAlpha(card: View) {
        card.alpha = 1f
    }

    private fun getExistingClickListener(view: View): View.OnClickListener? {
        return try {
            val info = XposedHelpers.callMethod(view, "getListenerInfo") ?: return null
            XposedHelpers.getObjectField(info, "mOnClickListener") as? View.OnClickListener
        } catch (_: Throwable) {
            null
        }
    }

    private fun collectAncestors(v: View): Set<ViewGroup> {
        val set = HashSet<ViewGroup>()
        var cur: View? = v
        while (cur != null) {
            val p = cur.parent as? ViewGroup ?: break
            set.add(p)
            cur = p
        }
        return set
    }

    private fun findDirectChildContaining(parent: ViewGroup, target: View): View? {
        var cur: View? = target
        while (cur != null) {
            val p = cur.parent
            if (p === parent) return cur
            cur = p as? View
        }
        return null
    }

    private fun findLargestImageOrGraphic(root: View): View? {
        var best: View? = null
        var bestArea = 0
        val stack = ArrayDeque<View>()
        stack.add(root)
        while (stack.isNotEmpty()) {
            val v = stack.removeFirst()
            if (v is ImageView || (v !is TextView && v !is ViewGroup && v.height > 60)) {
                val area = v.width * v.height
                if (area > bestArea) {
                    bestArea = area
                    best = v
                }
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) stack.add(v.getChildAt(i))
            }
        }
        return best
    }
}
