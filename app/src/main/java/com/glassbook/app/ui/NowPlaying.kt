package com.glassbook.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Which book is loaded and whether it's playing, for the play buttons on
 * cards and covers. Read where the button is drawn, so play and pause redraw
 * those buttons and nothing else on the page.
 */
@Stable
class NowPlaying(private val id: State<String?>, private val playing: State<Boolean>) {
    fun isPlaying(bookId: String): Boolean = playing.value && id.value == bookId
}

val LocalNowPlaying = staticCompositionLocalOf<NowPlaying?> { null }

/** Whether [bookId] is the one playing right now. */
@Composable
fun isPlayingNow(bookId: String): Boolean = LocalNowPlaying.current?.isPlaying(bookId) == true

/** Pause while [bookId] is playing, play otherwise. */
@Composable
fun playPauseIcon(bookId: String): ImageVector = if (isPlayingNow(bookId)) Icons.Filled.Pause else Icons.Filled.PlayArrow
