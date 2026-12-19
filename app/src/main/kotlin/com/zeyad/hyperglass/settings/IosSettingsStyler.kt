package com.zeyad.hyperglass.settings

import com.zeyad.hyperglass.HyperGlassPrefs

import android.app.Activity
import android.bluetooth.BluetoothManager
import android.net.wifi.WifiManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.sin

/**
 * v4.3 Zero-Flash Pixel-Clipped iOS 26 Settings Engine for HyperOS 4:
 * - Zero blue flash on Wi-Fi open or scan refresh: lightweight OnPreDrawListener intercepts
 *   HyperOS ViewHolder rebinds BEFORE the frame draws so the connected Wi-Fi card stays white/dark
 *   with crisp iOS Blue checkmark (✓) and iOS Blue (i) circle 100% of the time.
 * - Zero Hero Card bleed behind ActionBar: dynamic Rect clipBounds slices the card cleanly at
 *   action_bar_container bottom as it scrolls up.
 * - Zero double Bluetooth title: forces action_bar_title_expand transparent + INVISIBLE on Wi-Fi/BT.
 * - Real-time smart Bluetooth discoverable caption: live-tracks Bluetooth toggle/adapter state in
 *   OnPreDraw and toggles caption + RecyclerView top padding dynamically when BT flips ON/OFF.
 * - Intrinsic sizing on IosInfoCircleDrawable & IosCheckmarkDrawable so WRAP_CONTENT ImageViews
 *   on Other Networks and Bluetooth devices (oraimo SpaceBuds, Series 11, etc.) render crisp 22dp
 *   blue (i) circles instead of collapsing to 0x0.
 */
object IosSettingsStyler {

    private const val TAG_STYLED_LIST = 0x5A710001
    private const val TAG_WRAPPED_KEY = 0x5A710004
    private const val TAG_TOP_CARD_DARK = 0x5A710007
    private const val TAG_HERO_FIXED = 0x5A710008
    private const val TAG_ORIG_PAD_TOP = 0x5A710009
    private const val TAG_SUB_HERO_DARK = 0x5A71000A
    private const val TAG_PAD_LOCKED = 0x5A71000B
    private const val TAG_IOS_CONNECTED_BG = 0x5A71000C
    private const val TAG_BT_LAST_STATE = 0x5A71000D

    private val IOS_BLUE = Color.parseColor("#007AFF")
    private val IOS_GRAY_LABEL = Color.parseColor("#6E6E73")
    private val IOS_GRAY_VALUE = Color.parseColor("#8E8E93")

    fun isDarkMode(context: Context): Boolean {
        val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mask == Configuration.UI_MODE_NIGHT_YES
    }

