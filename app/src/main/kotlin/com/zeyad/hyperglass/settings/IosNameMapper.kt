package com.zeyad.hyperglass.settings

import com.zeyad.hyperglass.HyperGlassPrefs

import android.graphics.Color
import java.util.Locale

/**
 * v4.1 Zeyad 18 Pro Max (iOS 26 • Powered by Zeyad) Name & Spec Mapper:
 * - Guaranteed 24 GB Unified RAM across About & Hardware & Specs.
 * - Guaranteed 1 TB Storage across ALL 3 screens (About "42.6GB / 1TB",
 *   Hardware & Specs "Available storage 981.4GB / Total storage 1TB",
 *   and Storage Space "42.6 GB / 1 TB occupied | 981.4 GB available").
 * - Spoofs Model (24116RACCG -> MYX93LL/A), Modem Firmware (Apple C2 5G), and Darwin Kernel.
 */
object IosNameMapper {

    const val DEVICE_MODEL_NAME = "Zeyad 18 Pro Max"

    private val exactMapEn: Map<String, String> = mapOf(
        "about phone" to "About",
        "my device" to DEVICE_MODEL_NAME,
        "xiaomi hyperos" to "iOS 26",
        "hyperos" to "iOS 26",
        "system apps updater" to "Software Update",
        "system update" to "Software Update",
        "mobile networks" to "Mobile Service",
        "sim cards & mobile networks" to "Mobile Service",
        "sim cards and mobile networks" to "Mobile Service",
        "portable hotspot" to "Personal Hotspot",
        "hotspot" to "Personal Hotspot",
        "more connectivity options" to "Personal Hotspot",
        "connection & sharing" to "Personal Hotspot",
        "interconnectivity" to "AirDrop & Continuity",
        "xiaomi interconnectivity" to "AirDrop & Continuity",
        "display & brightness" to "Display & Brightness",
        "display" to "Display & Brightness",
        "always-on display & lock screen" to "Always On & Lock Screen",
        "lock screen" to "Lock Screen",
        "home screen" to "Home Screen & App Library",
        "wallpapers & personalization" to "Wallpaper",
        "personalization" to "Wallpaper",
        "wallpapers" to "Wallpaper",
        "themes" to "Appearance",
        "sound & vibration" to "Sounds & Haptics",
        "sound and vibration" to "Sounds & Haptics",
        "notifications & status bar" to "Notifications",
        "notifications & control center" to "Notifications",
        "do not disturb" to "Focus",
        "fingerprints, face data, and screen lock" to "Face ID & Passcode",
        "passwords & security" to "Face ID & Passcode",
        "passwords, passkeys & accounts" to "Passwords",
        "privacy protection" to "Privacy & Security",
        "privacy" to "Privacy & Security",
        "safety & emergency" to "Emergency SOS",
        "battery & performance" to "Battery",
        "additional settings" to "General",
        "digital wellbeing & parental controls" to "Screen Time",
        "digital wellbeing" to "Screen Time",
        "special features" to "Multitasking & Gestures",
        "xiaomi account" to "Apple Account",
        "mi account" to "Apple Account",
        "sign in to your xiaomi account" to "Sign in to access your iCloud data, the App Store, Apple services and more.",
        "accounts & sync" to "iCloud & Accounts",
        "accounts and backup" to "iCloud & Backup",
        "location" to "Location Services",
        "storage" to "Storage",
        "developer options" to "Developer",
        "search settings" to "Search",
        "search in settings" to "Search",
        "feedback" to "Analytics & Improvements",
        "services & feedback" to "AppleCare & Support",
        "xiaomi cloud" to "iCloud",
        "mi cloud" to "iCloud",

        // Wi-Fi (Exact iOS 26 Title Case)
        "available networks" to "Other Networks",
        "add network" to "Other...",
        "network acceleration" to "Connectivity Assist",
        "more settings" to "More Settings",
        "wi-fi assistant" to "Ask to Join Networks",

        // Bluetooth (Exact iOS 26 Title Case)
        "available devices" to "Other Devices",
        "paired devices" to "My Devices",
        "device name" to "Name",

        // Lock Screen
        "sleep" to "Auto-Lock",
        "raise to wake" to "Raise to Wake",
        "wake or turn off screen" to "Display & Wake",
        "customize lock screen" to "Customize",
        "customize shortcuts" to "Lock Screen Shortcuts",
        "others" to "Camera & Controls",
        "need other settings?" to "Related",
        "launch camera" to "Swipe Left for Camera",

        // Battery
        "current mode" to "Power Mode",
        "charging options" to "Charging Optimization",
        "battery protection" to "Battery Health & Charging",
        "additional features" to "Battery Insights",

        // About & Hardware
        "os version" to "iOS Version",
        "android version" to "Model Name",
        "android security update" to "Model Number",
        "detailed info and specs" to "Hardware & Specs",
        "all specs" to "Hardware & Specs",
        "processor" to "Chip",
        "cpu" to "Chip",
        "ram" to "Memory",
        "kernel version" to "Darwin Kernel",
        "baseband version" to "Modem Firmware",
        "internal storage" to "Capacity",
        "status" to "Carrier & Network"
    )

