package com.example

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.injector.TouchInjectorClient
import com.example.service.TouchpadTileService
import com.example.ui.ThumbPadApp
import com.example.ui.ThumbPadTab
import com.example.ui.ThumbPadViewModel
import com.example.ui.theme.ThumbPadTheme
import com.example.util.PermissionHelper

class MainActivity : ComponentActivity() {

    private val viewModel: ThumbPadViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        TouchInjectorClient.init(this)
        enableEdgeToEdge()

        setContent {
            ThumbPadTheme {
                ThumbPadApp(
                    viewModel = viewModel,
                    onRequestOverlayPermission = { openOverlaySettings() },
                    onRequestTouchPermission = { requestTouchPermission() },
                    onRequestAddTile = { requestAddQuickSettingsTile() },
                )
            }
        }

        handleLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(TouchpadTileService.EXTRA_NEEDS_SETUP, false) == true) {
            viewModel.selectTab(ThumbPadTab.HUB)
            viewModel.showSetupWarning()
        }
    }

    private fun openOverlaySettings() {
        runCatching {
            startActivity(PermissionHelper.overlaySettingsIntent(this))
        }
    }

    private fun openAccessibilitySettings() {
        runCatching {
            startActivity(PermissionHelper.accessibilitySettingsIntent())
        }
    }

    /**
     * Touch input can come from Shizuku (real-touch injection) or the
     * accessibility service. Prefer Shizuku when its binder is alive;
     * otherwise send the user to accessibility settings as the fallback.
     */
    private fun requestTouchPermission() {
        TouchInjectorClient.init(this)
        when {
            TouchInjectorClient.hasPermission() -> {
                TouchInjectorClient.ensureBound()
                viewModel.refreshPermissions()
            }
            TouchInjectorClient.isBinderAlive() -> {
                TouchInjectorClient.requestPermission()
                viewModel.refreshPermissions()
            }
            else -> openAccessibilitySettings()
        }
    }

    private fun requestAddQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = getSystemService(StatusBarManager::class.java)
            if (statusBarManager == null) {
                viewModel.setTileStatusMessage(getString(R.string.tile_status_manual))
                return
            }
            val componentName = ComponentName(this, TouchpadTileService::class.java)
            statusBarManager.requestAddTileService(
                componentName,
                getString(R.string.qs_tile_label),
                Icon.createWithResource(this, R.drawable.ic_qs_touchpad),
                mainExecutor,
            ) { resultCode ->
                val message = when (resultCode) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        getString(R.string.tile_status_added)

                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        getString(R.string.tile_status_already_added)

                    else ->
                        getString(R.string.tile_status_denied)
                }
                viewModel.setTileStatusMessage(message)
            }
        } else {
            viewModel.setTileStatusMessage(getString(R.string.tile_status_manual))
        }
    }
}
