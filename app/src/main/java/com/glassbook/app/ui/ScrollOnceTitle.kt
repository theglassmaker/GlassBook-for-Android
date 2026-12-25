package com.glassbook.app.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A one-line title that, when it doesn't fit, scrolls through once a beat
 * after it appears and comes back round to rest at the start, as Apple Music
 * does. The right edge always fades, where the words run on; the left fades
 * only while the title moves, so the first letter is never cut off mid-glide
 * and never dimmed at rest. A title that fits never moves.
 */
@Composable
fun ScrollOnceTitle(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    /** What it's in instead, read while drawing: the player's name turns to the mini player's color on its way there. */
    ink: (() -> Color)? = null,
    /** How much of its run is taken back: it lands on the mini player from its start. Read while drawing. */
    back: () -> Float = { 0f },
    initialDelayMillis: Long = 1_500
) {
    val density = LocalDensity.current
    val gap = with(density) { 56.dp.toPx() }
    val perSecond = with(density) { 30.dp.toPx() }
    val fade = with(density) { 28.dp.toPx() }
    var textWidth by remember(text) { mutableIntStateOf(0) }
    var width by remember { mutableIntStateOf(0) }
    val offset = remember(text) { Animatable(0f) }
    val leftFade = remember(text) { Animatable(0f) }
    val runs by remember(text) { derivedStateOf { textWidth > width && width > 0 } }
    val shade = ink?.let { ColorProducer { it() } }

    LaunchedEffect(text, runs) {
        offset.snapTo(0f)
        leftFade.snapTo(0f)
        if (!runs) return@LaunchedEffect
        delay(initialDelayMillis)
        val distance = textWidth + gap
        launch { leftFade.animateTo(1f, tween(220)) }
        offset.animateTo(-distance, tween(((distance / perSecond) * 1000).roundToInt(), easing = LinearEasing))
        // The second copy now sits exactly where the first began.
        offset.snapTo(0f)
        leftFade.animateTo(0f, tween(220))
    }

    val showSecond = rememberUpdatedState(runs)
    Box(
        modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width }
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val left = (fade / size.width).coerceIn(0f, 0.3f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 1f - leftFade.value),
                        left to Color.Black,
                        0.9f to Color.Black,
                        1f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    ) {
        BasicText(
            text = text,
            style = style,
            color = shade ?: ColorProducer { color },
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .onSizeChanged { textWidth = it.width }
                .graphicsLayer { translationX = offset.value * (1f - back()) }
        )
        if (showSecond.value) {
            BasicText(
                text = text,
                style = style,
                color = shade ?: ColorProducer { color },
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .wrapContentWidth(Alignment.Start, unbounded = true)
                    .clearAndSetSemantics { }
                    .graphicsLayer { translationX = offset.value * (1f - back()) + textWidth + gap }
            )
        }
    }
}