    private val exactMapAr: Map<String, String> = mapOf(
        "حول الهاتف" to "حول",
        "جهازي" to DEVICE_MODEL_NAME,
        "محدث تطبيقات النظام" to "تحديث البرامج",
        "تحديث تطبيقات النظام" to "تحديث البرامج",
        "تحديث النظام" to "تحديث البرامج",
        "بطاقات sim والشبكات الخلوية" to "خلوي",
        "شبكات الجوال" to "خلوي",
        "شبكات الهاتف المحمول" to "خلوي",
        "نقطة اتصال محمولة" to "نقطة الاتصال الشخصية",
        "نقطة الاتصال المحمولة" to "نقطة الاتصال الشخصية",
        "المزيد من خيارات الاتصال" to "نقطة الاتصال الشخصية",
        "الاتصال والمشاركة" to "نقطة الاتصال الشخصية",
        "الترابط البيني" to "الإرسال السريع والاستمرارية",
        "الشاشة والسطوع" to "شاشة العرض والإضاءة",
        "العرض" to "شاشة العرض والإضاءة",
        "الشاشة الدائمة وشاشة القفل" to "التشغيل دوماً وشاشة القفل",
        "الشاشة الرئيسية" to "الشاشة الرئيسية ومكتبة التطبيقات",
        "الخلفيات والتخصيص" to "خلفية الشاشة",
        "التخصيص" to "خلفية الشاشة",
        "السمات" to "المظهر",
        "الصوت والاهتزاز" to "الأصوات والحس اللمسي",
        "الإشعارات وشريط الحالة" to "الإشعارات",
        "الإشعارات ومركز التحكم" to "الإشعارات",
        "عدم الإزعاج" to "التركيز",
        "البصمات وبيانات الوجه وقفل الشاشة" to "بصمة الوجه ورمز الدخول",
        "كلمات المرور والأمان" to "بصمة الوجه ورمز الدخول",
        "حماية الخصوصية" to "الخصوصية والأمن",
        "الخصوصية" to "الخصوصية والأمن",
        "الأمان والطوارئ" to "طوارئ SOS",
        "البطارية والأداء" to "البطارية",
        "الإعدادات الإضافية" to "عام",
        "الرفاهية الرقمية والرقابة الأبوية" to "مدة استخدام الجهاز",
        "الميزات الخاصة" to "تعدد المهام والإيماءات",
        "حساب xiaomi" to "حساب Apple",
        "حساب شاومي" to "حساب Apple",
        "الحسابات والمزامنة" to "iCloud والحسابات",
        "الموقع" to "خدمات الموقع",
        "إمكانية الوصول" to "تسهيلات الاستخدام",
        "التخزين" to "مساحة التخزين",
        "خيارات المطور" to "المطور",
        "البحث في الإعدادات" to "بحث",
        "سحابة xiaomi" to "iCloud",
        "الشبكات المتاحة" to "شبكات أخرى",
        "إضافة شبكة" to "أخرى...",
        "الأجهزة المتاحة" to "أجهزة أخرى",
        "اسم الجهاز" to "الاسم",
        "سكون" to "القفل التلقائي",
        "إصدار نظام التشغيل" to "إصدار iOS",
        "إصدار android" to "اسم الطراز",
        "تحديث أمان android" to "رقم الطراز",
        "المعالج" to "الشريحة",
        "ذاكرة الوصول العشوائي" to "الذاكرة"
    )

    fun mapName(raw: CharSequence?, isMainScreen: Boolean = true): String? {
        if (raw == null) return null
        val trimmed = raw.toString().trim()
        if (trimmed.isEmpty() || trimmed.length > 140) return null

        val key = trimmed.lowercase(Locale.ROOT)
        if (!isMainScreen && (key == "additional settings" || key == "الإعدادات الإضافية")) {
            return if (key == "additional settings") "More Options" else "خيارات إضافية"
        }
        exactMapEn[key]?.let { if (it != trimmed) return it }
        exactMapAr[key]?.let { if (it != trimmed) return it }

        return mapSpoofedDeviceValue(trimmed, key)
    }

