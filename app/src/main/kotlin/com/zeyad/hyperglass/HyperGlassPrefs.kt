package com.zeyad.hyperglass

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import de.robv.android.xposed.XSharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Unified preference + JSON Backup/Restore engine for HyperGlass Suite v1.3.
 */
object HyperGlassPrefs {

    const val PKG = "com.zeyad.hyperglass"
    const val PREFS_NAME = "hyperglass_prefs"

    const val GLOBAL_KEY_IOS27_STYLE = "zeyad_ios27_notif_style"

    // Master Suite Switches
    const val KEY_ENABLE_SETTINGS = "enable_settings_ui"
    const val KEY_ENABLE_NOTIFICATIONS = "enable_ios27_notifications"
    const val KEY_ENABLE_SWITCHES = "enable_liquid_switches"
    const val KEY_ENABLE_SLIDERS = "enable_liquid_sliders"
    const val KEY_ENABLE_TOASTS = "enable_liquid_toasts"
    const val KEY_ENABLE_TEXT_MENU = "enable_liquid_text_menu"
    const val KEY_ENABLE_KASHI_GLASS = "enable_kashi_glass"

    // Pro Suite Switches
    const val KEY_ENABLE_FACEID = "enable_ios_faceid"
    const val KEY_ENABLE_ADBLOCK = "enable_stealth_adblock"
    const val KEY_ENABLE_AUDIO_BOOST = "enable_audio_boost"
    const val KEY_AUDIO_BOOST_DB = "audio_boost_db"
    const val KEY_ENABLE_AUTO_LAYOUT = "enable_auto_layout"

    // Universal Per-App Liquid Glass (v1.3)
    const val KEY_ENABLE_UNIVERSAL_GLASS = "enable_universal_app_glass"
    const val KEY_UNIVERSAL_GLASS_PACKAGES = "universal_app_glass_packages"
    const val KEY_UNIVERSAL_GLASS_INTENSITY = "universal_app_glass_intensity"
    const val KEY_UNIVERSAL_FLOATING_NAV = "universal_app_floating_nav"

    // iOS 27 Notifications Fine-Tuning
    const val KEY_NOTIF_GLASS_SLIDER = "ios27_glass_slider"
    const val KEY_NOTIF_SQUIRCLE_ICONS = "ios27_squircle_icons"
    const val KEY_NOTIF_HIDE_CHEVRON = "ios27_hide_chevron"
    const val KEY_NOTIF_PILL_ACTIONS = "ios27_pill_actions"
    const val KEY_NOTIF_COMPACT_HEADSUP = "ios27_compact_headsup"

    private val BOOL_DEFAULTS = linkedMapOf(
        KEY_ENABLE_SETTINGS to true,
        KEY_ENABLE_NOTIFICATIONS to true,
        KEY_ENABLE_SWITCHES to true,
        KEY_ENABLE_SLIDERS to true,
        KEY_ENABLE_TOASTS to true,
        KEY_ENABLE_TEXT_MENU to true,
        KEY_ENABLE_KASHI_GLASS to true,
        KEY_ENABLE_FACEID to true,
        KEY_ENABLE_ADBLOCK to true,
        KEY_ENABLE_AUDIO_BOOST to false,
        KEY_ENABLE_AUTO_LAYOUT to true,
        KEY_ENABLE_UNIVERSAL_GLASS to true,
        KEY_UNIVERSAL_FLOATING_NAV to true,
        KEY_NOTIF_SQUIRCLE_ICONS to true,
        KEY_NOTIF_HIDE_CHEVRON to false,
        KEY_NOTIF_PILL_ACTIONS to true,
        KEY_NOTIF_COMPACT_HEADSUP to true
    )

    private val INT_DEFAULTS = linkedMapOf(
        KEY_NOTIF_GLASS_SLIDER to 50,
        KEY_AUDIO_BOOST_DB to 6,
        KEY_UNIVERSAL_GLASS_INTENSITY to 55
    )

    private val STRING_DEFAULTS = linkedMapOf(
        KEY_UNIVERSAL_GLASS_PACKAGES to "com.whatsapp,com.whatsapp.w4b,org.telegram.messenger"
    )

