package com.glassbook.app.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/*
 * The status bar's room at the top of a page: its height whether it's showing
 * or not (1.5). Hide Status Bar takes it away while the player is open, and
 * pages that went by what's showing had run up to the top of the screen under
 * the player. As the bar slid back in they came down after it a step at a
 * time, each step laying them out again and painting their background again.
 */
@OptIn(ExperimentalLayoutApi::class)
internal val statusRoom: WindowInsets
    @Composable get() = WindowInsets.statusBarsIgnoringVisibility

/** Down past the status bar's room. */
@Composable
internal fun Modifier.statusRoomPadding(): Modifier = windowInsetsPadding(statusRoom)