    private fun mapSpoofedDeviceValue(trimmed: String, key: String): String? {
        // 1. About Phone Storage ratio: "42.6GB/256GB" -> "42.6GB / 1TB"
        val storageRatio = Regex("^(\\d+(?:\\.\\d+)?)\\s*gb\\s*/\\s*(128|256|512)\\s*gb$").find(key)
        if (storageRatio != null) {
            return "${storageRatio.groupValues[1]}GB / 1TB"
        }

        // 2. Storage Space summary: "42.6 GB/256 GB occupied | 213.4 GB available"
        val occupiedSummary = Regex("^(\\d+(?:\\.\\d+)?)\\s*gb\\s*/\\s*(128|256|512)\\s*gb\\s*occupied\\s*\\|\\s*(\\d+(?:\\.\\d+)?)\\s*gb\\s*available$").find(key)
        if (occupiedSummary != null) {
            val used = occupiedSummary.groupValues[1].toFloatOrNull() ?: 42.6f
            val avail = (1024f - used).coerceAtLeast(0f)
            return String.format(Locale.US, "%.1f GB / 1 TB occupied | %.1f GB available", used, avail)
        }

        // 3. Hardware & Specs Capacity: "Available storage 213.4GB / Total storage 256GB"
        val capSummary = Regex("available\\s+storage\\s+(\\d+(?:\\.\\d+)?)\\s*gb\\s*/\\s*total\\s+storage\\s+(128|256|512)\\s*gb").find(key)
        if (capSummary != null) {
            val oldAvail = capSummary.groupValues[1].toFloatOrNull() ?: 213.4f
            val oldTotal = capSummary.groupValues[2].toFloatOrNull() ?: 256f
            val used = (oldTotal - oldAvail).coerceAtLeast(0f)
            val newAvail = (1024f - used).coerceAtLeast(0f)
            return String.format(Locale.US, "Available storage %.1fGB / Total storage 1TB", newAvail)
        }

        // 4. Standalone 128GB / 256GB / 512GB capacity -> 1 TB
        if (key == "256gb" || key == "256 gb" || key == "128gb" || key == "128 gb" || key == "512gb" || key == "512 gb") {
            return "1 TB"
        }

        // 5. RAM strings ("8.0+4.0 GB", "8.0 GB", "12 GB Unified", "LPDDR...") -> 24 GB Unified
        if (key == "12 gb unified" ||
            (key.contains("gb") && !key.contains("/") && !key.contains("occupied") && !key.contains("available") &&
                (key.contains("+") || key.matches(Regex("^\\d+(\\.\\d+)?\\s*gb.*$")))) ||
            key.contains("lpddr")
        ) {
            return "24 GB"
        }

        // 6. Hardware & Specs: Model code, Modem Firmware, Darwin Kernel, CPU, OS, Device Name
        return when {
            key.startsWith("xiaomi ") || key.startsWith("redmi ") || key.startsWith("poco ") ->
                DEVICE_MODEL_NAME
            key.matches(Regex("^24\\d{3}[a-z0-9]{4,6}$")) ->
                "MYX93LL/A"
            key.startsWith("moly.") || key.startsWith("mp.") ->
                "Apple C2 5G (3.40.02)"
            key.startsWith("6.") && key.contains("android") ->
                "Darwin 26.5.0 (xnu-11417.101)"
            key.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+(\\.[a-z0-9.]+)?$")) ->
                if (key.length <= 10) "26.5" else "26.5 (23F80)"
            key.startsWith("17 cp") || key.startsWith("16 ") || key.startsWith("15 ") || key.contains("cp2a") ->
                DEVICE_MODEL_NAME
            key.matches(Regex("^202[4-9]-\\d{2}-\\d{2}$")) ->
                "MYX93LL/A"
            key.contains("mediatek") || key.contains("helio") || key.contains("dimensity") ||
                key.contains("snapdragon") || key.contains("octa-core") || key.contains("ghz") ->
                "Apple A20 Pro (2nm)"
            else -> null
        }
    }

    fun isAccountRow(title: String): Boolean {
        val k = title.lowercase(Locale.ROOT)
        return k.contains("apple account") ||
            k.contains("xiaomi account") ||
            k.contains("mi account") ||
            k.contains("حساب apple") ||
            k.contains("حساب xiaomi")
    }