    @Volatile
    private var xPrefs: XSharedPreferences? = null

    @Volatile
    private var lastReloadMs: Long = 0L

    private fun getXPrefs(): XSharedPreferences? {
        val now = SystemClock.uptimeMillis()
        var p = xPrefs
        if (p == null) {
            p = try {
                XSharedPreferences(PKG, PREFS_NAME).apply { makeWorldReadable() }
            } catch (_: Throwable) {
                null
            }
            xPrefs = p
            lastReloadMs = now
        } else if (now - lastReloadMs > 1200L) {
            try {
                p.reload()
            } catch (_: Throwable) {
            }
            lastReloadMs = now
        }
        return p
    }

    fun getBool(key: String, defaultValue: Boolean = true): Boolean {
        return try {
            val p = getXPrefs()
            if (p != null && p.file.canRead()) p.getBoolean(key, defaultValue) else defaultValue
        } catch (_: Throwable) {
            defaultValue
        }
    }

    fun getInt(key: String, defaultValue: Int): Int {
        return try {
            val p = getXPrefs()
            if (p != null && p.file.canRead()) p.getInt(key, defaultValue) else defaultValue
        } catch (_: Throwable) {
            defaultValue
        }
    }

    fun getString(key: String, defaultValue: String = ""): String {
        return try {
            val p = getXPrefs()
            if (p != null && p.file.canRead()) p.getString(key, defaultValue) ?: defaultValue else defaultValue
        } catch (_: Throwable) {
            defaultValue
        }
    }

    fun isIos27StyleActive(context: Context?): Boolean {
        if (!getBool(KEY_ENABLE_NOTIFICATIONS, true)) return false
        if (context != null) {
            try {
                val g = Settings.Global.getInt(context.contentResolver, GLOBAL_KEY_IOS27_STYLE, -1)
                if (g == 1) return true
                if (g == 0) return false
            } catch (_: Throwable) {
            }
        }
        return true
    }

    fun setIos27StyleGlobal(context: Context, active: Boolean): Boolean {
        return try {
            Settings.Global.putInt(context.contentResolver, GLOBAL_KEY_IOS27_STYLE, if (active) 1 else 0)
        } catch (_: Throwable) {
            false
        }
    }

