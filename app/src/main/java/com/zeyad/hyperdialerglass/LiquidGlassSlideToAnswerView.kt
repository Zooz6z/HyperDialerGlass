package com.zeyad.hyperdialerglass

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator

/**
 * Pure iOS 26/27 Liquid Glass "Slide to Answer" control + Decline pill
 * injected directly into HyperOS 4 com.android.incallui Incoming Call screen.
 */
@SuppressLint("ViewConstructor")
class LiquidGlassSlideToAnswerView(
    context: Context,
    private val onSlideAnswer: () -> Unit,
    private val onDeclineClick: () -> Unit
) : View(context) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    private val trackRect = RectF()
    private val thumbRect = RectF()
    private val declineRect = RectF()

    private val trackFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trackRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.3f)
    }
    private val thumbFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thumbRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.4f)
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeWidth = dp(2.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(17.5f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = false
    }
    private val declineFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val declineTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(14.5f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private var dragFraction = 0f
    private var isDragging = false
    private var downX = 0f
    private var answeredTriggered = false
    private var shimmerPhase = 0f

    private val shimmerAnim = ValueAnimator.ofFloat(-0.3f, 1.3f).apply {
        duration = 2100L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            shimmerPhase = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        shimmerAnim.start()
    }

    override fun onDetachedFromWindow() {
        shimmerAnim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val trackW = minOf(w - dp(44f), dp(312f))
        val trackH = dp(70f)
        val trackLeft = (w - trackW) / 2f
        val trackTop = dp(10f)
        trackRect.set(trackLeft, trackTop, trackLeft + trackW, trackTop + trackH)

        val declineW = dp(136f)
        val declineH = dp(44f)
        val declineLeft = (w - declineW) / 2f
        val declineTop = trackRect.bottom + dp(18f)
        declineRect.set(declineLeft, declineTop, declineLeft + declineW, declineTop + declineH)

        trackFillPaint.shader = LinearGradient(
            trackRect.left, trackRect.top, trackRect.left, trackRect.bottom,
            intArrayOf(Color.argb(82, 255, 255, 255), Color.argb(46, 215, 228, 250)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        trackRimPaint.shader = LinearGradient(
            trackRect.left, trackRect.top, trackRect.right, trackRect.bottom,
            intArrayOf(Color.argb(190, 255, 255, 255), Color.argb(45, 255, 255, 255), Color.argb(135, 200, 225, 255)),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        declineFillPaint.shader = LinearGradient(
            declineRect.left, declineRect.top, declineRect.left, declineRect.bottom,
            intArrayOf(Color.argb(226, 255, 72, 62), Color.argb(220, 210, 32, 26)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (trackRect.isEmpty) return

        val trackRadius = trackRect.height() / 2f

        // 1. Liquid Glass Slide Track
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, trackFillPaint)
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, trackRimPaint)

        // 2. Shimmering "slide to answer" label
        val textAlpha = ((1f - dragFraction * 1.4f).coerceIn(0f, 1f) * 235).toInt()
        if (textAlpha > 5) {
            val sx = trackRect.left + trackRect.width() * shimmerPhase
            labelPaint.shader = LinearGradient(
                sx - dp(55f), 0f, sx + dp(55f), 0f,
                intArrayOf(
                    Color.argb((textAlpha * 0.55f).toInt(), 255, 255, 255),
                    Color.argb(textAlpha, 255, 255, 255),
                    Color.argb((textAlpha * 0.55f).toInt(), 255, 255, 255)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            val textY = trackRect.centerY() - (labelPaint.descent() + labelPaint.ascent()) / 2f
            canvas.drawText("slide to answer", trackRect.centerX() + dp(18f), textY, labelPaint)
        }

        // 3. Draggable Emerald Liquid Glass Thumb
        val pad = dp(5f)
        val thumbDiameter = trackRect.height() - pad * 2f
        val maxTravel = (trackRect.width() - pad * 2f - thumbDiameter).coerceAtLeast(1f)
        val thumbLeft = trackRect.left + pad + maxTravel * dragFraction
        thumbRect.set(thumbLeft, trackRect.top + pad, thumbLeft + thumbDiameter, trackRect.top + pad + thumbDiameter)

        thumbFillPaint.shader = LinearGradient(
            thumbRect.left, thumbRect.top, thumbRect.left, thumbRect.bottom,
            intArrayOf(Color.argb(242, 62, 228, 106), Color.argb(235, 26, 178, 66)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        thumbRimPaint.shader = LinearGradient(
            thumbRect.left, thumbRect.top, thumbRect.right, thumbRect.bottom,
            intArrayOf(Color.argb(230, 255, 255, 255), Color.argb(95, 200, 255, 215)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawOval(thumbRect, thumbFillPaint)
        canvas.drawOval(thumbRect, thumbRimPaint)

        // Crisp chevron-right arrow inside the emerald thumb
        val cx = thumbRect.centerX()
        val cy = thumbRect.centerY()
        val arrowPath = Path().apply {
            moveTo(cx - dp(4f), cy - dp(8f))
            lineTo(cx + dp(5f), cy)
            lineTo(cx - dp(4f), cy + dp(8f))
        }
        canvas.drawPath(arrowPath, iconPaint)

        // 4. Crimson Liquid Glass Decline pill
        val decRadius = declineRect.height() / 2f
        canvas.drawRoundRect(declineRect, decRadius, decRadius, declineFillPaint)
        canvas.drawRoundRect(declineRect, decRadius, decRadius, trackRimPaint)
        val decTextY = declineRect.centerY() - (declineTextPaint.descent() + declineTextPaint.ascent()) / 2f
        canvas.drawText("Decline", declineRect.centerX(), decTextY, declineTextPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val pad = dp(5f)
        val thumbDiameter = trackRect.height() - pad * 2f
        val maxTravel = (trackRect.width() - pad * 2f - thumbDiameter).coerceAtLeast(1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (declineRect.contains(event.x, event.y)) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onDeclineClick()
                    return true
                }
                if (trackRect.contains(event.x, event.y)) {
                    isDragging = true
                    downX = event.x
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (isDragging) {
                    val dx = (event.x - downX).coerceAtLeast(0f)
                    dragFraction = (dx / maxTravel).coerceIn(0f, 1f)
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDragging) {
                    isDragging = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    if (dragFraction >= 0.72f && !answeredTriggered) {
                        answeredTriggered = true
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        dragFraction = 1f
                        invalidate()
                        onSlideAnswer()
                    } else {
                        ValueAnimator.ofFloat(dragFraction, 0f).apply {
                            duration = 280L
                            interpolator = OvershootInterpolator(1.2f)
                            addUpdateListener {
                                dragFraction = it.animatedValue as Float
                                invalidate()
                            }
                            start()
                        }
                    }
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    fun resetSlider() {
        answeredTriggered = false
        dragFraction = 0f
        invalidate()
    }
}
