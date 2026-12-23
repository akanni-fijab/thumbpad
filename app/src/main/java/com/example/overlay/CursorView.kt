package com.example.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.example.data.CursorStyle

/**
 * High-contrast minimalist cursor View rendered at native display refresh rate.
 * Hotspot is always centered at (width / 2f, height / 2f) so positioning via
 * hardware-accelerated translationX/translationY requires zero layout passes.
 */
class CursorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density

    var cursorStyle: CursorStyle = CursorStyle.ARROW
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var isDragLocked: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** Material You palette supplied by the overlay service. */
    var palette: OverlayPalette = OverlayPalette.Default
        set(value) {
            field = value
            outlinePaint.color = value.darkest
            accentDotPaint.color = value.primary
            dragHaloPaint.color = value.tertiary
            dragFillPaint.color = withAlpha(value.tertiaryContainer, 65)
            invalidate()
        }

    private var clickRippleProgress: Float = 0f
    private var rippleAnimator: ValueAnimator? = null

    private val arrowPath = Path()

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(150, 5, 10, 18)
        style = Paint.Style.FILL
    }

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.darkest
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val accentDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.primary
        style = Paint.Style.FILL
    }

    private val dragHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.tertiary
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
    }

    private val dragFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(palette.tertiaryContainer, 65)
        style = Paint.Style.FILL
    }

    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.primary
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * density
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val sizePx = (56f * density).toInt()
        setMeasuredDimension(sizePx, sizePx)
    }

    fun triggerClickPulse() {
        rippleAnimator?.cancel()
        rippleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                clickRippleProgress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f

        // 1. Expanding click ripple centered at hotspot
        if (clickRippleProgress in 0.01f..0.99f) {
            val maxR = 22f * density
            val r = (4f * density) + (maxR - 4f * density) * clickRippleProgress
            ripplePaint.alpha = ((1f - clickRippleProgress) * 235f).toInt().coerceIn(0, 255)
            ripplePaint.color = if (isDragLocked) palette.tertiary else palette.primary
            canvas.drawCircle(cx, cy, r, ripplePaint)
        }

        // 2. Active drag-lock halo
        if (isDragLocked) {
            val haloR = 13f * density
            canvas.drawCircle(cx, cy, haloR, dragFillPaint)
            canvas.drawCircle(cx, cy, haloR, dragHaloPaint)
        }

        when (cursorStyle) {
            CursorStyle.ARROW -> drawPointerArrow(canvas, cx, cy)
            CursorStyle.PRECISION_RING -> drawPrecisionRing(canvas, cx, cy)
        }
    }

    private fun drawPointerArrow(canvas: Canvas, tipX: Float, tipY: Float) {
        val scale = if (isDragLocked) 1.08f else 1.0f
        val d = density * scale

        arrowPath.reset()
        arrowPath.moveTo(tipX, tipY)
        arrowPath.lineTo(tipX, tipY + 19f * d)
        arrowPath.lineTo(tipX + 4.8f * d, tipY + 14.4f * d)
        arrowPath.lineTo(tipX + 8.4f * d, tipY + 21.6f * d)
        arrowPath.lineTo(tipX + 11.4f * d, tipY + 20.1f * d)
        arrowPath.lineTo(tipX + 7.7f * d, tipY + 13.0f * d)
        arrowPath.lineTo(tipX + 13.8f * d, tipY + 13.0f * d)
        arrowPath.close()

        // Subtle drop shadow offset
        canvas.save()
        canvas.translate(1.2f * density, 1.8f * density)
        canvas.drawPath(arrowPath, shadowPaint)
        canvas.restore()

        // Crisp dark contrast outline + bright white/amber core
        fillPaint.color = if (isDragLocked) palette.tertiaryContainer else palette.lightest
        canvas.drawPath(arrowPath, outlinePaint)
        canvas.drawPath(arrowPath, fillPaint)

        // Precision cyan/amber pinpoint dot near the tip
        accentDotPaint.color = if (isDragLocked) palette.tertiary else palette.primary
        canvas.drawCircle(tipX + 4.2f * d, tipY + 9.2f * d, 2.0f * d, accentDotPaint)
    }

    private fun drawPrecisionRing(canvas: Canvas, cx: Float, cy: Float) {
        val outerR = (if (isDragLocked) 10.5f else 9f) * density
        val innerR = 3.2f * density

        // Outer shadow
        canvas.drawCircle(cx, cy + 1f * density, outerR + 1.5f * density, shadowPaint)

        // High-contrast dark ring + crisp white stroke
        outlinePaint.strokeWidth = 3.4f * density
        outlinePaint.color = palette.darkest
        canvas.drawCircle(cx, cy, outerR, outlinePaint)

        outlinePaint.strokeWidth = 1.8f * density
        outlinePaint.color = if (isDragLocked) palette.tertiary else palette.lightest
        canvas.drawCircle(cx, cy, outerR, outlinePaint)

        // Center hotspot dot
        accentDotPaint.color = if (isDragLocked) palette.tertiary else palette.primary
        canvas.drawCircle(cx, cy, innerR, accentDotPaint)

        // Restore default outline paint width for arrow mode
        outlinePaint.strokeWidth = 2.4f * density
        outlinePaint.color = palette.darkest
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        rippleAnimator?.cancel()
        rippleAnimator = null
    }
}
