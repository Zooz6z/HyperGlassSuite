package com.zeyad.hyperglass

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.zeyad.hyperglass.audio.AudioBoostAndTones
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * HyperGlass v1.3 — 100% Native Optical Liquid Glass Control Center (ZERO WebView!):
 * - Live Interactive Previews for EVERY module (Notifications, Switches/Sliders/Toasts, Face ID HUD, Any-App Liquid Glass)
 * - Universal Per-App Liquid Glass Picker (WhatsApp, Telegram, Instagram, or ANY installed app!)
 * - Network-level Stealth AdBlock + Root DNS + Xiaomi Ad-Service Blocker
 * - Audio Boost (+12dB) + 4 Loud iOS Tones, Auto Screen Layout, JSON Backup & Restore
 */
class MainActivity : Activity() {

    companion object {
        private const val REQ_EXPORT_BACKUP = 2701
        private const val REQ_IMPORT_BACKUP = 2702
    }

    private var d = 1f
    private lateinit var rootFrame: FrameLayout
    private val pages = mutableListOf<View>()
    private val tabButtons = mutableListOf<TextView>()
    private val boundToggles = mutableListOf<Triple<LiquidGlassUiKit.IosGlassToggle, String, Boolean>>()

    // Audio boost refs
    private var dbSeekBar: SeekBar? = null
    private var dbValueLabel: TextView? = null

    // Live Notification Preview refs
    private var notifPreviewCard: LinearLayout? = null
    private var notifPreviewIcon: TextView? = null
    private var notifPreviewChevron: TextView? = null
    private var notifPreviewBody: TextView? = null
    private var notifPreviewActions: LinearLayout? = null

    // Live Universal Any-App Glass Preview refs
    private var appPreviewTopBar: LinearLayout? = null
    private var appPreviewBottomBar: LinearLayout? = null
    private var appGlassSlider: SeekBar? = null
    private var appGlassLabel: TextView? = null
    private var appsListContainer: LinearLayout? = null
    private var installedAppsCache: List<AppItem> = emptyList()
    private var appsLoaded = false

    private var activeTabIndex = 0

    data class AppItem(val label: String, val pkg: String, val icon: Drawable?)

    fun isModuleActive(): Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        d = resources.displayMetrics.density
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.parseColor("#061121")
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN

