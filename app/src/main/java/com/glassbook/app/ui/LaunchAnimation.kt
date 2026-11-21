package com.glassbook.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.glassbook.app.R

/**
 * The opening beat: the mark settles, then hands over to the library.
 *
 * Three things about how it is placed, all of which matter more than the
 * animation itself:
 *
 *  - It is the **last child of the root Box**, drawn over an app that is
 *    already composed underneath. The old version returned early and composed
 *    *instead of* the app, so the library's first frame, its cover decodes and
 *    its palette extraction all began only after the animation finished. The
 *    handover showed as a stall.
 *  - It **consumes every pointer event** while it is up. A tap landing on a
 *    book behind a screen the user cannot see yet is the worst kind of bug to
 *    reproduce.
 *  - [onOpening] fires as it starts to leave, not when it is gone, so anything
 *    waiting for launch has the length of the fade to get ready instead of
 *    appearing a beat after the library does.
 */
@Composable
fun LaunchAnimation(
    onOpening: () -> Unit,
    onFinished: () -> Unit
) {
    val scale = remember { Animatable(0.90f) }
    val fade = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        fade.animateTo(1f, tween(260))
        scale.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        onOpening()
        fade.animateTo(0f, tween(280))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Read in the layer, not in composition, so the fade does not
            // recompose this on every frame.
            .graphicsLayer { alpha = fade.value }
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.mipmap.ic_launcher_foreground),
            contentDescription = null,
            // The launcher asset is a white knockout, so it is tinted to read
            // against the ground rather than vanishing into a light one.
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .size(132.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
        )
    }
}
