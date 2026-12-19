package com.zeyad.hyperglass.settings

import com.zeyad.hyperglass.HyperGlassPrefs

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import java.util.Locale

/**
 * Pure-Kotlin SVG PathData parser + precision 24x24 Apple SF-Symbol style filled vector icons.
 * Zero external dependencies, zero @hide APIs, razor-sharp at any DPI.
 */
object SvgPathRenderer {

    enum class IconKind {
        WIFI, BLUETOOTH, CELLULAR, HOTSPOT, VPN, AIRDROP,
        GENERAL, UPDATE, LOCK, BELL, HOME_GRID, SUN,
        SPEAKER, WALLPAPER, FACE_ID, SOS, PRIVACY, APPS,
        BATTERY, HOURGLASS, ACCOUNT, CLOUD, LOCATION,
        ACCESSIBILITY, DEVELOPER, INFO
    }

    private val pathCache = HashMap<IconKind, Path>()

    fun resolveIcon(title: String?): IconKind {
        val k = title?.trim()?.lowercase(Locale.ROOT) ?: ""
        return when {
            k.contains("wi-fi") || k.contains("wifi") || k.contains("واي فاي") -> IconKind.WIFI
            k.contains("bluetooth") || k.contains("بلوتوث") -> IconKind.BLUETOOTH
            k.contains("hotspot") || k.contains("نقطة الاتصال") -> IconKind.HOTSPOT
            k.contains("cellular") || k.contains("mobile") || k.contains("sim") || k.contains("خلوي") -> IconKind.CELLULAR
            k.contains("vpn") -> IconKind.VPN
            k.contains("airdrop") || k.contains("continuity") || k.contains("الإرسال السريع") -> IconKind.AIRDROP
            k.contains("software update") || k.contains("updater") || k.contains("تحديث") -> IconKind.UPDATE
            k.contains("about") || k.contains("zeyad 18") || k.contains("حول") -> IconKind.INFO
            k.contains("lock screen") || k.contains("always on") || k.contains("شاشة القفل") -> IconKind.LOCK
            k.contains("notification") || k.contains("إشعارات") -> IconKind.BELL
            k.contains("home screen") || k.contains("app library") || k.contains("الشاشة الرئيسية") -> IconKind.HOME_GRID
            k.contains("display") || k.contains("brightness") || k.contains("شاشة العرض") -> IconKind.SUN
            k.contains("sound") || k.contains("haptic") || k.contains("صوت") || k.contains("أصوات") -> IconKind.SPEAKER
            k.contains("wallpaper") || k.contains("appearance") || k.contains("خلفية") || k.contains("المظهر") -> IconKind.WALLPAPER
            k.contains("face id") || k.contains("passcode") || k.contains("بصمة") -> IconKind.FACE_ID
            k.contains("emergency") || k.contains("sos") || k.contains("طوارئ") -> IconKind.SOS
            k.contains("privacy") || k.contains("security") || k.contains("الخصوصية") || k.contains("الأمن") -> IconKind.PRIVACY
            k.contains("battery") || k.contains("بطارية") -> IconKind.BATTERY
            k.contains("screen time") || k.contains("wellbeing") || k.contains("مدة استخدام") -> IconKind.HOURGLASS
            k.contains("app") || k.contains("تطبيقات") -> IconKind.APPS
            k.contains("apple account") || k.contains("sign in") || k.contains("حساب apple") -> IconKind.ACCOUNT
            k.contains("icloud") || k.contains("google") || k.contains("account") || k.contains("backup") -> IconKind.CLOUD
            k.contains("location") || k.contains("موقع") -> IconKind.LOCATION
            k.contains("accessibility") || k.contains("تسهيلات") -> IconKind.ACCESSIBILITY
            k.contains("developer") || k.contains("مطور") -> IconKind.DEVELOPER
            else -> IconKind.GENERAL
        }
    }