        rootFrame = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        // 1. Live blurred atmospheric backdrop
        rootFrame.addView(
            LiquidGlassUiKit.AmbientBackdropView(this),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // 2. Main scrollable native content
        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(46), dp(16), dp(106))
        }
        mainColumn.addView(buildTopHeader())

        val pageHost = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        pages.clear()
        pages.add(buildHomePage())          // 0: الرئيسية
        pages.add(buildUniversalAppsPage()) // 1: تطبيقات Glass
        pages.add(buildNotificationsPage()) // 2: إشعارات
        pages.add(buildProPage())           // 3: Pro (AdBlock/Audio/Layout/Switches)
        pages.add(buildBackupPage())        // 4: النسخ
        pages.forEachIndexed { idx, v ->
            v.visibility = if (idx == 0) View.VISIBLE else View.GONE
            pageHost.addView(v)
        }
        mainColumn.addView(pageHost)

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_ALWAYS
            addView(mainColumn)
        }
        rootFrame.addView(
            scroll,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // 3. Floating iOS 27 Liquid Glass Bottom Pill TabBar
        rootFrame.addView(
            buildFloatingBottomTabBar(),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM
                leftMargin = dp(14)
                rightMargin = dp(14)
                bottomMargin = dp(18)
            }
        )

        setContentView(rootFrame)
        syncAllFromPrefs()
    }

    private fun buildTopHeader(): View {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(16)
            }
        }

        val emblem = TextView(this).apply {
            text = "HG"
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = LiquidGlassUiKit.OpticalGlassDrawable(
                d, cornerDp = 14f,
                baseColor = Color.argb(105, 14, 165, 233),
                rimAlpha = 210
            )
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        }

        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
            }
        }
        titles.addView(TextView(this).apply {
            text = "HyperGlass"
            textSize = 22f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        titles.addView(TextView(this).apply {
            text = "Native Liquid Glass Suite · v1.5"
            textSize = 12f
            setTextColor(Color.argb(185, 224, 242, 254))
        })

        val active = isModuleActive()
        val statusPill = TextView(this).apply {
            text = if (active) "Vector مفعّل" else "فعّله في Vector"
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(if (active) Color.parseColor("#6EE7B7") else Color.parseColor("#FCD34D"))
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = LiquidGlassUiKit.OpticalGlassDrawable(
                d, cornerDp = 99f,
                baseColor = if (active) Color.argb(54, 48, 209, 88) else Color.argb(54, 245, 158, 11),
                rimAlpha = 140
            )
        }

        header.addView(emblem)
        header.addView(titles)
        header.addView(statusPill)
        return header
    }

    private fun buildFloatingBottomTabBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = LiquidGlassUiKit.OpticalGlassDrawable(
                d, cornerDp = 28f,
                baseColor = Color.argb(175, 10, 22, 44),
                rimAlpha = 190
            )
            elevation = dp(12).toFloat()
        }

        val labels = listOf("الرئيسية", "تطبيقات", "إشعارات", "Pro", "النسخ")
        tabButtons.clear()
        labels.forEachIndexed { idx, label ->
            val tv = TextView(this).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(2), dp(11), dp(2), dp(11))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            LiquidGlassUiKit.attachSpringTouch(tv) { selectTab(idx) }
            tabButtons.add(tv)
            bar.addView(tv)
        }
        updateTabStyles(0)
        return bar
    }

    private fun selectTab(idx: Int) {
        if (idx == activeTabIndex) return
        activeTabIndex = idx
        pages.forEachIndexed { i, v -> v.visibility = if (i == idx) View.VISIBLE else View.GONE }
        updateTabStyles(idx)
        if (idx == 1 && !appsLoaded) {
            loadInstalledAppsAsync()
        }
    }

    private fun updateTabStyles(selected: Int) {
        tabButtons.forEachIndexed { i, tv ->
            if (i == selected) {
                tv.setTextColor(Color.WHITE)
                tv.background = LiquidGlassUiKit.OpticalGlassDrawable(
                    d, cornerDp = 22f,
                    baseColor = Color.argb(105, 14, 165, 233),
                    rimAlpha = 215
                )
            } else {
                tv.setTextColor(Color.argb(175, 226, 232, 240))
                tv.background = null
            }
        }
    }

    // =========================================================================
    // TAB 0: HOME
    // =========================================================================

    private fun buildHomePage(): View = pageContainer().apply {
        addView(sectionLabel("الوحدات المدمجة (كلها في تطبيق واحد)"))
        addView(glassCard().apply {
            addView(toggleRow("إعدادات الآيفون (iOS 26/27)", "Zeyad 18 Pro Max · 24 GB · 1 TB · Wi-Fi و Bluetooth", HyperGlassPrefs.KEY_ENABLE_SETTINGS, true))
            addView(divider())
            addView(toggleRow("إشعارات iOS 27 + الكارت التالت", "خيار iOS 27 في Notification shade + بانر لحظي صغير", HyperGlassPrefs.KEY_ENABLE_NOTIFICATIONS, true))
            addView(divider())
            addView(toggleRow("تحويل أي تطبيق إلى Liquid Glass", "واتساب، تيليجرام، أو أي تطبيق تختاره من تبويب تطبيقات", HyperGlassPrefs.KEY_ENABLE_UNIVERSAL_GLASS, true))
            addView(divider())
            addView(toggleRow("iOS 27 Face ID لقفل التطبيقات", "نافذة Face ID الزجاجية المتحركة عند فتح التطبيقات المقفولة", HyperGlassPrefs.KEY_ENABLE_FACEID, true))
            addView(divider())
            addView(toggleRow("سويتشات وواجهات Liquid Glass", "مفاتيح iOS 27، السلايدر، الـ Toast، وقائمة النسخ الزجاجية", HyperGlassPrefs.KEY_ENABLE_SWITCHES, true))
            addView(divider())
            addView(toggleRow("Kashi Glass Details", "فتح تفاصيل مركز التحكم الزجاجية بالضغط المطوّل", HyperGlassPrefs.KEY_ENABLE_KASHI_GLASS, true))
        })

        addView(sectionLabel("معاينة فورية + إعادة تشغيل سريعة"))
        addView(buttonRow(
            glassButton("معاينة Face ID الآن", primary = false) { showLiveFaceIdPreview() },
            glassButton("Restart SystemUI", primary = true) { runRoot("killall com.android.systemui", "تم إعادة تشغيل SystemUI") }
        ))
        addView(glassButton("Restart Settings", primary = false) {
            runRoot("am force-stop com.android.settings", "تم إعادة تشغيل الإعدادات")
        })
    }

    // =========================================================================
    // TAB 1: UNIVERSAL PER-APP LIQUID GLASS + LIVE WHATSAPP PREVIEW
    // =========================================================================

    private fun buildUniversalAppsPage(): View = pageContainer().apply {
        addView(sectionLabel("معاينة حية (واتساب / أي تطبيق بـ Liquid Glass)"))

        // Live Interactive App Mockup Stage
        val stage = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = LiquidGlassUiKit.OpticalGlassDrawable(
                d, cornerDp = 24f,
                baseColor = Color.argb(60, 14, 116, 144),
                rimAlpha = 160
            )
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }

        val topBar = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
            addView(TextView(this@MainActivity).apply {
                text = "WhatsApp"
                textSize = 15f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Liquid Glass"
                textSize = 11f
                setTextColor(Color.parseColor("#6EE7B7"))
            })
        }
        appPreviewTopBar = topBar
        stage.addView(topBar)

        // Mini chat bubbles
        stage.addView(TextView(this@MainActivity).apply {
            text = "أي تطبيق تحدده بيتحول شريطه العلوي والسفلي والنوافذ لـ Liquid Glass!"
            textSize = 12f
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = LiquidGlassUiKit.OpticalGlassDrawable(
                d, cornerDp = 16f,
                baseColor = Color.argb(65, 48, 209, 88),
                rimAlpha = 130
            )
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        })

        // Floating Bottom Pill Nav Preview
        val bottomBar = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(9), dp(8), dp(9))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            listOf("المحادثات", "المستجدات", "المكالمات").forEach { tab ->
                addView(TextView(this@MainActivity).apply {
                    text = tab
                    textSize = 11.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
            }
        }
        appPreviewBottomBar = bottomBar
        stage.addView(bottomBar)
        addView(stage)

        // Intensity Slider & Floating Nav Toggle
        addView(glassCard().apply {
            val lbl = TextView(this@MainActivity).apply {
                text = "شدة زجاج التطبيقات (55%)"
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(0, dp(10), 0, dp(4))
            }
            appGlassLabel = lbl
            addView(lbl)

            val slider = SeekBar(this@MainActivity).apply {
                max = 100
                progress = 55
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        val clamped = p.coerceAtLeast(10)
                        lbl.text = "شدة زجاج التطبيقات ($clamped%)"
                        updateAppGlassPreview(clamped, HyperGlassPrefs.openWritablePrefs(this@MainActivity).first.getBoolean(HyperGlassPrefs.KEY_UNIVERSAL_FLOATING_NAV, true))
                        if (fromUser) saveInt(HyperGlassPrefs.KEY_UNIVERSAL_GLASS_INTENSITY, clamped)
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            appGlassSlider = slider
            addView(slider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            })
            addView(divider())
            addView(toggleRow("شريط سفلي عائم (Floating Glass Pill)", "يرفع شريط التنقل السفلي للتطبيق ككبسولة زجاجية عائمة", HyperGlassPrefs.KEY_UNIVERSAL_FLOATING_NAV, true) { checked ->
                updateAppGlassPreview(appGlassSlider?.progress ?: 55, checked)
            })
        })

        addView(sectionLabel("اختر التطبيقات (فعّلها هنا + في Vector Scope)"))

        // Search Box
        val searchBox = EditText(this@MainActivity).apply {
            hint = "ابحث عن تطبيق (واتساب، تيليجرام، انستجرام...)"
            setHintTextColor(Color.argb(145, 226, 232, 240))
            setTextColor(Color.WHITE)
            textSize = 13.5f
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = LiquidGlassUiKit.OpticalGlassDrawable(d, cornerDp = 18f, baseColor = Color.argb(52, 255, 255, 255), rimAlpha = 140)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    renderAppsList(s?.toString() ?: "")
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        addView(searchBox)

        val listBox = glassCard().apply {
            addView(TextView(this@MainActivity).apply {
                text = "جاري تحميل التطبيقات المثبتة..."
                textSize = 13f
                setTextColor(Color.argb(180, 226, 232, 240))
                setPadding(0, dp(12), 0, dp(12))
                gravity = Gravity.CENTER
            })
        }
        appsListContainer = listBox
        addView(listBox)
    }

    private fun updateAppGlassPreview(intensity: Int, floatingNav: Boolean) {
        val alpha = (115 + (intensity * 1.0f)).toInt().coerceIn(100, 225)
        appPreviewTopBar?.background = LiquidGlassUiKit.OpticalGlassDrawable(
            d, cornerDp = 16f,
            baseColor = Color.argb(alpha, 16, 24, 40),
            rimAlpha = 165
        )
        appPreviewBottomBar?.background = LiquidGlassUiKit.OpticalGlassDrawable(
            d, cornerDp = if (floatingNav) 24f else 6f,
            baseColor = Color.argb(alpha, 16, 24, 40),
            rimAlpha = if (floatingNav) 195 else 90
        )
        val lp = appPreviewBottomBar?.layoutParams as? LinearLayout.LayoutParams
        if (lp != null) {
            val m = if (floatingNav) dp(10) else 0
            lp.leftMargin = m
            lp.rightMargin = m
            appPreviewBottomBar?.layoutParams = lp
        }
    }

    private fun loadInstalledAppsAsync() {
        appsLoaded = true
        Thread {
            val pm = packageManager
            val apps = try {
                pm.getInstalledApplications(PackageManager.GET_META_DATA)
                    .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != packageName }
                    .map {
                        AppItem(
                            label = pm.getApplicationLabel(it).toString(),
                            pkg = it.packageName,
                            icon = try { pm.getApplicationIcon(it) } catch (_: Throwable) { null }
                        )
                    }
                    .sortedBy { it.label.lowercase() }
            } catch (_: Throwable) {
                emptyList()
            }
            installedAppsCache = apps
            runOnUiThread { renderAppsList("") }
        }.start()
    }

    private fun renderAppsList(query: String) {
        val container = appsListContainer ?: return
        container.removeAllViews()
        val (sp, _) = HyperGlassPrefs.openWritablePrefs(this)
        val selectedPkgs = HyperGlassPrefs.getUniversalGlassPackages(sp)
        val q = query.trim().lowercase()
        val filtered = installedAppsCache.filter {
            q.isEmpty() || it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q)
        }.sortedByDescending { it.pkg in selectedPkgs }.take(45)

        if (filtered.isEmpty()) {
            container.addView(TextView(this).apply {
                text = "لا توجد تطبيقات مطابقة"
                textSize = 13f
                setTextColor(Color.argb(175, 226, 232, 240))
                gravity = Gravity.CENTER
                setPadding(0, dp(14), 0, dp(14))
            })
            return
        }

        filtered.forEachIndexed { idx, app ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(9), 0, dp(9))
            }
            val iconIv = ImageView(this).apply {
                setImageDrawable(app.icon)
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) }
            }
            val infoCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
                addView(TextView(this@MainActivity).apply {
                    text = app.label
                    textSize = 13.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    maxLines = 1
                })
                addView(TextView(this@MainActivity).apply {
                    text = app.pkg
                    textSize = 10.5f
                    setTextColor(Color.argb(155, 226, 232, 240))
                    maxLines = 1
                })
            }
            val toggle = LiquidGlassUiKit.IosGlassToggle(this).apply {
                setChecked(app.pkg in selectedPkgs, animate = false, notify = false)
                setOnCheckedChangeListener { checked ->
                    val current = HyperGlassPrefs.getUniversalGlassPackages(sp)
                    if (checked) current.add(app.pkg) else current.remove(app.pkg)
                    HyperGlassPrefs.saveUniversalGlassPackages(sp, current)
                }
            }
            row.addView(iconIv)
            row.addView(infoCol)
            row.addView(toggle)
            container.addView(row)
            if (idx < filtered.lastIndex) container.addView(divider())
        }
    }

    // =========================================================================
    // TAB 2: NOTIFICATIONS + LIVE INTERACTIVE PREVIEW
    // =========================================================================

    private fun buildNotificationsPage(): View = pageContainer().apply {
        addView(sectionLabel("معاينة حية لإشعارات iOS 27"))

        val card = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = LiquidGlassUiKit.OpticalGlassDrawable(
                d, cornerDp = 24f,
                baseColor = Color.argb(128, 16, 22, 36),
                rimAlpha = 190
            )
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
        }
        notifPreviewCard = card

        val topRow = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        val iconView = TextView(this@MainActivity).apply {
            text = "W"
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { rightMargin = dp(12) }
        }
        notifPreviewIcon = iconView

        val textCol = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val headerLine = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@MainActivity).apply {
                text = "Zeyad · WhatsApp"
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(this@MainActivity).apply {
                text = "now"
                textSize = 11.5f
                setTextColor(Color.argb(165, 255, 255, 255))
            })
            val chevron = TextView(this@MainActivity).apply {
                text = " ⌄"
                textSize = 14f
                setTextColor(Color.argb(180, 255, 255, 255))
            }
            notifPreviewChevron = chevron
            addView(chevron)
        }
        val bodyTv = TextView(this@MainActivity).apply {
            text = "جرب تغيّر المفاتيح تحت وهتشوف شكل الإشعار بيتحدث قدامك فوراً!"
            textSize = 13f
            setTextColor(Color.argb(220, 241, 245, 249))
            setPadding(0, dp(2), 0, 0)
        }
        notifPreviewBody = bodyTv

        textCol.addView(headerLine)
        textCol.addView(bodyTv)
        topRow.addView(iconView)
        topRow.addView(textCol)
        card.addView(topRow)

        val actionsRow = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(50), dp(10), 0, 0)
            addView(smallPillButton("Reply", primary = false) {})
            addView(smallPillButton("Mark as read", primary = false) {}.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    leftMargin = dp(8)
                }
            })
        }
        notifPreviewActions = actionsRow
        card.addView(actionsRow)
        addView(card)

        addView(glassCard().apply {
            addView(toggleRow("بانر لحظي صغير زي الآيفون (Heads-Up)", "تصغير الإشعار وإخفاء الأزرار أثناء ظهوره فوق", HyperGlassPrefs.KEY_NOTIF_COMPACT_HEADSUP, true) { updateNotifPreview() })
            addView(divider())
            addView(toggleRow("أيقونات Squircle ناعمة", "قص الأيقونة الأساسية بحواف آيفون ناعمة", HyperGlassPrefs.KEY_NOTIF_SQUIRCLE_ICONS, true) { updateNotifPreview() })
            addView(divider())
            addView(toggleRow("إخفاء سهم التوسيع بتاع أندرويد", "محاذاة نظيفة للوقت فوق على اليمين", HyperGlassPrefs.KEY_NOTIF_HIDE_CHEVRON, true) { updateNotifPreview() })
            addView(divider())
            addView(toggleRow("أزرار كبسولات زجاجية (Pill Actions)", "تكيّف تلقائي مع لون النص الفاتح والداكن", HyperGlassPrefs.KEY_NOTIF_PILL_ACTIONS, true) { updateNotifPreview() })
        })

        addView(glassButton("فتح إعدادات Notification shade", primary = true) {
            try {
                startActivity(Intent(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS))
            } catch (_: Throwable) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        })
    }

    private fun updateNotifPreview() {
        val (sp, _) = HyperGlassPrefs.openWritablePrefs(this)
        val compact = sp.getBoolean(HyperGlassPrefs.KEY_NOTIF_COMPACT_HEADSUP, true)
        val squircle = sp.getBoolean(HyperGlassPrefs.KEY_NOTIF_SQUIRCLE_ICONS, true)
        val hideChevron = sp.getBoolean(HyperGlassPrefs.KEY_NOTIF_HIDE_CHEVRON, true)
        val pills = sp.getBoolean(HyperGlassPrefs.KEY_NOTIF_PILL_ACTIONS, true)

        notifPreviewCard?.animate()?.scaleX(if (compact) 0.94f else 1f)?.scaleY(if (compact) 0.94f else 1f)?.setDuration(180L)?.start()
        notifPreviewIcon?.background = LiquidGlassUiKit.OpticalGlassDrawable(
            d, cornerDp = if (squircle) 11f else 2f,
            baseColor = Color.argb(235, 48, 209, 88),
            rimAlpha = 160
        )
        notifPreviewChevron?.visibility = if (hideChevron) View.GONE else View.VISIBLE
        notifPreviewBody?.maxLines = if (compact) 2 else 4
        notifPreviewActions?.visibility = if (!compact && pills) View.VISIBLE else View.GONE
    }

    // =========================================================================
    // TAB 3: PRO (ADBLOCK + AUDIO + LAYOUT + SWITCHES LIVE SANDBOX)
    // =========================================================================

    private fun buildProPage(): View = pageContainer().apply {
        // Live Switches/Sliders/Toast Sandbox Preview
        addView(sectionLabel("معاينة حية للسويتشات والـ Toast الزجاجي"))
        addView(glassCard().apply {
            val demoRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10), 0, dp(10))
                addView(TextView(this@MainActivity).apply {
                    text = "جرّب مفتاح iOS 27 Liquid Glass"
                    textSize = 13.5f
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(LiquidGlassUiKit.IosGlassToggle(this@MainActivity).apply { setChecked(true, false, false) })
            }
            addView(demoRow)
            addView(buttonRow(
                glassButton("تجربة Glass Toast", primary = false) {
                    Toast.makeText(this@MainActivity, "HyperGlass iOS 27 Liquid Glass ✨", Toast.LENGTH_SHORT).show()
                },
                glassButton("معاينة Face ID", primary = true) { showLiveFaceIdPreview() }
            ))
            addView(divider())
            addView(toggleRow("مفاتيح iOS 27 Liquid Switches", "تحويل مفاتيح HyperOS و Android", HyperGlassPrefs.KEY_ENABLE_SWITCHES, true))
            addView(divider())
            addView(toggleRow("شرائط التمرير (Liquid Sliders)", "سلايدر الصوت والسطوع والإعدادات", HyperGlassPrefs.KEY_ENABLE_SLIDERS, true))
            addView(divider())
            addView(toggleRow("إشعارات Toast الزجاجية", "كبسولة عائمة بتأثير Liquid Glass", HyperGlassPrefs.KEY_ENABLE_TOASTS, true))
            addView(divider())
            addView(toggleRow("قائمة النسخ واللصق العائمة", "قائمة تحديد النص لشكل iOS 27", HyperGlassPrefs.KEY_ENABLE_TEXT_MENU, true))
        })

        addView(sectionLabel("مانع الإعلانات الذكي الشامل (بدون الاعتماد على WebView)"))
        addView(glassCard().apply {
            addView(toggleRow(
                "حظر الشبكة + التخفّي الذكي",
                "يحجب دومينات الإعلانات وإعلانات شاومي من InetAddress لكل التطبيقات بدون كشف",
                HyperGlassPrefs.KEY_ENABLE_ADBLOCK,
                true
            ))
            addView(divider())
            addView(buttonRow(
                glassButton("AdGuard DNS", primary = true) { setStealthDns("adguard") },
                glassButton("Mullvad DNS", primary = false) { setStealthDns("mullvad") },
                glassButton("إيقاف DNS", danger = true) { setStealthDns("off") }
            ).apply { setPadding(0, dp(10), 0, dp(4)) })
            addView(glassButton("تعطيل إعلانات نظام شاومي (MSA / Analytics)", primary = false) {
                runRoot(
                    "pm disable-user --user 0 com.miui.msa.global; pm disable-user --user 0 com.miui.analytics",
                    "تم تعطيل خدمات إعلانات شاومي بنجاح"
                )
            }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(6)
                    bottomMargin = dp(6)
                }
            })
        })

        addView(sectionLabel("محسّن الصوت والنغمات العالية (Audio Pro)"))
        addView(glassCard().apply {
            val dbTv = TextView(this@MainActivity).apply {
                text = "تضخيم الصوت العام (+6 dB)"
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
            }
            dbValueLabel = dbTv

            val boostToggle = LiquidGlassUiKit.IosGlassToggle(this@MainActivity)
            boundToggles.add(Triple(boostToggle, HyperGlassPrefs.KEY_ENABLE_AUDIO_BOOST, false))
            boostToggle.setOnCheckedChangeListener { checked ->
                saveBool(HyperGlassPrefs.KEY_ENABLE_AUDIO_BOOST, checked)
                AudioBoostAndTones.applyGlobalBoost(checked, dbSeekBar?.progress ?: 6)
            }

            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10), 0, dp(6))
                addView(dbTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(boostToggle)
            })

            val sb = SeekBar(this@MainActivity).apply {
                max = 12
                progress = 6
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        dbTv.text = "تضخيم الصوت العام (+$p dB)"
                        if (fromUser) {
                            saveInt(HyperGlassPrefs.KEY_AUDIO_BOOST_DB, p)
                            AudioBoostAndTones.applyGlobalBoost(boostToggle.isChecked(), p)
                        }
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            dbSeekBar = sb
            addView(sb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            addView(divider())
            addView(toneRow("Reflection Pro (رنين عالي)", "نغمة آيفون نقية ومضخّمة", 0))
            addView(divider())
            addView(toneRow("Tri-Tone Max (إشعار عالي)", "نغمة إشعار آيفون واضحة جداً", 1))
            addView(divider())
            addView(toneRow("Crystal Glass Alert", "رنة زجاجية عالية للإشعارات", 2))
            addView(divider())
            addView(toneRow("Sonar Boost (رنين قوي)", "نغمة عالية للأماكن الصاخبة", 3))
        })

        addView(sectionLabel("التخطيط التلقائي للشاشة (Auto Screen Layout)"))
        addView(glassCard().apply {
            addView(toggleRow("ملء الشاشة الذكي (Edge-to-Edge)", "إزالة الحواف السوداء وتمديد المحتوى حول النوتش", HyperGlassPrefs.KEY_ENABLE_AUTO_LAYOUT, true))
            addView(divider())
            addView(buttonRow(
                glassButton("iPhone Pro", primary = true) { runRoot("wm density 410 && settings put system accelerometer_rotation 1", "تم تطبيق تخطيط iPhone Pro (410 DPI)") },
                glassButton("واسع 380", primary = false) { runRoot("wm density 380 && settings put system accelerometer_rotation 1", "تم تطبيق التخطيط الواسع (380 DPI)") },
                glassButton("افتراضي", danger = true) { runRoot("wm density reset", "تم إرجاع تخطيط الشاشة للافتراضي") }
            ).apply { setPadding(0, dp(10), 0, dp(6)) })
        })
    }

    // =========================================================================
    // TAB 4: BACKUP & RESTORE
    // =========================================================================

    private fun buildBackupPage(): View = pageContainer().apply {
        addView(sectionLabel("النسخ الاحتياطي والاستيراد (JSON)"))
        addView(glassCard().apply {
            addView(TextView(this@MainActivity).apply {
                text = "استيراد وتصدير كل إعدادات HyperGlass"
                textSize = 15f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(0, dp(10), 0, dp(4))
            })
            addView(TextView(this@MainActivity).apply {
                text = "يحفظ كل تفعيلاتك + قائمة تطبيقات Liquid Glass في ملف JSON واحد واسترجاعه بضغطة واحدة."
                textSize = 12f
                setTextColor(Color.argb(185, 226, 232, 240))
                setPadding(0, 0, 0, dp(14))
            })
            addView(buttonRow(
                glassButton("تصدير (Export)", primary = true) { launchExportBackup() },
                glassButton("استيراد (Restore)", primary = false) { launchImportBackup() }
            ))
            addView(glassButton("إعادة الضبط الافتراضي", danger = true) {
                HyperGlassPrefs.resetDefaults(this@MainActivity)
                syncAllFromPrefs()
                if (appsLoaded) renderAppsList("")
                Toast.makeText(this@MainActivity, "تمت إعادة الضبط الافتراضي", Toast.LENGTH_SHORT).show()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(8)
                    bottomMargin = dp(8)
                }
            })
        })
    }

    // =========================================================================
    // LIVE FACE ID PREVIEW OVERLAY
    // =========================================================================

    private fun showLiveFaceIdPreview() {
        val overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = LiquidGlassUiKit.OpticalGlassDrawable(
                d, cornerDp = 30f,
                baseColor = Color.argb(215, 14, 20, 34),
                rimAlpha = 210
            )
            alpha = 0f
            scaleX = 0.82f
            scaleY = 0.82f
            elevation = dp(20).toFloat()
        }
        val iconTv = TextView(this).apply {
            text = "☺"
            textSize = 44f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val statusTv = TextView(this).apply {
            text = "Face ID"
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.argb(230, 255, 255, 255))
        }
        overlay.addView(iconTv)
        overlay.addView(statusTv)

        val lp = FrameLayout.LayoutParams(dp(146), dp(146)).apply {
            gravity = Gravity.CENTER
        }
        rootFrame.addView(overlay, lp)
        overlay.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220L).setInterpolator(DecelerateInterpolator()).start()

        val pulse = ValueAnimator.ofFloat(0.92f, 1.08f).apply {
            duration = 550L
            repeatCount = 2
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener {
                val v = it.animatedValue as Float
                iconTv.scaleX = v
                iconTv.scaleY = v
            }
            start()
        }

        val h = Handler(Looper.getMainLooper())
        h.postDelayed({
            pulse.cancel()
            iconTv.scaleX = 1f; iconTv.scaleY = 1f
            iconTv.text = "✓"
            iconTv.setTextColor(Color.parseColor("#30D158"))
            statusTv.text = "Unlocked"
            statusTv.setTextColor(Color.parseColor("#30D158"))
        }, 1250L)

        h.postDelayed({
            overlay.animate().alpha(0f).scaleX(0.86f).scaleY(0.86f).setDuration(240L)
                .withEndAction { rootFrame.removeView(overlay) }.start()
        }, 2150L)
    }

    // =========================================================================
    // UI COMPONENT BUILDERS
    // =========================================================================

    private fun pageContainer(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun sectionLabel(title: String): TextView = TextView(this).apply {
        text = title
        textSize = 12.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(Color.parseColor("#7DD3FC"))
        setPadding(dp(6), dp(8), dp(6), dp(8))
    }

    private fun glassCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(6), dp(16), dp(6))
        background = LiquidGlassUiKit.OpticalGlassDrawable(d, cornerDp = 24f)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14)
        }
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(Color.argb(26, 255, 255, 255))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
    }

    private fun toggleRow(
        title: String,
        desc: String,
        key: String,
        defaultVal: Boolean,
        onAfterChange: ((Boolean) -> Unit)? = null
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(11), 0, dp(11))
        }
        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(12) }
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            addView(TextView(this@MainActivity).apply {
                text = desc
                textSize = 11.5f
                setTextColor(Color.argb(180, 226, 232, 240))
                setPadding(0, dp(2), 0, 0)
            })
        }

        val toggle = LiquidGlassUiKit.IosGlassToggle(this)
        boundToggles.add(Triple(toggle, key, defaultVal))
        toggle.setOnCheckedChangeListener { checked ->
            saveBool(key, checked)
            boundToggles.filter { it.second == key && it.first !== toggle }.forEach {
                it.first.setChecked(checked, animate = false, notify = false)
            }
            onAfterChange?.invoke(checked)
        }

        row.addView(textCol)
        row.addView(toggle)
        return row
    }

    private fun toneRow(title: String, desc: String, presetId: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10))
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 13.5f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            addView(TextView(this@MainActivity).apply {
                text = desc
                textSize = 11f
                setTextColor(Color.argb(175, 226, 232, 240))
            })
        }
        val playBtn = smallPillButton("تشغيل", primary = false) { AudioBoostAndTones.previewTone(this, presetId) }
        val saveBtn = smallPillButton("حفظ", primary = true) {
            Thread {
                val msg = try {
                    val f = AudioBoostAndTones.generateToneFile(this, presetId, saveToPublic = true)
                    "تم حفظ النغمة العالية في ${f.parentFile?.name}/${f.name}"
                } catch (t: Throwable) {
                    "فشل الحفظ: ${t.message}"
                }
                runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
            }.start()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(6) }
        }
        row.addView(col)
        row.addView(playBtn)
        row.addView(saveBtn)
        return row
    }

    private fun smallPillButton(label: String, primary: Boolean, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 11.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(7), dp(12), dp(7))
        background = LiquidGlassUiKit.OpticalGlassDrawable(
            d, cornerDp = 14f,
            baseColor = if (primary) Color.argb(150, 10, 132, 255) else Color.argb(46, 255, 255, 255),
            rimAlpha = 165
        )
        LiquidGlassUiKit.attachSpringTouch(this, onClick)
    }

    private fun glassButton(label: String, primary: Boolean = false, danger: Boolean = false, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 12.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setTextColor(if (danger) Color.parseColor("#FCA5A5") else Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(13), dp(10), dp(13))
        background = LiquidGlassUiKit.OpticalGlassDrawable(
            d, cornerDp = 18f,
            baseColor = when {
                primary -> Color.argb(165, 10, 132, 255)
                danger -> Color.argb(65, 239, 68, 68)
                else -> Color.argb(46, 255, 255, 255)
            },
            rimAlpha = 180
        )
        LiquidGlassUiKit.attachSpringTouch(this, onClick)
    }

    private fun buttonRow(vararg buttons: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        buttons.forEachIndexed { idx, b ->
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx > 0) marginStart = dp(8) }
            addView(b, lp)
        }
    }

    // =========================================================================
    // PREFS, BACKUP/RESTORE & ROOT HELPERS
    // =========================================================================

    private fun syncAllFromPrefs() {
        val (sp, _) = HyperGlassPrefs.openWritablePrefs(this)
        boundToggles.forEach { (toggle, key, def) ->
            toggle.setChecked(sp.getBoolean(key, def), animate = false, notify = false)
        }
        val db = sp.getInt(HyperGlassPrefs.KEY_AUDIO_BOOST_DB, 6)
        dbSeekBar?.progress = db
        dbValueLabel?.text = "تضخيم الصوت العام (+$db dB)"

        val intensity = sp.getInt(HyperGlassPrefs.KEY_UNIVERSAL_GLASS_INTENSITY, 55)
        appGlassSlider?.progress = intensity
        appGlassLabel?.text = "شدة زجاج التطبيقات ($intensity%)"
        updateAppGlassPreview(intensity, sp.getBoolean(HyperGlassPrefs.KEY_UNIVERSAL_FLOATING_NAV, true))
        updateNotifPreview()
    }

    private fun saveBool(key: String, value: Boolean) {
        val (sp, _) = HyperGlassPrefs.openWritablePrefs(this)
        sp.edit().putBoolean(key, value).apply()
        if (key == HyperGlassPrefs.KEY_ENABLE_NOTIFICATIONS) {
            HyperGlassPrefs.setIos27StyleGlobal(this, value)
        }
    }

    private fun saveInt(key: String, value: Int) {
        val (sp, _) = HyperGlassPrefs.openWritablePrefs(this)
        sp.edit().putInt(key, value).apply()
    }

    private fun setStealthDns(mode: String) {
        val cmd = when (mode) {
            "adguard" -> "settings put global private_dns_mode hostname && settings put global private_dns_specifier dns.adguard-dns.com"
            "mullvad" -> "settings put global private_dns_mode hostname && settings put global private_dns_specifier base.dns.mullvad.net"
            else -> "settings put global private_dns_mode opportunistic"
        }
        val msg = when (mode) {
            "adguard" -> "تم تفعيل مانع الإعلانات الشامل (AdGuard DNS)"
            "mullvad" -> "تم تفعيل مانع الإعلانات (Mullvad DNS)"
            else -> "تم إرجاع الـ DNS للوضع الافتراضي"
        }
        runRoot(cmd, msg)
    }

    private fun launchExportBackup() {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "HyperGlass_backup_$ts.json")
        }
        startActivityForResult(intent, REQ_EXPORT_BACKUP)
    }

    private fun launchImportBackup() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain"))
        }
        startActivityForResult(intent, REQ_IMPORT_BACKUP)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri: Uri = data.data ?: return

        when (requestCode) {
            REQ_EXPORT_BACKUP -> {
                try {
                    val json = HyperGlassPrefs.exportToJson(this)
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    Toast.makeText(this, "تم حفظ النسخة الاحتياطية بنجاح", Toast.LENGTH_SHORT).show()
                } catch (t: Throwable) {
                    Toast.makeText(this, "فشل التصدير: ${t.message}", Toast.LENGTH_LONG).show()
                }
            }
            REQ_IMPORT_BACKUP -> {
                try {
                    val json = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    if (json.isNullOrBlank()) {
                        Toast.makeText(this, "الملف فاضي أو غير صالح", Toast.LENGTH_SHORT).show()
                        return
                    }
                    val count = HyperGlassPrefs.importFromJson(this, json)
                    if (count >= 0) {
                        syncAllFromPrefs()
                        if (appsLoaded) renderAppsList("")
                        Toast.makeText(this, "تم استيراد $count إعداد بنجاح", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "ملف النسخة الاحتياطية غير متوافق", Toast.LENGTH_LONG).show()
                    }
                } catch (t: Throwable) {
                    Toast.makeText(this, "فشل الاستيراد: ${t.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun runRoot(cmd: String, okMsg: String) {
        Thread {
            val ok = try {
                val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
                p.waitFor() == 0
            } catch (_: Throwable) {
                false
            }
            runOnUiThread {
                val msg = if (ok) okMsg else "امنح صلاحية Root في KernelSU لتنفيذ الإجراء"
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    private fun dp(v: Int): Int = (v * d).toInt()
}
