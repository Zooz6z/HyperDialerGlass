package com.zeyad.hyperdialerglass

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.min

object GlassTheme {
    fun isDarkMode(resources: Resources): Boolean {
        val uiMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    fun dp(resources: Resources, value: Float): Float {
        return value * resources.displayMetrics.density
    }
}

/**
 * Call-screen-grade Optical Liquid Glass Circle (iOS 26/27).
 * Rich multi-layer glass: soft elevation shadow + frosted optical core + top specular lens dome
 * + lower internal bounce refraction + dual-layer directional refraction rim.
 */
class LiquidGlassKeyDrawable(
    private val resources: Resources,
    private val forceCircle: Boolean = true,
    private val forceDarkGlass: Boolean = false,
    private val frostLevel: Int = 1
) : Drawable() {

    private val rect = RectF()
    private val innerRect = RectF()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val domePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bottomBouncePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.0f)
    }
    private val outerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.45f)
    }

    var pressProgress: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (field != clamped) {
                field = clamped
                invalidateSelf()
            }
        }

    private var cachedDarkMode: Boolean? = null
    private var cachedW = -1
    private var cachedH = -1

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        rebuildShaders(bounds, force = true)
    }

    private fun rebuildShaders(bounds: Rect, force: Boolean = false) {
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) return

        val dark = forceDarkGlass || GlassTheme.isDarkMode(resources)
        if (!force && cachedDarkMode == dark && cachedW == w && cachedH == h) return
        cachedDarkMode = dark
        cachedW = w
        cachedH = h

        if (forceCircle) {
            val diameter = min(w * 0.90f, h * 0.94f)
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            val r = diameter / 2f
            rect.set(cx - r, cy - r, cx + r, cy + r)
        } else {
            val inset = GlassTheme.dp(resources, 3.5f)
            rect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
        }

        val strokeInset = outerRimPaint.strokeWidth
        innerRect.set(rect.left + strokeInset, rect.top + strokeInset, rect.right - strokeInset, rect.bottom - strokeInset)

        val frostBoost = when (frostLevel) {
            0 -> 0.80f
            2 -> 1.24f
            else -> 1.0f
        }

        // Soft floating glass shadow (gives true 3D lens lift in both Light & Dark!)
        shadowPaint.color = if (dark) Color.argb(82, 0, 0, 0) else Color.argb(38, 15, 28, 52)

        bodyPaint.shader = if (dark) {
            val aTop = (74 * frostBoost).toInt().coerceIn(32, 118)
            val aMid = (46 * frostBoost).toInt().coerceIn(22, 88)
            val aBot = (36 * frostBoost).toInt().coerceIn(18, 72)
            LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                intArrayOf(
                    Color.argb(aTop, 255, 255, 255),
                    Color.argb(aMid, 224, 234, 250),
                    Color.argb(aBot, 196, 212, 238)
                ),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            // Luminous iOS 26/27 Light Mode Optical Glass (real glass contrast instead of flat white!)
            LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                intArrayOf(
                    Color.argb(232, 255, 255, 255),
                    Color.argb(198, 228, 235, 246),
                    Color.argb(182, 208, 218, 235)
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        // Top specular glass lens highlight
        domePaint.shader = RadialGradient(
            rect.centerX() - rect.width() * 0.10f,
            rect.top + rect.height() * 0.16f,
            rect.width() * 0.52f,
            if (dark) Color.argb(64, 255, 255, 255) else Color.argb(175, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        // Lower internal bounce refraction (signature Apple Liquid Glass look)
        bottomBouncePaint.shader = RadialGradient(
            rect.centerX() + rect.width() * 0.12f,
            rect.bottom - rect.height() * 0.10f,
            rect.width() * 0.45f,
            if (dark) Color.argb(42, 185, 215, 255) else Color.argb(115, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        // Crisp outer directional specular rim
        outerRimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(225, 255, 255, 255),
                    Color.argb(48, 255, 255, 255),
                    Color.argb(30, 255, 255, 255),
                    Color.argb(155, 208, 228, 255)
                )
            } else {
                intArrayOf(
                    Color.argb(255, 255, 255, 255),
                    Color.argb(135, 165, 180, 205),
                    Color.argb(115, 148, 165, 192),
                    Color.argb(235, 255, 255, 255)
                )
            },
            floatArrayOf(0f, 0.34f, 0.66f, 1f),
            Shader.TileMode.CLAMP
        )

        innerRimPaint.color = if (dark) Color.argb(36, 255, 255, 255) else Color.argb(72, 255, 255, 255)
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        rebuildShaders(bounds, force = false)

        val radius = rect.height() / 2f

        // 1. Floating drop shadow
        canvas.save()
        canvas.translate(0f, GlassTheme.dp(resources, 3.0f))
        canvas.drawRoundRect(rect, radius, radius, shadowPaint)
        canvas.restore()

        // 2. Frosted optical glass body
        canvas.drawRoundRect(rect, radius, radius, bodyPaint)

        // 3. Top lens dome + lower bounce refraction
        canvas.drawRoundRect(rect, radius, radius, domePaint)
        canvas.drawRoundRect(rect, radius, radius, bottomBouncePaint)

        // 4. Touch press specular flash
        if (pressProgress > 0.005f) {
            val dark = cachedDarkMode ?: true
            val alpha = ((if (dark) 120 else 105) * pressProgress).toInt().coerceIn(0, 255)
            pressGlowPaint.color = if (dark) Color.argb(alpha, 255, 255, 255) else Color.argb(alpha, 165, 195, 240)
            canvas.drawRoundRect(rect, radius, radius, pressGlowPaint)
        }

        // 5. Dual specular refraction bevel
        val innerR = (innerRect.height() / 2f).coerceAtLeast(0f)
        canvas.drawRoundRect(innerRect, innerR, innerR, innerRimPaint)
        canvas.drawRoundRect(rect, radius, radius, outerRimPaint)
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        outerRimPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Rich Frosted Liquid Glass Sheet for dialer_background_view.
 */
class LiquidGlassPanelDrawable(
    private val resources: Resources,
    private val frostLevel: Int = 1
) : Drawable() {

    private val rect = RectF()
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.4f)
    }
    private val cornerRadius = GlassTheme.dp(resources, 34f)

    private var cachedDarkMode: Boolean? = null
    private var cachedW = -1
    private var cachedH = -1

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        rebuildShaders(bounds, force = true)
    }

    private fun rebuildShaders(bounds: Rect, force: Boolean = false) {
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) return

        val dark = GlassTheme.isDarkMode(resources)
        if (!force && cachedDarkMode == dark && cachedW == w && cachedH == h) return
        cachedDarkMode = dark
        cachedW = w
        cachedH = h

        val inset = GlassTheme.dp(resources, 1.5f)
        rect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)

        val alphaAdd = when (frostLevel) {
            0 -> -18
            2 -> 16
            else -> 0
        }

        bodyPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb((212 + alphaAdd).coerceIn(165, 240), 22, 26, 36),
                    Color.argb((228 + alphaAdd).coerceIn(180, 248), 12, 15, 22)
                )
            } else {
                intArrayOf(
                    Color.argb((216 + alphaAdd).coerceIn(175, 244), 232, 238, 248),
                    Color.argb((230 + alphaAdd).coerceIn(190, 248), 218, 226, 240)
                )
            },
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            if (dark) {
                intArrayOf(Color.argb(175, 255, 255, 255), Color.argb(38, 255, 255, 255), Color.argb(100, 200, 222, 255))
            } else {
                intArrayOf(Color.argb(255, 255, 255, 255), Color.argb(125, 175, 190, 214), Color.argb(225, 255, 255, 255))
            },
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        rebuildShaders(bounds, force = false)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bodyPaint)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, rimPaint)
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Emerald (Call/Accept) or Crimson (End/Decline) Liquid Glass pill/circle.
 */
