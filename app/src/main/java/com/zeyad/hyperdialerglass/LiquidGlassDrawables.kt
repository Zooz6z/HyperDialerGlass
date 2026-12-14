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
 * iOS 26/27 Liquid Glass pill for the 12 DialpadImageButton keys.
 * Calibrated for unmistakable optical glass refraction on both Dark and Light HyperOS 4 themes.
 */
class LiquidGlassKeyDrawable(
    private val resources: Resources,
    private val isCompact: Boolean = false
) : Drawable() {

    private val rect = RectF()
    private val innerRect = RectF()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val meniscusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.35f)
    }
    private val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 0.75f)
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

        val dark = GlassTheme.isDarkMode(resources)
        if (!force && cachedDarkMode == dark && cachedW == w && cachedH == h) return
        cachedDarkMode = dark
        cachedW = w
        cachedH = h

        val insetX = if (isCompact) GlassTheme.dp(resources, 4f) else (w * 0.085f)
        val insetY = if (isCompact) GlassTheme.dp(resources, 4f) else (h * 0.075f)
        rect.set(
            bounds.left + insetX,
            bounds.top + insetY,
            bounds.right - insetX,
            bounds.bottom - insetY
        )

        val insetStroke = rimPaint.strokeWidth
        innerRect.set(
            rect.left + insetStroke,
            rect.top + insetStroke,
            rect.right - insetStroke,
            rect.bottom - insetStroke
        )

        shadowPaint.color = if (dark) Color.argb(72, 0, 0, 0) else Color.argb(24, 15, 23, 42)

        bodyPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(76, 255, 255, 255), // Crisp frosted top luminance
                    Color.argb(44, 230, 238, 252), // Optical glass body
                    Color.argb(34, 200, 214, 240)  // Lower cool refraction
                )
            } else {
                intArrayOf(
                    Color.argb(220, 255, 255, 255),
                    Color.argb(178, 244, 247, 252),
                    Color.argb(150, 228, 236, 248)
                )
            },
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP
        )

        meniscusPaint.shader = RadialGradient(
            rect.centerX(),
            rect.top + rect.height() * 0.10f,
            rect.width() * 0.58f,
            if (dark) Color.argb(72, 255, 255, 255) else Color.argb(135, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(210, 255, 255, 255), // Bright iOS specular top-left rim
                    Color.argb(48, 255, 255, 255),  // Clear mid glass
                    Color.argb(32, 255, 255, 255),  // Subtle valley
                    Color.argb(135, 215, 235, 255)  // Cool bottom-right bounce rim
                )
            } else {
                intArrayOf(
                    Color.argb(245, 255, 255, 255),
                    Color.argb(115, 255, 255, 255),
                    Color.argb(85, 190, 208, 235),
                    Color.argb(185, 255, 255, 255)
                )
            },
            floatArrayOf(0f, 0.34f, 0.66f, 1f),
            Shader.TileMode.CLAMP
        )

        innerRimPaint.color = if (dark) Color.argb(34, 255, 255, 255) else Color.argb(48, 148, 163, 184)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        rebuildShaders(b, force = false)

        val radius = rect.height() / 2f
        val shadowOffset = GlassTheme.dp(resources, 2.4f)

        canvas.save()
        canvas.translate(0f, shadowOffset)
        canvas.drawRoundRect(rect, radius, radius, shadowPaint)
        canvas.restore()

        canvas.drawRoundRect(rect, radius, radius, bodyPaint)
        canvas.drawRoundRect(rect, radius, radius, meniscusPaint)

        if (pressProgress > 0.005f) {
            val dark = cachedDarkMode ?: true
            val alpha = ((if (dark) 115 else 125) * pressProgress).toInt().coerceIn(0, 255)
            pressGlowPaint.color = if (dark) Color.argb(alpha, 255, 255, 255) else Color.argb(alpha, 195, 218, 255)
            canvas.drawRoundRect(rect, radius, radius, pressGlowPaint)
        }

        val innerRadius = (innerRect.height() / 2f).coerceAtLeast(0f)
        canvas.drawRoundRect(innerRect, innerRadius, innerRadius, innerRimPaint)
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
 * Translucent Liquid Glass floating sheet for dialer_background_view.
 * Lets the Recents list softly shine through with a specular directional rim.
 */
class LiquidGlassPanelDrawable(
    private val resources: Resources
) : Drawable() {

    private val rect = RectF()
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.35f)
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
        rect.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )

        bodyPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(172, 28, 30, 38),
                    Color.argb(192, 16, 18, 24)
                )
            } else {
                intArrayOf(
                    Color.argb(192, 245, 248, 253),
                    Color.argb(212, 232, 238, 248)
                )
            },
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(155, 255, 255, 255),
                    Color.argb(35, 255, 255, 255),
                    Color.argb(85, 205, 225, 255)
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
 * iOS 26/27 Emerald Liquid Glass pill for Single SIM & Dual SIM Call Buttons.
 */
class LiquidGlassCallDrawable(
    private val resources: Resources
) : Drawable() {

    private val rect = RectF()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(72, 20, 185, 70)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.35f)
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

        val insetX = GlassTheme.dp(resources, 3.5f)
        val insetY = GlassTheme.dp(resources, 2.5f)
        rect.set(
            bounds.left + insetX,
            bounds.top + insetY,
            bounds.right - insetX,
            bounds.bottom - insetY
        )

        bodyPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            intArrayOf(
                Color.argb(218, 56, 224, 100),
                Color.argb(204, 34, 192, 76),
                Color.argb(218, 22, 160, 58)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        sheenPaint.shader = RadialGradient(
            rect.centerX(),
            rect.top + rect.height() * 0.14f,
            rect.width() * 0.55f,
            Color.argb(115, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                Color.argb(225, 255, 255, 255),
                Color.argb(72, 255, 255, 255),
                Color.argb(165, 195, 255, 210)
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
        canvas.translate(0f, GlassTheme.dp(resources, 2.5f))
        canvas.drawRoundRect(rect, radius, radius, shadowPaint)
        canvas.restore()

        canvas.drawRoundRect(rect, radius, radius, bodyPaint)
        canvas.drawRoundRect(rect, radius, radius, sheenPaint)

        if (pressProgress > 0.005f) {
            pressOverlayPaint.color = Color.argb((80 * pressProgress).toInt(), 255, 255, 255)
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
