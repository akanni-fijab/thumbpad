package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.MintSuccess
import kotlin.math.roundToInt

@Composable
fun PlaygroundScreen(
    state: PlaygroundState,
    onToggleTarget: (Int) -> Unit,
    onResetTargets: () -> Unit,
    onMovePuck: (nx: Float, ny: Float) -> Unit,
    onToggleFeedItem: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 188.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Far Top-Corner Reach Targets
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.playground_targets_title),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = "${state.hitTargets.size} / 4 corners tapped",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.hitTargets.size == 4) {
                                    MintSuccess
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                        TextButton(
                            onClick = onResetTargets,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("playground_reset_targets"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.playground_targets_reset))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        listOf("NW", "N1", "N2", "NE").forEachIndexed { index, label ->
                            val isHit = index in state.hitTargets
                            Surface(
                                onClick = { onToggleTarget(index) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp)
                                    .testTag("reach_target_$index"),
                                shape = MaterialTheme.shapes.medium,
                                color = if (isHit) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                border = BorderStroke(
                                    width = if (isHit) 1.5.dp else 1.dp,
                                    color = if (isHit) {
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
                                    Icon(
                                        imageVector = if (isHit) Icons.Filled.Check else Icons.Filled.MyLocation,
                                        contentDescription = stringResource(R.string.cd_target_button),
                                        tint = if (isHit) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isHit) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Drag & Drop Arena
        item {
            DragAndDropArenaCard(
                state = state,
                onMovePuck = onMovePuck,
                modifier = Modifier.widthIn(max = 680.dp),
            )
        }

        // 3. Scrollable Action Feed (tests Hold-to-Scroll + Tap-to-Toggle)
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.playground_scroll_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(R.string.playground_scroll_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .testTag("playground_scroll_feed"),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.feedItems, key = { it.id }) { item ->
                            Surface(
                                onClick = { onToggleFeedItem(item.id) },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("feed_item_${item.id}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            text = item.subtitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = item.enabled,
                                        onCheckedChange = { onToggleFeedItem(item.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DragAndDropArenaCard(
    state: PlaygroundState,
    onMovePuck: (nx: Float, ny: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentNx by rememberUpdatedState(state.puckNormalizedX)
    val currentNy by rememberUpdatedState(state.puckNormalizedY)
    val density = LocalDensity.current

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                    text = stringResource(R.string.playground_drag_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Surface(
                    shape = CircleShape,
                    color = if (state.isInDropZone) {
                        MintSuccess.copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = "DROPS: ${state.successfulDrops}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.isInDropZone) MintSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Text(
                text = stringResource(R.string.playground_drag_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.inverseSurface)
                    .testTag("playground_drag_arena"),
            ) {
                val widthPx = with(density) { maxWidth.toPx() }
                val heightPx = with(density) { maxHeight.toPx() }
                val puckDiameter = 52.dp
                val puckHalfPx = with(density) { (puckDiameter / 2).toPx() }

                // Subtle grid & target drop ring (colors captured from the
                // Material You scheme; Canvas draw blocks are not composable)
                val gridColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
                val zoneColor = if (state.isInDropZone) MintSuccess else MaterialTheme.colorScheme.tertiaryFixed
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cols = 6
                    val rows = 3
                    for (c in 1 until cols) {
                        val x = size.width * c / cols
                        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    }
                    for (r in 1 until rows) {
                        val y = size.height * r / rows
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }

                    val targetCenter = Offset(size.width * 0.78f, size.height * 0.50f)
                    val targetRadius = size.minDimension * 0.26f
                    drawCircle(
                        color = zoneColor.copy(alpha = 0.14f),
                        radius = targetRadius,
                        center = targetCenter,
                    )
                    drawCircle(
                        color = zoneColor,
                        radius = targetRadius,
                        center = targetCenter,
                        style = Stroke(
                            width = 3f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                        ),
                    )
                }

                // Draggable token (Material You primary; mint once in the drop zone)
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (currentNx * widthPx - puckHalfPx).roundToInt(),
                                y = (currentNy * heightPx - puckHalfPx).roundToInt(),
                            )
                        }
                        .size(puckDiameter)
                        .clip(CircleShape)
                        .background(if (state.isInDropZone) MintSuccess else MaterialTheme.colorScheme.primary)
                        .pointerInput(widthPx, heightPx) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                if (widthPx > 0f && heightPx > 0f) {
                                    onMovePuck(
                                        currentNx + dragAmount.x / widthPx,
                                        currentNy + dragAmount.y / heightPx,
                                    )
                                }
                            }
                        }
                        .testTag("playground_drag_puck"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenWith,
                        contentDescription = "Draggable puck",
                        tint = if (state.isInDropZone) {
                            Color(0xFF052E22)
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
