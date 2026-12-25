package com.glassbook.app.ui

import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.glassbook.app.data.AppIcon
import com.glassbook.app.data.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The opening: the mark becomes the mini player's bubble, and the app is
 * through it.
 *
 * On the icon's ground, the headphones' band sweeps on round into a ring as it
 * comes to the middle, the cups and the book drawn in after it; the ring thins
 * to the bubble's weight and its nine scallops ripple out on a spring (the
 * mark from ic_mark.xml, the ring CookieShape's with the bubble's 3.5dp on
 * 58dp). Then the ring opens: it grows past the screen's corners with the app
 * inside it, the app coming up to full size as it does ([launchAppScale],
 * read by GlassBookActivity). GlassCast's opening, from this app's own mark.
 *
 * In the colors of the app icon that's on: its ground and its glyph's color,
 * so the icon that was tapped carries on into the opening.
 *
 * Drawn over the app, which is already composed underneath, so the first
 * screen's work happens behind it. It takes every touch until it's gone.
 * [onOpening] is when the ring starts to open: the app is showing from then.
 * The clock is the activity's, so the app's scale reads the same time. With
 * animations turned off on the phone, it's over at once.
 */
@Composable
fun SplashScreen(
    clock: Animatable<Float, AnimationVector1D>,
    onOpening: () -> Unit,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    var palette by remember { mutableStateOf<OpeningPalette?>(null) }
    LaunchedEffect(Unit) {
        // Which icon is on: a few calls to the package manager, off the main
        // thread. Until then it's the plain launch screen, as Android's own.
        val icon = withTimeoutOrNull(300) {
            withContext(Dispatchers.IO) { runCatching { AppIcons.current(context) }.getOrNull() }
        } ?: AppIcon.ORIGINAL
        palette = openingPalette(icon)
        val opener = launch {
            snapshotFlow { clock.value >= OpenAt }.first { it }
            onOpening()
        }
        clock.animateTo(EndAt, tween((EndAt * Pace * 1000).toInt(), easing = LinearEasing))
        if (opener.isActive) {
            opener.cancel()
            onOpening()
        }
        onFinished()
    }

    // Android's own launch screen is the app's plain ground (it shows on
    // warm starts too, when this doesn't play); the icon's ground comes up from it.
    val base = MaterialTheme.colorScheme.background
    val mark = androidx.compose.ui.res.painterResource(com.glassbook.app.R.drawable.ic_mark)
    Canvas(
        Modifier
            .fillMaxSize()
            // Nothing underneath takes a touch until it's gone.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
    ) {
        val colors = palette
        if (colors == null) drawRect(base) else drawOpening(clock.value, base, colors, mark)
    }
}

/** How big the app is at [u] on the opening's clock: small behind the mark, full size as the ring opens. */
fun launchAppScale(u: Float): Float = mix(0.84f, 1f, Emphasized.transform(span(u, OpenAt, EndAt)))

/** Seconds of the approved video per second shown: 15% quicker. */
private const val Pace = 0.85f

/** On the video's clock (seconds): where the ring starts to open, and where it's gone. */
private const val OpenAt = 1.95f
private const val EndAt = 2.62f

private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val DrawIn = CubicBezierEasing(0.3f, 0f, 0.6f, 1f)
private val ZoomIn = CubicBezierEasing(0.45f, 0f, 0.85f, 0.3f)

/** The opening's colors: the icon's ground, top to bottom, and its glyph. */
private class OpeningPalette(val top: Color, val middle: Color, val bottom: Color, val mark: Color)

/**
 * Each icon's colors, read off its picture: the ground down its middle and
 * the glyph. Glass glyphs are drawn solid, in the color they show as.
 */
