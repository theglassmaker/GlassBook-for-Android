package com.glassbook.app.tv

import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.LocalImageStore
import com.glassbook.app.ui.clock
import com.glassbook.app.ui.seaglass.LocalSea
import com.glassbook.app.ui.seaglass.drawSeaWash
import com.glassbook.app.ui.seaglass.seaPigment
import com.glassbook.app.ui.seaglass.seaWash
import com.glassbook.app.ui.softened
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * False where a backdrop is covered — a page under the open player — so it
 * holds still instead of animating unseen.
 */
val LocalTvBackdropMoving = compositionLocalOf { true }

/**
 * The blurred cover behind the TV's pages and player — alive, as Apple Music's
 * is: two copies of the softened cover, drawn larger than the screen, turning
 * slowly in opposite directions around centers that drift, the upper one
 * half-transparent. The overlap keeps changing, so the colors wander across
 * the screen, and nothing large sits still on an OLED panel.
 *
 * Kept light for the Streamer:
 * - the cover is the same 32px pre-blurred bitmap as before; the GPU scales
 *   it, and the drawing is two image draws — no live blur, no layers;
 * - the clock is read only in the Canvas's draw, so a tick redraws this one
 *   node and never recomposes or re-lays-out the page on top;
 * - it ticks about 25 times a second, not 60 — the motion is a quarter-degree
 *   per tick on a blurred image, below what the eye can step through;
 * - it stops while the app isn't visible, and wherever [LocalTvBackdropMoving]
 *   says the backdrop is covered.
 *
 * A new cover crossfades in over the old one rather than flashing the base
 * color between them. [even] darkens evenly — for the browse pages — instead
 * of the player's left-to-right fall-off.
 */
@Composable
internal fun TvCoverBackdrop(url: String, colors: ArtworkColors, darken: Float = 1f, even: Boolean = false) {
    val tokens = LocalSea.current
    if (tokens != null) {
        TvSeaBackdrop(colors, tokens, even)
        return
    }
    val store = LocalImageStore.current
    var soft by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        if (url.isBlank()) {
            soft = null
            return@LaunchedEffect
        }
        val source = store.peek(url, 96) ?: store.load(url, 96) ?: return@LaunchedEffect
        soft = withContext(Dispatchers.Default) { com.glassbook.app.ui.softened(source).asImageBitmap() }
    }
    val clock = rememberDriftClock(LocalTvBackdropMoving.current)
    // Material Glass: the page is the color its cover ends in, with the
    // cover's light moving in it; it falls to that color, not to black.
    val tones = colors.tones
    if (tones != null) {
        Box(Modifier.fillMaxSize().background(tones.surface)) {
            Crossfade(targetState = soft, animationSpec = tween(700), label = "backdropCover") { image ->
                if (image != null) DriftingCover(image, clock)
            }
            // A pale cover needs more of the page's color over it, for the words.
            val hold = 0.52f + 0.30f * colors.meshBase.luminance()
            fun a(more: Float) = ((hold + more) * darken).coerceIn(0f, 0.94f)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (even) Brush.verticalGradient(0f to tones.wash.copy(alpha = a(0f)), 1f to tones.surface.copy(alpha = a(0.20f)))
                        else Brush.horizontalGradient(0f to tones.surface.copy(alpha = a(0.10f)), 1f to tones.surface.copy(alpha = a(0.14f)))
                    )
            )
        }
        return
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.meshBase)
    ) {
        Crossfade(targetState = soft, animationSpec = tween(700), label = "backdropCover") { image ->
            if (image != null) DriftingCover(image, clock)
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    if (even) {
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = (0.46f * darken).coerceAtMost(0.9f)),
                            1f to Color.Black.copy(alpha = (0.58f * darken).coerceAtMost(0.9f))
                        )
                    } else {
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.30f * darken),
                            0.45f to Color.Black.copy(alpha = 0.48f * darken),
                            1f to Color.Black.copy(alpha = 0.66f * darken)
                        )
                    }
                )
        )
    }
}

/**
 * Sea Glass's backdrop: the night tide, tinted by the cover's glass, with the
 * cover's colors pooled on it as light through colored glass falls on a
 * floor. The pools drift slowly on the same clock as the Original look's
 * cover, and hold still under the same conditions; drawing them is three
 * gradient fills, lighter than the cover's two image draws.
 *
 * The main pool sits toward the top right, above the player's title and
 * clear of the cover, which has its own pool under it.
 */
@Composable
private fun TvSeaBackdrop(colors: ArtworkColors, tokens: com.glassbook.app.ui.seaglass.SeaTokens, even: Boolean) {
    val wash = remember(colors, tokens) { seaWash(colors, seaPigment(colors.meshAccent, dark = true), tokens) }
    val clock = rememberDriftClock(LocalTvBackdropMoving.current)
    Canvas(Modifier.fillMaxSize()) {
        val t = clock.floatValue
        val drift = Offset(
            cos(t / 31f) * 0.05f * size.width,
            sin(t / 43f) * 0.06f * size.height
        )
        val home = if (even) Offset(size.width * 0.70f, size.height * 0.16f) else Offset(size.width * 0.66f, size.height * 0.18f)
        drawSeaWash(wash, dark = true, center = home + drift, reach = size.maxDimension * 0.58f)
    }
}

@Composable
private fun DriftingCover(image: ImageBitmap, clock: FloatState) {
    Canvas(Modifier.fillMaxSize()) {
        val t = clock.floatValue
        // A square this big still covers the screen at any angle, with its
        // center anywhere inside the drift below (8% of the screen).
        val side = sqrt(size.width * size.width + size.height * size.height) * 1.2f
        val dst = IntSize(side.roundToInt(), side.roundToInt())
        fun layer(periodS: Float, phase: Float, turn: Float, alpha: Float) {
            val cycle = (t / periodS + phase) * 2f * PI.toFloat()
            val cx = center.x + cos(cycle * 0.5f) * 0.08f * size.width
            val cy = center.y + sin(cycle * 0.35f) * 0.08f * size.height
            rotate(degrees = turn * (t / periodS + phase) * 360f, pivot = Offset(cx, cy)) {
                drawImage(
                    image = image,
                    dstOffset = IntOffset((cx - side / 2f).roundToInt(), (cy - side / 2f).roundToInt()),
                    dstSize = dst,
                    alpha = alpha,
                    filterQuality = FilterQuality.Low
                )
            }
        }
        layer(periodS = 110f, phase = 0f, turn = 1f, alpha = 1f)
        layer(periodS = 150f, phase = 0.37f, turn = -1f, alpha = 0.55f)
    }
}

/**
 * Seconds of drift, advanced ~25 times a second while [moving] and the app is
 * started. Each step is capped, so time spent paused never turns into a jump
 * when it resumes. Starts at a random point, so it isn't the same picture
 * every time a page opens.
 */
@Composable
private fun rememberDriftClock(moving: Boolean): FloatState {
    val seconds = remember { mutableFloatStateOf(Random.nextFloat() * 900f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(moving, lifecycle) {
        if (!moving) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = SystemClock.uptimeMillis()
            while (true) {
                delay(40)
                val now = SystemClock.uptimeMillis()
                seconds.floatValue += (now - last).coerceAtMost(100L) / 1000f
                last = now
            }
        }
    }
    return seconds
}
