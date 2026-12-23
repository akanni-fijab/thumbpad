package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ControlMode
import com.example.data.CursorStyle
import com.example.data.Handedness
import com.example.data.PreferencesManager
import com.example.data.TouchpadPreferences
import com.example.data.TouchpadSize
import com.example.injector.TouchInjectorClient
import com.example.service.TouchpadAccessibilityService
import com.example.service.TouchpadOverlayService
import com.example.service.TouchpadTelemetry
import com.example.service.TouchpadTileService
import com.example.util.PermissionHelper
import com.example.util.PermissionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ThumbPadTab {
    HUB,
    PLAYGROUND,
    SETTINGS,
}

data class PlaygroundFeedItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val enabled: Boolean,
)

data class PlaygroundState(
    val hitTargets: Set<Int> = emptySet(),
    val puckNormalizedX: Float = 0.24f,
    val puckNormalizedY: Float = 0.50f,
    val isInDropZone: Boolean = false,
    val successfulDrops: Int = 0,
    val feedItems: List<PlaygroundFeedItem> = defaultFeedItems(),
)

private fun defaultFeedItems(): List<PlaygroundFeedItem> = listOf(
    PlaygroundFeedItem("1", "Corner Reach Boost", "Accelerates long thumb flicks across tall displays", true),
    PlaygroundFeedItem("2", "Edge Clamp Guard", "Keeps pointer anchored cleanly inside viewport edges", true),
    PlaygroundFeedItem("3", "Double-Tap Drag Lock", "Tap once then hold to start scrolling instantly", true),
    PlaygroundFeedItem("4", "Bezel Rim Grip", "Long-press outer rim arc to slide pad to either side", true),
    PlaygroundFeedItem("5", "Micro Deadzone Filter", "Eliminates thumb tremor during precision clicks", true),
    PlaygroundFeedItem("6", "3-Second Idle Dim", "Fades pad smoothly out of the way when resting", true),
    PlaygroundFeedItem("7", "Dual-Contrast Outline", "High visibility on bright white or obsidian screens", false),
    PlaygroundFeedItem("8", "VSync Joystick Glide", "120Hz Choreographer velocity curve in Joystick mode", true),
)

class ThumbPadViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsManager = PreferencesManager.getInstance(application)

    val preferences: StateFlow<TouchpadPreferences> = prefsManager.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TouchpadPreferences(),
        )

    val isOverlayRunning: StateFlow<Boolean> = TouchpadOverlayService.isRunning
    val telemetry: StateFlow<TouchpadTelemetry> = TouchpadOverlayService.telemetry

    private val _permissionStatus = MutableStateFlow(PermissionHelper.snapshot(application))
    val permissionStatus: StateFlow<PermissionStatus> = _permissionStatus.asStateFlow()

    private val _selectedTab = MutableStateFlow(ThumbPadTab.HUB)
    val selectedTab: StateFlow<ThumbPadTab> = _selectedTab.asStateFlow()

    private val _tileStatusMessage = MutableStateFlow<String?>(null)
    val tileStatusMessage: StateFlow<String?> = _tileStatusMessage.asStateFlow()

    private val _setupWarningVisible = MutableStateFlow(false)
    val setupWarningVisible: StateFlow<Boolean> = _setupWarningVisible.asStateFlow()

    private val _playgroundState = MutableStateFlow(PlaygroundState())
    val playgroundState: StateFlow<PlaygroundState> = _playgroundState.asStateFlow()

    init {
        viewModelScope.launch {
            TouchpadAccessibilityService.isServiceConnected.collect {
                refreshPermissions()
            }
        }
        viewModelScope.launch {
            TouchInjectorClient.isPermissionGranted.collect {
                refreshPermissions()
            }
        }
        viewModelScope.launch {
            TouchInjectorClient.isConnected.collect {
                refreshPermissions()
            }
        }
    }

    fun refreshPermissions() {
        val status = PermissionHelper.snapshot(getApplication())
        _permissionStatus.value = status
        if (status.canStartOverlay) {
            _setupWarningVisible.value = false
        }
        TouchpadTileService.requestTileSync(getApplication())
    }

    fun selectTab(tab: ThumbPadTab) {
        _selectedTab.value = tab
    }

    fun showSetupWarning() {
        _setupWarningVisible.value = true
    }

    fun setTileStatusMessage(message: String) {
        _tileStatusMessage.value = message
    }

    fun toggleOverlay(enable: Boolean): Boolean {
        val app = getApplication<Application>()
        if (!enable) {
            TouchpadOverlayService.stop(app)
            return true
        }
        val status = PermissionHelper.snapshot(app)
        _permissionStatus.value = status
        if (!PermissionHelper.canStartNow(status)) {
            _setupWarningVisible.value = true
            return false
        }
        _setupWarningVisible.value = false
        TouchpadOverlayService.start(app)
        return true
    }

    fun toggleRepositionMode() {
        TouchpadOverlayService.toggleRepositionMode(getApplication())
    }

    fun recenterCursor() {
        TouchpadOverlayService.recenterCursor(getApplication())
    }

    fun previewIdleOpacity() {
        TouchpadOverlayService.previewIdleOpacity(getApplication())
    }

    fun setSensitivity(value: Float) {
        viewModelScope.launch {
            prefsManager.setSensitivity(value)
        }
    }

    fun setTouchpadSize(size: TouchpadSize) {
        viewModelScope.launch {
            prefsManager.setTouchpadSize(size)
        }
    }

    fun setIdleOpacity(opacity: Float) {
        viewModelScope.launch {
            prefsManager.setIdleOpacity(opacity)
        }
    }

    fun setControlMode(mode: ControlMode) {
        viewModelScope.launch {
            prefsManager.setControlMode(mode)
            TouchpadTileService.requestTileSync(getApplication())
        }
    }

    fun setHandedness(handedness: Handedness) {
        viewModelScope.launch {
            prefsManager.setHandedness(handedness)
        }
    }

    fun setCursorStyle(style: CursorStyle) {
        viewModelScope.launch {
            prefsManager.setCursorStyle(style)
        }
    }

    fun setHapticEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.setHapticEnabled(enabled)
        }
    }

    fun toggleReachTarget(index: Int) {
        _playgroundState.update { state ->
            val updated = if (index in state.hitTargets) {
                state.hitTargets - index
            } else {
                state.hitTargets + index
            }
            state.copy(hitTargets = updated)
        }
    }

    fun resetReachTargets() {
        _playgroundState.update { it.copy(hitTargets = emptySet()) }
    }

    fun updatePlaygroundPuck(nx: Float, ny: Float) {
        val clampedX = nx.coerceIn(0.10f, 0.90f)
        val clampedY = ny.coerceIn(0.18f, 0.82f)
        val distToZone = kotlin.math.hypot(clampedX - 0.78f, clampedY - 0.50f)
        val inside = distToZone < 0.16f
        _playgroundState.update { state ->
            val countBump = if (inside && !state.isInDropZone) 1 else 0
            state.copy(
                puckNormalizedX = clampedX,
                puckNormalizedY = clampedY,
                isInDropZone = inside,
                successfulDrops = state.successfulDrops + countBump,
            )
        }
    }

    fun toggleFeedItem(id: String) {
        _playgroundState.update { state ->
            state.copy(
                feedItems = state.feedItems.map { item ->
                    if (item.id == id) item.copy(enabled = !item.enabled) else item
                }
            )
        }
    }
}
