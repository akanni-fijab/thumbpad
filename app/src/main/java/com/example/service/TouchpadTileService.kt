package com.example.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.R
import com.example.injector.TouchInjectorClient
import com.example.data.ControlMode
import com.example.data.PreferencesManager
import com.example.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick Settings Tile toggling the system-wide floating Virtual Touchpad overlay.
 * - Syncs STATE_ACTIVE / STATE_INACTIVE with TouchpadOverlayService.isRunning.
 * - If Overlay or Accessibility permissions are missing on tap, launches MainActivity setup
 *   using startActivityAndCollapse().
 */
class TouchpadTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        TouchInjectorClient.init(this)
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTileVisualState()
    }

    override fun onClick() {
        super.onClick()
        val isCurrentlyRunning = TouchpadOverlayService.isRunning.value
        if (isCurrentlyRunning) {
            TouchpadOverlayService.stop(applicationContext)
            applyTileVisualState(
                active = false,
                permissionsReady = true,
                mode = ControlMode.TRACKPAD,
            )
            return
        }

        val status = PermissionHelper.snapshot(applicationContext)
        if (!PermissionHelper.canStartNow(status)) {
            applyTileVisualState(
                active = false,
                permissionsReady = false,
                mode = ControlMode.TRACKPAD,
            )
            launchSetupActivity()
            return
        }

        TouchpadOverlayService.start(applicationContext)
        serviceScope.launch {
            val mode = PreferencesManager.getInstance(applicationContext).currentPreferences().controlMode
            applyTileVisualState(
                active = true,
                permissionsReady = true,
                mode = mode,
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private fun syncTileVisualState() {
        val active = TouchpadOverlayService.isRunning.value
        val status = PermissionHelper.snapshot(applicationContext)
        val ready = PermissionHelper.canStartNow(status)
        serviceScope.launch {
            val mode = PreferencesManager.getInstance(applicationContext).currentPreferences().controlMode
            applyTileVisualState(active = active, permissionsReady = ready, mode = mode)
        }
    }

    private fun applyTileVisualState(
        active: Boolean,
        permissionsReady: Boolean,
        mode: ControlMode,
    ) {
        val tile = qsTile ?: return
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.qs_tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                active && mode == ControlMode.TRACKPAD -> getString(R.string.qs_tile_subtitle_trackpad)
                active && mode == ControlMode.JOYSTICK -> getString(R.string.qs_tile_subtitle_joystick)
                !permissionsReady -> getString(R.string.qs_tile_subtitle_setup)
                else -> getString(R.string.qs_tile_subtitle_off)
            }
        }
        tile.updateTile()
    }

    private fun launchSetupActivity() {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_NEEDS_SETUP, true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                applicationContext,
                REQUEST_CODE_SETUP,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        const val EXTRA_NEEDS_SETUP = "extra_needs_setup"
        private const val REQUEST_CODE_SETUP = 4202

        fun requestTileSync(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, TouchpadTileService::class.java),
                )
            }
        }
    }
}