private fun openingPalette(icon: AppIcon): OpeningPalette = when (icon) {
    AppIcon.ORIGINAL -> OpeningPalette(Color(0xFFFAAA3D), Color(0xFFF2833B), Color(0xFFEB6038), Color(0xFFFFFFFF))
    AppIcon.MIDNIGHT -> OpeningPalette(Color(0xFF23232C), Color(0xFF1A1C22), Color(0xFF1E1816), Color(0xFFEEA666))
    AppIcon.PAPER -> OpeningPalette(Color(0xFFFAF7EF), Color(0xFFF3F0E8), Color(0xFFEFE9E2), Color(0xFFD66C39))
    AppIcon.SEA_GLASS -> OpeningPalette(Color(0xFFFFCA95), Color(0xFFF8AB71), Color(0xFFEF874D), Color(0xFFFFF7EC))
    AppIcon.PEBBLE -> OpeningPalette(Color(0xFFF7F3EB), Color(0xFFF5EFE8), Color(0xFFF3EEE5), Color(0xFFAE4917))
    AppIcon.SHORE -> OpeningPalette(Color(0xFFFBF8F0), Color(0xFFF2EDE3), Color(0xFFEEE9DD), Color(0xFFCE9970))
    AppIcon.TIDE -> OpeningPalette(Color(0xFF332A26), Color(0xFF1E1816), Color(0xFF191514), Color(0xFFEDDFD4))
    AppIcon.LAGOON -> OpeningPalette(Color(0xFFB5D5EE), Color(0xFF8CB4DB), Color(0xFF6393C7), Color(0xFFF2FCFF))
    AppIcon.ROSE -> OpeningPalette(Color(0xFFF7C5D1), Color(0xFFE599B0), Color(0xFFD36F8E), Color(0xFFFFF4F6))
    AppIcon.AMBER -> OpeningPalette(Color(0xFFF5DCA7), Color(0xFFEABD78), Color(0xFFDB9743), Color(0xFFFFF9EB))
    AppIcon.MINT -> OpeningPalette(Color(0xFFBFE7D3), Color(0xFF91CAB0), Color(0xFF62AB89), Color(0xFFF0FFF5))
    AppIcon.LIQUID_GLASS -> OpeningPalette(Color(0xFFFDCD98), Color(0xFFF4A068), Color(0xFFE15623), Color(0xFF6A1E05))
    AppIcon.PRISM -> OpeningPalette(Color(0xFFFFCDA4), Color(0xFFE7BFB4), Color(0xFFBF8DC4), Color(0xFF45145F))
    AppIcon.CLEAR -> OpeningPalette(Color(0xFFC96A34), Color(0xFFC75F28), Color(0xFFE9A06C), Color(0xFFFFF2E2))
    AppIcon.DARK -> OpeningPalette(Color(0xFF472610), Color(0xFF381D0D), Color(0xFF250F0D), Color(0xFFFFF3E8))
    AppIcon.GRAPHITE -> OpeningPalette(Color(0xFF3B3D43), Color(0xFF232428), Color(0xFF0E0F11), Color(0xFFFDFDFF))
    AppIcon.OCEAN -> OpeningPalette(Color(0xFF4494F0), Color(0xFF2B66DC), Color(0xFF0E358B), Color(0xFFFDFDFF))
    AppIcon.EMBER -> OpeningPalette(Color(0xFFF57E5B), Color(0xFFE2486A), Color(0xFF8C1B53), Color(0xFFFDFDFF))
    AppIcon.EMERALD -> OpeningPalette(Color(0xFF56C285), Color(0xFF219A78), Color(0xFF065348), Color(0xFFFDFDFF))
}

/** The mark in its 24-unit viewport (ic_mark.xml): how far it reaches, and its headphones' band, a half circle. */
private const val MarkX0 = 2.0f
private const val MarkY0 = 3.82f
private const val MarkX1 = 22.0f
private const val MarkY1 = 20.3f
private const val BandX = 11.99f
private const val BandY = 11.96f
private const val BandR = 7.34f
private const val BandW = 1.64f

private const val Lobes = 9
private const val Depth = 0.06f

