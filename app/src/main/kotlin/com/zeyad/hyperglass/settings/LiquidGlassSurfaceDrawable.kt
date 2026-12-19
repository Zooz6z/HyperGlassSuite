package com.zeyad.hyperglass.settings

import com.zeyad.hyperglass.HyperGlassPrefs

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build

/**
 * Studio-grade iOS 26/27 Optical Liquid Glass surface drawable powered by AGSL RuntimeShader.
 * Renders curved bevel refraction, Fresnel prism rim, top/bottom specular arcs, and
 * soft diffused elevation shadow via BlurMaskFilter.
 */
class LiquidGlassSurfaceDrawable(
    private val cornerRadiusPx: Float,
    private val isDarkMode: Boolean,
    private val elevationPx: Float = 0f,
    private val isCardMode: Boolean = false
) : Drawable() {

    private val rect = RectF()
    private val shadowRect = RectF()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        if (elevationPx > 0.5f) {
            maskFilter = BlurMaskFilter(elevationPx * 1.15f, BlurMaskFilter.Blur.NORMAL)
        }
        color = if (isDarkMode) Color.argb(115, 0, 0, 0) else Color.argb(32, 18, 28, 45)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = if (isCardMode) 1.5f else 2.0f
    }

    private val runtimeShader: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        try {
            RuntimeShader(AGSL_GLASS_SURFACE)
        } catch (_: Throwable) {
            null
        }
    } else {
        null
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return

        val inset = if (elevationPx > 0.5f) elevationPx * 0.45f else 0f
        rect.set(
            b.left + inset,
            b.top + inset * 0.5f,
            b.right - inset,
            b.bottom - inset * 1.1f
        )
        val r = cornerRadiusPx.coerceAtMost(minOf(rect.width(), rect.height()) * 0.5f)

        if (elevationPx > 0.5f) {
            shadowRect.set(rect)
            shadowRect.offset(0f, elevationPx * 0.35f)
            canvas.drawRoundRect(shadowRect, r, r, shadowPaint)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader is RuntimeShader) {
            try {
                runtimeShader.setFloatUniform("uSize", rect.width(), rect.height())
                runtimeShader.setFloatUniform("uRadius", r)
                runtimeShader.setFloatUniform("uDark", if (isDarkMode) 1.0f else 0.0f)
                runtimeShader.setFloatUniform("uCard", if (isCardMode) 1.0f else 0.0f)
                fillPaint.shader = runtimeShader
                canvas.save()
                canvas.translate(rect.left, rect.top)
                canvas.drawRoundRect(0f, 0f, rect.width(), rect.height(), r, r, fillPaint)
                canvas.restore()
                return
            } catch (_: Throwable) {
                fillPaint.shader = null
            }
        }

        // High-craft fallback gradient if AGSL is unavailable
        val topColor = when {
            isDarkMode && isCardMode -> Color.argb(235, 34, 34, 38)
            isDarkMode -> Color.argb(218, 42, 42, 48)
            isCardMode -> Color.argb(252, 255, 255, 255)
            else -> Color.argb(232, 255, 255, 255)
        }
        val botColor = when {
            isDarkMode && isCardMode -> Color.argb(235, 26, 26, 29)
            isDarkMode -> Color.argb(210, 28, 28, 32)
            isCardMode -> Color.argb(248, 250, 251, 254)
            else -> Color.argb(218, 240, 244, 250)
        }
        fillPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            topColor, botColor, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, r, r, fillPaint)

        borderPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            if (isDarkMode) Color.argb(95, 255, 255, 255) else Color.argb(215, 255, 255, 255),
            if (isDarkMode) Color.argb(28, 255, 255, 255) else Color.argb(55, 170, 185, 210),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(rect, r, r, borderPaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        borderPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        private const val AGSL_GLASS_SURFACE = """
            uniform float2 uSize;
            uniform float uRadius;
            uniform float uDark;
            uniform float uCard;

            float sdRoundedBox(float2 p, float2 b, float r) {
                float2 q = abs(p) - b + float2(r);
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            }

            half4 main(float2 fragCoord) {
                float2 halfSize = uSize * 0.5;
                float2 p = fragCoord - halfSize;
                float r = min(uRadius, min(halfSize.x, halfSize.y));
                float d = sdRoundedBox(p, halfSize, r);
                float aa = 1.0 - smoothstep(-1.0, 0.75, d);
                if (aa <= 0.001) return half4(0.0);

                float2 uv = fragCoord / max(uSize, float2(1.0));
                float edgeDist = clamp(-d / max(r * 0.55, 8.0), 0.0, 1.0);
                float bevel = 1.0 - edgeDist;
                float fold = sqrt(max(0.0, 1.0 - (1.0 - bevel) * (1.0 - bevel)));

                // Base adaptive glass body
                float3 lightPill = mix(float3(0.995, 0.997, 1.0), float3(0.935, 0.952, 0.985), uv.y);
                float3 lightCard = mix(float3(1.0, 1.0, 1.0), float3(0.985, 0.988, 0.996), uv.y);
                float3 darkPill  = mix(float3(0.18, 0.185, 0.205), float3(0.11, 0.115, 0.13), uv.y);
                float3 darkCard  = mix(float3(0.125, 0.125, 0.135), float3(0.105, 0.105, 0.114), uv.y);

                float3 baseLight = mix(lightPill, lightCard, uCard);
                float3 baseDark  = mix(darkPill, darkCard, uCard);
                float3 col = mix(baseLight, baseDark, uDark);

                // Subtle chromatic prism sheen along curved bevel
                float rimMask = smoothstep(0.68, 0.99, bevel);
                float topArc = smoothstep(0.55, 0.0, uv.y) * rimMask;
                float botArc = smoothstep(0.55, 1.0, uv.y) * rimMask;

                float3 prism = float3(
                    0.96 + 0.04 * sin(uv.x * 6.283 + 0.4),
                    0.98,
                    1.00 + 0.03 * cos(uv.x * 6.283)
                );

                // Top specular highlight + lower caustic bounce
                float topIntensity = mix(0.55, 0.22, uCard) * mix(1.0, 0.45, uDark);
                float botIntensity = mix(0.24, 0.08, uCard) * mix(1.0, 0.40, uDark);
                col += prism * topArc * topIntensity;
                col += float3(0.86, 0.93, 1.0) * botArc * botIntensity;

                // Subtle optical rim contour
                float contour = smoothstep(2.2, 0.0, abs(d + 0.8));
                float3 borderLight = mix(float3(0.78, 0.82, 0.89), float3(1.0, 1.0, 1.0), smoothstep(0.6, 0.0, uv.y));
                float3 borderDark  = mix(float3(0.24, 0.24, 0.27), float3(0.45, 0.46, 0.52), smoothstep(0.55, 0.0, uv.y));
                col = mix(col, mix(borderLight, borderDark, uDark), contour * mix(0.65, 0.42, uCard));

                // Gentle internal caustic glow for floating pills
                float caustic = (1.0 - uCard) * fold * 0.055 * (1.0 - uDark * 0.5);
                col += float3(caustic);

                float alpha = mix(mix(0.89, 0.985, uCard), mix(0.86, 0.96, uCard), uDark) * aa;
                return half4(clamp(col, 0.0, 1.0) * alpha, alpha);
            }
        """
    }
}