    fun dp(context: Context, value: Float): Float {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        )
    }

    fun styleActivity(activity: Activity) {
        val root = activity.window?.decorView ?: return
        val dark = isDarkMode(activity)
        val groupedBg = if (dark) Color.parseColor("#000000") else Color.parseColor("#F2F2F7")
        val actName = activity.javaClass.name
        val isMainSettings = actName.contains("MiuiSettings")

        try {
            activity.window.setBackgroundDrawable(ColorDrawable(groupedBg))
            @Suppress("DEPRECATION")
            activity.window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            activity.window.navigationBarColor = groupedBg
        } catch (_: Throwable) {
        }

        val pageTitle = findVisibleTitle(root, activity).lowercase()
        val isWifiPage = !isMainSettings && (
            pageTitle.contains("wi-fi") || pageTitle.contains("wifi") || pageTitle.contains("واي فاي") ||
                containsKeywordText(root, "connectivity assist") || containsKeywordText(root, "other networks") ||
                containsKeywordText(root, "available networks")
            )
        val isBluetoothPage = !isMainSettings && !isWifiPage && (
            pageTitle.contains("bluetooth") || pageTitle.contains("بلوتوث") ||
                containsKeywordText(root, "other devices") || containsKeywordText(root, "available devices")
            )
        val isAboutPage = !isMainSettings && (
            pageTitle.contains("about") || pageTitle.contains("zeyad 18") ||
                actName.contains("MyDevice", ignoreCase = true) || hasHyperOsHeroText(root)
            )

        traverseAndStyle(root, activity, dark, groupedBg, isMainSettings, isWifiPage, isBluetoothPage)

        if (isAboutPage) {
            fixAboutHeroBanner(root, activity, dark)
        }

        if (isWifiPage || isBluetoothPage) {
            root.postDelayed({
                try {
                    traverseAndStyle(root, activity, dark, groupedBg, isMainSettings, isWifiPage, isBluetoothPage)
                } catch (_: Throwable) {
                }
            }, 60L)
            root.postDelayed({
                try {
                    traverseAndStyle(root, activity, dark, groupedBg, isMainSettings, isWifiPage, isBluetoothPage)
                } catch (_: Throwable) {
                }
            }, 220L)
        }
    }

    @Suppress("DEPRECATION")
    private fun getActiveWifiSsid(ctx: Context): String? {
        return try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
            if (!wm.isWifiEnabled) return null
            val raw = wm.connectionInfo?.ssid?.trim() ?: return null
            val cleaned = raw.trim().trim('"').trim()
            if (cleaned.isEmpty() || cleaned.equals("<unknown ssid>", ignoreCase = true) || cleaned == "0x") null else cleaned
        } catch (_: Throwable) {
            null
        }
    }

    private fun isConnectedWifiSubtitle(lower: String): Boolean {
        return lower.contains("tap to share password") ||
            lower.contains("share password") ||
            lower.contains("انقر لمشاركة كلمة المرور") ||
            lower.contains("مشاركة كلمة المرور") ||
            lower.contains("connected") ||
            lower.contains("checking for internet") ||
            lower.contains("no internet") ||
            lower.contains("limited connection") ||
            lower.contains("sign in to network") ||
            lower.contains("متصل")
    }

    private fun isBluetoothCurrentlyEnabled(ctx: Context, root: View): Boolean {
        findFirstSwitch(root)?.let { sw -> return sw.isChecked }
        return try {
            val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            bm?.adapter?.isEnabled == true
        } catch (_: Throwable) {
            false
        }
    }

    private fun findFirstSwitch(view: View): CompoundButton? {
        if (view is CompoundButton) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findFirstSwitch(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun findViewByResName(view: View, ctx: Context, targetName: String): View? {
        if (safeResourceEntryName(ctx, view.id) == targetName) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findViewByResName(view.getChildAt(i), ctx, targetName)
                if (found != null) return found
            }
        }
        return null
    }

    private fun findVisibleTitle(view: View, ctx: Context): String {
        if (view is TextView && view.visibility == View.VISIBLE) {
            val resName = safeResourceEntryName(ctx, view.id)
            if (resName == "action_bar_title_expand" || resName == "action_bar_title" || resName == "action_bar_title_medium") {
                val t = view.text?.toString()?.trim() ?: ""
                if (t.isNotEmpty()) return t
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findVisibleTitle(view.getChildAt(i), ctx)
                if (found.isNotEmpty()) return found
            }
        }
        return ""
    }

    private fun containsKeywordText(view: View, keyword: String): Boolean {
        if (view is TextView && view.visibility == View.VISIBLE) {
            val t = view.text?.toString()?.lowercase() ?: ""
            if (t.contains(keyword)) return true
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                if (containsKeywordText(view.getChildAt(i), keyword)) return true
            }
        }
        return false
    }

    private fun hasHyperOsHeroText(view: View): Boolean {
        if (view is TextView) {
            val t = view.text?.toString()?.lowercase() ?: ""
            if (t.contains("hyperos") || t == "ios 26" || t == "26.5") return true
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                if (hasHyperOsHeroText(view.getChildAt(i))) return true
            }
        }
        return false
    }

    private fun fixAboutHeroBanner(root: View, ctx: Context, dark: Boolean) {
        val heroLogoViews = ArrayList<View>()
        findAboutLogoViews(root, ctx, heroLogoViews)
        if (heroLogoViews.isEmpty()) return

        var heroParent: ViewGroup? = null
        for (v in heroLogoViews) {
            val p = v.parent as? ViewGroup
            if (heroParent == null && p != null) heroParent = p
            v.visibility = View.GONE
        }

        val parent = heroParent ?: return
        val existingHero = parent.findViewWithTag<View>("ios26_zeyad_hero")
        val heroBox: LinearLayout
        if (existingHero is LinearLayout && parent.getTag(TAG_HERO_FIXED) == dark) {
            heroBox = existingHero
        } else {
            if (existingHero != null) parent.removeView(existingHero)
            parent.setTag(TAG_HERO_FIXED, dark)

            heroBox = LinearLayout(ctx).apply {
                tag = "ios26_zeyad_hero"
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(ctx, 16f).toInt(), dp(ctx, 26f).toInt(), dp(ctx, 16f).toInt(), dp(ctx, 16f).toInt())
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            heroBox.addView(TextView(ctx).apply {
                text = "iOS 26"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                letterSpacing = -0.03f
                gravity = Gravity.CENTER
                setTextColor(if (dark) Color.WHITE else Color.parseColor("#111318"))
            })

            heroBox.addView(TextView(ctx).apply {
                text = "Powered by Zeyad"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                letterSpacing = 0.02f
                gravity = Gravity.CENTER
                setTextColor(if (dark) Color.parseColor("#B8BCC8") else Color.parseColor("#4A5060"))
                setPadding(dp(ctx, 14f).toInt(), dp(ctx, 5f).toInt(), dp(ctx, 14f).toInt(), dp(ctx, 5f).toInt())
                background = LiquidGlassSurfaceDrawable(
                    cornerRadiusPx = dp(ctx, 16f),
                    isDarkMode = dark,
                    elevationPx = dp(ctx, 2f),
                    isCardMode = false
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(ctx, 8f).toInt()
                }
            })

            parent.addView(heroBox, 0)
        }

        val scroller = findFirstScroller(root)
        if (scroller != null) {
            val fadeDist = dp(ctx, 110f)
            val syncHero = {
                try {
                    val y = getVerticalScrollOffset(scroller)
                    heroBox.translationY = -y * 0.85f
                    val a = (1f - y / fadeDist).coerceIn(0f, 1f)
                    heroBox.alpha = a
                    heroBox.visibility = if (a <= 0.03f) View.INVISIBLE else View.VISIBLE
                } catch (_: Throwable) {
                }
            }
            scroller.viewTreeObserver.addOnScrollChangedListener { syncHero() }
            syncHero()
        }
    }

    private fun findFirstScroller(view: View): View? {
        val cls = view.javaClass.name
        if (cls.contains("RecyclerView") || cls.contains("ScrollView")) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findFirstScroller(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun getVerticalScrollOffset(view: View): Int {
        return try {
            if (view.javaClass.name.contains("RecyclerView")) {
                view.javaClass.getMethod("computeVerticalScrollOffset").invoke(view) as? Int ?: view.scrollY
            } else {
                view.scrollY
            }
        } catch (_: Throwable) {
            view.scrollY
        }
    }

    private fun findAboutLogoViews(view: View, ctx: Context, out: MutableList<View>) {
        if (view.tag == "ios26_zeyad_hero") return
        val resName = safeResourceEntryName(ctx, view.id)

        if (view is ImageView &&
            (resName.contains("hyperos", ignoreCase = true) ||
                resName.contains("miui_logo", ignoreCase = true) ||
                resName.contains("os_logo", ignoreCase = true) ||
                resName.contains("logo_img", ignoreCase = true) ||
                resName.contains("os_name", ignoreCase = true))
        ) {
            out.add(view)
            return
        }

        if (view is TextView) {
            val t = view.text?.toString()?.trim()?.lowercase() ?: ""
            if (t == "xiaomi hyperos" || t == "ios 26" || t == "26.5" || t == "4.0.2.0") {
                out.add(view)
                return
            }
        }

        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findAboutLogoViews(view.getChildAt(i), ctx, out)
            }
        }
    }

    private fun traverseAndStyle(
        view: View,
        ctx: Context,
        dark: Boolean,
        groupedBg: Int,
        isMainSettings: Boolean,
        isWifiPage: Boolean,
        isBluetoothPage: Boolean
    ) {
        val cls = view.javaClass.name
        val resName = safeResourceEntryName(ctx, view.id)

        if (resName.contains("search", ignoreCase = true) ||
            cls.contains("OverlayMask", ignoreCase = true) ||
            cls.contains("SearchMode", ignoreCase = true) ||
            cls.contains("SearchActionMode", ignoreCase = true)
        ) {
            return
        }

        if (resName == "action_bar_overlay_layout" && view.parent?.javaClass?.name?.contains("Decor") == true) {
            view.setBackgroundColor(groupedBg)
        }

        // Authentic iOS 26 floating circular white Liquid Glass Back button (<) on sub-pages
        if (!isMainSettings && view is ImageView && (resName == "up" || resName.contains("back") || resName == "home")) {
            view.setColorFilter(if (dark) Color.WHITE else Color.parseColor("#111318"))
            view.background = LiquidGlassSurfaceDrawable(
                cornerRadiusPx = dp(ctx, 22f),
                isDarkMode = dark,
                elevationPx = dp(ctx, 2.5f),
                isCardMode = false
            )
            val p = dp(ctx, 8f).toInt()
            view.setPadding(p, p, p, p)
        }

        if (view is TextView && view.tag != "ios26_zeyad_hero" && view.tag != "ios_sub_hero_text" && view.tag != "bt_discoverable_caption") {
            val mapped = IosNameMapper.mapName(view.text, isMainSettings)
            if (mapped != null) {
                view.text = mapped
            }
            when (resName) {
                "action_bar_title_expand" -> {
                    if (isWifiPage || isBluetoothPage) {
                        // Force transparent + INVISIBLE so MIUIX scroll animations can NEVER show a double title!
                        view.setTextColor(Color.TRANSPARENT)
                        view.alpha = 0f
                        view.visibility = View.INVISIBLE
                    } else {
                        view.visibility = View.VISIBLE
                        view.alpha = 1f
                        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 33f)
                        view.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                        view.letterSpacing = -0.025f
                        view.setTextColor(if (dark) Color.WHITE else Color.parseColor("#000000"))
                    }
                }
                "action_bar_title", "action_bar_title_medium" -> {
                    view.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    view.setTextColor(if (dark) Color.WHITE else Color.parseColor("#000000"))
                }
            }
            val txt = view.text?.toString()?.trim() ?: ""
            if (txt == "Other..." || txt == "أخرى..." || txt == "Refresh") {
                view.setTextColor(IOS_BLUE)
            }
        }

        if (cls.contains("RecyclerView") && view is ViewGroup) {
            if (resName == "scroll_headers" || view.id == android.R.id.list || resName == "recycler_view") {
                view.setBackgroundColor(groupedBg)
            }
            if (isMainSettings && resName == "scroll_headers") {
                injectTopAccountHeaderCard(view, ctx, dark)
            } else if (isWifiPage) {
                injectSubPageHeroCard(
                    rv = view,
                    ctx = ctx,
                    dark = dark,
                    iconKind = SvgPathRenderer.IconKind.WIFI,
                    title = "Wi-Fi",
                    description = "Connect to Wi-Fi, view available networks, and manage settings for joining networks and nearby hotspots. Learn more...",
                    centered = false,
                    isBluetooth = false
                )
            } else if (isBluetoothPage) {
                injectSubPageHeroCard(
                    rv = view,
                    ctx = ctx,
                    dark = dark,
                    iconKind = SvgPathRenderer.IconKind.BLUETOOTH,
                    title = "Bluetooth",
                    description = "Connect to accessories you can use for activities such as streaming music, making phone calls, and gaming. Learn more...",
                    centered = true,
                    isBluetooth = true
                )
            }
            attachRecyclerWatcher(view, ctx, isMainSettings, isWifiPage, isBluetoothPage)
            styleVisibleChildren(view, ctx, dark, isMainSettings, isWifiPage, isBluetoothPage)
            return
        }

        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                traverseAndStyle(view.getChildAt(i), ctx, dark, groupedBg, isMainSettings, isWifiPage, isBluetoothPage)
            }
        }
    }

    private fun lockMinTopPadding(rv: ViewGroup, minPadTop: Int) {
        val enforce = {
            val target = (rv.getTag(TAG_PAD_LOCKED) as? Int) ?: minPadTop
            if (rv.paddingTop != target && target > 0) {
                rv.setPadding(rv.paddingLeft, target, rv.paddingRight, rv.paddingBottom)
                rv.clipToPadding = false
            }
        }
        val alreadyAttached = rv.getTag(TAG_PAD_LOCKED) != null
        rv.setTag(TAG_PAD_LOCKED, minPadTop)
        enforce()
        if (!alreadyAttached) {
            rv.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> enforce() }
        }
    }

    /**
     * Pixel-locks an injected header card directly above RecyclerView's first child (index 0)
     * at solid alpha=1.0 AND clips it cleanly at action_bar_container bottom so it NEVER bleeds
     * behind the ActionBar title or Back button when scrolling!
     * Also live-monitors Bluetooth state for the smart discoverable caption.
     */
    private fun bindHeaderCardToRecyclerFirstChild(
        rv: ViewGroup,
        ctx: Context,
        card: View,
        gapPx: Int,
        origPadTop: Int,
        isBluetooth: Boolean
    ) {
        val rvLoc = IntArray(2)
        val parentLoc = IntArray(2)
        val abLoc = IntArray(2)
        var actionBarView: View? = null

        val sync = {
            val parent = card.parent as? ViewGroup
            if (parent != null && rv.childCount > 0) {
                // Live smart Bluetooth discoverable caption sync
                if (isBluetooth) {
                    val btOn = isBluetoothCurrentlyEnabled(ctx, rv)
                    val prev = card.getTag(TAG_BT_LAST_STATE) as? Boolean
                    if (prev != btOn) {
                        card.setTag(TAG_BT_LAST_STATE, btOn)
                        val cap = card.findViewWithTag<View>("bt_discoverable_caption")
                        if (cap != null) {
                            cap.visibility = if (btOn) View.VISIBLE else View.GONE
                            card.post {
                                val h = card.height
                                if (h > 0) {
                                    lockMinTopPadding(rv, origPadTop + h + gapPx + dp(ctx, 4f).toInt())
                                }
                            }
                        }
                    }
                }

                if (card.height > 0) {
                    val firstChild = rv.getChildAt(0)
                    val scrollOffset = getVerticalScrollOffset(rv)
                    if (scrollOffset > card.height + gapPx + 60) {
                        card.visibility = View.GONE
                    } else {
                        rv.getLocationInWindow(rvLoc)
                        parent.getLocationInWindow(parentLoc)
                        val rvTopInParent = rvLoc[1] - parentLoc[1]
                        val targetTop = rvTopInParent + firstChild.top - card.height - gapPx

                        // Determine ActionBar bottom so we clip cleanly right under the ActionBar!
                        if (actionBarView == null) {
                            actionBarView = findViewByResName(rv.rootView, ctx, "action_bar_container")
                        }
                        val clipLineInParent = actionBarView?.let { ab ->
                            if (ab.height > 0) {
                                ab.getLocationInWindow(abLoc)
                                (abLoc[1] - parentLoc[1]) + ab.height
                            } else {
                                rvTopInParent
                            }
                        } ?: rvTopInParent

                        val overlapTop = (clipLineInParent - targetTop).coerceAtLeast(0)
                        if (overlapTop >= card.height) {
                            card.visibility = View.GONE
                        } else {
                            card.y = targetTop.toFloat()
                            card.alpha = 1.0f
                            card.clipBounds = if (overlapTop > 0) {
                                Rect(0, overlapTop, card.width, card.height)
                            } else {
                                null
                            }
                            card.visibility = View.VISIBLE
                        }
                    }
                }
            }
        }

        rv.viewTreeObserver.addOnPreDrawListener {
            try {
                sync()
            } catch (_: Throwable) {
            }
            true
        }
        rv.post { sync() }
    }

    private fun injectTopAccountHeaderCard(scrollHeaders: ViewGroup, ctx: Context, dark: Boolean) {
        val springParent = scrollHeaders.parent as? ViewGroup ?: return
        val hostParent = springParent.parent as? ViewGroup ?: return

        val existing = hostParent.findViewWithTag<View>("ios_top_account_card")
        if (existing != null && existing.getTag(TAG_TOP_CARD_DARK) == dark) return
        if (existing != null) hostParent.removeView(existing)

        val origPadTop = (scrollHeaders.getTag(TAG_ORIG_PAD_TOP) as? Int) ?: scrollHeaders.paddingTop.also {
            scrollHeaders.setTag(TAG_ORIG_PAD_TOP, it)
        }

        val cardHeightPx = dp(ctx, 88f).toInt()
        val gapPx = dp(ctx, 14f).toInt()
        lockMinTopPadding(scrollHeaders, origPadTop + cardHeightPx + gapPx + dp(ctx, 6f).toInt())

        val card = LinearLayout(ctx).apply {
            tag = "ios_top_account_card"
            setTag(TAG_TOP_CARD_DARK, dark)
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val hPad = dp(ctx, 16f).toInt()
            val vPad = dp(ctx, 12f).toInt()
            setPadding(hPad, vPad, hPad, vPad)
            background = GradientDrawable().apply {
                setColor(if (dark) Color.parseColor("#1C1C1E") else Color.WHITE)
                cornerRadius = dp(ctx, 24f)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                try {
                    val intent = Intent(Settings.ACTION_SYNC_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    ctx.startActivity(intent)
                } catch (_: Throwable) {
                }
            }
        }

        val avatarSize = dp(ctx, 56f).toInt()
        card.addView(View(ctx).apply {
            background = IosAppleAccountAvatarDrawable(avatarSize)
            layoutParams = LinearLayout.LayoutParams(avatarSize, avatarSize).apply {
                marginEnd = dp(ctx, 14f).toInt()
            }
        })

        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        textCol.addView(TextView(ctx).apply {
            text = "Zeyad Saber"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(if (dark) Color.WHITE else Color.parseColor("#000000"))
        })
        textCol.addView(TextView(ctx).apply {
            text = "Apple Account, iCloud+, and more"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 2
            setTextColor(IOS_GRAY_VALUE)
            setPadding(0, dp(ctx, 2f).toInt(), 0, 0)
        })
        card.addView(textCol)

        card.addView(TextView(ctx).apply {
            text = "›"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(if (dark) Color.parseColor("#545458") else Color.parseColor("#C7C7CC"))
        })

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            cardHeightPx
        ).apply {
            leftMargin = dp(ctx, 16f).toInt()
            rightMargin = dp(ctx, 16f).toInt()
        }
        hostParent.addView(card, lp)

        bindHeaderCardToRecyclerFirstChild(scrollHeaders, ctx, card, gapPx, origPadTop, isBluetooth = false)
    }

    private fun injectSubPageHeroCard(
        rv: ViewGroup,
        ctx: Context,
        dark: Boolean,
        iconKind: SvgPathRenderer.IconKind,
        title: String,
        description: String,
        centered: Boolean,
        isBluetooth: Boolean
    ) {
        val parent = rv.parent as? ViewGroup ?: return
        val hostParent = (parent.parent as? ViewGroup) ?: parent

        val cardTag = "ios_sub_hero_${title.lowercase()}"
        val existing = hostParent.findViewWithTag<View>(cardTag)
        if (existing != null && existing.getTag(TAG_SUB_HERO_DARK) == dark) {
            return
        }
        if (existing != null) hostParent.removeView(existing)

        val origPadTop = (rv.getTag(TAG_ORIG_PAD_TOP) as? Int) ?: rv.paddingTop.also {
            rv.setTag(TAG_ORIG_PAD_TOP, it)
        }

        val wrapper = LinearLayout(ctx).apply {
            tag = cardTag
            setTag(TAG_SUB_HERO_DARK, dark)
            orientation = LinearLayout.VERTICAL
        }

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (centered) Gravity.CENTER_HORIZONTAL else Gravity.START
            val pad = dp(ctx, 18f).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(if (dark) Color.parseColor("#1C1C1E") else Color.WHITE)
                cornerRadius = dp(ctx, 24f)
            }
        }

        val iconSize = dp(ctx, 56f).toInt()
        card.addView(ImageView(ctx).apply {
            setImageDrawable(
                IosSquircleIconDrawable(
                    iconKind,
                    Color.parseColor("#1A8CFF"),
                    Color.parseColor("#007AFF")
                )
            )
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                bottomMargin = dp(ctx, 10f).toInt()
            }
        })

        card.addView(TextView(ctx).apply {
            tag = "ios_sub_hero_text"
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(if (dark) Color.WHITE else Color.parseColor("#000000"))
            gravity = if (centered) Gravity.CENTER else Gravity.START
        })

        val spannable = SpannableString(description)
        val lmIdx = description.indexOf("Learn more...")
        if (lmIdx >= 0) {
            spannable.setSpan(
                ForegroundColorSpan(IOS_BLUE),
                lmIdx,
                description.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        card.addView(TextView(ctx).apply {
            tag = "ios_sub_hero_text"
            text = spannable
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(if (dark) Color.parseColor("#AEAEB2") else Color.parseColor("#6E6E73"))
            setLineSpacing(dp(ctx, 2f), 1.0f)
            gravity = if (centered) Gravity.CENTER else Gravity.START
            setPadding(0, dp(ctx, 5f).toInt(), 0, 0)
        })

        wrapper.addView(card)

        // Smart Bluetooth discoverable caption: ONLY visible when Bluetooth is actually ON!
        if (isBluetooth) {
            val btOn = isBluetoothCurrentlyEnabled(ctx, rv)
            wrapper.setTag(TAG_BT_LAST_STATE, btOn)
            wrapper.addView(TextView(ctx).apply {
                tag = "bt_discoverable_caption"
                text = "This iPhone is discoverable as \"${IosNameMapper.DEVICE_MODEL_NAME}\" while Bluetooth Settings is open."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setTextColor(IOS_GRAY_VALUE)
                setPadding(dp(ctx, 12f).toInt(), dp(ctx, 8f).toInt(), dp(ctx, 12f).toInt(), 0)
                visibility = if (btOn) View.VISIBLE else View.GONE
            })
        }

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            leftMargin = dp(ctx, 16f).toInt()
            rightMargin = dp(ctx, 16f).toInt()
        }
        hostParent.addView(wrapper, lp)

        val gapPx = dp(ctx, 14f).toInt()
        val fallbackH = dp(ctx, 198f).toInt()
        lockMinTopPadding(rv, origPadTop + fallbackH + gapPx)

        wrapper.post {
            val realH = wrapper.height
            if (realH > 0) {
                lockMinTopPadding(rv, origPadTop + realH + gapPx + dp(ctx, 4f).toInt())
            }
        }

        bindHeaderCardToRecyclerFirstChild(rv, ctx, wrapper, gapPx, origPadTop, isBluetooth = isBluetooth)
    }

    private fun attachRecyclerWatcher(
        rv: ViewGroup,
        ctx: Context,
        isMainSettings: Boolean,
        isWifiPage: Boolean,
        isBluetoothPage: Boolean
    ) {
        if (rv.getTag(TAG_STYLED_LIST) == true) return
        rv.setTag(TAG_STYLED_LIST, true)

        rv.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View?, child: View?) {
                if (child != null) {
                    val currentDark = isDarkMode(ctx)
                    // Style synchronously first, then post for late binding
                    styleSettingsRow(child, ctx, currentDark, isMainSettings, isWifiPage, isBluetoothPage)
                    child.post {
                        styleSettingsRow(child, ctx, isDarkMode(ctx), isMainSettings, isWifiPage, isBluetoothPage)
                    }
                }
            }

            override fun onChildViewRemoved(parent: View?, child: View?) = Unit
        })

        rv.viewTreeObserver.addOnScrollChangedListener {
            val currentDark = isDarkMode(ctx)
            styleVisibleChildren(rv, ctx, currentDark, isMainSettings, isWifiPage, isBluetoothPage)
        }

        // Zero-flash guard for Wi-Fi and Bluetooth: intercepts HyperOS ViewHolder rebinds
        // BEFORE Android draws the frame so Connected Wi-Fi NEVER flashes blue!
        if (isWifiPage || isBluetoothPage) {
            rv.viewTreeObserver.addOnPreDrawListener {
                try {
                    val currentDark = isDarkMode(ctx)
                    for (i in 0 until rv.childCount) {
                        val child = rv.getChildAt(i)
                        if (needsSubPageRestyle(child, ctx, isWifiPage)) {
                            styleSettingsRow(child, ctx, currentDark, isMainSettings, isWifiPage, isBluetoothPage)
                        }
                    }
                } catch (_: Throwable) {
                }
                true
            }
        }
    }

    /**
     * Fast O(1)-ish check: returns true if a Wi-Fi/BT row was rebound by HyperOS
     * (e.g., background overwritten back to Xiaomi's blue drawable, or right arrow reset).
     */
    private fun needsSubPageRestyle(row: View, ctx: Context, isWifiPage: Boolean): Boolean {
        val taggedBg = row.getTag(TAG_IOS_CONNECTED_BG)
        if (taggedBg != null && row.background !== taggedBg) return true
        val dark = isDarkMode(ctx)
        val activeSsid = if (isWifiPage) getActiveWifiSsid(ctx) else null
        var hasConnSignal = false
        var hasStaleCheckmark = false
        var hasInvisibleWhiteTitle = false
        var hasUnstyledRightArrow = false
        var isUtilityOrHeader = false
        var imgCount = 0

        collectRowElements(row) { v ->
            if (v is TextView) {
                val raw = v.text?.toString()?.trim() ?: ""
                val lower = raw.lowercase()
                val idName = safeResourceEntryName(ctx, v.id)
                if (lower == "wi-fi" || lower == "connectivity assist" || lower == "other..." ||
                    lower == "more options" || lower == "other networks" || lower == "saved networks" ||
                    lower == "more settings" || lower == "bluetooth" || lower == "name" ||
                    lower == "other devices" || lower == "my devices" || lower.startsWith("rarely used")
                ) {
                    isUtilityOrHeader = true
                }
                if (isConnectedWifiSubtitle(lower) || (activeSsid != null && raw == activeSsid)) {
                    hasConnSignal = true
                }
                if (idName == "title" && !dark && v.currentTextColor == Color.WHITE) {
                    hasInvisibleWhiteTitle = true
                }
            } else if (v is ImageView && v.visibility == View.VISIBLE) {
                imgCount++
                if (v.drawable is IosCheckmarkDrawable) {
                    hasStaleCheckmark = true
                }
                val idName = safeResourceEntryName(ctx, v.id)
                if ((idName.contains("arrow") || idName.contains("right") || idName.contains("chevron") ||
                        idName.contains("detail") || idName.contains("info")) &&
                    v.drawable !is IosInfoCircleDrawable
                ) {
                    hasUnstyledRightArrow = true
                }
            }
        }
        if (hasConnSignal && (taggedBg == null || hasInvisibleWhiteTitle)) return true
        if (!hasConnSignal && (taggedBg != null || hasStaleCheckmark)) return true
        if (!isUtilityOrHeader && imgCount >= 2 && hasUnstyledRightArrow) return true
        return false
    }

    private fun styleVisibleChildren(
        rv: ViewGroup,
        ctx: Context,
        dark: Boolean,
        isMainSettings: Boolean,
        isWifiPage: Boolean,
        isBluetoothPage: Boolean
    ) {
        for (i in 0 until rv.childCount) {
            styleSettingsRow(rv.getChildAt(i), ctx, dark, isMainSettings, isWifiPage, isBluetoothPage)
        }
    }

    fun styleSettingsRow(
        row: View,
        ctx: Context,
        dark: Boolean,
        isMainSettings: Boolean,
        isWifiPage: Boolean,
        isBluetoothPage: Boolean
    ) {
        val cls = row.javaClass.name
        if (cls.contains("SlidingButton") || cls.contains("SlidingSwitch") || cls.contains("SeekBar")) {
            return
        }

        val allTexts = ArrayList<TextView>()
        val allImages = ArrayList<ImageView>()
        var primaryTitle: TextView? = null
        var secondaryText: TextView? = null
        var leadingIcon: ImageView? = null
        var rightArrowIcon: ImageView? = null
        var hasSwitchOrControl = false

        collectRowElements(row) { v ->
            val vCls = v.javaClass.name
            if (vCls.contains("SlidingButton") || vCls.contains("SlidingSwitch") || vCls.contains("SeekBar")) {
                hasSwitchOrControl = true
                return@collectRowElements
            }
            when (v) {
                is TextView -> {
                    val mapped = IosNameMapper.mapName(v.text, isMainSettings)
                    if (mapped != null) v.text = mapped
                    allTexts.add(v)

                    val idName = safeResourceEntryName(ctx, v.id)
                    if (idName == "title" || primaryTitle == null) {
                        if (primaryTitle == null || idName == "title") {
                            if (primaryTitle != null && primaryTitle != v && secondaryText == null) {
                                secondaryText = primaryTitle
                            }
                            primaryTitle = v
                        } else if (secondaryText == null) {
                            secondaryText = v
                        }
                    } else if (secondaryText == null) {
                        secondaryText = v
                    }
                }
                is ImageView -> {
                    val idName = safeResourceEntryName(ctx, v.id)
                    if (idName.contains("refresh") || idName.contains("scan") || idName.contains("progress") ||
                        vCls.contains("Progress")
                    ) {
                        return@collectRowElements
                    }
                    if (v.visibility == View.VISIBLE) {
                        allImages.add(v)
                    }
                    val w = v.layoutParams?.width ?: v.width
                    if (idName.contains("arrow") || idName.contains("right") || idName.contains("chevron") ||
                        idName.contains("detail") || idName.contains("info") || idName.contains("preference_detail")
                    ) {
                        rightArrowIcon = v
                    } else if (idName == "icon" && (w <= 0 || w < dp(ctx, 52f))) {
                        leadingIcon = v
                    }
                }
            }
        }

        val titleStr = primaryTitle?.text?.toString()?.trim() ?: ""
        if (titleStr.isEmpty()) return

        // NEVER treat section headers as network/device rows!
        val isSectionHeader = (
            titleStr.equals("Other Networks", ignoreCase = true) ||
                titleStr.equals("Available networks", ignoreCase = true) ||
                titleStr.equals("Saved networks", ignoreCase = true) ||
                titleStr.equals("My Networks", ignoreCase = true) ||
                titleStr.equals("My Devices", ignoreCase = true) ||
                titleStr.equals("Paired devices", ignoreCase = true) ||
                titleStr.equals("Other Devices", ignoreCase = true) ||
                titleStr.equals("Available devices", ignoreCase = true) ||
                titleStr.equals("More Settings", ignoreCase = true) ||
                titleStr.equals("More Options", ignoreCase = true) && secondaryText == null && leadingIcon == null && row.height in 1..dp(ctx, 48f).toInt() ||
                titleStr.equals("Display & Wake", ignoreCase = true) ||
                titleStr.equals("Customize", ignoreCase = true)
            )

        if (isSectionHeader) {
            row.setBackgroundColor(Color.TRANSPARENT)
            primaryTitle?.let { tv ->
                tv.isAllCaps = false
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                tv.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                tv.setTextColor(IOS_GRAY_LABEL)
            }
            return
        }

        val joinedTexts = allTexts.joinToString(" ") { it.text?.toString()?.lowercase() ?: "" }
        val activeSsid = if (isWifiPage) getActiveWifiSsid(ctx) else null
        val isConnectedWifi = !isMainSettings && !hasSwitchOrControl && (
            isConnectedWifiSubtitle(joinedTexts) ||
                (activeSsid != null && titleStr == activeSsid)
            )

        // CRITICAL: If this row is NOT actually connected (e.g. moved to Saved networks or recycled),
        // strip any stale blue checkmark immediately so only the REAL connected network has ✓!
        if (!isConnectedWifi) {
            if (row.getTag(TAG_IOS_CONNECTED_BG) != null) {
                row.setTag(TAG_IOS_CONNECTED_BG, null)
            }
            for (iv in allImages) {
                if (iv.drawable is IosCheckmarkDrawable) {
                    val wifiColor = if (dark) Color.parseColor("#AEAEB2") else Color.parseColor("#6E6E73")
                    iv.clearColorFilter()
                    iv.setImageDrawable(IosMiniWifiDrawable(wifiColor, dp(ctx, 20f).toInt()))
                }
            }
        }

        val checkPx = dp(ctx, 22f).toInt()
        val infoPx = dp(ctx, 22f).toInt()

        // Exact iOS 26 Compact Single-Line Connected Wi-Fi Row:
        // White/dark compact row (~52dp) + iOS Blue checkmark (✓) + SSID ONLY (hides bulky "Connected / No internet access") + lock + iOS Blue (i)
        if (isConnectedWifi && (isWifiPage || allImages.isNotEmpty())) {
            stripNestedBackgrounds(row)
            val cardBg = GradientDrawable().apply {
                setColor(if (dark) Color.parseColor("#1C1C1E") else Color.WHITE)
                cornerRadius = dp(ctx, 20f)
            }
            row.background = cardBg
            row.setTag(TAG_IOS_CONNECTED_BG, cardBg)

            val exactRowH = dp(ctx, 54f).toInt()
            var layoutChanged = false
            if (row.minimumHeight != exactRowH) {
                row.minimumHeight = exactRowH
                layoutChanged = true
            }
            if (row.paddingTop != 0 || row.paddingBottom != 0) {
                row.setPadding(row.paddingLeft, 0, row.paddingRight, 0)
                layoutChanged = true
            }
            row.layoutParams?.let { lp ->
                if (lp.height != exactRowH) {
                    lp.height = exactRowH
                    row.layoutParams = lp
                    layoutChanged = true
                }
            }
            if (row is ViewGroup) {
                if (row is LinearLayout) row.gravity = Gravity.CENTER_VERTICAL
                fun flattenVerticalPadding(vg: ViewGroup) {
                    for (i in 0 until vg.childCount) {
                        val child = vg.getChildAt(i)
                        if (child.minimumHeight != 0) child.minimumHeight = 0
                        if (child is ViewGroup) {
                            if (child.paddingTop != 0 || child.paddingBottom != 0) {
                                child.setPadding(child.paddingLeft, 0, child.paddingRight, 0)
                            }
                            if (child is LinearLayout) child.gravity = Gravity.CENTER_VERTICAL
                            flattenVerticalPadding(child)
                        }
                    }
                }
                flattenVerticalPadding(row)
            }

            val primaryColor = if (dark) Color.WHITE else Color.parseColor("#000000")
            val titleTv = primaryTitle ?: allTexts.firstOrNull()
            for (tv in allTexts) {
                if (tv === titleTv) {
                    if (tv.visibility != View.VISIBLE) tv.visibility = View.VISIBLE
                    if (tv.currentTextColor != primaryColor) tv.setTextColor(primaryColor)
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
                    tv.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                    tv.gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    tv.includeFontPadding = false
                    if (tv.paddingTop != 0 || tv.paddingBottom != 0) {
                        tv.setPadding(tv.paddingLeft, 0, tv.paddingRight, 0)
                    }
                    (tv.layoutParams as? ViewGroup.MarginLayoutParams)?.let { mlp ->
                        if (mlp.topMargin != 0 || mlp.bottomMargin != 0) {
                            mlp.topMargin = 0
                            mlp.bottomMargin = 0
                            if (mlp is LinearLayout.LayoutParams) mlp.gravity = Gravity.CENTER_VERTICAL
                            tv.layoutParams = mlp
                            layoutChanged = true
                        }
                    }
                } else {
                    if (tv.visibility != View.GONE) {
                        tv.visibility = View.GONE
                        layoutChanged = true
                    }
                }
            }
            if (layoutChanged) row.requestLayout()

            val leftIcon = leadingIcon ?: allImages.minByOrNull { it.left }
            if (leftIcon != null) {
                leftIcon.clearColorFilter()
                leftIcon.setImageDrawable(IosCheckmarkDrawable(IOS_BLUE, checkPx))
                leftIcon.visibility = View.VISIBLE
                leftIcon.layoutParams?.let { lp ->
                    lp.width = checkPx
                    lp.height = checkPx
                    if (lp is ViewGroup.MarginLayoutParams) {
                        lp.topMargin = 0
                        lp.bottomMargin = 0
                    }
                    if (lp is LinearLayout.LayoutParams) lp.gravity = Gravity.CENTER_VERTICAL
                    leftIcon.layoutParams = lp
                }
            }

            val sortedImgs = allImages.sortedBy { it.left }
            if (sortedImgs.size >= 2) {
                val rightIv = sortedImgs.last()
                rightIv.clearColorFilter()
                rightIv.setImageDrawable(IosInfoCircleDrawable(IOS_BLUE, infoPx))
                rightIv.layoutParams?.let { lp ->
                    lp.width = infoPx
                    lp.height = infoPx
                    if (lp is ViewGroup.MarginLayoutParams) {
                        lp.topMargin = 0
                        lp.bottomMargin = 0
                    }
                    if (lp is LinearLayout.LayoutParams) lp.gravity = Gravity.CENTER_VERTICAL
                    rightIv.layoutParams = lp
                }
                for (i in 1 until sortedImgs.size - 1) {
                    sortedImgs[i].setColorFilter(if (dark) Color.WHITE else Color.parseColor("#1C1C1E"))
                }
            }
            return
        }

        // Wi-Fi networks & Bluetooth devices -> rightmost arrow becomes crisp 22dp iOS Blue (i) circle!
        if ((isWifiPage || isBluetoothPage) && !hasSwitchOrControl && allImages.isNotEmpty()) {
            val isUtilityRow = (
                titleStr.equals("Other...", ignoreCase = true) ||
                    titleStr.equals("More Options", ignoreCase = true) ||
                    titleStr.equals("Connectivity Assist", ignoreCase = true) ||
                    titleStr.equals("Name", ignoreCase = true) ||
                    titleStr.startsWith("Rarely used", ignoreCase = true)
                )
            val isNetworkOrDevice = !isUtilityRow && (
                leadingIcon != null || joinedTexts.contains("saved") ||
                    joinedTexts.contains("connecting") || joinedTexts.contains("paired") ||
                    allImages.size >= 2
                )
            if (isNetworkOrDevice) {
                val sortedImgs = allImages.sortedBy { it.left }
                val targetInfoIv = rightArrowIcon ?: if (sortedImgs.size >= 2) sortedImgs.last() else null
                if (targetInfoIv != null && targetInfoIv != leadingIcon) {
                    targetInfoIv.clearColorFilter()
                    targetInfoIv.setImageDrawable(IosInfoCircleDrawable(IOS_BLUE, infoPx))
                    targetInfoIv.layoutParams?.let { lp ->
                        lp.width = infoPx
                        lp.height = infoPx
                        targetInfoIv.layoutParams = lp
                    }
                }
            }
        }

        // Generic compact category headers
        val isCompactHeader = (
            leadingIcon == null &&
                !hasSwitchOrControl &&
                rightArrowIcon == null &&
                secondaryText == null &&
                titleStr != "Other..." &&
                titleStr != "أخرى..." &&
                row.height in 1..dp(ctx, 46f).toInt()
            )
        if (isCompactHeader) {
            row.setBackgroundColor(Color.TRANSPARENT)
            primaryTitle?.let { tv ->
                tv.isAllCaps = false
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                tv.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                tv.setTextColor(IOS_GRAY_LABEL)
            }
            return
        }

        primaryTitle?.let { tv ->
            val currentSizeSp = tv.textSize / ctx.resources.displayMetrics.scaledDensity
            if (currentSizeSp in 13f..22f) {
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
                tv.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                val isActionLink = (titleStr == "Other..." || titleStr == "أخرى...")
                tv.setTextColor(
                    when {
                        isActionLink -> IOS_BLUE
                        dark -> Color.WHITE
                        else -> Color.parseColor("#000000")
                    }
                )
            }
        }

        secondaryText?.let { tv ->
            val mapped = IosNameMapper.mapName(tv.text, isMainSettings)
            if (mapped != null) tv.text = mapped
            tv.setTextColor(IOS_GRAY_VALUE)
        }

        if (!isWifiPage && !isBluetoothPage) {
            rightArrowIcon?.setColorFilter(
                if (dark) Color.parseColor("#545458") else Color.parseColor("#C7C7CC")
            )
        }

        // Precision SVG SF-Symbol Squircle icons on Main Settings rows
        if (isMainSettings) {
            leadingIcon?.let { iv ->
                if (iv.visibility == View.VISIBLE) {
                    val lastKey = iv.getTag(TAG_WRAPPED_KEY) as? String
                    if (lastKey != titleStr || iv.drawable !is IosSquircleIconDrawable) {
                        val iconKind = SvgPathRenderer.resolveIcon(titleStr)
                        val (topCol, botCol) = IosNameMapper.getIosIconGradient(titleStr)
                        val iconPx = dp(ctx, 30f).toInt()
                        iv.layoutParams?.let { lp ->
                            if (lp.width > 0 && lp.height > 0) {
                                lp.width = iconPx
                                lp.height = iconPx
                                iv.layoutParams = lp
                            }
                        }
                        iv.setPadding(0, 0, 0, 0)
                        iv.clearColorFilter()
                        iv.setImageDrawable(IosSquircleIconDrawable(iconKind, topCol, botCol))
                        iv.setTag(TAG_WRAPPED_KEY, titleStr)
                    }
                }
            }
        }
    }

    private fun stripNestedBackgrounds(view: View) {
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i)
                if (child !is ImageView && child !is TextView) {
                    child.background = null
                    child.backgroundTintList = null
                    stripNestedBackgrounds(child)
                }
            }
        }
    }

    private fun collectRowElements(view: View, visitor: (View) -> Unit) {
        visitor(view)
        val cls = view.javaClass.name
        if (cls.contains("SlidingButton") || cls.contains("SlidingSwitch") || cls.contains("SeekBar")) {
            return
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectRowElements(view.getChildAt(i), visitor)
            }
        }
    }

    private fun safeResourceEntryName(ctx: Context, id: Int): String {
        if (id == View.NO_ID || id == 0) return ""
        return try {
            ctx.resources.getResourceEntryName(id)
        } catch (_: Throwable) {
            ""
        }
    }

    private class IosAppleAccountAvatarDrawable(private val intrinsicPx: Int) : Drawable() {
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#007AFF")
            style = Paint.Style.FILL
        }
        private val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }

        override fun getIntrinsicWidth(): Int = intrinsicPx
        override fun getIntrinsicHeight(): Int = intrinsicPx

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val side = minOf(b.width(), b.height()).toFloat()
            val cx = b.centerX().toFloat()
            val cy = b.centerY().toFloat()

            val outerR = side * 0.44f
            dotPaint.color = Color.parseColor("#64B5FF")
            for (i in 0 until 18) {
                val a = Math.toRadians(i * 20.0)
                canvas.drawCircle(cx + (outerR * cos(a)).toFloat(), cy + (outerR * sin(a)).toFloat(), side * 0.032f, dotPaint)
            }
            val innerR = side * 0.34f
            dotPaint.color = Color.parseColor("#9AD1FF")
            for (i in 0 until 12) {
                val a = Math.toRadians(i * 30.0 + 15.0)
                canvas.drawCircle(cx + (innerR * cos(a)).toFloat(), cy + (innerR * sin(a)).toFloat(), side * 0.025f, dotPaint)
            }
            canvas.drawCircle(cx, cy, side * 0.23f, centerPaint)
            letterPaint.textSize = side * 0.25f
            val ty = cy - (letterPaint.descent() + letterPaint.ascent()) * 0.5f
            canvas.drawText("Z", cx, ty, letterPaint)
        }

        override fun setAlpha(alpha: Int) { dotPaint.alpha = alpha; centerPaint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { dotPaint.colorFilter = cf; centerPaint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class IosInfoCircleDrawable(
        private val accent: Int,
        private val intrinsicPx: Int
    ) : Drawable() {
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            style = Paint.Style.STROKE
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            style = Paint.Style.FILL
            strokeCap = Paint.Cap.ROUND
        }

        override fun getIntrinsicWidth(): Int = intrinsicPx
        override fun getIntrinsicHeight(): Int = intrinsicPx

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val side = minOf(b.width(), b.height()).toFloat()
            val r = side * 0.42f
            val cx = b.centerX().toFloat()
            val cy = b.centerY().toFloat()
            ringPaint.strokeWidth = (side * 0.075f).coerceAtLeast(2.4f)
            canvas.drawCircle(cx, cy, r, ringPaint)
            canvas.drawCircle(cx, cy - r * 0.36f, r * 0.12f, fillPaint)
            fillPaint.strokeWidth = (side * 0.09f).coerceAtLeast(2.6f)
            fillPaint.style = Paint.Style.STROKE
            canvas.drawLine(cx, cy - r * 0.06f, cx, cy + r * 0.42f, fillPaint)
            fillPaint.style = Paint.Style.FILL
        }

        override fun setAlpha(alpha: Int) { ringPaint.alpha = alpha; fillPaint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { ringPaint.colorFilter = cf; fillPaint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class IosCheckmarkDrawable(
        private val accent: Int,
        private val intrinsicPx: Int
    ) : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        override fun getIntrinsicWidth(): Int = intrinsicPx
        override fun getIntrinsicHeight(): Int = intrinsicPx

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val side = minOf(b.width(), b.height()).toFloat()
            val cx = b.centerX().toFloat()
            val cy = b.centerY().toFloat()
            p.strokeWidth = (side * 0.13f).coerceAtLeast(4.0f)
            val path = Path().apply {
                moveTo(cx - side * 0.32f, cy + side * 0.02f)
                lineTo(cx - side * 0.07f, cy + side * 0.28f)
                lineTo(cx + side * 0.35f, cy - side * 0.26f)
            }
            canvas.drawPath(path, p)
        }

        override fun setAlpha(alpha: Int) { p.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class IosMiniWifiDrawable(
        private val color: Int,
        private val intrinsicPx: Int
    ) : Drawable() {
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = this@IosMiniWifiDrawable.color
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = this@IosMiniWifiDrawable.color
            style = Paint.Style.FILL
        }

        override fun getIntrinsicWidth(): Int = intrinsicPx
        override fun getIntrinsicHeight(): Int = intrinsicPx

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val side = minOf(b.width(), b.height()).toFloat()
            val cx = b.centerX().toFloat()
            val cy = b.bottom - side * 0.22f
            arcPaint.strokeWidth = (side * 0.11f).coerceAtLeast(2.2f)
            for (rad in floatArrayOf(side * 0.54f, side * 0.34f)) {
                val oval = android.graphics.RectF(cx - rad, cy - rad, cx + rad, cy + rad)
                canvas.drawArc(oval, -135f, 90f, false, arcPaint)
            }
            canvas.drawCircle(cx, cy, (side * 0.095f).coerceAtLeast(2.0f), dotPaint)
        }

        override fun setAlpha(alpha: Int) { arcPaint.alpha = alpha; dotPaint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { arcPaint.colorFilter = cf; dotPaint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
