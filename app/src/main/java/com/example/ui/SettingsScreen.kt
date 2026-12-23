package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ControlMode
import com.example.data.CursorStyle
import com.example.data.Handedness
import com.example.data.TouchpadPreferences
import com.example.data.TouchpadSize
import com.example.util.PermissionStatus
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    preferences: TouchpadPreferences,
    permissionStatus: PermissionStatus,
    isOverlayRunning: Boolean,
    isRepositionMode: Boolean,
    onSelectMode: (ControlMode) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onSizeChange: (TouchpadSize) -> Unit,
    onIdleOpacityChange: (Float) -> Unit,
    onHandednessChange: (Handedness) -> Unit,
    onCursorStyleChange: (CursorStyle) -> Unit,
    onHapticToggle: (Boolean) -> Unit,
    onToggleRepositionMode: () -> Unit,
    onRequestTouchPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 188.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 0. Touch Backend (Shizuku real-touch vs accessibility fallback)
        item {
            SettingsCard(
                title = stringResource(R.string.settings_backend_title),
                trailingBadge = when {
                    permissionStatus.hasShizukuPermission -> stringResource(R.string.settings_backend_real)
                    permissionStatus.hasAccessibilityPermission -> stringResource(R.string.settings_backend_a11y)
                    else -> stringResource(R.string.settings_backend_none)
                },
                modifier = Modifier.widthIn(max = 680.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_backend_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (permissionStatus.hasShizukuPermission) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.settings_backend_granted),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    FilledTonalButton(
                        onClick = onRequestTouchPermission,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("shizuku_auth_button"),
                    ) {
                        Text(text = stringResource(R.string.settings_backend_button))
                    }
                }
            }
        }

        // 1. Input Mode Card (Trackpad vs Joystick)
        item {
            SettingsCard(
                title = stringResource(R.string.settings_mode_title),
                modifier = Modifier.widthIn(max = 680.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ChoiceTile(
                        selected = preferences.controlMode == ControlMode.TRACKPAD,
                        title = stringResource(R.string.mode_trackpad),
                        subtitle = stringResource(R.string.mode_trackpad_desc),
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Mouse,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { onSelectMode(ControlMode.TRACKPAD) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_mode_trackpad"),
                    )
                    ChoiceTile(
                        selected = preferences.controlMode == ControlMode.JOYSTICK,
                        title = stringResource(R.string.mode_joystick),
                        subtitle = stringResource(R.string.mode_joystick_desc),
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Gamepad,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { onSelectMode(ControlMode.JOYSTICK) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_mode_joystick"),
                    )
                }
            }
        }

        // 2. Cursor Sensitivity & Idle Opacity Sliders
        item {
            SettingsCard(
                title = stringResource(R.string.settings_sensitivity_title),
                trailingBadge = String.format(Locale.US, "%.2fx", preferences.sensitivity),
                modifier = Modifier.widthIn(max = 680.dp),
            ) {
                Slider(
                    value = preferences.sensitivity,
                    onValueChange = onSensitivityChange,
                    valueRange = 0.5f..3.0f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sensitivity_slider"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("0.5x Precision", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("3.0x Fast", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // 3. Touchpad Size
        item {
            SettingsCard(
                title = stringResource(R.string.settings_size_title),
                trailingBadge = "${preferences.touchpadSize.diameterDp}dp",
                modifier = Modifier.widthIn(max = 680.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val labels = mapOf(
                        TouchpadSize.SMALL to stringResource(R.string.size_small),
                        TouchpadSize.MEDIUM to stringResource(R.string.size_medium),
                        TouchpadSize.LARGE to stringResource(R.string.size_large),
                    )
                    TouchpadSize.entries.forEach { size ->
                        val selected = preferences.touchpadSize == size
                        Surface(
                            onClick = { onSizeChange(size) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("size_option_${size.name.lowercase()}"),
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = labels[size].orEmpty(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                Text(
                                    text = "${size.diameterDp}dp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Idle Opacity
        item {
            SettingsCard(
                title = stringResource(R.string.settings_idle_opacity_title),
                trailingBadge = "${(preferences.idleOpacity * 100).roundToInt()}%",
                modifier = Modifier.widthIn(max = 680.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_idle_opacity_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = preferences.idleOpacity,
                    onValueChange = onIdleOpacityChange,
                    valueRange = 0.15f..0.85f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("idle_opacity_slider"),
                )
            }
        }

        // 5. Handedness & Free Positioning
        item {
            SettingsCard(
                title = stringResource(R.string.settings_handedness_title),
                modifier = Modifier.widthIn(max = 680.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Handedness.entries.forEach { preset ->
                        val selected = preferences.handedness == preset
                        Surface(
                            onClick = { onHandednessChange(preset) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("handedness_${preset.name.lowercase()}"),
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = stringResource(
                                        if (preset == Handedness.LEFT) {
                                            R.string.handedness_left
                                        } else {
                                            R.string.handedness_right
                                        }
                                    ),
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
                }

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
                            .testTag("settings_reposition_button"),
                        colors = if (isRepositionMode) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenWith,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isRepositionMode) R.string.action_done_reposition else R.string.action_reposition
                            )
                        )
                    }

                    OutlinedButton(
                        onClick = { onHandednessChange(preferences.handedness) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_snap_corner_button"),
                    ) {
                        Text(text = stringResource(R.string.settings_reset_position))
                    }
                }
            }
        }

        // 6. Cursor Style & Haptics
        item {
            SettingsCard(
                title = stringResource(R.string.settings_cursor_style_title),
                modifier = Modifier.widthIn(max = 680.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ChoiceTile(
                        selected = preferences.cursorStyle == CursorStyle.ARROW,
                        title = stringResource(R.string.cursor_arrow),
                        subtitle = "Crisp contrast pointer",
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.TouchApp,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { onCursorStyleChange(CursorStyle.ARROW) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cursor_style_arrow"),
                    )
                    ChoiceTile(
                        selected = preferences.cursorStyle == CursorStyle.PRECISION_RING,
                        title = stringResource(R.string.cursor_ring),
                        subtitle = "Minimal target dot",
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.RadioButtonChecked,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = { onCursorStyleChange(CursorStyle.PRECISION_RING) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cursor_style_ring"),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Vibration,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_haptics_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.settings_haptics_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = preferences.hapticEnabled,
                        onCheckedChange = onHapticToggle,
                        modifier = Modifier.testTag("haptic_feedback_switch"),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    modifier: Modifier = Modifier,
    trailingBadge: String? = null,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                )
                if (trailingBadge != null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = trailingBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun ChoiceTile(
    selected: Boolean,
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 84.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                icon()
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
