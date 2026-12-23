package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.hypot

/**
 * AccessibilityService exposing a clean gesture-dispatch interface for:
 * - Single tap clicks at arbitrary screen coordinates (x, y)
 * - Long presses
 * - Continuous real-time drag/scroll gestures via API 26+ StrokeDescription.continueStroke()
 *   with a non-overlapping state-machine pump so consecutive strokes never cancel each other.
 */
class TouchpadAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    // Continuous drag state machine (API 26+)
    private var dragActive = false
    private var strokeInFlight = false
    private var pendingFinish = false
    private var currentStroke: GestureDescription.StrokeDescription? = null
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var lastDispatchedX = 0f
    private var lastDispatchedY = 0f
    private var targetX = 0f
    private var targetY = 0f

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isServiceConnected.value = true
        TouchpadTileService.requestTileSync(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Minimal event surface; gesture injection is driven directly by TouchpadOverlayService
    }

    override fun onInterrupt() {
        cancelContinuousDrag()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handleServiceRevoked()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        handleServiceRevoked()
        super.onDestroy()
    }

    private fun handleServiceRevoked() {
        cancelContinuousDrag()
        mainHandler.removeCallbacksAndMessages(null)
        instance = null
        _isServiceConnected.value = false
        // If overlay was running when Accessibility was revoked, stop it and reset QS tile
        TouchpadOverlayService.stop(applicationContext)
        TouchpadTileService.requestTileSync(applicationContext)
    }

    fun dispatchTap(
        x: Float,
        y: Float,
        onFinished: (() -> Unit)? = null,
    ) {
        val safeX = x.coerceAtLeast(0f)
        val safeY = y.coerceAtLeast(0f)
        val path = Path().apply {
            moveTo(safeX, safeY)
            lineTo(safeX + 0.5f, safeY + 0.5f)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, TAP_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        val accepted = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onFinished?.invoke()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onFinished?.invoke()
                }
            },
            mainHandler,
        )
        if (!accepted) {
            onFinished?.invoke()
        }
    }

    fun dispatchLongPress(
        x: Float,
        y: Float,
        durationMs: Long = 520L,
        onFinished: (() -> Unit)? = null,
    ) {
        val safeX = x.coerceAtLeast(0f)
        val safeY = y.coerceAtLeast(0f)
        val path = Path().apply {
            moveTo(safeX, safeY)
            lineTo(safeX + 0.5f, safeY + 0.5f)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val accepted = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    onFinished?.invoke()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    onFinished?.invoke()
                }
            },
            mainHandler,
        )
        if (!accepted) {
            onFinished?.invoke()
        }
    }

    fun startContinuousDrag(x: Float, y: Float) {
        val safeX = x.coerceAtLeast(0f)
        val safeY = y.coerceAtLeast(0f)
        dragStartX = safeX
        dragStartY = safeY
        lastDispatchedX = safeX
        lastDispatchedY = safeY
        targetX = safeX
        targetY = safeY
        dragActive = true
        pendingFinish = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            dispatchInitialHoldStroke(safeX, safeY)
        }
    }

    fun updateContinuousDrag(x: Float, y: Float) {
        if (!dragActive) return
        targetX = x.coerceAtLeast(0f)
        targetY = y.coerceAtLeast(0f)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !strokeInFlight) {
            pumpNextDragSegment()
        }
    }

    fun endContinuousDrag(x: Float, y: Float) {
        if (!dragActive) return
        targetX = x.coerceAtLeast(0f)
        targetY = y.coerceAtLeast(0f)
        pendingFinish = true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!strokeInFlight) {
                pumpFinalLiftStroke()
            }
        } else {
            // API 24-25 fallback: dispatch single complete swipe stroke on release
            dragActive = false
            pendingFinish = false
            val path = Path().apply {
                moveTo(dragStartX, dragStartY)
                lineTo(targetX, targetY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 260L)
            dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, mainHandler)
        }
    }

    fun cancelContinuousDrag() {
        if (!dragActive && currentStroke == null) return
        pendingFinish = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!strokeInFlight && currentStroke != null) {
                pumpFinalLiftStroke()
            } else if (!strokeInFlight) {
                resetDragState()
            }
        } else {
            resetDragState()
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun dispatchInitialHoldStroke(x: Float, y: Float) {
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x + 0.25f, y + 0.25f)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, SEGMENT_DURATION_MS, true)
        currentStroke = stroke
        strokeInFlight = true
        val accepted = dispatchGesture(
            GestureDescription.Builder().addStroke(stroke).build(),
            continuousCallback,
            mainHandler,
        )
        if (!accepted) {
            resetDragState()
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun pumpNextDragSegment() {
        val prev = currentStroke ?: return
        val dist = hypot(targetX - lastDispatchedX, targetY - lastDispatchedY)
        if (dist < MIN_SEGMENT_DELTA_PX) {
            return
        }
        val fromX = lastDispatchedX
        val fromY = lastDispatchedY
        val toX = targetX
        val toY = targetY
        lastDispatchedX = toX
        lastDispatchedY = toY

        val path = Path().apply {
            moveTo(fromX, fromY)
            lineTo(toX, toY)
        }
        val next = prev.continueStroke(path, 0L, SEGMENT_DURATION_MS, true)
        currentStroke = next
        strokeInFlight = true
        val accepted = dispatchGesture(
            GestureDescription.Builder().addStroke(next).build(),
            continuousCallback,
            mainHandler,
        )
        if (!accepted) {
            resetDragState()
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun pumpFinalLiftStroke() {
        val prev = currentStroke
        if (prev == null) {
            resetDragState()
            return
        }
        val path = Path().apply {
            moveTo(lastDispatchedX, lastDispatchedY)
            lineTo(targetX, targetY)
        }
        val finalStroke = prev.continueStroke(path, 0L, SEGMENT_DURATION_MS, false)
        currentStroke = null
        strokeInFlight = true
        dragActive = false
        pendingFinish = false

        dispatchGesture(
            GestureDescription.Builder().addStroke(finalStroke).build(),
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    strokeInFlight = false
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    strokeInFlight = false
                }
            },
            mainHandler,
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private val continuousCallback = object : GestureResultCallback() {
        override fun onCompleted(gestureDescription: GestureDescription?) {
            strokeInFlight = false
            if (pendingFinish) {
                pumpFinalLiftStroke()
            } else if (dragActive) {
                pumpNextDragSegment()
            }
        }

        override fun onCancelled(gestureDescription: GestureDescription?) {
            resetDragState()
        }
    }

    private fun resetDragState() {
        dragActive = false
        strokeInFlight = false
        pendingFinish = false
        currentStroke = null
    }

    companion object {
        private const val TAP_DURATION_MS = 38L
        private const val SEGMENT_DURATION_MS = 18L
        private const val MIN_SEGMENT_DELTA_PX = 1.5f

        @Volatile
        var instance: TouchpadAccessibilityService? = null
            private set

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

        fun dispatchTap(x: Float, y: Float, onFinished: (() -> Unit)? = null): Boolean {
            val svc = instance ?: return false
            svc.dispatchTap(x, y, onFinished)
            return true
        }

        fun startDrag(x: Float, y: Float): Boolean {
            val svc = instance ?: return false
            svc.startContinuousDrag(x, y)
            return true
        }

        fun moveDrag(x: Float, y: Float) {
            instance?.updateContinuousDrag(x, y)
        }

        fun endDrag(x: Float, y: Float) {
            instance?.endContinuousDrag(x, y)
        }

        fun cancelDrag() {
            instance?.cancelContinuousDrag()
        }
    }
}
