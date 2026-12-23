package com.example.ui

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.PanToolAlt
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ControlMode
import com.example.data.Handedness
import com.example.data.TouchpadPreferences
import com.example.overlay.GestureState
import com.example.service.TouchpadTelemetry
import com.example.ui.theme.MintSuccess
import com.example.util.PermissionStatus

@Composable
fun DashboardScreen(
    preferences: TouchpadPreferences,
    isOverlayRunning: Boolean,
    permissionStatus: PermissionStatus,
    setupWarningVisible: Boolean,
    telemetry: TouchpadTelemetry,
    tileStatusMessage: String?,
    onToggleOverlay: (Boolean) -> Unit,
    onToggleRepositionMode: () -> Unit,
    onRecenterCursor: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestAddTile: () -> Unit,
    onSelectMode: (ControlMode) -> Unit,
    onSelectHandedness: (Handedness) -> Unit,
    onOpenPlayground: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 188.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            HeroControlCard(
                isOverlayRunning = isOverlayRunning,
                permissionsReady = permissionStatus.canStartOverlay,
                setupWarningVisible = setupWarningVisible,
                telemetry = telemetry,
                onToggleOverlay = onToggleOverlay,
                onToggleRepositionMode = onToggleRepositionMode,
                onRecenterCursor = onRecenterCursor,
                modifier = Modifier.widthIn(max = 680.dp),
            )
        }

        item {
            PermissionsOnboardingCard(
                status = permissionStatus,
                onGrantOverlay = onRequestOverlayPermission,
                onGrantAccessibility = onRequestAccessibilityPermission,
                onGrantNotification = onRequestNotificationPermission,
                modifier = Modifier.widthIn(max = 680.dp),
            )
        }

        item {
            QuickSettingsTileCard(
                tileStatusMessage = tileStatusMessage,
                onRequestAddTile = onRequestAddTile,
                modifier = Modifier.widthIn(max = 680.dp),
            )
        }

        item {
            QuickModeAndCornerStrip(
                preferences = preferences,
                onSelectMode = onSelectMode,
                onSelectHandedness = onSelectHandedness,
                onOpenPlayground = onOpenPlayground,
                modifier = Modifier.widthIn(max = 680.dp),
            )
        }

        item {
            GesturesReferenceCard(
                modifier = Modifier.widthIn(max = 680.dp),
            )
        }
    }
}

@Composable
private fun HeroControlCard(
    isOverlayRunning: Boolean,
    permissionsReady: Boolean,
    setupWarningVisible: Boolean,
    telemetry: TouchpadTelemetry,
    onToggleOverlay: (Boolean) -> Unit,
    onToggleRepositionMode: () -> Unit,
    onRecenterCursor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val toggleCd = stringResource(R.string.cd_toggle_touchpad)
    val gestureLabel = when (telemetry.gestureState) {
        GestureState.IDLE -> stringResource(R.string.gesture_state_idle)
        GestureState.MOVING -> stringResource(R.string.gesture_state_moving)
        GestureState.CLICKING -> stringResource(R.string.gesture_state_clicking)
        GestureState.DRAGGING -> stringResource(R.string.gesture_state_dragging)
        GestureState.REPOSITIONING -> stringResource(R.string.gesture_state_repositioning)
    }

    val gestureBadgeColor = when (telemetry.gestureState) {
        GestureState.DRAGGING -> MaterialTheme.colorScheme.tertiary
        GestureState.CLICKING -> MintSuccess
        GestureState.MOVING -> MaterialTheme.colorScheme.primary
        GestureState.REPOSITIONING -> MaterialTheme.colorScheme.secondary
        GestureState.IDLE -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f)
    }

    val statusText = when {
        isOverlayRunning -> stringResource(R.string.status_active)
        permissionsReady -> stringResource(R.string.status_ready)
        else -> stringResource(R.string.status_setup_needed)
    }

    val statusDotColor = when {
        isOverlayRunning -> MintSuccess
        permissionsReady -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.tertiary
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        border = BorderStroke(
            width = 1.dp,
            color = if (isOverlayRunning) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.28f)
            },
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Vibrant tonal layer (Material 3 Expressive): diagonal
            // primary->tertiary container gradient with soft concentric
            // pad rings, replacing the stock photo backdrop.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.tertiaryContainer,
                            ),
                            start = Offset.Zero,
                            end = Offset.Infinite,
                        )
                    )
            )
            val ringColor = MaterialTheme.colorScheme.primary
            Canvas(modifier = Modifier.matchParentSize()) {
                val center = Offset(size.width * 0.94f, -size.height * 0.25f)
                listOf(1.15f, 0.85f, 0.55f).forEachIndexed { index, scale ->
                    drawCircle(
                        color = ringColor.copy(alpha = 0.16f - index * 0.04f),
                        radius = size.minDimension * scale,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = statusDotColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, statusDotColor.copy(alpha = 0.55f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(statusDotColor)
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }

                    Switch(
                        checked = isOverlayRunning,
                        onCheckedChange = onToggleOverlay,
                        modifier = Modifier
                            .testTag("master_touchpad_switch")
                            .semantics { contentDescription = toggleCd },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = MaterialTheme.colorScheme.surface,
                            uncheckedTrackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.28f),
                        ),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.hero_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = stringResource(R.string.hero_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    )
                }

                AnimatedVisibility(visible = setupWarningVisible && !permissionsReady) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.perm_missing_banner),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }

                // Live Telemetry Pill Bar
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "CURSOR",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "X:${telemetry.cursorX}  Y:${telemetry.cursorY}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "STATE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = gestureLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = gestureBadgeColor,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "CLICKS / DRAGS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${telemetry.totalClicks} / ${telemetry.totalDrags}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Quick Pad Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onToggleRepositionMode,
                        enabled = isOverlayRunning,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("reposition_pad_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (telemetry.isRepositionMode) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)
                            },
                            contentColor = if (telemetry.isRepositionMode) {
                                MaterialTheme.colorScheme.onSecondary
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenWith,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (telemetry.isRepositionMode) {
                                    R.string.action_done_reposition
                                } else {
                                    R.string.action_reposition
                                }
                            ),
                            maxLines = 1,
                        )
                    }

                    OutlinedButton(
                        onClick = onRecenterCursor,
                        enabled = isOverlayRunning,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("recenter_cursor_button"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CenterFocusStrong,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_recenter_cursor),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsOnboardingCard(
    status: PermissionStatus,
    onGrantOverlay: () -> Unit,
    onGrantAccessibility: () -> Unit,
    onGrantNotification: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            width = 1.dp,
            color = if (status.canStartOverlay) {
                MintSuccess.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.permissions_card_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.permissions_card_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            PermissionStepRow(
                icon = Icons.Filled.Layers,
                title = stringResource(R.string.perm_overlay_title),
                description = stringResource(R.string.perm_overlay_desc),
                granted = status.hasOverlayPermission,
                required = true,
                actionLabel = stringResource(R.string.perm_action_grant),
                onAction = onGrantOverlay,
                buttonTag = "grant_overlay_permission_button",
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            PermissionStepRow(
                icon = Icons.Filled.AccessibilityNew,
                title = stringResource(R.string.perm_accessibility_title),
                description = stringResource(R.string.perm_accessibility_desc),
                granted = status.hasAccessibilityPermission,
                required = true,
                actionLabel = stringResource(R.string.perm_action_open),
                onAction = onGrantAccessibility,
                buttonTag = "grant_accessibility_permission_button",
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                PermissionStepRow(
                    icon = Icons.Filled.NotificationsActive,
                    title = stringResource(R.string.perm_notification_title),
                    description = stringResource(R.string.perm_notification_desc),
                    granted = status.hasNotificationPermission,
                    required = false,
                    actionLabel = stringResource(R.string.perm_action_grant),
                    onAction = onGrantNotification,
                    buttonTag = "grant_notification_permission_button",
                )
            }
        }
    }
}

@Composable
private fun PermissionStepRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    required: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    buttonTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = if (granted) {
                MintSuccess.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.size(42.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (granted) Icons.Filled.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) MintSuccess else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = when {
                    granted -> stringResource(R.string.perm_status_granted)
                    required -> stringResource(R.string.perm_status_required)
                    else -> stringResource(R.string.perm_status_recommended)
                },
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    granted -> MintSuccess
                    required -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.primary
                },
            )
        }

        if (!granted) {
            FilledTonalButton(
                onClick = onAction,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(buttonTag),
            ) {
                Text(text = actionLabel)
            }
        }
    }
}

