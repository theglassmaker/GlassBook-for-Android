package com.glassbook.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Swiped left, a row is taken out: the drop that comes out of it says so (see [MeltSwipe]). */
@Composable
fun SwipeToDelete(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** What taking it out is called here. */
    description: String? = null,
    content: @Composable () -> Unit
) {
    MeltSwipe(
        right = null,
        left = SwipeAction(Icons.Outlined.DeleteOutline, description ?: tr("Delete"), MaterialTheme.colorScheme.error, run = onDelete),
        enabled = enabled,
        modifier = modifier,
        content = content
    )
}