    fun getIosIconGradient(title: String?): Pair<Int, Int> {
        val k = title?.trim()?.lowercase(Locale.ROOT) ?: ""
        return when {
            k.contains("wi-fi") || k.contains("wifi") || k.contains("واي فاي") ->
                Pair(Color.parseColor("#1A8CFF"), Color.parseColor("#007AFF"))
            k.contains("bluetooth") || k.contains("بلوتوث") ->
                Pair(Color.parseColor("#1A8CFF"), Color.parseColor("#007AFF"))
            k.contains("cellular") || k.contains("mobile") || k.contains("sim") || k.contains("خلوي") ->
                Pair(Color.parseColor("#42D968"), Color.parseColor("#28B84C"))
            k.contains("hotspot") || k.contains("نقطة الاتصال") ->
                Pair(Color.parseColor("#42D968"), Color.parseColor("#28B84C"))
            k.contains("vpn") || k.contains("airdrop") || k.contains("continuity") || k.contains("الإرسال السريع") ->
                Pair(Color.parseColor("#1A8CFF"), Color.parseColor("#007AFF"))
            k.contains("notification") || k.contains("إشعارات") ->
                Pair(Color.parseColor("#FF4F45"), Color.parseColor("#FF3B30"))
            k.contains("sound") || k.contains("haptic") || k.contains("صوت") || k.contains("أصوات") ->
                Pair(Color.parseColor("#FF4267"), Color.parseColor("#FF2D55"))
            k.contains("focus") || k.contains("disturb") || k.contains("تركيز") ->
                Pair(Color.parseColor("#6E6CE8"), Color.parseColor("#5856D6"))
            k.contains("screen time") || k.contains("wellbeing") || k.contains("مدة استخدام") ->
                Pair(Color.parseColor("#6E6CE8"), Color.parseColor("#5856D6"))
            k.contains("general") || k.contains("about") || k.contains("zeyad 18") || k.contains("software") ||
                k.contains("storage") || k.contains("عام") || k.contains("حول") || k.contains("تحديث") ->
                Pair(Color.parseColor("#9C9CA3"), Color.parseColor("#808087"))
            k.contains("display") || k.contains("brightness") || k.contains("شاشة العرض") ->
                Pair(Color.parseColor("#1A8CFF"), Color.parseColor("#007AFF"))
            k.contains("wallpaper") || k.contains("خلفية") ->
                Pair(Color.parseColor("#4BC2F5"), Color.parseColor("#229ED9"))
            k.contains("appearance") || k.contains("المظهر") ->
                Pair(Color.parseColor("#2C2C2E"), Color.parseColor("#000000"))
            k.contains("lock screen") || k.contains("always on") || k.contains("شاشة القفل") ->
                Pair(Color.parseColor("#38B6FF"), Color.parseColor("#007AFF"))
            k.contains("accessibility") || k.contains("تسهيلات") ->
                Pair(Color.parseColor("#1A8CFF"), Color.parseColor("#007AFF"))
            k.contains("face id") || k.contains("passcode") || k.contains("بصمة") ->
                Pair(Color.parseColor("#42D968"), Color.parseColor("#28B84C"))
            k.contains("emergency") || k.contains("sos") || k.contains("طوارئ") ->
                Pair(Color.parseColor("#FF4F45"), Color.parseColor("#FF3B30"))
            k.contains("privacy") || k.contains("security") || k.contains("الخصوصية") ->
                Pair(Color.parseColor("#1A8CFF"), Color.parseColor("#007AFF"))
            k.contains("battery") || k.contains("بطارية") ->
                Pair(Color.parseColor("#42D968"), Color.parseColor("#28B84C"))
            k.contains("app") || k.contains("تطبيقات") ->
                Pair(Color.parseColor("#6E6CE8"), Color.parseColor("#5856D6"))
            k.contains("icloud") || k.contains("google") || k.contains("account") || k.contains("backup") ->
                Pair(Color.parseColor("#4BC2F5"), Color.parseColor("#007AFF"))
            k.contains("location") || k.contains("موقع") ->
                Pair(Color.parseColor("#1A8CFF"), Color.parseColor("#007AFF"))
            k.contains("developer") || k.contains("مطور") ->
                Pair(Color.parseColor("#54545C"), Color.parseColor("#3A3A40"))
            else ->
                Pair(Color.parseColor("#8E8E93"), Color.parseColor("#636366"))
        }
    }
}