@Composable
private fun QuickModeAndCornerStrip(
    preferences: TouchpadPreferences,
    onSelectMode: (ControlMode) -> Unit,
    onSelectHandedness: (Handedness) -> Unit,
    onOpenPlayground: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Pill-in-pill segmented selector for one-handed reach
            // (Material 3 Expressive pattern).
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ModeQuickTile(
                        selected = preferences.controlMode == ControlMode.TRACKPAD,
                        icon = Icons.Filled.Mouse,
                        label = stringResource(R.string.mode_trackpad),
                        onClick = { onSelectMode(ControlMode.TRACKPAD) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_mode_trackpad"),
                    )
                    ModeQuickTile(
                        selected = preferences.controlMode == ControlMode.JOYSTICK,
                        icon = Icons.Filled.Gamepad,
                        label = stringResource(R.string.mode_joystick),
                        onClick = { onSelectMode(ControlMode.JOYSTICK) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_mode_joystick"),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val next = if (preferences.handedness == Handedness.RIGHT) {
                            Handedness.LEFT
                        } else {
                            Handedness.RIGHT
                        }
                        onSelectHandedness(next)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("quick_switch_corner_button"),
                ) {
                    Text(
                        text = if (preferences.handedness == Handedness.RIGHT) {
                            "Corner: Right"
                        } else {
                            "Corner: Left"
                        },
                    )
                }

                Button(
                    onClick = onOpenPlayground,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("open_playground_cta"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.TouchApp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.nav_playground))
                }
            }
        }
    }
}

@Composable
private fun ModeQuickTile(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        border = if (selected) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}

@Composable
private fun QuickSettingsTileCard(
    tileStatusMessage: String?,
    onRequestAddTile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.DashboardCustomize,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tile_card_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.tile_card_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Button(
                onClick = onRequestAddTile,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("add_qs_tile_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DashboardCustomize,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.tile_add_button))
            }

            AnimatedVisibility(visible = tileStatusMessage != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = tileStatusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GesturesReferenceCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.gestures_title),
                style = MaterialTheme.typography.titleLarge,
            )

            GestureRow(
                icon = Icons.Outlined.Swipe,
                title = stringResource(R.string.gesture_move_title),
                description = stringResource(R.string.gesture_move_desc),
            )
            GestureRow(
                icon = Icons.Filled.TouchApp,
                title = stringResource(R.string.gesture_tap_title),
                description = stringResource(R.string.gesture_tap_desc),
            )
            GestureRow(
                icon = Icons.Outlined.PanToolAlt,
                title = stringResource(R.string.gesture_drag_title),
                description = stringResource(R.string.gesture_drag_desc),
            )
            GestureRow(
                icon = Icons.Filled.DragIndicator,
                title = stringResource(R.string.gesture_reposition_title),
                description = stringResource(R.string.gesture_reposition_desc),
            )
        }
    }
}

@Composable
private fun GestureRow(
    icon: ImageVector,
    title: String,
    description: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(36.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
