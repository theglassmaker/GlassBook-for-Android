package com.glassbook.app.ui

import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.abs
import kotlin.math.PI
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

/**
 * Shared-element plumbing.
 *
 * A shared element needs two things wherever it appears: the SharedTransition
 * layout that spans both screens, and the AnimatedVisibility scope of whichever
 * screen it belongs to — the one that is entering or leaving. Both are
 * provided here as composition locals, so any artwork in the app can opt in
 * with one modifier and no screen has to thread scopes through its parameters.
 *
 * When either is missing (a preview, a screen outside any transition) the
 * modifier does nothing, rather than crashing.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/** The page-level scope: the AnimatedContent that swaps Listen Now, Library, a book, Search. */
val LocalNavScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The player's scope: the mini player and the full player hand the cover between them. */
val LocalPlayerScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * The now-playing cover's key. The card and the bubble are one element
 * (MiniPlayer morphs between them), so there is one cover, one key, and the
 * full player grows from wherever that cover is at the time.
 */
const val MiniArtKey = "now-playing-art"

/**
 * Which tab a page belongs to. A book's cover key includes it, so a book on
 * Listen Now and the same book in the Library are different elements: when
 * the tab changes and both pages are briefly on screen, the cover doesn't fly
 * from one to the other.
 */
val LocalTabKey = compositionLocalOf { 0 }

/**
 * How deep the page is in its tab's stack: 0 for the tab's own page, 1 for a
 * book opened from it, and so on. Part of every cover key, so a cover key
 * belongs to exactly one page.
 */
val LocalPageDepth = compositionLocalOf { 0 }

/** A book's cover on the current tab and page. Tiles add a slot to it (see [slotKey]). */
@Composable
fun coverKey(bookId: String) = "cover:$bookId@${LocalTabKey.current}.${LocalPageDepth.current}"

/**
 * One particular tile's cover: the book, the tab, the page, and which part of
 * the page it's in. The same book can be on a page twice (the large card on
 * Listen Now and its tile under Recently added), and each needs its own key.
 */
@Composable
fun slotKey(bookId: String, slot: String) = "${coverKey(bookId)}#$slot"

/**
 * How covers fly, and why it's set up this way.
 *
 * A flight needs two shared elements with the same key, one on the page
 * leaving and one on the page arriving, and the one leaving has to have been
 * laid out at least once so its starting bounds are known.
 *
 * 0.6 gave every cover a key per book and tab, so any book on both pages flew,
 * not just the one tapped. 0.7 fixed that by switching a tile's shared element
 * on only as it was tapped, in the same frame the page changed; its starting
 * bounds didn't exist yet, so the cover jumped to the new page instead of
 * flying. Back still flew, because the page header had been there all along.
 *
 * Now every tile is a shared element all the time, but its key includes the
 * page's depth, so no two pages ever share a tile key. The only matching pair
 * is a page's header and the tile it was opened from: the tile writes its key
 * to [CoverFlight] as it's tapped, the root keeps it with the page it opens,
 * and the header uses it (see [flightTarget]).
 */
object CoverFlight {
    /** The key of the tile tapped last. Read by the root when it opens a page; not state. */
    @JvmField var key: String? = null
}

/** The flight key the page being shown was opened with: its header cover is the other end. */
val LocalPageFlight = compositionLocalOf<String?> { null }

/** A tile's cover, always ready to fly. */
@Composable
fun Modifier.flightSource(key: String, clip: Shape): Modifier =
    sharedArtwork(key, LocalNavScope.current, clip = clip)

/** A page's header cover, landing place for the flight that opened the page. */
@Composable
fun Modifier.flightTarget(clip: Shape): Modifier {
    val key = LocalPageFlight.current ?: return this
    return sharedArtwork(key, LocalNavScope.current, clip = clip)
}

/**
 * spring(0.86, 320): slightly underdamped, so the cover arrives, overshooting
 * a hair and settling. A tween here reads as a zoom effect rather than an
 * object moving.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
private val ArtBounds = BoundsTransform { _: Rect, _: Rect ->
    spring(dampingRatio = 0.86f, stiffness = 320f)
}

/**
 * [clip] shapes the cover *while it flies*. In flight it's drawn on the
 * transition's overlay, above everything, and the clip its home gives it
 * doesn't reach there — so without this, the mini player's cover traveled as
 * a hard-cornered square and only took its shape once it landed.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedArtwork(key: String, scope: AnimatedVisibilityScope?, clip: Shape? = null): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val visibility = scope ?: return this
    return with(shared) {
        if (clip != null) {
            this@sharedArtwork.sharedElement(
                state = rememberSharedContentState(key),
                animatedVisibilityScope = visibility,
                boundsTransform = ArtBounds,
                clipInOverlayDuringTransition = OverlayClip(clip)
            )
        } else {
            this@sharedArtwork.sharedElement(
                state = rememberSharedContentState(key),
                animatedVisibilityScope = visibility,
                boundsTransform = ArtBounds
            )
        }
    }
}

/**
 * The mini player cover's shape right now, for the flight to land on. Written
 * by MiniPlayer each time it draws — a plain field, so writing it costs
 * nothing and recomposes nothing; the flight's clip reads it every frame.
 */
