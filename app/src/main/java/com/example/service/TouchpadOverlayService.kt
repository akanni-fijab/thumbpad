package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.injector.TouchInjectorClient
import com.example.data.PreferencesManager
import com.example.data.TouchpadPreferences
import com.example.overlay.CursorView
import com.example.overlay.GestureState
import com.example.overlay.OverlayPalette
import com.example.overlay.TouchpadListener
import com.example.overlay.TouchpadView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TouchpadTelemetry(
    val cursorX: Int = 0,
    val cursorY: Int = 0,
    val gestureState: GestureState = GestureState.IDLE,
    val totalClicks: Int = 0,
    val totalDrags: Int = 0,
    val isRepositionMode: Boolean = false,
)

/**
 * Foreground Service managing the system-wide floating Virtual Touchpad and Precision Cursor
 * via WindowManager (TYPE_APPLICATION_OVERLAY).
 *
 * Performance & Edge-Case Architecture:
 * - CursorView lives inside a full-screen FLAG_NOT_TOUCHABLE overlay container so cursor movement
 *   uses hardware-accelerated RenderNode translationX/translationY at 60/120Hz with ZERO
 *   WindowManager.updateViewLayout() calls per frame.
 * - TouchpadView uses a compact circular WindowManager window so touches outside the pad pass
 *   directly to underlying apps.
 * - Before single-tap dispatch, if the cursor sits over the touchpad bounds, TouchpadView is
 *   temporarily marked FLAG_NOT_TOUCHABLE and restored in the gesture callback so dispatched taps
 *   never intercept themselves.
 * - Watches both Overlay and Accessibility permissions continuously and stops cleanly + resets the
 *   Quick Settings tile if either permission is revoked while active.
 */
