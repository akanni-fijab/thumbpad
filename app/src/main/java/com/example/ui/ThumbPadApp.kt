package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R

private data class NavDestination(
    val tab: ThumbPadTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

private val navDestinations = listOf(
    NavDestination(
        tab = ThumbPadTab.HUB,
        labelRes = R.string.nav_hub,
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        tag = "nav_tab_hub",
    ),
    NavDestination(
        tab = ThumbPadTab.PLAYGROUND,
        labelRes = R.string.nav_playground,
        selectedIcon = Icons.Filled.Gamepad,
        unselectedIcon = Icons.Outlined.Gamepad,
        tag = "nav_tab_playground",
    ),
    NavDestination(
        tab = ThumbPadTab.SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        tag = "nav_tab_settings",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThumbPadApp(
    viewModel: ThumbPadViewModel,
    onRequestOverlayPermission: () -> Unit,
    onRequestTouchPermission: () -> Unit,
    onRequestAddTile: () -> Unit,
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isOverlayRunning by viewModel.isOverlayRunning.collectAsStateWithLifecycle()
    val permissionStatus by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val setupWarningVisible by viewModel.setupWarningVisible.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val tileStatusMessage by viewModel.tileStatusMessage.collectAsStateWithLifecycle()
    val playgroundState by viewModel.playgroundState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    BackHandler(enabled = selectedTab != ThumbPadTab.HUB) {
        viewModel.selectTab(ThumbPadTab.HUB)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        val titleText = when (selectedTab) {
                            ThumbPadTab.HUB -> stringResource(R.string.app_name)
                            ThumbPadTab.PLAYGROUND -> stringResource(R.string.playground_title)
                            ThumbPadTab.SETTINGS -> stringResource(R.string.settings_title)
                        }
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    FloatingNavBar(
                        selectedTab = selectedTab,
                        onSelectTab = viewModel::selectTab,
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        navDestinations.forEach { dest ->
                            val isSelected = selectedTab == dest.tab
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.tag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        ThumbPadTab.HUB -> DashboardScreen(
                            preferences = preferences,
                            isOverlayRunning = isOverlayRunning,
                            permissionStatus = permissionStatus,
                            setupWarningVisible = setupWarningVisible,
                            telemetry = telemetry,
                            tileStatusMessage = tileStatusMessage,
                            onToggleOverlay = { enable ->
                                val started = viewModel.toggleOverlay(enable)
                                if (enable && !started) {
                                    if (!permissionStatus.hasOverlayPermission) {
                                        onRequestOverlayPermission()
                                    } else if (!permissionStatus.hasTouchInput) {
                                        onRequestTouchPermission()
                                    }
                                }
                            },
                            onToggleRepositionMode = viewModel::toggleRepositionMode,
                            onRecenterCursor = viewModel::recenterCursor,
                            onRequestOverlayPermission = onRequestOverlayPermission,
                            onRequestTouchPermission = onRequestTouchPermission,
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onRequestAddTile = onRequestAddTile,
                            onSelectMode = viewModel::setControlMode,
                            onSelectHandedness = viewModel::setHandedness,
                            onOpenPlayground = { viewModel.selectTab(ThumbPadTab.PLAYGROUND) },
                        )

                        ThumbPadTab.PLAYGROUND -> PlaygroundScreen(
                            state = playgroundState,
                            onToggleTarget = viewModel::toggleReachTarget,
                            onResetTargets = viewModel::resetReachTargets,
                            onMovePuck = viewModel::updatePlaygroundPuck,
                            onToggleFeedItem = viewModel::toggleFeedItem,
                        )

                        ThumbPadTab.SETTINGS -> SettingsScreen(
                            preferences = preferences,
                            permissionStatus = permissionStatus,
                            isOverlayRunning = isOverlayRunning,
                            isRepositionMode = telemetry.isRepositionMode,
                            onRequestTouchPermission = onRequestTouchPermission,
                            onSelectMode = viewModel::setControlMode,
                            onSensitivityChange = viewModel::setSensitivity,
                            onSizeChange = viewModel::setTouchpadSize,
                            onIdleOpacityChange = {
                                viewModel.setIdleOpacity(it)
                                viewModel.previewIdleOpacity()
                            },
                            onHandednessChange = viewModel::setHandedness,
                            onCursorStyleChange = viewModel::setCursorStyle,
                            onHapticToggle = viewModel::setHapticEnabled,
                            onToggleRepositionMode = viewModel::toggleRepositionMode,
                        )
                    }
                }
            }
        }
    }
}

/** Floating pill navigation bar for one-handed reach (compact widths). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FloatingNavBar(
    selectedTab: ThumbPadTab,
    onSelectTab: (ThumbPadTab) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
            tonalElevation = 3.dp,
        ) {
            Row(
                modifier = Modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                navDestinations.forEach { dest ->
                    val selected = selectedTab == dest.tab
                    Surface(
                        onClick = { onSelectTab(dest.tab) },
                        shape = CircleShape,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier.testTag(dest.tag),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = stringResource(dest.labelRes),
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp),
                            )
                            if (selected) {
                                Text(
                                    text = stringResource(dest.labelRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