internal object MiniArtShape {
    /** Corner radius as a fraction of the cover's side: 0.25 on the card, 0.5 in the bubble. */
    @JvmField var roundness: Float = 0.25f
    /** How far into the bubble it is: 0 card, 1 bubble (scalloped). */
    @JvmField var bubble: Float = 0f
    /** The bubble's current spin, so the scallops line up on landing. */
    @JvmField var rotation: Float = 0f
    /**
     * The player's cover corner in pixels: 0 for the Original look's
     * full-bleed cover, the inset cover's rounding in Sea Glass. Written by
     * the player.
     */
    @JvmField var bigCorner: Float = 0f
    /** Sea Glass: the bubble is a pebble (seaBubbleOutline), at this turn. */
    @JvmField var sea: Boolean = false
    @JvmField var seaTurn: Float = 0f
}

/**
 * The now-playing cover's shape in flight, between the player and the mini
 * player. Worked out from its size at each frame: square-cornered at the
 * player's size (the player's cover is full-bleed), and arriving at exactly the
 * mini player's current shape. The same clip serves the opening flight, in
 * reverse.
 *
 * To the card it rounds into a 12dp-cornered square. To the bubble it can't
 * just round off, or it lands as a plain circle and the scallops pop in after:
 * it's drawn as a superellipse — near-rectangular while large, relaxing into a
 * circle as it shrinks — with the scallops growing in over the last part of the
 * trip at the bubble's own spin. On landing it is, point for point, the path
 * the bubble draws (see cookiePath).
 */
internal val FlightClip: Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val side = minOf(size.width, size.height)
        val small = with(density) { 48.dp.toPx() }
        val big = with(density) { 280.dp.toPx() }
        val t = ((big - side) / (big - small)).coerceIn(0f, 1f)
        if (MiniArtShape.bubble >= 1f) {
            if (MiniArtShape.sea) {
                // From the player's rounded cover into the bubble's pebble:
                // the corners round off and the edge starts to wander as it
                // shrinks, arriving as exactly the bubble's outline.
                val path = Path()
                val k = t * t * (3f - 2f * t)
                seaBubbleOutline(
                    path, size.width, size.height, density.density,
                    e = k, cornerDp = MiniArtShape.bigCorner / density.density, turn = MiniArtShape.seaTurn
                )
                return Outline.Generic(path)
            }
            return Outline.Generic(bubbleFlightPath(size, t))
        }
        val radius = MiniArtShape.bigCorner * (1f - t) + MiniArtShape.roundness * side * t * t
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius)))
    }
}

private fun bubbleFlightPath(size: Size, t: Float): Path {
    // Squareness: a superellipse exponent from 24 (all but a rectangle) down
    // to 2 (an ellipse — a circle once the bounds are square), done by 70%.
    val relax = (t / 0.7f).coerceIn(0f, 1f)
    val n = 24.0 + (2.0 - 24.0) * (1f - (1f - relax) * (1f - relax))
    // Scallops grow in over the last 40%, eased at both ends.
    val g = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)
    val depth = CookieDepth * g * g * (3f - 2f * g)
    val a = size.width / 2.0
    val b = size.height / 2.0
    val steps = 96
    val path = Path()
    for (i in 0..steps) {
        val theta = -PI / 2 + 2 * PI * i / steps
        val c = abs(cos(theta))
        val s = abs(sin(theta))
        // Superellipse radius in this direction; written as a·b / (…)^(1/n)
        // so the powers stay in range at any size.
        val se = a * b / ((b * c).pow(n) + (a * s).pow(n)).pow(1.0 / n)
        // As cookiePath: shrunk by the depth so the crests land on the edge.
        val r = se * (1.0 + depth * cos(CookieLobes * (theta + MiniArtShape.rotation))) / (1.0 + depth)
        val x = (a + r * cos(theta)).toFloat()
        val y = (b + r * sin(theta)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}
