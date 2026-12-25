package com.glassbook.app.tv

import androidx.compose.ui.input.key.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.ui.Artwork
import com.glassbook.app.ui.timeLeft
import com.glassbook.app.ui.tr
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.delay

/*
 * A book goes on for hours, and a TV shouldn't have the same bright picture on
 * it all that time: it lights up the room you're listening in, and some screens
 * keep a trace of what's left standing on them. So some minutes after the last
 * press, while a book plays, the screen goes dark. The cover, the chapter and
 * how much is left stay, dim, and move somewhere else every so often. Any
 * button brings it all back, and does only that.
 */

@Stable
internal class TvRest {
    /** The screen is dark. */
    var on by mutableStateOf(false)
        private set
    /** Counts presses, for what waits for there to be none. */
    var presses by mutableIntStateOf(0)
        private set
    /** Something's being read on the screen: it stays lit. */
    var reading by mutableStateOf(false)
    private var waking: Key? = null

    fun rest() { on = true }

    /** Back: no key comes with it on every TV. */
    fun wake() {
        on = false
        presses++
    }

    /** A key, before anything else sees it. True if it was only to light the screen. */
    fun sees(e: KeyEvent): Boolean {
        if (e.type == KeyEventType.KeyUp) return (e.key == waking).also { if (it) waking = null }
        if (e.type != KeyEventType.KeyDown) return false
        if (e.key == waking) return true
        if (!on) {
            // Held down it repeats: one press is one.
            if (e.nativeKeyEvent.repeatCount == 0) presses++
            return false
        }
        // The remote's own play and skip buttons do what they do in the dark.
        if (e.key in MediaKeys) return false
        waking = e.key
        wake()
        return true
    }

    private companion object {
        val MediaKeys = setOf(
            Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause, Key.MediaStop, Key.MediaNext, Key.MediaPrevious,
            Key.MediaFastForward, Key.MediaRewind, Key.MediaSkipForward, Key.MediaSkipBackward
        )
    }
}

/** The shell's, for the player to say when it's being read. */
internal val LocalTvRest = staticCompositionLocalOf { TvRest() }

/** How long after the last press. */
private const val REST_AFTER_MS = 5 * 60_000L

/** How long it stands in one place. */
private const val STANDS_MS = 50_000L

/**
 * Puts the screen to rest while a book plays, and draws it. Paused, the screen
 * stays as it is and is the TV's own to turn off: a book that a sleep timer
 * has stopped shouldn't light up the room again.
 */
@Composable
internal fun TvResting(rest: TvRest, wanted: Boolean, book: Book?, isPlaying: Boolean, position: () -> Long) {
    val view = LocalView.current
    LaunchedEffect(rest.presses, isPlaying, wanted, rest.reading) {
        // On while it plays, and for as long again after the last press.
        view.keepScreenOn = true
        if (rest.on) {
            if (!isPlaying) view.keepScreenOn = false
            return@LaunchedEffect
        }
        delay(REST_AFTER_MS)
        if (!isPlaying) view.keepScreenOn = false
        else if (wanted && !rest.reading) rest.rest()
    }
    BackHandler(enabled = rest.on) { rest.wake() }
    AnimatedVisibility(rest.on && book != null, enter = fadeIn(tween(2_200)), exit = fadeOut(tween(420))) {
        // The one that was playing, while it goes.
        val shown = remember { book } ?: return@AnimatedVisibility
        val now = book ?: shown
        var place by remember { mutableStateOf(BiasAlignment(-0.55f, 0.35f)) }
        val there = remember { Animatable(1f) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(STANDS_MS)
                there.animateTo(0f, tween(1_600))
                // Somewhere else, and not a step away.
                var next = place
                while (abs(next.horizontalBias - place.horizontalBias) + abs(next.verticalBias - place.verticalBias) < 0.7f) {
                    next = BiasAlignment(Random.nextFloat() * 1.7f - 0.85f, Random.nextFloat() * 1.6f - 0.8f)
                }
                place = next
                there.animateTo(1f, tween(1_600))
            }
        }
        val left by remember(now.id, now.durationMs) { derivedStateOf { if (now.durationMs > 0) timeLeft(now.durationMs - position()) else "" } }
        val chapter by remember(now.id, now.chapters) { derivedStateOf { now.chapterNow(position()) } }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Row(
                Modifier.align(place).padding(TvSpacing.overscanV).width(430.dp).graphicsLayer { alpha = there.value * 0.42f },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(url = now.coverPath, sizeDp = 132.dp, corner = 20.dp)
                Spacer(Modifier.width(22.dp))
                Column(Modifier.weight(1f)) {
                    Text(now.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        chapter.ifBlank { now.author }, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (isPlaying) tr("{0} left", left) else tr("Paused"),
                        style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.75f), maxLines = 1
                    )
                }
            }
        }
    }
}