class TouchpadOverlayService : Service(), TouchpadListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var windowManager: WindowManager
    private lateinit var prefsManager: PreferencesManager
    private lateinit var cursorContainer: FrameLayout
    private lateinit var cursorView: CursorView
    private lateinit var touchpadView: TouchpadView
    private lateinit var touchpadParams: WindowManager.LayoutParams

    private var viewsAttached = false
    private var screenWidth = 1080
    private var screenHeight = 2400
    private var cursorX = 540f
    private var cursorY = 820f
    private var currentPrefs = TouchpadPreferences()
    private var isDragDispatching = false
    private var density = 1f

    /** Which backend delivers touches to target apps (see TouchInjectorClient). */
    private enum class TouchBackend { REAL_TOUCH, ACCESSIBILITY }

    private var touchBackend = TouchBackend.ACCESSIBILITY
    private var realTouchDownTimeMs = 0L
    private var pendingTapUpJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        density = resources.displayMetrics.density
        windowManager = getSystemService(WindowManager::class.java)
        prefsManager = PreferencesManager.getInstance(applicationContext)

        TouchInjectorClient.init(this)
        TouchInjectorClient.onServiceDisconnected = {
            // Shizuku injector died mid-session: fall back or stop cleanly.
            if (touchBackend == TouchBackend.REAL_TOUCH) {
                if (TouchpadAccessibilityService.isServiceConnected.value) {
                    touchBackend = TouchBackend.ACCESSIBILITY
                } else {
                    stopSelf()
                }
            }
        }
        val shizukuReady = TouchInjectorClient.hasPermission()
        if (shizukuReady) TouchInjectorClient.ensureBound()
        val accessibilityReady = TouchpadAccessibilityService.isServiceConnected.value
        if (!Settings.canDrawOverlays(this) || (!shizukuReady && !accessibilityReady)) {
            stopSelf()
            return
        }
        // Prefer true finger-level injection when Shizuku is authorized.
        touchBackend = if (shizukuReady) TouchBackend.REAL_TOUCH else TouchBackend.ACCESSIBILITY

        startAsForeground()
        refreshScreenBounds(preserveCursorRatio = false)
        attachOverlayViews()

        _isRunning.value = true
        TouchpadTileService.requestTileSync(applicationContext)

        observePreferences()
        observePermissionRevocation()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_REPOSITION -> {
                if (viewsAttached) {
                    val next = !touchpadView.isRepositionMode
                    touchpadView.isRepositionMode = next
                    _telemetry.update { it.copy(isRepositionMode = next) }
                }
            }

            ACTION_RECENTER_CURSOR -> {
                if (viewsAttached) {
                    cursorX = screenWidth * 0.5f
                    cursorY = screenHeight * 0.36f
                    clampAndRenderCursor()
                    cursorView.triggerClickPulse()
                    touchpadView.wakeUpAndScheduleIdle()
                }
            }

            ACTION_PREVIEW_OPACITY -> {
                if (viewsAttached) {
                    touchpadView.wakeUpAndScheduleIdle()
                }
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!viewsAttached) return
        refreshScreenBounds(preserveCursorRatio = true)
        clampAndRenderCursor()
        positionTouchpadFromNormalized(currentPrefs.normalizedX, currentPrefs.normalizedY)
        applyOverlayPalette()
    }

    override fun onDestroy() {
        pendingTapUpJob?.cancel()
        pendingTapUpJob = null
        TouchInjectorClient.onServiceDisconnected = null

        if (isDragDispatching) {
            isDragDispatching = false
            if (touchBackend == TouchBackend.REAL_TOUCH) {
                TouchInjectorClient.injectSingle(
                    MotionEvent.ACTION_CANCEL,
                    cursorX,
                    cursorY,
                    realTouchDownTimeMs,
                    SystemClock.uptimeMillis(),
                )
            } else {
                TouchpadAccessibilityService.cancelDrag()
            }
        }

        serviceScope.cancel()

        if (viewsAttached) {
            touchpadView.listener = null
            touchpadView.resetAllTouchState(cancelled = false)
            runCatching { windowManager.removeViewImmediate(touchpadView) }
            runCatching { windowManager.removeViewImmediate(cursorContainer) }
            viewsAttached = false
        }

        _isRunning.value = false
        _telemetry.update { it.copy(gestureState = GestureState.IDLE, isRepositionMode = false) }
        TouchpadTileService.requestTileSync(applicationContext)

        super.onDestroy()
    }

    private fun startAsForeground() {
        createNotificationChannel()
        val notification = buildNotification()
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TouchpadOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val recenterIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, TouchpadOverlayService::class.java).setAction(ACTION_RECENTER_CURSOR),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_touchpad)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notification_action_recenter), recenterIntent)
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun attachOverlayViews() {
        // 1. Full-screen non-touchable cursor layer (zero updateViewLayout jank at 60/120Hz)
        cursorView = CursorView(this)
        cursorContainer = FrameLayout(this).apply {
            isClickable = false
            isFocusable = false
            addView(
                cursorView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.START,
                ),
            )
        }

        val cursorWindowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        // 2. Compact circular floating Touchpad window
        touchpadView = TouchpadView(this).apply {
            listener = this@TouchpadOverlayService
        }

        // Material You palette (dynamic on Android 12+, baseline below)
        val palette = OverlayPalette.fromContext(this)
        cursorView.palette = palette
        touchpadView.palette = palette
        val initialPadPx = (currentPrefs.touchpadSize.diameterDp * density).toInt()
        touchpadParams = WindowManager.LayoutParams(
            initialPadPx,
            initialPadPx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        windowManager.addView(touchpadView, touchpadParams)
        windowManager.addView(cursorContainer, cursorWindowParams)
        viewsAttached = true

        cursorX = screenWidth * 0.5f
        cursorY = screenHeight * 0.36f
        cursorContainer.post { clampAndRenderCursor() }
        positionTouchpadFromNormalized(currentPrefs.normalizedX, currentPrefs.normalizedY)
    }

    private fun observePreferences() {
        serviceScope.launch {
            prefsManager.preferencesFlow.collect { prefs ->
                applyPreferences(prefs)
            }
        }
    }

    private fun observePermissionRevocation() {
        // Watchdog 1: Stop if the active backend's service disconnects
        // (accessibility loss is harmless while running on Real Touch).
        serviceScope.launch {
            TouchpadAccessibilityService.isServiceConnected.collect { connected ->
                if (!connected && touchBackend == TouchBackend.ACCESSIBILITY) {
                    stopSelf()
                }
            }
        }

        // Watchdog 2: Periodically verify SYSTEM_ALERT_WINDOW wasn't revoked in system settings
        serviceScope.launch {
            while (isActive) {
                delay(2000L)
                if (!Settings.canDrawOverlays(this@TouchpadOverlayService)) {
                    stopSelf()
                    break
                }
            }
        }
    }

    private fun applyOverlayPalette() {
        if (!viewsAttached) return
        val palette = OverlayPalette.fromContext(this)
        cursorView.palette = palette
        touchpadView.palette = palette
    }

    private fun applyPreferences(prefs: TouchpadPreferences) {
        if (!viewsAttached) return
        // Refreshing here also picks up wallpaper/dynamic-color changes
        // whenever any setting is applied while the overlay is running.
        applyOverlayPalette()
        val sizeChanged = currentPrefs.touchpadSize != prefs.touchpadSize
        val posChanged = currentPrefs.normalizedX != prefs.normalizedX ||
            currentPrefs.normalizedY != prefs.normalizedY
        val modeChanged = currentPrefs.controlMode != prefs.controlMode

        currentPrefs = prefs

        touchpadView.controlMode = prefs.controlMode
        touchpadView.sensitivity = prefs.sensitivity
        touchpadView.idleOpacity = prefs.idleOpacity
        touchpadView.hapticEnabled = prefs.hapticEnabled
        touchpadView.diameterDp = prefs.touchpadSize.diameterDp
        cursorView.cursorStyle = prefs.cursorStyle

        if (sizeChanged) {
            val px = (prefs.touchpadSize.diameterDp * density).toInt()
            touchpadParams.width = px
            touchpadParams.height = px
            positionTouchpadFromNormalized(prefs.normalizedX, prefs.normalizedY)
        } else if (posChanged) {
            positionTouchpadFromNormalized(prefs.normalizedX, prefs.normalizedY)
        }

        if (modeChanged) {
            TouchpadTileService.requestTileSync(applicationContext)
        }
    }

    private fun refreshScreenBounds(preserveCursorRatio: Boolean) {
        val oldW = screenWidth
        val oldH = screenHeight

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            screenWidth = bounds.width().coerceAtLeast(1)
            screenHeight = bounds.height().coerceAtLeast(1)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay?.getRealMetrics(metrics)
            screenWidth = metrics.widthPixels.coerceAtLeast(1)
            screenHeight = metrics.heightPixels.coerceAtLeast(1)
        }

        if (preserveCursorRatio && oldW > 0 && oldH > 0) {
            cursorX = (cursorX / oldW) * screenWidth
            cursorY = (cursorY / oldH) * screenHeight
        }
    }

    private fun positionTouchpadFromNormalized(nx: Float, ny: Float) {
        if (!viewsAttached) return
        val padSize = touchpadParams.width.coerceAtLeast((currentPrefs.touchpadSize.diameterDp * density).toInt())
        val margin = (12f * density).toInt()
        val maxX = (screenWidth - padSize - margin).coerceAtLeast(margin)
        val maxY = (screenHeight - padSize - margin).coerceAtLeast(margin)

        touchpadParams.x = (nx * screenWidth - padSize / 2f).toInt().coerceIn(margin, maxX)
        touchpadParams.y = (ny * screenHeight - padSize / 2f).toInt().coerceIn(margin, maxY)
        runCatching { windowManager.updateViewLayout(touchpadView, touchpadParams) }
    }

    private fun clampAndRenderCursor() {
        cursorX = cursorX.coerceIn(0f, screenWidth.toFloat())
        cursorY = cursorY.coerceIn(0f, screenHeight.toFloat())

        val halfW = if (cursorView.width > 0) cursorView.width / 2f else 28f * density
        val halfH = if (cursorView.height > 0) cursorView.height / 2f else 28f * density
        cursorView.translationX = cursorX - halfW
        cursorView.translationY = cursorY - halfH

        _telemetry.update {
            it.copy(cursorX = cursorX.toInt(), cursorY = cursorY.toInt())
        }
    }

    private fun setTouchpadTemporarilyNonTouchable(nonTouchable: Boolean) {
        if (!viewsAttached) return
        val nextFlags = if (nonTouchable) {
            touchpadParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            touchpadParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        if (touchpadParams.flags != nextFlags) {
            touchpadParams.flags = nextFlags
            runCatching { windowManager.updateViewLayout(touchpadView, touchpadParams) }
        }
    }

    private fun isCursorOverTouchpad(): Boolean {
        val left = touchpadParams.x.toFloat()
        val top = touchpadParams.y.toFloat()
        val right = left + touchpadParams.width
        val bottom = top + touchpadParams.height
        return cursorX in left..right && cursorY in top..bottom
    }

    // --- TouchpadListener implementation ---

    override fun onCursorMove(dx: Float, dy: Float) {
        cursorX += dx
        cursorY += dy
        clampAndRenderCursor()

        if (isDragDispatching) {
            if (touchBackend == TouchBackend.REAL_TOUCH) {
                TouchInjectorClient.injectSingle(
                    MotionEvent.ACTION_MOVE,
                    cursorX,
                    cursorY,
                    realTouchDownTimeMs,
                    SystemClock.uptimeMillis(),
                )
            } else {
                TouchpadAccessibilityService.moveDrag(cursorX, cursorY)
            }
        }
    }

    override fun onTapClick() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        cursorView.triggerClickPulse()
        val cursorOverPad = isCursorOverTouchpad()

        if (touchBackend == TouchBackend.REAL_TOUCH) {
            val now = SystemClock.uptimeMillis()
            if (cursorOverPad) {
                // Prevent the synthetic tap from hitting our own pad window
                setTouchpadTemporarilyNonTouchable(true)
            }
            val injected = TouchInjectorClient.injectSingle(
                MotionEvent.ACTION_DOWN, cursorX, cursorY, now, now,
            )
            if (injected) {
                pendingTapUpJob?.cancel()
                pendingTapUpJob = serviceScope.launch {
                    delay(45L)
                    TouchInjectorClient.injectSingle(
                        MotionEvent.ACTION_UP,
                        cursorX,
                        cursorY,
                        now,
                        SystemClock.uptimeMillis(),
                    )
                    if (cursorOverPad) {
                        setTouchpadTemporarilyNonTouchable(false)
                    }
                }
                _telemetry.update { it.copy(totalClicks = it.totalClicks + 1) }
                return
            }
            if (cursorOverPad) {
                setTouchpadTemporarilyNonTouchable(false)
            }
            // Injection just failed: downgrade to accessibility if live.
            if (TouchpadAccessibilityService.isServiceConnected.value) {
                touchBackend = TouchBackend.ACCESSIBILITY
            } else {
                stopSelf()
                return
            }
        }

        if (!TouchpadAccessibilityService.isServiceConnected.value) {
            stopSelf()
            return
        }
        if (cursorOverPad) {
            // Prevent dispatched tap from hitting our own touchpad window
            setTouchpadTemporarilyNonTouchable(true)
        }

        val dispatched = TouchpadAccessibilityService.dispatchTap(
            x = cursorX,
            y = cursorY,
            onFinished = {
                if (cursorOverPad) {
                    setTouchpadTemporarilyNonTouchable(false)
                }
            },
        )
        if (!dispatched && cursorOverPad) {
            setTouchpadTemporarilyNonTouchable(false)
        }
        _telemetry.update { it.copy(totalClicks = it.totalClicks + 1) }
    }

    override fun onDragStart() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        if (isDragDispatching) return

        var started = false
        if (touchBackend == TouchBackend.REAL_TOUCH) {
            // A drag supersedes any synthetic tap still releasing.
            pendingTapUpJob?.cancel()
            pendingTapUpJob = null
            val now = SystemClock.uptimeMillis()
            started = TouchInjectorClient.injectSingle(
                MotionEvent.ACTION_DOWN, cursorX, cursorY, now, now,
            )
            if (started) {
                realTouchDownTimeMs = now
            } else if (TouchpadAccessibilityService.isServiceConnected.value) {
                touchBackend = TouchBackend.ACCESSIBILITY
            }
        }
        if (!started && touchBackend == TouchBackend.ACCESSIBILITY) {
            if (!TouchpadAccessibilityService.isServiceConnected.value) {
                stopSelf()
                return
            }
            started = TouchpadAccessibilityService.startDrag(cursorX, cursorY)
        }

        if (started) {
            isDragDispatching = true
            cursorView.isDragLocked = true
            cursorView.triggerClickPulse()
            _telemetry.update { it.copy(totalDrags = it.totalDrags + 1) }
        }
    }

    override fun onDragEnd() {
        if (!isDragDispatching) return
        isDragDispatching = false
        cursorView.isDragLocked = false
        if (touchBackend == TouchBackend.REAL_TOUCH) {
            TouchInjectorClient.injectSingle(
                MotionEvent.ACTION_UP,
                cursorX,
                cursorY,
                realTouchDownTimeMs,
                SystemClock.uptimeMillis(),
            )
        } else {
            TouchpadAccessibilityService.endDrag(cursorX, cursorY)
        }
    }

    override fun onDragCancel() {
        if (!isDragDispatching) return
        isDragDispatching = false
        cursorView.isDragLocked = false
        if (touchBackend == TouchBackend.REAL_TOUCH) {
            TouchInjectorClient.injectSingle(
                MotionEvent.ACTION_CANCEL,
                cursorX,
                cursorY,
                realTouchDownTimeMs,
                SystemClock.uptimeMillis(),
            )
        } else {
            TouchpadAccessibilityService.cancelDrag()
        }
    }

    override fun onPadDragged(deltaX: Float, deltaY: Float) {
        if (!viewsAttached) return
        val margin = (12f * density).toInt()
        val maxX = (screenWidth - touchpadParams.width - margin).coerceAtLeast(margin)
        val maxY = (screenHeight - touchpadParams.height - margin).coerceAtLeast(margin)

        touchpadParams.x = (touchpadParams.x + deltaX.toInt()).coerceIn(margin, maxX)
        touchpadParams.y = (touchpadParams.y + deltaY.toInt()).coerceIn(margin, maxY)
        runCatching { windowManager.updateViewLayout(touchpadView, touchpadParams) }
    }

    override fun onPadDragFinished() {
        if (!viewsAttached) return
        val centerX = touchpadParams.x + touchpadParams.width / 2f
        val centerY = touchpadParams.y + touchpadParams.height / 2f
        val nx = (centerX / screenWidth).coerceIn(0.08f, 0.92f)
        val ny = (centerY / screenHeight).coerceIn(0.14f, 0.90f)
        serviceScope.launch {
            prefsManager.setNormalizedPosition(nx, ny)
        }
    }

    override fun onInteractionStateChanged(state: GestureState) {
        _telemetry.update { it.copy(gestureState = state) }
    }

    companion object {
        private const val CHANNEL_ID = "thumbpad_overlay_channel"
        private const val NOTIFICATION_ID = 1042

        const val ACTION_START = "com.example.action.START_OVERLAY"
        const val ACTION_STOP = "com.example.action.STOP_OVERLAY"
        const val ACTION_TOGGLE_REPOSITION = "com.example.action.TOGGLE_REPOSITION"
        const val ACTION_RECENTER_CURSOR = "com.example.action.RECENTER_CURSOR"
        const val ACTION_PREVIEW_OPACITY = "com.example.action.PREVIEW_OPACITY"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _telemetry = MutableStateFlow(TouchpadTelemetry())
        val telemetry: StateFlow<TouchpadTelemetry> = _telemetry.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context.applicationContext, TouchpadOverlayService::class.java)
                .setAction(ACTION_START)
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun stop(context: Context) {
            context.applicationContext.stopService(
                Intent(context.applicationContext, TouchpadOverlayService::class.java)
            )
        }

        fun toggleRepositionMode(context: Context) {
            if (!_isRunning.value) return
            val intent = Intent(context.applicationContext, TouchpadOverlayService::class.java)
                .setAction(ACTION_TOGGLE_REPOSITION)
            context.applicationContext.startService(intent)
        }

        fun recenterCursor(context: Context) {
            if (!_isRunning.value) return
            val intent = Intent(context.applicationContext, TouchpadOverlayService::class.java)
                .setAction(ACTION_RECENTER_CURSOR)
            context.applicationContext.startService(intent)
        }

        fun previewIdleOpacity(context: Context) {
            if (!_isRunning.value) return
            val intent = Intent(context.applicationContext, TouchpadOverlayService::class.java)
                .setAction(ACTION_PREVIEW_OPACITY)
            context.applicationContext.startService(intent)
        }
    }
}