private fun span(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

/** The scallops' spring: settles with a little past their depth on the way. */
private fun scallopSpring(tau: Float, zeta: Float = 0.5f, omega: Float = 11f): Float {
    if (tau <= 0f) return 0f
    val wd = omega * sqrt(1f - zeta * zeta)
    return 1f - exp(-zeta * omega * tau) * (cos(wd * tau) + zeta / sqrt(1f - zeta * zeta) * sin(wd * tau))
}

/** The ring (or the arc on its way to being one): CookieShape's curve, from [a0] to [a1]. */
private fun ringPath(cx: Float, cy: Float, radius: Float, a0: Float, a1: Float, depth: Float, rot: Float, closed: Boolean): Path {
    val base = radius / (1f + depth)
    val steps = max(8, (kotlin.math.abs(a1 - a0) / (2f * PI.toFloat()) * 360f).toInt())
    val path = Path()
    for (i in 0..steps) {
        val t = a0 + (a1 - a0) * i / steps
        val r = base * (1f + depth * cos(Lobes * (t + rot)))
        val x = cx + r * cos(t)
        val y = cy + r * sin(t)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    if (closed) path.close()
    return path
}

private fun DrawScope.drawOpening(u: Float, base: Color, colors: OpeningPalette, mark: androidx.compose.ui.graphics.painter.Painter) {
    val w = size.width
    val h = size.height
    val s = min(w, h)
    val unit = s * 0.42f / max(MarkX1 - MarkX0, MarkY1 - MarkY0)
    val ox = w / 2f - (MarkX0 + (MarkX1 - MarkX0) / 2f) * unit
    val oy = h / 2f - (MarkY0 + (MarkY1 - MarkY0) / 2f) * unit

    val band = Offset(ox + BandX * unit, oy + BandY * unit)

    val center = Offset(w / 2f, h / 2f)
    val ringD = s * 0.42f
    val wRing = ringD * 3.5f / 58f
    val rRing = ringD / 2f - wRing / 2f

    val move = Emphasized.transform(span(u, 0.30f, 1.25f))
    val sweep = Emphasized.transform(span(u, 0.32f, 1.35f))
    val absorb = DrawIn.transform(span(u, 0.28f, 0.92f))
    val thin = Emphasized.transform(span(u, 0.22f, 0.95f))
    val depth = Depth * scallopSpring(u - 1.12f)
    val rot = 0.30f * Emphasized.transform(span(u, 1.12f, 2.4f)) + 0.05f * max(0f, u - 1.12f)
    val zoom = ZoomIn.transform(span(u, OpenAt, EndAt))

    val ground = Brush.verticalGradient(0f to colors.top, 0.5f to colors.middle, 1f to colors.bottom)
    val ink = colors.mark
    val round = { width: Float -> Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round) }

    if (zoom > 0f) {
        // The ring opening: the app inside it (the ground there fading off
        // as it starts), the ring carried out past the corners, thickening
        // as it comes closer, then gone.
        val reach = hypot(w / 2f, h / 2f) * 1.2f / rRing
        val ring = ringPath(center.x, center.y, rRing * mix(1f, reach, zoom), -PI.toFloat() / 2f, 1.5f * PI.toFloat(), depth, rot, true)
        clipPath(ring, ClipOp.Difference) { drawRect(ground) }
        val inside = 1f - span(zoom, 0f, 0.12f)
        if (inside > 0f) clipPath(ring) { drawRect(ground, alpha = inside) }
        val ringAlpha = 1f - span(zoom, 0.45f, 0.85f)
        if (ringAlpha > 0f) drawPath(ring, ink.copy(alpha = ringAlpha), style = round(wRing * mix(1f, 4f, zoom)))
        return
    }

    // The ground and the mark come up from the plain launch screen.
    val shown = span(u, 0f, 0.14f)
    if (shown < 1f) drawRect(base)
    drawRect(ground, alpha = shown)

    // The cups and the book, drawn into the middle: the mark from the foot of
    // its band down, going with the band and into it.
    val cx = mix(band.x, center.x, move)
    val cy = mix(band.y, center.y, move)
    if (absorb < 1f) {
        val k = 1f - absorb
        val side = 24f * unit
        withTransform({
            translate(cx - BandX * unit, cy - BandY * unit)
            scale(k, k, Offset(BandX * unit, BandY * unit))
            clipRect(0f, (BandY - 0.62f) * unit, side, side)
        }) {
            with(mark) { draw(Size(side, side), alpha = shown * minOf(1f, k * 2.2f), colorFilter = ColorFilter.tint(ink)) }
        }
    }

    // The band, sweeping on round into the ring.
    val a0 = -PI.toFloat()
    val closed = sweep >= 0.9995f
    val a1 = if (closed) a0 + 2f * PI.toFloat() else sweep * PI.toFloat()
    val arc = ringPath(cx, cy, mix(BandR * unit, rRing, move), a0, a1, depth, rot, closed)
    drawPath(arc, ink.copy(alpha = shown), style = if (sweep > 0.02f) round(mix(BandW * unit, wRing, thin)) else Stroke(BandW * unit, cap = StrokeCap.Butt))
}