    // Crisp, filled 24x24 viewport SVG paths modeled on iOS SF Symbols
    private val svgData: Map<IconKind, String> = mapOf(
        IconKind.WIFI to "M12 18.2 C10.9 18.2 10 19.1 10 20.2 C10 21.3 10.9 22.2 12 22.2 C13.1 22.2 14 21.3 14 20.2 C14 19.1 13.1 18.2 12 18.2 Z M7.76 15.76 L9.18 17.18 C10.74 15.62 13.26 15.62 14.82 17.18 L16.24 15.76 C13.9 13.42 10.1 13.42 7.76 15.76 Z M4.22 12.22 L5.64 13.64 C9.15 10.13 14.85 10.13 18.36 13.64 L19.78 12.22 C15.48 7.92 8.52 7.92 4.22 12.22 Z M0.7 8.7 L2.12 10.12 C7.58 4.66 16.42 4.66 21.88 10.12 L23.3 8.7 C17.06 2.46 6.94 2.46 0.7 8.7 Z",
        IconKind.BLUETOOTH to "M17.71 7.71 L12 2 L11 2 L11 9.59 L6.41 5 L5 6.41 L10.59 12 L5 17.59 L6.41 19 L11 14.41 L11 22 L12 22 L17.71 16.29 L13.41 12 L17.71 7.71 Z M13 5.83 L14.88 7.71 L13 9.59 L13 5.83 Z M14.88 16.29 L13 18.17 L13 14.41 L14.88 16.29 Z",
        IconKind.CELLULAR to "M12 10 C10.9 10 10 10.9 10 12 C10 12.74 10.4 13.38 11 13.72 L11 21 L13 21 L13 13.72 C13.6 13.38 14 12.74 14 12 C14 10.9 13.1 10 12 10 Z M7.76 7.76 C5.42 10.1 5.42 13.9 7.76 16.24 L9.18 14.82 C7.62 13.26 7.62 10.74 9.18 9.18 L7.76 7.76 Z M16.24 7.76 L14.82 9.18 C16.38 10.74 16.38 13.26 14.82 14.82 L16.24 16.24 C18.58 13.9 18.58 10.1 16.24 7.76 Z M4.93 4.93 C1.02 8.84 1.02 15.16 4.93 19.07 L6.34 17.66 C3.22 14.54 3.22 9.46 6.34 6.34 L4.93 4.93 Z M19.07 4.93 L17.66 6.34 C20.78 9.46 20.78 14.54 17.66 17.66 L19.07 19.07 C22.98 15.16 22.98 8.84 19.07 4.93 Z",
        IconKind.HOTSPOT to "M8 12 C8 9.79 9.79 8 12 8 C13.3 8 14.46 8.62 15.19 9.58 L16.72 8.27 C15.63 6.89 13.92 6 12 6 C8.69 6 6 8.69 6 12 C6 15.31 8.69 18 12 18 C13.92 18 15.63 17.11 16.72 15.73 L15.19 14.42 C14.46 15.38 13.3 16 12 16 C9.79 16 8 14.21 8 12 Z M16 12 C16 14.21 14.21 16 12 16 L12 18 C15.31 18 18 15.31 18 12 C18 8.69 15.31 6 12 6 L12 8 C14.21 8 16 9.79 16 12 Z M3.9 12 C3.9 9.79 5.69 8 7.9 8 L10 8 L10 6 L7.9 6 C4.59 6 1.9 8.69 1.9 12 C1.9 15.31 4.59 18 7.9 18 L10 18 L10 16 L7.9 16 C5.69 16 3.9 14.21 3.9 12 Z M16.1 6 L14 6 L14 8 L16.1 8 C18.31 8 20.1 9.79 20.1 12 C20.1 14.21 18.31 16 16.1 16 L14 16 L14 18 L16.1 18 C19.41 18 22.1 15.31 22.1 12 C22.1 8.69 19.41 6 16.1 6 Z",
        IconKind.AIRDROP to "M12 14 C10.9 14 10 14.9 10 16 C10 17.1 10.9 18 12 18 C13.1 18 14 17.1 14 16 C14 14.9 13.1 14 12 14 Z M7.76 11.76 L9.18 13.18 C10.74 11.62 13.26 11.62 14.82 13.18 L16.24 11.76 C13.9 9.42 10.1 9.42 7.76 11.76 Z M4.93 8.93 L6.34 10.34 C9.46 7.22 14.54 7.22 17.66 10.34 L19.07 8.93 C15.16 5.02 8.84 5.02 4.93 8.93 Z M2.1 6.1 L3.51 7.51 C8.19 2.83 15.81 2.83 20.49 7.51 L21.9 6.1 C16.44 0.64 7.56 0.64 2.1 6.1 Z",
        IconKind.GENERAL to "M19.14 12.94 C19.18 12.64 19.2 12.33 19.2 12 C19.2 11.68 19.18 11.36 19.13 11.06 L21.16 9.48 C21.34 9.34 21.39 9.07 21.28 8.87 L19.36 5.55 C19.24 5.33 18.99 5.26 18.77 5.33 L16.38 6.29 C15.88 5.91 15.35 5.59 14.76 5.35 L14.4 2.81 C14.36 2.57 14.16 2.4 13.92 2.4 L10.08 2.4 C9.84 2.4 9.65 2.57 9.61 2.81 L9.25 5.35 C8.66 5.59 8.12 5.92 7.63 6.29 L5.24 5.33 C5.02 5.25 4.77 5.33 4.65 5.55 L2.74 8.87 C2.62 9.08 2.66 9.34 2.86 9.48 L4.89 11.06 C4.84 11.36 4.8 11.69 4.8 12 C4.8 12.31 4.82 12.64 4.87 12.94 L2.84 14.52 C2.66 14.66 2.61 14.93 2.72 15.13 L4.64 18.45 C4.76 18.67 5.01 18.74 5.23 18.67 L7.62 17.71 C8.12 18.09 8.65 18.41 9.24 18.65 L9.6 21.19 C9.65 21.43 9.84 21.6 10.08 21.6 L13.92 21.6 C14.16 21.6 14.36 21.43 14.39 21.19 L14.75 18.65 C15.34 18.41 15.88 18.09 16.37 17.71 L18.76 18.67 C18.98 18.75 19.23 18.67 19.35 18.45 L21.27 15.13 C21.39 14.91 21.34 14.66 21.15 14.52 L19.14 12.94 Z M12 15.6 C10.02 15.6 8.4 13.98 8.4 12 C8.4 10.02 10.02 8.4 12 8.4 C13.98 8.4 15.6 10.02 15.6 12 C15.6 13.98 13.98 15.6 12 15.6 Z",
        IconKind.UPDATE to "M17.65 6.35 C16.2 4.9 14.21 4 12 4 C7.58 4 4.01 7.58 4.01 12 C4.01 16.42 7.58 20 12 20 C15.73 20 18.84 17.45 19.73 14 L17.65 14 C16.83 16.33 14.61 18 12 18 C8.69 18 6 15.31 6 12 C6 8.69 8.69 6 12 6 C13.66 6 15.14 6.69 16.22 7.78 L13 11 L20 11 L20 4 L17.65 6.35 Z",
        IconKind.INFO to "M12 2 C6.48 2 2 6.48 2 12 C2 17.52 6.48 22 12 22 C17.52 22 22 17.52 22 12 C22 6.48 17.52 2 12 2 Z M13 17 L11 17 L11 11 L13 11 L13 17 Z M13 9 L11 9 L11 7 L13 7 L13 9 Z",
        IconKind.LOCK to "M18 8 L17 8 L17 6 C17 3.24 14.76 1 12 1 C9.24 1 7 3.24 7 6 L7 8 L6 8 C4.9 8 4 8.9 4 10 L4 20 C4 21.1 4.9 22 6 22 L18 22 C19.1 22 20 21.1 20 20 L20 10 C20 8.9 19.1 8 18 8 Z M12 17 C10.9 17 10 16.1 10 15 C10 13.9 10.9 13 12 13 C13.1 13 14 13.9 14 15 C14 16.1 13.1 17 12 17 Z M15.1 8 L8.9 8 L8.9 6 C8.9 4.29 10.29 2.9 12 2.9 C13.71 2.9 15.1 4.29 15.1 6 L15.1 8 Z",
        IconKind.BELL to "M12 22 C13.1 22 14 21.1 14 20 L10 20 C10 21.1 10.89 22 12 22 Z M18 16 L18 11 C18 7.93 16.36 5.36 13.5 4.68 L13.5 4 C13.5 3.17 12.83 2.5 12 2.5 C11.17 2.5 10.5 3.17 10.5 4 L10.5 4.68 C7.63 5.36 6 7.92 6 11 L6 16 L4 18 L4 19 L20 19 L20 18 L18 16 Z",
        IconKind.HOME_GRID to "M4 8 L8 8 L8 4 L4 4 L4 8 Z M10 20 L14 20 L14 16 L10 16 L10 20 Z M4 20 L8 20 L8 16 L4 16 L4 20 Z M4 14 L8 14 L8 10 L4 10 L4 14 Z M10 14 L14 14 L14 10 L10 10 L10 14 Z M16 4 L16 8 L20 8 L20 4 L16 4 Z M10 8 L14 8 L14 4 L10 4 L10 8 Z M16 14 L20 14 L20 10 L16 10 L16 14 Z M16 20 L20 20 L20 16 L16 16 L16 20 Z",
        IconKind.APPS to "M4 8 L8 8 L8 4 L4 4 L4 8 Z M10 20 L14 20 L14 16 L10 16 L10 20 Z M4 20 L8 20 L8 16 L4 16 L4 20 Z M4 14 L8 14 L8 10 L4 10 L4 14 Z M10 14 L14 14 L14 10 L10 10 L10 14 Z M16 4 L16 8 L20 8 L20 4 L16 4 Z M10 8 L14 8 L14 4 L10 4 L10 8 Z M16 14 L20 14 L20 10 L16 10 L16 14 Z M16 20 L20 20 L20 16 L16 16 L16 20 Z",
        IconKind.SUN to "M12 7 C9.24 7 7 9.24 7 12 C7 14.76 9.24 17 12 17 C14.76 17 17 14.76 17 12 C17 9.24 14.76 7 12 7 Z M11 1 L13 1 L13 4.5 L11 4.5 L11 1 Z M11 19.5 L13 19.5 L13 23 L11 23 L11 19.5 Z M1 11 L4.5 11 L4.5 13 L1 13 L1 11 Z M19.5 11 L23 11 L23 13 L19.5 13 L19.5 11 Z M4.22 5.64 L5.64 4.22 L8.11 6.69 L6.69 8.11 L4.22 5.64 Z M15.89 17.31 L17.31 15.89 L19.78 18.36 L18.36 19.78 L15.89 17.31 Z M18.36 4.22 L19.78 5.64 L17.31 8.11 L15.89 6.69 L18.36 4.22 Z M6.69 15.89 L8.11 17.31 L5.64 19.78 L4.22 18.36 L6.69 15.89 Z",
        IconKind.SPEAKER to "M3 9 L3 15 L7 15 L12 20 L12 4 L7 9 L3 9 Z M16.5 12 C16.5 10.23 15.48 8.71 14 7.97 L14 16.02 C15.48 15.29 16.5 13.77 16.5 12 Z M14 3.23 L14 5.29 C16.89 6.15 19 8.83 19 12 C19 15.17 16.89 17.85 14 18.71 L14 20.77 C18.01 19.86 21 16.28 21 12 C21 7.72 18.01 4.14 14 3.23 Z",
        IconKind.WALLPAPER to "M12 2 C10.34 2 9 3.34 9 5 C9 6.66 10.34 8 12 8 C13.66 8 15 6.66 15 5 C15 3.34 13.66 2 12 2 Z M12 16 C10.34 16 9 17.34 9 19 C9 20.66 10.34 22 12 22 C13.66 22 15 20.66 15 19 C15 17.34 13.66 16 12 16 Z M5 9 C3.34 9 2 10.34 2 12 C2 13.66 3.34 15 5 15 C6.66 15 8 13.66 8 12 C8 10.34 6.66 9 5 9 Z M19 9 C17.34 9 16 10.34 16 12 C16 13.66 17.34 15 19 15 C20.66 15 22 13.66 22 12 C22 10.34 20.66 9 19 9 Z M12 9.5 C10.62 9.5 9.5 10.62 9.5 12 C9.5 13.38 10.62 14.5 12 14.5 C13.38 14.5 14.5 13.38 14.5 12 C14.5 10.62 13.38 9.5 12 9.5 Z",
        IconKind.FACE_ID to "M5 3 L3 3 L3 8 L5 8 L5 5 L8 5 L8 3 L5 3 Z M19 3 L16 3 L16 5 L19 5 L19 8 L21 8 L21 3 L19 3 Z M5 16 L3 16 L3 21 L8 21 L8 19 L5 19 L5 16 Z M19 19 L16 19 L16 21 L21 21 L21 16 L19 16 L19 19 Z M9 9.5 C9 10.33 8.33 11 7.5 11 C6.67 11 6 10.33 6 9.5 C6 8.67 6.67 8 7.5 8 C8.33 8 9 8.67 9 9.5 Z M18 9.5 C18 10.33 17.33 11 16.5 11 C15.67 11 15 10.33 15 9.5 C15 8.67 15.67 8 16.5 8 C17.33 8 18 8.67 18 9.5 Z M12 17 C9.67 17 7.8 15.56 7.25 13.6 L9.12 13.1 C9.45 14.25 10.62 15.1 12 15.1 C13.38 15.1 14.55 14.25 14.88 13.1 L16.75 13.6 C16.2 15.56 14.33 17 12 17 Z",
        IconKind.PRIVACY to "M12 1 L3 5 L3 11 C3 16.55 6.84 21.74 12 23 C17.16 21.74 21 16.55 21 11 L21 5 L12 1 Z M10 17 L6 13 L7.41 11.59 L10 14.17 L16.59 7.58 L18 9 L10 17 Z",
        IconKind.BATTERY to "M17 6 L4 6 C2.9 6 2 6.9 2 8 L2 16 C2 17.1 2.9 18 4 18 L17 18 C18.1 18 19 17.1 19 16 L19 8 C19 6.9 18.1 6 17 6 Z M17 16 L4 16 L4 8 L17 8 L17 16 Z M5.5 9.5 L14.5 9.5 L14.5 14.5 L5.5 14.5 L5.5 9.5 Z M20.5 9.5 L20.5 14.5 C21.33 14.5 22 13.83 22 13 L22 11 C22 10.17 21.33 9.5 20.5 9.5 Z",
        IconKind.HOURGLASS to "M6 2 L6 8 L10 12 L6 16 L6 22 L18 22 L18 16 L14 12 L18 8 L18 2 L6 2 Z M16 16.5 L16 20 L8 20 L8 16.5 L12 12.5 L16 16.5 Z M12 11.5 L8 7.5 L8 4 L16 4 L16 7.5 L12 11.5 Z",
        IconKind.ACCOUNT to "M12 12 C14.76 12 17 9.76 17 7 C17 4.24 14.76 2 12 2 C9.24 2 7 4.24 7 7 C7 9.76 9.24 12 12 12 Z M12 14 C8.67 14 2 15.67 2 19 L2 21 L22 21 L22 19 C22 15.67 15.33 14 12 14 Z",
        IconKind.CLOUD to "M19.35 10.04 C18.67 6.59 15.64 4 12 4 C9.11 4 6.6 5.64 5.35 8.04 C2.34 8.36 0 10.91 0 14 C0 17.31 2.69 20 6 20 L19 20 C21.76 20 24 17.76 24 15 C24 12.36 21.95 10.22 19.35 10.04 Z",
        IconKind.LOCATION to "M21 3 L3 10.53 L3 11.51 L9.84 14.16 L12.48 21 L13.46 21 L21 3 Z",
        IconKind.ACCESSIBILITY to "M12 2 C13.1 2 14 2.9 14 4 C14 5.1 13.1 6 12 6 C10.9 6 10 5.1 10 4 C10 2.9 10.9 2 12 2 Z M21 9 L15 9 L15 22 L13 22 L13 16 L11 16 L11 22 L9 22 L9 9 L3 9 L3 7 L21 7 L21 9 Z"
    )

