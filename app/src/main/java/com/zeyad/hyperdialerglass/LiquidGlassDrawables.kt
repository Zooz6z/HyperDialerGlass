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

/**
 * Hardware-accelerated iOS 26/27 Liquid Glass Drawables.
 * Pure Android Canvas rendering (no heavy blur passes on child views) for 120fps scrolling & tapping.
 */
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
 * Translucent Liquid Glass pill/capsule for the 12 DialpadImageButton keys.
 * Renders frosted body gradient, top specular meniscus, directional refraction rim,
 * and smooth animated press luminescence.
 */
class LiquidGlassKeyDrawable(
    private val resources: Resources,
    private val isCompact: Boolean = false
) : Drawable() {

    private val rect = RectF()
    private val innerRect = RectF()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pressGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val meniscusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.15f)
    }
    private val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 0.7f)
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
    private var cachedWidth: Int = -1
    private var cachedHeight: Int = -1

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        rebuildShaders(bounds, force = true)
    }

    private fun rebuildShaders(bounds: Rect, force: Boolean = false) {
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) return

        val dark = GlassTheme.isDarkMode(resources)
        if (!force && cachedDarkMode == dark && cachedWidth == w && cachedHeight == h) return

        cachedDarkMode = dark
        cachedWidth = w
        cachedHeight = h

        val insetX = if (isCompact) GlassTheme.dp(resources, 4f) else (w * 0.075f)
        val insetY = if (isCompact) GlassTheme.dp(resources, 4f) else (h * 0.065f)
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

        // Subtle outer ambient shadow for floating glass depth
        shadowPaint.color = if (dark) Color.argb(46, 0, 0, 0) else Color.argb(18, 15, 23, 42)

        // Translucent frosted glass body gradient
        bodyPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(58, 255, 255, 255), // Top diffused light catch
                    Color.argb(34, 235, 240, 250), // Frosted glass core
                    Color.argb(26, 210, 220, 240)  // Lower refraction tint
                )
            } else {
                intArrayOf(
                    Color.argb(205, 255, 255, 255),
                    Color.argb(165, 244, 247, 252),
                    Color.argb(140, 232, 238, 248)
                )
            },
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        // Top specular glass meniscus highlight
        meniscusPaint.shader = RadialGradient(
            rect.centerX(),
            rect.top + rect.height() * 0.12f,
            rect.width() * 0.55f,
            if (dark) Color.argb(48, 255, 255, 255) else Color.argb(115, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        // Signature iOS 26/27 Liquid Glass directional refraction rim
        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(155, 255, 255, 255), // Bright top-left specular edge
                    Color.argb(36, 255, 255, 255),  // Clear mid refraction
                    Color.argb(24, 255, 255, 255),  // Subtle valley
                    Color.argb(95, 220, 235, 255)   // Cool bottom-right bounce rim
                )
            } else {
                intArrayOf(
                    Color.argb(235, 255, 255, 255),
                    Color.argb(105, 255, 255, 255),
                    Color.argb(75, 195, 210, 235),
                    Color.argb(170, 255, 255, 255)
                )
            },
            floatArrayOf(0f, 0.35f, 0.68f, 1f),
            Shader.TileMode.CLAMP
        )

        innerRimPaint.color = if (dark) Color.argb(22, 255, 255, 255) else Color.argb(40, 148, 163, 184)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        rebuildShaders(b, force = false)

        val radius = rect.height() / 2f
        val shadowOffset = GlassTheme.dp(resources, 2.2f)

        // 1. Soft floating ambient shadow
        canvas.save()
        canvas.translate(0f, shadowOffset)
        canvas.drawRoundRect(rect, radius, radius, shadowPaint)
        canvas.restore()

        // 2. Frosted glass base
        canvas.drawRoundRect(rect, radius, radius, bodyPaint)

        // 3. Top liquid glass meniscus
        canvas.drawRoundRect(rect, radius, radius, meniscusPaint)

        // 4. Interactive press specular illumination
        if (pressProgress > 0.005f) {
            val dark = cachedDarkMode ?: true
            val alpha = ((if (dark) 92 else 110) * pressProgress).toInt().coerceIn(0, 255)
            pressGlowPaint.color = if (dark) {
                Color.argb(alpha, 255, 255, 255)
            } else {
                Color.argb(alpha, 200, 220, 255)
            }
            canvas.drawRoundRect(rect, radius, radius, pressGlowPaint)
        }

        // 5. Inner subtle bevel & outer directional specular rim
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
 * Translucent floating Liquid Glass sheet for dialer_background_view.
 */
class LiquidGlassPanelDrawable(
    private val resources: Resources
) : Drawable() {

    private val rect = RectF()
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.1f)
    }
    private val cornerRadius = GlassTheme.dp(resources, 30f)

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
                    Color.argb(215, 22, 24, 30),
                    Color.argb(228, 16, 18, 24)
                )
            } else {
                intArrayOf(
                    Color.argb(218, 242, 245, 251),
                    Color.argb(232, 232, 238, 247)
                )
            },
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            if (dark) {
                intArrayOf(
                    Color.argb(115, 255, 255, 255),
                    Color.argb(24, 255, 255, 255),
                    Color.argb(50, 210, 228, 255)
                )
            } else {
                intArrayOf(
                    Color.argb(225, 255, 255, 255),
                    Color.argb(90, 255, 255, 255),
                    Color.argb(140, 215, 225, 245)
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
        color = Color.argb(58, 20, 180, 65)
    }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = GlassTheme.dp(resources, 1.25f)
    }
    private val pressOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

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

        val inset = GlassTheme.dp(resources, 2.5f)
        rect.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )

        bodyPaint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            intArrayOf(
                Color.argb(232, 52, 214, 92),  // Luminous iOS Emerald top
                Color.argb(222, 36, 190, 74),  // Core glass green
                Color.argb(232, 24, 162, 60)   // Deep translucent bottom
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        sheenPaint.shader = RadialGradient(
            rect.centerX(),
            rect.top + rect.height() * 0.14f,
            rect.width() * 0.52f,
            Color.argb(95, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        rimPaint.shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(
                Color.argb(205, 255, 255, 255),
                Color.argb(65, 255, 255, 255),
                Color.argb(145, 190, 255, 205)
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
            pressOverlayPaint.color = Color.argb((72 * pressProgress).toInt(), 255, 255, 255)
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