class LiquidGlassAccentDrawable(
    private val resources: Resources,
    private val isRed: Boolean = false
) : Drawable() {

    private val rect = RectF()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = if (isRed) Color.argb(72, 220, 38, 38) else Color.argb(76, 20, 185, 70)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.4f)
    }
    private val pressOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    var pressProgress: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (field != clamped) {
                field = clamped
                invalidateSelf()
            }
        }

    private var cachedW = -1
    private var cachedH = -1

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        rebuildShaders(bounds, force = true)
    }

    private fun rebuildShaders(bounds: Rect, force: Boolean = false) {
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) return
        if (!force && cachedW == w && cachedH == h) return
        cachedW = w
        cachedH = h

        val insetX = GlassTheme.dp(resources, 3.0f)
        val insetY = GlassTheme.dp(resources, 2.5f)
        rect.set(bounds.left + insetX, bounds.top + insetY, bounds.right - insetX, bounds.bottom - insetY)

        bodyPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            if (isRed) {
                intArrayOf(Color.argb(236, 255, 76, 66), Color.argb(226, 238, 48, 40), Color.argb(236, 198, 30, 24))
            } else {
                intArrayOf(Color.argb(230, 56, 226, 102), Color.argb(218, 34, 194, 76), Color.argb(230, 20, 158, 56))
            },
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        sheenPaint.shader = RadialGradient(
            rect.centerX(),
            rect.top + rect.height() * 0.14f,
            rect.width() * 0.54f,
            Color.argb(115, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                Color.argb(230, 255, 255, 255),
                Color.argb(72, 255, 255, 255),
                if (isRed) Color.argb(155, 255, 195, 195) else Color.argb(170, 195, 255, 210)
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        rebuildShaders(bounds, force = false)

        val radius = rect.height() / 2f
        canvas.save()
        canvas.translate(0f, GlassTheme.dp(resources, 2.4f))
        canvas.drawRoundRect(rect, radius, radius, shadowPaint)
        canvas.restore()

        canvas.drawRoundRect(rect, radius, radius, bodyPaint)
        canvas.drawRoundRect(rect, radius, radius, sheenPaint)

        if (pressProgress > 0.005f) {
            pressOverlayPaint.color = Color.argb((78 * pressProgress).toInt(), 255, 255, 255)
            canvas.drawRoundRect(rect, radius, radius, pressOverlayPaint)
        }

        canvas.drawRoundRect(rect, radius, radius, rimPaint)
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