    fun drawIcon(canvas: Canvas, kind: IconKind, bounds: RectF) {
        if (kind == IconKind.VPN || kind == IconKind.SOS || kind == IconKind.DEVELOPER) {
            drawBadgeText(canvas, kind, bounds)
            return
        }

        val basePath = pathCache.getOrPut(kind) {
            parsePath(svgData[kind] ?: svgData[IconKind.GENERAL]!!)
        }

        val scale = minOf(bounds.width(), bounds.height()) / 24f
        val m = Matrix().apply {
            postScale(scale, scale)
            postTranslate(bounds.left, bounds.top)
        }
        val transformed = Path()
        basePath.transform(m, transformed)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawPath(transformed, paint)
    }

    private fun drawBadgeText(canvas: Canvas, kind: IconKind, bounds: RectF) {
        val label = when (kind) {
            IconKind.VPN -> "VPN"
            IconKind.SOS -> "SOS"
            else -> "</>"
        }
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = bounds.height() * if (kind == IconKind.VPN) 0.42f else 0.48f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        if (kind == IconKind.VPN) {
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = (bounds.height() * 0.08f).coerceAtLeast(1.5f)
            }
            val pill = RectF(
                bounds.left,
                bounds.centerY() - bounds.height() * 0.34f,
                bounds.right,
                bounds.centerY() + bounds.height() * 0.34f
            )
            canvas.drawRoundRect(pill, pill.height() * 0.48f, pill.height() * 0.48f, sp)
        }
        val y = bounds.centerY() - (tp.descent() + tp.ascent()) * 0.5f
        canvas.drawText(label, bounds.centerX(), y, tp)
    }

    private val tokenRegex = Regex("[A-Za-z]|[-+]?(?:\\d+\\.?\\d*|\\.\\d+)")

    private fun parsePath(d: String): Path {
        val path = Path()
        try {
            val tokens = tokenRegex.findAll(d).map { it.value }.toList()
            var i = 0
            var cmd = 'M'
            while (i < tokens.size) {
                val t = tokens[i]
                if (t.length == 1 && t[0].isLetter()) {
                    cmd = t[0]
                    i++
                    if (cmd == 'Z' || cmd == 'z') {
                        path.close()
                    }
                    continue
                }
                when (cmd) {
                    'M' -> {
                        if (i + 1 < tokens.size) {
                            path.moveTo(tokens[i].toFloat(), tokens[i + 1].toFloat())
                        }
                        i += 2
                        cmd = 'L'
                    }
                    'L' -> {
                        if (i + 1 < tokens.size) {
                            path.lineTo(tokens[i].toFloat(), tokens[i + 1].toFloat())
                        }
                        i += 2
                    }
                    'C' -> {
                        if (i + 5 < tokens.size) {
                            path.cubicTo(
                                tokens[i].toFloat(), tokens[i + 1].toFloat(),
                                tokens[i + 2].toFloat(), tokens[i + 3].toFloat(),
                                tokens[i + 4].toFloat(), tokens[i + 5].toFloat()
                            )
                        }
                        i += 6
                    }
                    'Q' -> {
                        if (i + 3 < tokens.size) {
                            path.quadTo(
                                tokens[i].toFloat(), tokens[i + 1].toFloat(),
                                tokens[i + 2].toFloat(), tokens[i + 3].toFloat()
                            )
                        }
                        i += 4
                    }
                    else -> i++
                }
            }
        } catch (_: Throwable) {
        }
        return path
    }
}
