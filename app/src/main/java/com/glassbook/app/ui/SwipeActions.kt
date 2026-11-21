package com.glassbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** One swipe: an icon (no text), its color, and what it does. Destructive ones use the error color. */
class SwipeAction(
    val icon: ImageVector,
    val description: String,
    val color: Color,
    val onAction: () -> Unit
)

/**
 * Swipe actions on a row: a quarter-row flick.
 *
 * Neither swipe commits the row. The action runs inside confirmValueChange,
 * which then returns false, so the row springs back on its own animation
 * instead of sliding out and snapping home. The tile behind grows in from the
 * edge toward the threshold, its scale read in the layer, so a swipe redraws
 * the tile and never recomposes it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeActions(
    modifier: Modifier = Modifier,
    /** Revealed by swiping right. */
    startAction: SwipeAction? = null,
    /** Revealed by swiping left. */
    endAction: SwipeAction? = null,
    content: @Composable () -> Unit
) {
    val haptics = rememberHaptics()
    val latestStart by rememberUpdatedState(startAction)
    val latestEnd by rememberUpdatedState(endAction)

    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> latestEnd?.let {
                    haptics.play(Haptic.ToggleOn)
                    it.onAction()
                }
                SwipeToDismissBoxValue.StartToEnd -> latestStart?.let {
                    haptics.play(Haptic.ToggleOn)
                    it.onAction()
                }
                else -> Unit
            }
            false
        },
        positionalThreshold = { distance -> distance * 0.25f }
    )

    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = startAction != null,
        enableDismissFromEndToStart = endAction != null,
        backgroundContent = {
            when (state.dismissDirection) {
                SwipeToDismissBoxValue.EndToStart -> endAction?.let { RevealTile(state, Alignment.CenterEnd, it) }
                SwipeToDismissBoxValue.StartToEnd -> startAction?.let { RevealTile(state, Alignment.CenterStart, it) }
                else -> Unit
            }
        },
        content = { content() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RevealTile(state: SwipeToDismissBoxState, alignment: Alignment, action: SwipeAction) {
    Box(Modifier.fillMaxSize(), contentAlignment = alignment) {
        Box(
            Modifier
                .fillMaxHeight()
                .width(76.dp)
                .graphicsLayer {
                    val grow = 0.55f + 0.45f * (state.progress * 4f).coerceIn(0f, 1f)
                    scaleX = grow
                    scaleY = grow
                }
                .clip(RoundedCornerShape(18.dp))
                .background(action.color.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = action.icon,
                contentDescription = action.description,
                tint = action.color,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
