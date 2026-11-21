package com.glassbook.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.ui.theme.LocalIsDark
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout

/** Side inset for floating chrome, so the page shows past it on both edges. */
val GlassGutter = 14.dp

/** Corner radius shared by the mini player and the tab bar, so they stack as one object. */
val GlassCorner = 26.dp

/**
 * How wide a page's content runs before it stops and centers: 720dp, a
 * comfortable reading width on a tablet. A phone on its side is the
 * exception (1.2): it's wide but short, so content runs wider there and
 * covers come smaller (see [isShortLandscape]), or a row of covers would
 * be taller than the screen.
 */
val ContentMaxWidth: Dp
    @Composable @ReadOnlyComposable get() = if (isShortLandscape()) 1040.dp else 720.dp

/** A phone on its side: wider than tall, and under 500dp of height. */
@Composable
@ReadOnlyComposable
fun isShortLandscape(): Boolean {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    return config.screenWidthDp > config.screenHeightDp && config.screenHeightDp < 500
}

/**
 * The wide layout (1.2): the tabs as a rail down the left side, with what's
 * playing at its foot, instead of the tab bar and mini player across the
 * bottom. For a phone on its side, an unfolded foldable, or a tablet: at
 * least 600dp wide and on its side, or 720dp wide either way.
 */
@Composable
@ReadOnlyComposable
fun isWideLayout(): Boolean {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val w = config.screenWidthDp
    val h = config.screenHeightDp
    return (w >= 600 && w > h) || w >= 720
}

/** Tablets: the mini player and tab bar stop widening here, centered. */
val ChromeMaxWidth = 640.dp

/**
 * The hairline that makes glass read as glass. A light top edge is what a real
 * pane catches, and without it a blurred panel just looks like a smudge.
 */
@Composable
fun glassEdge(): Color =
    if (LocalIsDark.current) Color.White.copy(alpha = 0.12f)
    else Color.White.copy(alpha = 0.55f)

/**
 * Frosted panel. Falls back to a solid container when blur isn't available —
 * Haze needs RenderEffect (API 31+), and below that a translucent panel over
 * unblurred content is worse than an opaque one.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun Modifier.glassPanel(
    hazeState: HazeState,
    shape: RoundedCornerShape,
    container: Color = MaterialTheme.colorScheme.surfaceContainer
): Modifier {
    // Solid now, like Cider's surfaces. A live blur here re-rendered whatever
    // was behind it on every frame; an opaque tint costs a single fill.
    val edge = glassEdge()
    return this
        .clip(shape)
        .background(container.copy(alpha = 0.97f))
        .border(0.5.dp, edge, shape)
}

/**
 * The blur ramp under the status bar.
 *
 * A uniform pane of glass across the top is a rectangle laid on the page, and
 * its bottom edge is a line — the same kind of line the artwork wash spends its
 * whole gradient avoiding. Fading the blur out instead gives the title and the
 * back arrow something to be legible against and leaves the artwork
 * uninterrupted.
 *
 * The ramp stops short of full blur at its peak on purpose: a blur has nothing
 * to sample past the top of its own layer, so pushed all the way it turns into
 * a band of flat material color — exactly the artifact it was added to remove.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun TopGlassFade(
    hazeState: HazeState,
    pageColor: Color,
    modifier: Modifier = Modifier,
    /** False while the page is at its top — see below. */
    active: Boolean = true
) {
    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // Only while there's something scrolled under it: at the top of a page
    // the strip would blur the page's own still header, which reads the same
    // unblurred — so it costs nothing until you scroll.
    if (!active) return
    // Sea Glass and Liquid Glass: the page also fades back into its ground
    // under the status bar, so titles scrolling up don't run crisp under the
    // clock (and Liquid Glass's bar title, which has no pill, stays readable).
    val sea = com.glassbook.app.ui.seaglass.LocalSea.current != null ||
        com.glassbook.app.ui.liquid.LocalLiquid.current != null
    Box(
        modifier
            .fillMaxWidth()
            .height(statusInset + 52.dp + 96.dp)
            .hazeEffect(state = hazeState, style = HazeMaterials.ultraThin(pageColor)) {
                progressive = HazeProgressive.verticalGradient(
                    startIntensity = 0.72f,
                    endIntensity = 0f
                )
                // Blur a scaled-down copy. Haze's own benchmarks put the saving
                // at 5-20% of its cost — small, but free, and the result is
                // indistinguishable under a blur this soft.
                inputScale = HazeInputScale.Auto
                noiseFactor = 0f
            }
    ) {
        // Sea Glass: the page fades back into paper under the status bar, so
        // titles scrolling up don't run crisp under the clock.
        if (sea) {
            // Frosted Glass reaches lower and holds more: its bar title has
            // no pill, and the page's own type ran under it.
            val liquid = com.glassbook.app.ui.liquid.LocalLiquid.current != null
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(statusInset + if (liquid) 88.dp else 72.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to pageColor.copy(alpha = if (liquid) 0.98f else 0.96f),
                            (if (liquid) 0.62f else 0.5f) to pageColor.copy(alpha = if (liquid) 0.93f else 0.82f),
                            1f to pageColor.copy(alpha = 0f)
                        )
                    )
            )
        }
    }
}

/**
 * The blur ramp under the floating chrome — the bottom counterpart to
 * [TopGlassFade].
 *
 * The panels themselves are glass, but content was sliding under them against a
 * hard edge: sharp text right up to the panel's border, blurred text inside it.
 * A ramp behind them blurs the page on the way in, so the transition happens
 * over 100dp instead of at a line.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun BottomGlassFade(
    hazeState: HazeState,
    pageColor: Color,
    /** Read while measuring, so a height that animates re-lays this out without recomposing. */
    height: () -> Dp,
    modifier: Modifier = Modifier
) {
    /*
     * The one blur behind all the bottom chrome. The tab bar used to run its
     * own blur on top of this one — two passes over the same pixels. Now the
     * bar is a tinted pane over this blur, which still reads as frosted glass,
     * and the ramp runs a little stronger at its foot to carry the bar alone.
     */
    Box(
        modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val h = height().roundToPx().coerceAtLeast(0)
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, h))
                layout(placeable.width, h) { placeable.place(0, 0) }
            }
            .hazeEffect(state = hazeState, style = HazeMaterials.ultraThin(pageColor)) {
                progressive = HazeProgressive.verticalGradient(
                    startIntensity = 0f,
                    endIntensity = 0.9f
                )
                inputScale = HazeInputScale.Auto
                noiseFactor = 0f
            }
    )
}

data class GlassTab(val label: String, val icon: ImageVector)

/** Spacer under scrolling content so the last row clears the floating chrome. */
@Composable
fun glassBottomInset(miniPlayerVisible: Boolean): androidx.compose.ui.unit.Dp {
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Liquid Glass: the capsule and the accessory above it, and the gaps.
    if (com.glassbook.app.ui.liquid.LocalLiquid.current != null) {
        return navInset + 8.dp + com.glassbook.app.ui.liquid.liquidChromeHeight(miniPlayerVisible) + 6.dp
    }
    return navInset + 66.dp + if (miniPlayerVisible) 78.dp else 0.dp
}
