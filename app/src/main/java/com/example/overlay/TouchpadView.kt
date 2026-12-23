package com.example.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.OvershootInterpolator
import com.example.data.ControlMode
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max

interface TouchpadListener {
    fun onCursorMove(dx: Float, dy: Float)
    fun onTapClick()
    fun onDragStart()
    fun onDragEnd()
    fun onDragCancel()
    fun onPadDragged(deltaX: Float, deltaY: Float)
    fun onPadDragFinished()
    fun onInteractionStateChanged(state: GestureState)
}

enum class GestureState {
    IDLE,
    MOVING,
    CLICKING,
    DRAGGING,
    REPOSITIONING,
}

/**
 * Translucent circular one-handed virtual touchpad supporting:
 * - Trackpad mode (relative delta with velocity acceleration)
 * - Joystick mode (Choreographer-driven 60/120Hz continuous velocity)
 * - Single tap to click
 * - Long-press or double-tap-and-hold drag/scroll lock
 * - Rim hold or toggleable Reposition Mode to move the touchpad to either corner
 * - Automatic 3-second idle fade
 */
class TouchpadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat() * 0.85f
    private val deadzonePx = 1.6f * density
    private val mainHandler = Handler(Looper.getMainLooper())

    var listener: TouchpadListener? = null

    /** Material You palette supplied by the overlay service. */
    var palette: OverlayPalette = OverlayPalette.Default
        set(value) {
            field = value
            updateBackgroundShader()
            invalidate()
        }

    var controlMode: ControlMode = ControlMode.TRACKPAD
        set(value) {
            field = value
            if (value == ControlMode.TRACKPAD) stopJoystickLoop()
            invalidate()
        }

    var sensitivity: Float = 1.6f
    var idleOpacity: Float = 0.34f
        set(value) {
            field = value.coerceIn(0.15f, 0.85f)
            if (!isPointerActive) {
                animateAlphaTo(field, 180L)
            }
        }

    var hapticEnabled: Boolean = true

    var isRepositionMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                wakeUpAndScheduleIdle()
                invalidate()
            }
        }

    var diameterDp: Int = 140
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    // Visual puck state (relative to center)
    private var puckOffsetX = 0f
    private var puckOffsetY = 0f
    private var puckSnapAnimator: ValueAnimator? = null
    private var alphaAnimator: ValueAnimator? = null

    // Touch gesture state
    private var isPointerActive = false
    private var isDragLocked = false
    private var isRimRepositioning = false
    private var downTimeMs = 0L
    private var lastTapUpTimeMs = 0L
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var lastMoveTimeMs = 0L
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var totalTravelPx = 0f

    // Trackpad fine-movement accumulator: sub-threshold deltas are summed
    // across events until they are worth dispatching, instead of being
    // discarded event-by-event (which made slow precise drags vanish).
    private var pendingDxPx = 0f
    private var pendingDyPx = 0f
    private var pendingSinceMs = 0L

    // Exponentially smoothed puck position used by joystick mode so finger
    // jitter near the centre is not amplified into cursor jitter.
    private var smoothedPuckX = 0f
    private var smoothedPuckY = 0f

    // Joystick Choreographer loop state
    private var isJoystickRunning = false
    private var lastFrameNanos = 0L

    private val rimArcRect = RectF()

    // Paints
    private val bgFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * density
        color = Color.parseColor("#38E8F5")
    }

    private val repositionDashEffect = DashPathEffect(floatArrayOf(8f * density, 5f * density), 0f)

    private val innerGuidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.0f * density
        color = Color.argb(64, 56, 232, 245)
    }

    private val gripArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.0f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(145, 226, 244, 255)
    }

    private val vectorLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(140, 56, 232, 245)
    }

    private val puckFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(210, 56, 232, 245)
    }

    private val puckRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
        color = Color.WHITE
    }

    private val idleFadeRunnable = Runnable {
        if (!isPointerActive && !isRepositionMode) {
            animateAlphaTo(idleOpacity, 340L)
        }
    }

    private val holdDragLockRunnable = Runnable {
        if (isPointerActive && !isDragLocked && !isRepositionMode && !isRimRepositioning) {
            if (totalTravelPx < touchSlopPx * 1.4f) {
                engageDragLock()
            }
        }
    }

    private val rimHoldRepositionRunnable = Runnable {
        if (isPointerActive && !isDragLocked && !isRepositionMode) {
            if (totalTravelPx < touchSlopPx * 1.6f) {
                isRimRepositioning = true
                fireHaptic(HapticFeedbackConstants.LONG_PRESS)
                listener?.onInteractionStateChanged(GestureState.REPOSITIONING)
                invalidate()
            }
        }
    }

    private val joystickFrameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isJoystickRunning || !isPointerActive) return

            if (lastFrameNanos != 0L) {
                val dtSec = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                // Smooth the puck (frame-rate independent exponential blend)
                // so jitter near the centre does not become cursor jitter.
                val smoothing = 1f - exp(-dtSec * 18f)
                smoothedPuckX += (puckOffsetX - smoothedPuckX) * smoothing
                smoothedPuckY += (puckOffsetY - smoothedPuckY) * smoothing
                val maxR = maxPuckTravelRadius()
                val mag = hypot(smoothedPuckX, smoothedPuckY)
                if (mag > deadzonePx && maxR > deadzonePx) {
                    val norm = ((mag - deadzonePx) / (maxR - deadzonePx)).coerceIn(0f, 1f)
                    val speedFactor = MovementCurve.joystickSpeedFactor(norm)
                    val maxSpeedPxPerSec = 980f * sensitivity
                    val dist = maxSpeedPxPerSec * speedFactor * dtSec
                    val dx = (smoothedPuckX / mag) * dist
                    val dy = (smoothedPuckY / mag) * dist
                    listener?.onCursorMove(dx, dy)
                }
            }
            lastFrameNanos = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    init {
        isClickable = true
        isFocusable = false
        contentDescription = "Floating virtual touchpad"
        scheduleIdleFade()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val sizePx = (diameterDp * density).toInt()
        setMeasuredDimension(sizePx, sizePx)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateBackgroundShader()
    }

    private fun updateBackgroundShader() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) / 2f
        if (r > 0f) {
            bgFillPaint.shader = RadialGradient(
                cx,
                cy - r * 0.25f,
                r * 1.15f,
                palette.padGradientColors,
                floatArrayOf(0f, 0.65f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
    }

    fun wakeUpAndScheduleIdle() {
        mainHandler.removeCallbacks(idleFadeRunnable)
        animateAlphaTo(1f, 110L)
        if (!isPointerActive && !isRepositionMode) {
            scheduleIdleFade()
        }
    }

    private fun scheduleIdleFade() {
        mainHandler.removeCallbacks(idleFadeRunnable)
        mainHandler.postDelayed(idleFadeRunnable, IDLE_FADE_DELAY_MS)
    }

    private fun animateAlphaTo(target: Float, durationMs: Long) {
        alphaAnimator?.cancel()
        if (alpha == target) return
        alphaAnimator = ValueAnimator.ofFloat(alpha, target).apply {
            duration = durationMs
            addUpdateListener { alpha = it.animatedValue as Float }
            start()
        }
    }

    private fun maxPuckTravelRadius(): Float {
        val padRadius = minOf(width, height) / 2f
        val puckRadius = padRadius * 0.24f
        return (padRadius - puckRadius - 8f * density).coerceAtLeast(12f * density)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cx = width / 2f
        val cy = height / 2f
        val padRadius = minOf(width, height) / 2f

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val distFromCenter = hypot(event.x - cx, event.y - cy)
                if (distFromCenter > padRadius) {
                    // Let touches outside the circular pad pass through to underlying Compose UI
                    return false
                }

                parent?.requestDisallowInterceptTouchEvent(true)
                puckSnapAnimator?.cancel()
                mainHandler.removeCallbacks(idleFadeRunnable)
                mainHandler.removeCallbacks(holdDragLockRunnable)
                mainHandler.removeCallbacks(rimHoldRepositionRunnable)

                animateAlphaTo(1f, 90L)
                isPointerActive = true
                isDragLocked = false
                isRimRepositioning = false
                downTimeMs = event.eventTime
                lastMoveTimeMs = event.eventTime
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                lastRawX = event.rawX
                lastRawY = event.rawY
                totalTravelPx = 0f
                pendingDxPx = 0f
                pendingDyPx = 0f
                pendingSinceMs = downTimeMs

                if (isRepositionMode) {
                    listener?.onInteractionStateChanged(GestureState.REPOSITIONING)
                    invalidate()
                    return true
                }

                // Update puck position toward thumb
                updatePuckPosition(event.x - cx, event.y - cy)

                val isOnOuterRim = distFromCenter > padRadius * 0.78f
                val isDoubleTapHold = (downTimeMs - lastTapUpTimeMs) in 1L..DOUBLE_TAP_WINDOW_MS

                if (isDoubleTapHold && !isOnOuterRim) {
                    // Instant drag/scroll lock on double-tap-and-hold
                    engageDragLock()
                } else if (isOnOuterRim) {
                    mainHandler.postDelayed(rimHoldRepositionRunnable, RIM_HOLD_MS)
                    listener?.onInteractionStateChanged(GestureState.MOVING)
                } else {
                    mainHandler.postDelayed(holdDragLockRunnable, HOLD_DRAG_LOCK_MS)
                    listener?.onInteractionStateChanged(GestureState.MOVING)
                }

                if (controlMode == ControlMode.JOYSTICK) {
                    startJoystickLoop()
                }

                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isPointerActive) return false

                val rawDx = event.rawX - lastRawX
                val rawDy = event.rawY - lastRawY
                lastRawX = event.rawX
                lastRawY = event.rawY

                if (isRepositionMode || isRimRepositioning) {
                    listener?.onPadDragged(rawDx, rawDy)
                    return true
                }

                val dx = event.x - lastX
                val dy = event.y - lastY
                lastX = event.x
                lastY = event.y
                lastMoveTimeMs = event.eventTime

                val stepDist = hypot(dx, dy)
                totalTravelPx += stepDist

                if (totalTravelPx > touchSlopPx * 1.4f) {
                    mainHandler.removeCallbacks(holdDragLockRunnable)
                    mainHandler.removeCallbacks(rimHoldRepositionRunnable)
                }

                updatePuckPosition(event.x - cx, event.y - cy)

                if (controlMode == ControlMode.TRACKPAD) {
                    // Accumulate sub-threshold movement instead of dropping
                    // it: slow fine drags arrive as many tiny events which
                    // must sum up (the old per-event deadzone discarded
                    // them, and lastX/lastY advanced anyway, losing them).
                    pendingDxPx += dx
                    pendingDyPx += dy
                    val pendingDistPx = hypot(pendingDxPx, pendingDyPx)
                    if (pendingDistPx >= 0.6f * density) {
                        val pendingMs = (event.eventTime - pendingSinceMs).coerceAtLeast(1L)
                        val speedDpPerMs = (pendingDistPx / density) / pendingMs.toFloat()
                        val gain = MovementCurve.trackpadGain(speedDpPerMs, sensitivity)
                        listener?.onCursorMove(pendingDxPx * gain, pendingDyPx * gain)
                        pendingDxPx = 0f
                        pendingDyPx = 0f
                        pendingSinceMs = event.eventTime
                    }
                }

                invalidate()
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (!isPointerActive) return false
                mainHandler.removeCallbacks(holdDragLockRunnable)
                mainHandler.removeCallbacks(rimHoldRepositionRunnable)
                stopJoystickLoop()

                val durationMs = event.eventTime - downTimeMs
                val wasRepositioning = isRepositionMode || isRimRepositioning
                val wasDragLocked = isDragLocked

                isPointerActive = false
                isDragLocked = false
                isRimRepositioning = false
                pendingDxPx = 0f
                pendingDyPx = 0f

                when {
                    wasRepositioning -> {
                        listener?.onPadDragFinished()
                        listener?.onInteractionStateChanged(GestureState.IDLE)
                    }

                    wasDragLocked -> {
                        listener?.onDragEnd()
                        fireHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        listener?.onInteractionStateChanged(GestureState.IDLE)
                    }

                    durationMs < TAP_TIMEOUT_MS && totalTravelPx < touchSlopPx * 1.3f -> {
                        lastTapUpTimeMs = event.eventTime
                        fireHaptic(HapticFeedbackConstants.CLOCK_TICK)
                        listener?.onInteractionStateChanged(GestureState.CLICKING)
                        listener?.onTapClick()
                        mainHandler.postDelayed({
                            if (!isPointerActive) {
                                listener?.onInteractionStateChanged(GestureState.IDLE)
                            }
                        }, 160L)
                    }

                    else -> {
                        listener?.onInteractionStateChanged(GestureState.IDLE)
                    }
                }

                snapPuckToCenter()
                scheduleIdleFade()
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                resetAllTouchState(cancelled = true)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun engageDragLock() {
        pendingDxPx = 0f
        pendingDyPx = 0f
        isDragLocked = true
        fireHaptic(HapticFeedbackConstants.LONG_PRESS)
        listener?.onDragStart()
        listener?.onInteractionStateChanged(GestureState.DRAGGING)
        invalidate()
    }

    private fun updatePuckPosition(dxFromCenter: Float, dyFromCenter: Float) {
        val maxR = maxPuckTravelRadius()
        val dist = hypot(dxFromCenter, dyFromCenter)
        if (dist <= maxR) {
            puckOffsetX = dxFromCenter
            puckOffsetY = dyFromCenter
        } else if (dist > 0f) {
            val scale = maxR / dist
            puckOffsetX = dxFromCenter * scale
            puckOffsetY = dyFromCenter * scale
        }
    }

    private fun snapPuckToCenter() {
        val startX = puckOffsetX
        val startY = puckOffsetY
        if (hypot(startX, startY) < 0.5f) {
            puckOffsetX = 0f
            puckOffsetY = 0f
            return
        }
        puckSnapAnimator?.cancel()
        puckSnapAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 210L
            interpolator = OvershootInterpolator(1.3f)
            addUpdateListener {
                val frac = it.animatedValue as Float
                puckOffsetX = startX * frac
                puckOffsetY = startY * frac
                invalidate()
            }
            start()
        }
    }

    private fun startJoystickLoop() {
        if (!isJoystickRunning) {
            isJoystickRunning = true
            smoothedPuckX = 0f
            smoothedPuckY = 0f
            lastFrameNanos = 0L
            Choreographer.getInstance().postFrameCallback(joystickFrameCallback)
        }
    }

    private fun stopJoystickLoop() {
        if (isJoystickRunning) {
            isJoystickRunning = false
            lastFrameNanos = 0L
            Choreographer.getInstance().removeFrameCallback(joystickFrameCallback)
        }
    }

    fun resetAllTouchState(cancelled: Boolean) {
        mainHandler.removeCallbacks(holdDragLockRunnable)
        mainHandler.removeCallbacks(rimHoldRepositionRunnable)
        stopJoystickLoop()

        val wasDragLocked = isDragLocked
        val wasRepositioning = isRimRepositioning

        isPointerActive = false
        isDragLocked = false
        isRimRepositioning = false
        pendingDxPx = 0f
        pendingDyPx = 0f

        if (cancelled && wasDragLocked) {
            listener?.onDragCancel()
        } else if (wasRepositioning) {
            listener?.onPadDragFinished()
        }
        listener?.onInteractionStateChanged(GestureState.IDLE)
        snapPuckToCenter()
        scheduleIdleFade()
        invalidate()
    }

    private fun fireHaptic(constant: Int) {
        if (hapticEnabled) {
            performHapticFeedback(constant)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val padRadius = (minOf(width, height) / 2f) - (2.5f * density)
        if (padRadius <= 0f) return

        // 1. Frosted translucent slate disc
        canvas.drawCircle(cx, cy, padRadius, bgFillPaint)

        // 2. Subtle concentric guide ring + cardinal precision ticks
        val innerRingR = padRadius * 0.56f
        innerGuidePaint.color = when {
            isDragLocked -> withAlpha(palette.tertiary, 95)
            isRepositionMode || isRimRepositioning -> withAlpha(palette.secondary, 95)
            else -> withAlpha(palette.primary, 62)
        }
        canvas.drawCircle(cx, cy, innerRingR, innerGuidePaint)

        val tickInner = padRadius - 7.5f * density
        val tickOuter = padRadius - 2.5f * density
        canvas.drawLine(cx, cy - tickOuter, cx, cy - tickInner, innerGuidePaint)
        canvas.drawLine(cx, cy + tickInner, cx, cy + tickOuter, innerGuidePaint)
        canvas.drawLine(cx - tickOuter, cy, cx - tickInner, cy, innerGuidePaint)
        canvas.drawLine(cx + tickInner, cy, cx + tickOuter, cy, innerGuidePaint)

        // 3. Crisp outer bezel ring
        when {
            isDragLocked -> {
                outerRingPaint.color = palette.tertiary
                outerRingPaint.strokeWidth = 2.8f * density
                outerRingPaint.pathEffect = null
            }

            isRepositionMode || isRimRepositioning -> {
                outerRingPaint.color = palette.secondary
                outerRingPaint.strokeWidth = 2.6f * density
                outerRingPaint.pathEffect = repositionDashEffect
            }

            isPointerActive -> {
                outerRingPaint.color = palette.primary
                outerRingPaint.strokeWidth = 2.4f * density
                outerRingPaint.pathEffect = null
            }

            else -> {
                outerRingPaint.color = withAlpha(palette.primary, 185)
                outerRingPaint.strokeWidth = 1.6f * density
                outerRingPaint.pathEffect = null
            }
        }
        canvas.drawCircle(cx, cy, padRadius, outerRingPaint)

        // 4. Subtle top grip arc indicating bezel hold-to-move
        val arcInset = 5.5f * density
        rimArcRect.set(
            cx - padRadius + arcInset,
            cy - padRadius + arcInset,
            cx + padRadius - arcInset,
            cy + padRadius - arcInset,
        )
        gripArcPaint.color = if (isRepositionMode || isRimRepositioning) {
            withAlpha(palette.secondary, 220)
        } else {
            withAlpha(palette.lightest, 115)
        }
        canvas.drawArc(rimArcRect, -116f, 52f, false, gripArcPaint)

        // 5. Joystick directional tether line when puck is deflected
        val puckX = cx + puckOffsetX
        val puckY = cy + puckOffsetY
        if (controlMode == ControlMode.JOYSTICK && hypot(puckOffsetX, puckOffsetY) > 3f * density) {
            vectorLinePaint.color = if (isDragLocked) {
                withAlpha(palette.tertiary, 165)
            } else {
                withAlpha(palette.primary, 145)
            }
            canvas.drawLine(cx, cy, puckX, puckY, vectorLinePaint)
        }

        // 6. Thumb-tracking inner puck (or 4-way crosshair in Reposition Mode)
        if (isRepositionMode || isRimRepositioning) {
            val cross = 13f * density
            puckRingPaint.color = palette.lightest
            puckRingPaint.strokeWidth = 2.4f * density
            canvas.drawLine(cx - cross, cy, cx + cross, cy, puckRingPaint)
            canvas.drawLine(cx, cy - cross, cx, cy + cross, puckRingPaint)
            canvas.drawCircle(cx, cy, 5f * density, puckRingPaint)
        } else {
            val puckR = padRadius * (if (isPointerActive) 0.25f else 0.21f)
            puckFillPaint.color = when {
                isDragLocked -> withAlpha(palette.tertiary, 230)
                isPointerActive -> withAlpha(palette.primary, 230)
                else -> withAlpha(palette.primary, 155)
            }
            puckRingPaint.color = palette.lightest
            puckRingPaint.strokeWidth = 1.8f * density
            canvas.drawCircle(puckX, puckY, puckR, puckFillPaint)
            canvas.drawCircle(puckX, puckY, puckR, puckRingPaint)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        mainHandler.removeCallbacksAndMessages(null)
        stopJoystickLoop()
        puckSnapAnimator?.cancel()
        alphaAnimator?.cancel()
    }

    companion object {
        private const val IDLE_FADE_DELAY_MS = 3000L
        private const val TAP_TIMEOUT_MS = 230L
        private const val HOLD_DRAG_LOCK_MS = 320L
        private const val RIM_HOLD_MS = 320L
        private const val DOUBLE_TAP_WINDOW_MS = 280L
    }
}
