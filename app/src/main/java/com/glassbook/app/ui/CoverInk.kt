package com.glassbook.app.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.core.graphics.ColorUtils
import com.glassbook.app.R
import com.glassbook.app.ui.theme.AccentOrange
import com.glassbook.app.ui.theme.AccentOrangeLight
import com.glassbook.app.ui.theme.LocalIsDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * What's written over a cover's blur, and on buttons in a cover's colors: the
 * part of a book's look that GlassCast's Artwork.kt doesn't have.
 */

/**
 * Near-black or white, whichever reads on [fill]. The crossover sits a little
 * above the point of equal contrast, so a saturated orange or blue keeps a
 * white glyph and only pale fills take a dark one.
 */
fun glyphOn(fill: Color): Color = if (fill.lightness() > 0.30f) Color(0xFF16161A) else Color.White

/** How light a color looks (the standard's relative luminance, not the quick sum in Artwork.kt). */
private fun Color.lightness(): Float = ColorUtils.calculateLuminance(android.graphics.Color.rgb((red * 255f + 0.5f).toInt(), (green * 255f + 0.5f).toInt(), (blue * 255f + 0.5f).toInt())).toFloat()

/** How far apart two colors are to read by, 1 to 21. */
internal fun contrast(a: Color, b: Color): Float {
    val la = a.lightness()
    val lb = b.lightness()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
}

private const val TINT_FADE_MS = 260

/** A cover's colors, each on its way to the next cover's: a short fade when they're new, none when they were known. */
@Composable
fun rememberFadingColors(url: String?, dark: Boolean = LocalIsDark.current): ArtworkColors {
    val (target, known) = rememberArtworkColors(url, dark, com.glassbook.app.ui.theme.LocalBrandAccent.current)
    val spec: AnimationSpec<Color> = if (known) snap() else tween(TINT_FADE_MS)
    return target.copy(
        background = animateColorAsState(target.background, spec, label = "background").value,
        wash = animateColorAsState(target.wash, spec, label = "wash").value,
        elevated = animateColorAsState(target.elevated, spec, label = "elevated").value,
        accent = animateColorAsState(target.accent, spec, label = "accent").value,
        meshBase = animateColorAsState(target.meshBase, spec, label = "meshBase").value,
        meshAccent = animateColorAsState(target.meshAccent, spec, label = "meshAccent").value
    )
}

// ------------------------------------------------------------------ text over a cover's blur

/**
 * A cover's average color, as its blur shows it: over the whole cover, its
 * right half (where a card's text sits beside the cover), and its lower part
 * (where a page header's title sits as the blur fades out).
 */
@Immutable
data class CoverTone(val whole: Color, val right: Color, val lower: Color)

private val toneCache = object : LruCache<String, CoverTone>(256) {}

/** The cover's tone, measured once off the main thread and cached; null until then. */
@Composable
fun rememberCoverTone(url: String?): CoverTone? {
    val store = LocalImageStore.current
    var tone by remember(url) { mutableStateOf(url?.let { toneCache.get(it) }) }
    LaunchedEffect(url) {
        if (tone != null || url.isNullOrBlank()) return@LaunchedEffect
        val measured = withContext(Dispatchers.Default) {
            val bitmap = store.load(url, 48) ?: return@withContext null
            runCatching { measureTone(bitmap) }.getOrNull()
        } ?: return@LaunchedEffect
        toneCache.put(url, measured)
        tone = measured
    }
    return tone
}

private fun measureTone(bitmap: Bitmap): CoverTone {
    val n = 24
    val small = Bitmap.createScaledBitmap(bitmap, n, n, true)
    val px = IntArray(n * n)
    small.getPixels(px, 0, n, 0, 0, n, n)
    fun average(include: (x: Int, y: Int) -> Boolean): Color {
        var r = 0L
        var g = 0L
        var b = 0L
        var count = 0
        for (y in 0 until n) for (x in 0 until n) {
            if (!include(x, y)) continue
            val c = px[y * n + x]
            r += (c shr 16) and 0xFF
            g += (c shr 8) and 0xFF
            b += c and 0xFF
            count++
        }
        val k = count.coerceAtLeast(1)
        return Color((r / k).toInt(), (g / k).toInt(), (b / k).toInt())
    }
    return CoverTone(
        whole = average { _, _ -> true },
        right = average { x, y -> x >= n / 2 && y in n / 5 until n * 4 / 5 },
        lower = average { _, y -> y >= n * 3 / 5 }
    )
}