    @Suppress("DEPRECATION")
    fun openWritablePrefs(context: Context): Pair<SharedPreferences, Boolean> {
        return try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE) to true
        } catch (_: Throwable) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) to false
        }
    }

    fun getUniversalGlassPackages(sp: SharedPreferences): MutableSet<String> {
        val raw = sp.getString(KEY_UNIVERSAL_GLASS_PACKAGES, STRING_DEFAULTS[KEY_UNIVERSAL_GLASS_PACKAGES]) ?: ""
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
    }

    fun saveUniversalGlassPackages(sp: SharedPreferences, pkgs: Set<String>) {
        sp.edit().putString(KEY_UNIVERSAL_GLASS_PACKAGES, pkgs.sorted().joinToString(",")).apply()
    }

    fun isUniversalGlassEnabledFor(packageName: String): Boolean {
        if (!getBool(KEY_ENABLE_UNIVERSAL_GLASS, true)) return false
        if (packageName == PKG || packageName == "com.android.systemui" || packageName == "com.android.settings") {
            return false
        }
        val raw = getString(KEY_UNIVERSAL_GLASS_PACKAGES, STRING_DEFAULTS[KEY_UNIVERSAL_GLASS_PACKAGES] ?: "")
        return raw.split(",").any { it.trim() == packageName }
    }

    // Suite accessors
    fun enableSettingsUi(): Boolean = getBool(KEY_ENABLE_SETTINGS, true)
    fun enableNotifications(): Boolean = getBool(KEY_ENABLE_NOTIFICATIONS, true)
    fun enableSwitches(): Boolean = getBool(KEY_ENABLE_SWITCHES, true)
    fun enableSliders(): Boolean = getBool(KEY_ENABLE_SLIDERS, true)
    fun enableToasts(): Boolean = getBool(KEY_ENABLE_TOASTS, true)
    fun enableTextMenu(): Boolean = getBool(KEY_ENABLE_TEXT_MENU, true)
    fun enableKashiGlass(): Boolean = getBool(KEY_ENABLE_KASHI_GLASS, true)

    // Pro accessors
    fun enableFaceId(): Boolean = getBool(KEY_ENABLE_FACEID, true)
    fun enableStealthAdBlock(): Boolean = getBool(KEY_ENABLE_ADBLOCK, true)
    fun enableAudioBoost(): Boolean = getBool(KEY_ENABLE_AUDIO_BOOST, false)
    fun audioBoostDb(): Int = getInt(KEY_AUDIO_BOOST_DB, 6).coerceIn(0, 12)
    fun enableAutoLayout(): Boolean = getBool(KEY_ENABLE_AUTO_LAYOUT, true)
    fun universalGlassIntensity(): Int = getInt(KEY_UNIVERSAL_GLASS_INTENSITY, 55).coerceIn(10, 100)
    fun universalFloatingNav(): Boolean = getBool(KEY_UNIVERSAL_FLOATING_NAV, true)

    // Notifications fine-tuning
    fun glassSlider(): Int = getInt(KEY_NOTIF_GLASS_SLIDER, 50).coerceIn(0, 100)
    fun squircleIcons(): Boolean = getBool(KEY_NOTIF_SQUIRCLE_ICONS, true)
    fun hideChevron(): Boolean = getBool(KEY_NOTIF_HIDE_CHEVRON, false)
    fun pillActions(): Boolean = getBool(KEY_NOTIF_PILL_ACTIONS, true)
    fun compactHeadsUp(): Boolean = getBool(KEY_NOTIF_COMPACT_HEADSUP, true)

    fun exportToJson(context: Context): String {
        val (sp, _) = openWritablePrefs(context)
        val root = JSONObject()
        root.put("appName", "HyperGlass")
        root.put("packageName", PKG)
        root.put("versionCode", 6)
        root.put("versionName", "1.5")
        val items = JSONArray()
        for ((k, def) in BOOL_DEFAULTS) {
            items.put(JSONObject().apply {
                put("key", k)
                put("type", "boolean")
                put("value", sp.getBoolean(k, def))
            })
        }
        for ((k, def) in INT_DEFAULTS) {
            items.put(JSONObject().apply {
                put("key", k)
                put("type", "int")
                put("value", sp.getInt(k, def))
            })
        }
        for ((k, def) in STRING_DEFAULTS) {
            items.put(JSONObject().apply {
                put("key", k)
                put("type", "string")
                put("value", sp.getString(k, def) ?: def)
            })
        }
        root.put("items", items)
        return root.toString(2)
    }

    fun importFromJson(context: Context, rawJson: String): Int {
        return try {
            val root = JSONObject(rawJson)
            val items = root.optJSONArray("items") ?: return -1
            val (sp, _) = openWritablePrefs(context)
            val ed = sp.edit()
            var count = 0
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                val key = obj.optString("key", "")
                val type = obj.optString("type", "")
                if (key.isEmpty()) continue
                when (type) {
                    "boolean" -> {
                        val v = obj.optBoolean("value", true)
                        ed.putBoolean(key, v)
                        if (key == KEY_ENABLE_NOTIFICATIONS) {
                            setIos27StyleGlobal(context, v)
                        }
                        count++
                    }
                    "int" -> {
                        ed.putInt(key, obj.optInt("value", 50))
                        count++
                    }
                    "string" -> {
                        ed.putString(key, obj.optString("value", ""))
                        count++
                    }
                }
            }
            ed.apply()
            count
        } catch (_: Throwable) {
            -1
        }
    }

    fun resetDefaults(context: Context) {
        val (sp, _) = openWritablePrefs(context)
        val ed = sp.edit()
        for ((k, def) in BOOL_DEFAULTS) ed.putBoolean(k, def)
        for ((k, def) in INT_DEFAULTS) ed.putInt(k, def)
        for ((k, def) in STRING_DEFAULTS) ed.putString(k, def)
        ed.apply()
        setIos27StyleGlobal(context, true)
    }
}
