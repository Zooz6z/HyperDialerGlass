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
 * Pure iOS 26/27 Circular Optical Liquid Glass Key (for 1..9, *, 0, # and In-Call Controls).
 * Refined v2.0: cleaner frosted glass core, softer top specular catch, crisp directional refraction rim.
 */
class LiquidGlassKeyDrawable(
    private val resources: Resources,
    private val forceCircle: Boolean = true,
    private val forceDarkGlass: Boolean = false
) : Drawable() {

    private val rect = RectF()
    private val innerRect = RectF()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val meniscusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.15f)
    }

    var pressProgress: Float = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (field != clamped) {
                field = clamped
                invalidateSelf()
            }
        }

    var isToggledActive: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                rebuildShaders(bounds, force = true)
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
            val diameter = min(w, h) * 0.90f
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            val r = diameter / 2f
            rect.set(cx - r, cy - r, cx + r, cy + r)
        } else {
            val insetX = GlassTheme.dp(resources, 4f)
            val insetY = GlassTheme.dp(resources, 4f)
            rect.set(bounds.left + insetX, bounds.top + insetY, bounds.right - insetX, bounds.bottom - insetY)
        }

        val insetStroke = rimPaint.strokeWidth
        innerRect.set(rect.left + insetStroke, rect.top + insetStroke, rect.right - insetStroke, rect.bottom - insetStroke)

        shadowPaint.color = if (dark) Color.argb(56, 0, 0, 0) else Color.argb(18, 15, 23, 42)

        bodyPaint.shader = if (isToggledActive) {
            LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                intArrayOf(Color.argb(230, 255, 255, 255), Color.argb(208, 235, 240, 248)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                if (dark) {
                    intArrayOf(
                        Color.argb(54, 255, 255, 255), // Clean frosted upper light
                        Color.argb(34, 232, 238, 250), // Pure translucent glass body
                        Color.argb(26, 208, 218, 238)  // Subtle lower depth
                    )
                } else {
                    intArrayOf(
                        Color.argb(228, 255, 255, 255),
                        Color.argb(192, 245, 248, 253),
                        Color.argb(168, 232, 238, 248)
                    )
                },
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        // Softer, refined iOS 26/27 specular meniscus (less metallic than v1.1)
        meniscusPaint.shader = RadialGradient(
            rect.centerX(),
            rect.top + rect.height() * 0.14f,
            rect.width() * 0.50f,
            if (dark) Color.argb(38, 255, 255, 255) else Color.argb(95, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(175, 255, 255, 255), // Crisp top-left refraction rim
                    Color.argb(36, 255, 255, 255),  // Clear center edge
                    Color.argb(24, 255, 255, 255),  // Soft valley
                    Color.argb(110, 215, 232, 255)  // Bottom-right bounce light
                )
            } else {
                intArrayOf(
                    Color.argb(245, 255, 255, 255),
                    Color.argb(105, 255, 255, 255),
                    Color.argb(80, 195, 210, 235),
                    Color.argb(180, 255, 255, 255)
                )
            },
            floatArrayOf(0f, 0.34f, 0.66f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        rebuildShaders(bounds, force = false)

        val radius = rect.height() / 2f
        val shadowOffset = GlassTheme.dp(resources, 2.0f)

        canvas.save()
        canvas.translate(0f, shadowOffset)
        canvas.drawRoundRect(rect, radius, radius, shadowPaint)
        canvas.restore()

        canvas.drawRoundRect(rect, radius, radius, bodyPaint)
        canvas.drawRoundRect(rect, radius, radius, meniscusPaint)

        if (pressProgress > 0.005f) {
            val dark = cachedDarkMode ?: true
            val alpha = ((if (dark) 105 else 115) * pressProgress).toInt().coerceIn(0, 255)
            pressGlowPaint.color = if (dark) Color.argb(alpha, 255, 255, 255) else Color.argb(alpha, 195, 218, 255)
            canvas.drawRoundRect(rect, radius, radius, pressGlowPaint)
        }

        canvas.drawRoundRect(rect, radius, radius, rimPaint)
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        rimPaint.alpha = alpha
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
 * Refined Frosted Smoked Liquid Glass Sheet for dialer_background_view.
 * Calibrated alpha so background Recents subtly glow without sharp text distracting behind digits.
 */
class LiquidGlassPanelDrawable(
    private val resources: Resources
) : Drawable() {

    private val rect = RectF()
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.25f)
    }
    private val cornerRadius = GlassTheme.dp(resources, 32f)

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

        bodyPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(216, 22, 24, 30),
                    Color.argb(232, 14, 16, 22)
                )
            } else {
                intArrayOf(
                    Color.argb(226, 245, 248, 253),
                    Color.argb(238, 234, 239, 248)
                )
            },
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(145, 255, 255, 255),
                    Color.argb(30, 255, 255, 255),
                    Color.argb(72, 205, 225, 255)
                )
            } else {
                intArrayOf(
                    Color.argb(235, 255, 255, 255),
                    Color.argb(95, 255, 255, 255),
                    Color.argb(155, 210, 222, 245)
                )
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
 * Luminous Emerald (Call/Accept) or Crimson (End/Decline) Liquid Glass pill/circle.
 */
class LiquidGlassAccentDrawable(
    private val resources: Resources,
    private val isRed: Boolean = false
) : Drawable() {

    private val rect = RectF()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = if (isRed) Color.argb(72, 220, 38, 38) else Color.argb(72, 20, 185, 70)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.3f)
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
                intArrayOf(
                    Color.argb(232, 255, 76, 66),
                    Color.argb(222, 238, 48, 40),
                    Color.argb(232, 198, 30, 24)
                )
            } else {
                intArrayOf(
                    Color.argb(222, 56, 224, 100),
                    Color.argb(210, 34, 192, 76),
                    Color.argb(222, 22, 160, 58)
                )
            },
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        sheenPaint.shader = RadialGradient(
            rect.centerX(),
            rect.top + rect.height() * 0.14f,
            rect.width() * 0.54f,
            Color.argb(105, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                Color.argb(220, 255, 255, 255),
                Color.argb(68, 255, 255, 255),
                if (isRed) Color.argb(150, 255, 195, 195) else Color.argb(160, 195, 255, 210)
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
        canvas.translate(0f, GlassTheme.dp(resources, 2.2f))
        canvas.drawRoundRect(rect, radius, radius, shadowPaint)
        canvas.restore()

        canvas.drawRoundRect(rect, radius, radius, bodyPaint)
        canvas.drawRoundRect(rect, radius, radius, sheenPaint)

        if (pressProgress > 0.005f) {
            pressOverlayPaint.color = Color.argb((76 * pressProgress).toInt(), 255, 255, 255)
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