/**
 * Colors for text that sits on a cover's own blur: a ground, a veil laid over
 * the blur, and ink that reads on it.
 *
 * 0.7 took text colors from the theme alone, so in light mode a black cover
 * like The Wax Child put near-black text on a near-black blur. Now the choice
 * comes from what's really under the text: the cover's measured tone there.
 * It leans toward the theme (in dark mode only a light cover gets dark text;
 * in light mode only a dark cover gets white), and the veil darkens or lightens
 * the blur toward whichever ink won, so a busy cover still leaves a margin.
 * The accent is checked against the ground too, and gives way to the plain
 * ink if it wouldn't read.
 */
@Immutable
data class CoverInk(
    val ground: Color,
    val veil: Color,
    val content: Color,
    val contentVariant: Color,
    val accent: Color,
    val onAccent: Color,
    val whiteText: Boolean
)

/** For a card that's the cover's blur all over, with its text beside the cover (the right half). */
@Composable
fun rememberCardInk(url: String?): CoverInk {
    val themeDark = LocalIsDark.current
    val tone = rememberCoverTone(url)
    val (onDark, _) = rememberArtworkColors(url, dark = true, brand = AccentOrange)
    val (onLight, _) = rememberArtworkColors(url, dark = false, brand = AccentOrangeLight)
    return remember(tone, onDark, onLight, themeDark) {
        val under = tone?.right ?: if (themeDark) Color(0xFF2C2C33) else Color(0xFFDCDCE2)
        val whiteText = under.lightness() < if (themeDark) 0.40f else 0.12f
        val veil = if (whiteText) Color.Black.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.52f)
        inkFor(veil.compositeOver(under), veil, whiteText, onDark, onLight)
    }
}

/**
 * For a page header's text, where the cover's blur is fading into the page:
 * [share] is how much of the blur is left at that line (the title sits higher
 * in the fade than the author, the author higher than the details).
 */
@Composable
fun rememberHeaderInk(url: String?, page: Color, share: Float): CoverInk {
    val themeDark = LocalIsDark.current
    val tone = rememberCoverTone(url)
    val (onDark, _) = rememberArtworkColors(url, dark = true, brand = AccentOrange)
    val (onLight, _) = rememberArtworkColors(url, dark = false, brand = AccentOrangeLight)
    return remember(tone, page, share, onDark, onLight, themeDark) {
        val under = tone?.lower?.let { lerp(page, it, share) } ?: page
        val white = contrast(Color.White, under)
        val dark = contrast(InkDark, under)
        // Ties go to the theme's own ink, so a header doesn't flip on a close call.
        val whiteText = if (themeDark) white >= dark * 0.8f else white > dark * 1.25f
        inkFor(under, Color.Transparent, whiteText, onDark, onLight)
    }
}

private val InkDark = Color(0xFF101014)

private fun inkFor(ground: Color, veil: Color, whiteText: Boolean, onDark: ArtworkColors, onLight: ArtworkColors): CoverInk {
    val p = if (whiteText) onDark else onLight
    val accent = if (contrast(p.accent, ground) >= 3f) p.accent else p.content
    return CoverInk(
        ground = ground,
        veil = veil,
        content = p.content,
        contentVariant = p.contentVariant,
        accent = accent,
        onAccent = glyphOn(accent),
        whiteText = whiteText
    )
}

// ------------------------------------------------------------------ the corner check

/**
 * Mean luminance of the bottom-right 38% of a cover: the region a corner
 * button covers. A cover with a bright Audible stripe in that corner gave a
 * yellow button on a yellow stripe, because the accent comes from the whole
 * jacket.
 */
fun cornerLuminance(bitmap: Bitmap?): Float? {
    if (bitmap == null) return null
    return runCatching {
        val w = (bitmap.width * 0.38f).toInt().coerceIn(1, bitmap.width)
        val h = (bitmap.height * 0.38f).toInt().coerceIn(1, bitmap.height)
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, bitmap.width - w, bitmap.height - h, w, h)
        var sum = 0.0
        pixels.forEach { sum += ColorUtils.calculateLuminance(it or (0xFF shl 24)) }
        (sum / pixels.size.coerceAtLeast(1)).toFloat()
    }.getOrNull()
}

/** The accent where it reads against that corner; otherwise a plain white or near-black. */
fun visibleOn(accent: Color, against: Float?): Pair<Color, Color> {
    if (against == null) return accent to glyphOn(accent)
    val la = accent.lightness()
    val ratio = (maxOf(la, against) + 0.05f) / (minOf(la, against) + 0.05f)
    if (ratio >= 1.8f) return accent to glyphOn(accent)
    return if (against > 0.4f) Color(0xFF16161A) to Color.White else Color.White to Color(0xFF16161A)
}

/** The app's mark, quiet, where there's nothing to show. */
@Composable
fun CoverPlaceholder(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_mark),
        contentDescription = null,
        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
        modifier = modifier
    )
}
