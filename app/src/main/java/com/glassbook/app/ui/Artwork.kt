package com.glassbook.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import com.glassbook.app.R
import com.glassbook.app.data.CoverStore
import com.glassbook.app.ui.theme.LocalIsDark
import com.glassbook.app.ui.theme.Orange500
import com.glassbook.app.ui.theme.OrangeLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sqrt

val LocalCoverStore = staticCompositionLocalOf<CoverStore> { error("No CoverStore") }

/** The store's covers by URL, and pictures in update notes (1.0: GlassCast's loader, in place of Coil). */
val LocalImageStore = staticCompositionLocalOf<com.glassbook.app.data.ImageStore> { error("No ImageStore") }

/** Set by GlassBookApp: the one ImageStore, for code that has a path but no composition. */
@Volatile
internal var remoteImages: com.glassbook.app.data.ImageStore? = null

/** What reads on the pale chrome. */
val ChromeInk = Color(0xFF16141A)

/**
 * The tab bar's pale version, for a dark page (see GlassBookRoot, chromeMix):
 * the mini player's pale card is [ArtworkColors.chromeButton], and the bar
 * sits a step lighter under it, so the two still stack as one object.
 */
val ArtworkColors.chromeBarPale: Color
    get() = accent.withHsl({ it.coerceIn(0.16f, 0.48f) }, { 0.90f })

/** GlassCast's names, for code shared with it: GlassBook's player has no mesh, so these are the page's own colors. */
val ArtworkColors.meshAccent: Color get() = accent
val ArtworkColors.mesh: List<Color> get() = listOf(background, wash, elevated, accent)

/**
 * An accent made fit to be the whole app's primary for this theme (dynamic
 * color): saturated enough to be a color, and light or deep enough to read on
 * the app's own ground.
 */
fun themeAccent(accent: Color, darkTheme: Boolean): Color = accent.withHsl(
    saturation = { it.coerceIn(0.50f, 0.95f) },
    lightness = { if (darkTheme) it.coerceIn(0.56f, 0.74f) else it.coerceIn(0.28f, 0.42f) }
)

/*
 * Covers by URL: the store's books in Discover, Search and the store page.
 * Everything that takes a cover path (Artwork, the palette, the backdrop)
 * takes a URL too, and fetches it through the ImageStore (GlassCast's: a disk
 * cache, decoded at about the drawn size, as a software bitmap so the palette
 * can read its pixels, and one instance per URL and size so a page you return
 * to shows its covers on the first frame).
 */

fun isRemoteCover(path: String?): Boolean =
    path != null && (path.startsWith("https://") || path.startsWith("http://"))

/** Cache only. Safe on the main thread. */
internal fun peekCover(store: CoverStore, path: String?, px: Int): Bitmap? =
    if (isRemoteCover(path)) remoteImages?.peek(path!!, px) else store.peek(path, px)

/** A cover by file path or URL, decoded at about [px]. Suspends; never call it in composition. */
internal suspend fun loadCover(context: Context, store: CoverStore, path: String?, px: Int): Bitmap? {
    if (path.isNullOrBlank()) return null
    if (!isRemoteCover(path)) return withContext(Dispatchers.IO) { store.load(path, px) }
    val images = remoteImages ?: (context.applicationContext as? com.glassbook.app.GlassBookApp)?.images ?: return null
    return images.load(path, px)
}

/**
 * A book's colors, as a finished set rather than raw swatches for each screen
 * to interpret.
 *
 * **Hue and saturation come from the cover; lightness is pinned by the
 * theme.** The page is legible by construction, and the hue is what makes it
 * this book's page. On top of the version GlassBook had, this brings over what
 * GlassCast fixed since:
 *
 * - **Chroma, not HSL saturation.** HSL calls a pale cream half saturated;
 *   ranked by that, a cream won the accent and turned olive. Chroma is the
 *   distance between a color's strongest and weakest channel, which is what
 *   the eye reads as "colorful". Under 0.14 a color is a neutral.
 * - **Hue families.** The quantizer hands a cover's main color back as several
 *   near-identical swatches, each with a small share, so swatches are pooled
 *   into 30° families, neutrals in a family of their own, before anything is
 *   ranked.
 * - **Ground** is the biggest colored family, as long as color is at least a
 *   fifth of the cover. Otherwise the cover is mostly black, white or gray and
 *   the page stays neutral.
 * - **Accent** is the family with the best chroma × √population among those
 *   covering 4% of the cover (then 1.5%; below that, orange). The square root
 *   stops a huge flat area winning on size alone without letting a speck win.
 * - **No gray is inflated into a hue**: saturation is capped so the result is
 *   never more than 1.5× as colorful as its source, and a neutral source stays
 *   under 0.08.
 * - **Yellows turn gold** at every lightness. Audiobook covers are full of
 *   yellow type, and yellow at a pinned lightness is either a highlighter or
 *   khaki.
 */
@Immutable
data class ArtworkColors(
    /** The page ground: L 0.13 dark, 0.91 light. */
    val background: Color,
    /** What the cover's bottom edge blurs down to. See [bottomEdgeColor]. */
    val wash: Color,
    /** Pills and buttons on [background]: L 0.22 dark, 0.83 light. */
    val elevated: Color,
    /** Play, scrubber, links. */
    val accent: Color,
    val content: Color,
    val contentVariant: Color,
    val divider: Color,
    /** The mini player's card. Dark in both themes, in the cover's hue. */
    val chromeSurface: Color,
    /** The tab bar: the same hue, a step darker, so the two stack as one object. */
    val chromeBar: Color,
    /** The player's pull-up panel. */
    val panelSurface: Color,
    /** Filled buttons on the chrome: a pale tone of the accent. Cider's pink pill. */
    val chromeButton: Color,
    /**
     * The color around the cover's edges, as printed: its background. Null when
     * the edges are too mixed to have one. See [playButton].
     */
    val coverBackground: Color? = null
) {
    /** White or near-black, whichever reads on [accent]. */
    val onAccent: Color
        get() = glyphOn(accent)

    /**
     * The book page's Play button and its glyph.
     *
     * The cover's own background color, so the button looks like it belongs to
     * the jacket. If that doesn't stand out from [page] (a white cover on a
     * light page), the accent; if that doesn't either, black or white.
     */
    fun playButton(page: Color): Pair<Color, Color> {
        val fill = listOfNotNull(coverBackground, accent).firstOrNull { contrast(it, page) >= PLAY_CONTRAST }
            ?: if (page.luminance() > 0.4f) Color(0xFF16161A) else Color.White
        return fill to glyphOn(fill)
    }
}

private const val PALETTE_PX = 128
private const val NEUTRAL_CHROMA = 0.14f
private const val PLAY_CONTRAST = 1.6f

/** The shape every caller gets before the cover has been read. */
private fun neutralColors(dark: Boolean): ArtworkColors {
    val brand = if (dark) Orange500 else OrangeLight
    return if (dark) {
        ArtworkColors(
            background = Color(0xFF17171B),
            wash = Color(0xFF202027),
            elevated = Color(0xFF2C2C33),
            accent = brand,
            content = Color.White,
            contentVariant = Color.White.copy(alpha = 0.80f),
            divider = Color.White.copy(alpha = 0.12f),
            chromeSurface = Color(0xFF34343A),
            chromeBar = Color(0xFF232227),
            panelSurface = Color(0xFF1E1E22),
            chromeButton = Color(0xFFFFD199)
        )
    } else {
        ArtworkColors(
            background = Color(0xFFF3F3F5),
            wash = Color(0xFFE7E7EB),
            elevated = Color(0xFFDCDCE2),
            accent = brand,
            content = Color(0xFF101014),
            contentVariant = Color(0xFF101014).copy(alpha = 0.70f),
            divider = Color(0xFF101014).copy(alpha = 0.10f),
            chromeSurface = Color(0xFF34343A),
            chromeBar = Color(0xFF232227),
            panelSurface = Color(0xFF1E1E22),
            chromeButton = Color(0xFFFFD199)
        )
    }
}

private val paletteCache = object : LruCache<String, ArtworkColors>(128) {}

/** Colors for a cover in light or dark, from the cache only. Never decodes. */
fun peekArtworkColors(path: String?, dark: Boolean): ArtworkColors? =
    path?.let { paletteCache.get("$it@${if (dark) "d" else "l"}") }

/**
 * Colors for a cover, and whether they were already known.
 *
 * Never decodes in composition: the first frame gets the cache's answer (or
 * the neutral set), the read happens off the main thread. When the answer was
 * cached up front, callers snap rather than crossfade; there's nothing to
 * fade from, and animating anyway just delays a surface that could already be
 * right. Only a cover seen for the first time fades in.
 */
@Composable
fun rememberArtworkPalette(path: String?, dark: Boolean = LocalIsDark.current): Pair<ArtworkColors, Boolean> {
    val store = LocalCoverStore.current
    val context = LocalContext.current
    val key = "${path.orEmpty()}@${if (dark) "d" else "l"}"
    val seed = remember(key) { path?.let { paletteCache.get(key) } }
    val knownUpFront = remember(key) { seed != null }
    var colors by remember(key) { mutableStateOf(seed ?: neutralColors(dark)) }

    LaunchedEffect(key) {
        if (path.isNullOrBlank() || paletteCache.get(key) != null) return@LaunchedEffect
        val extracted = withContext(Dispatchers.Default) {
            val bitmap = loadCover(context, store, path, PALETTE_PX) ?: return@withContext null
            runCatching { extract(bitmap, dark) }.getOrNull()
        } ?: return@LaunchedEffect
        paletteCache.put(key, extracted)
        colors = extracted
    }
    return colors to knownUpFront
}

/** The same, every color animated: snapped when cached, a short fade when new. */
@Composable
fun rememberArtworkColors(path: String?, dark: Boolean = LocalIsDark.current): ArtworkColors {
    val (target, known) = rememberArtworkPalette(path, dark)
    val spec: AnimationSpec<Color> = if (known) snap() else tween(TINT_FADE_MS)
    return ArtworkColors(
        background = animateColorAsState(target.background, spec, label = "background").value,
        wash = animateColorAsState(target.wash, spec, label = "wash").value,
        elevated = animateColorAsState(target.elevated, spec, label = "elevated").value,
        accent = animateColorAsState(target.accent, spec, label = "accent").value,
        content = target.content,
        contentVariant = target.contentVariant,
        divider = target.divider,
        chromeSurface = animateColorAsState(target.chromeSurface, spec, label = "chromeSurface").value,
        chromeBar = animateColorAsState(target.chromeBar, spec, label = "chromeBar").value,
        panelSurface = animateColorAsState(target.panelSurface, spec, label = "panel").value,
        chromeButton = animateColorAsState(target.chromeButton, spec, label = "chromeButton").value,
        coverBackground = target.coverBackground
    )
}

private const val TINT_FADE_MS = 260

// ------------------------------------------------------------------ extraction

private class Family {
    var population = 0
    var best: Palette.Swatch? = null
    var bestScore = -1f
    var r = 0.0
    var g = 0.0
    var b = 0.0

    fun add(swatch: Palette.Swatch, chroma: Float) {
        val pop = swatch.population
        population += pop
        val c = Color(swatch.rgb)
        r += c.red * pop
        g += c.green * pop
        b += c.blue * pop
        val score = chroma * sqrt(pop.toFloat())
        if (score > bestScore) {
            bestScore = score
            best = swatch
        }
    }

    /** The family's average, weighted by area: what it looks like as a whole. */
    fun mean(): Color {
        val n = population.coerceAtLeast(1).toDouble()
        return Color((r / n).toFloat(), (g / n).toFloat(), (b / n).toFloat())
    }

    /** Its most characteristic swatch: colorful and well represented. */
    fun representative(): Color = best?.let { Color(it.rgb) } ?: mean()
}

private fun extract(bitmap: Bitmap, dark: Boolean): ArtworkColors {
    /*
     * Filters cleared from the start, not only as a retry. Palette's default
     * filter drops near-black and near-white, which is how a cover four fifths
     * black came out "mostly blue", and it also drops a band of oranges and
     * browns near skin tone, which on audiobook jackets is often the title.
     * Every pixel counts toward a family's share here.
     */
    val found = Palette.from(bitmap).clearFilters().maximumColorCount(24).generate().swatches
    if (found.isEmpty()) return neutralColors(dark)

    val neutral = Family()
    val families = HashMap<Int, Family>()
    found.forEach { swatch ->
        val color = Color(swatch.rgb)
        val chroma = color.chroma()
        if (chroma < NEUTRAL_CHROMA) {
            neutral.add(swatch, chroma)
        } else {
            val hue = FloatArray(3).also { ColorUtils.colorToHSL(swatch.rgb, it) }[0]
            families.getOrPut((hue / 30f).toInt().coerceIn(0, 11)) { Family() }.add(swatch, chroma)
        }
    }
    val total = (neutral.population + families.values.sumOf { it.population }).coerceAtLeast(1)
    val colored = total - neutral.population

    // Ground: the biggest colored family, if color is at least a fifth of the cover.
    val groundFamily = families.values.maxByOrNull { it.population }
        ?.takeIf { neutral.population <= colored * 4 }
    val ground = groundFamily?.mean() ?: neutral.mean()

    // Accent: chroma × √population among families with a real share of the cover.
    fun rank(f: Family) = f.representative().chroma() * sqrt(f.population.toFloat())
    val accentFamily = families.values.filter { it.population >= total * 0.04f }.maxByOrNull(::rank)
        ?: families.values.filter { it.population >= total * 0.015f }.maxByOrNull(::rank)
    val brand = if (dark) Orange500 else OrangeLight
    val accentSource = accentFamily?.representative()

    val edge = bitmap.bottomEdgeColor()
    val coverBackground = bitmap.edgeBackground()

    val accent = accentSource?.let {
        if (dark) it.withHsl({ s -> s.coerceAtLeast(0.55f) }, { l -> l.coerceIn(0.62f, 0.78f) })
        else it.withHsl({ s -> s.coerceAtLeast(0.50f) }, { l -> l.coerceIn(0.30f, 0.44f) })
    } ?: brand

    // Chrome: the cover's hue at a fixed lightness, dark in both themes.
    val chromeSurface = ground.withHsl({ it.coerceAtMost(0.36f) }, { 0.22f })
    val chromeBar = ground.withHsl({ it.coerceAtMost(0.32f) }, { 0.14f })
    val panelSurface = ground.withHsl({ it.coerceAtMost(0.30f) }, { 0.12f })
    val chromeButton = (accentSource ?: Orange500).withHsl({ it.coerceIn(0.22f, 0.62f) }, { 0.82f })

    return if (dark) {
        ArtworkColors(
            background = ground.withHsl({ it.coerceIn(0.20f, 0.62f) }, { 0.13f }),
            wash = edge.withHsl({ it.coerceIn(0.18f, 0.58f) }, { it.coerceIn(0.14f, 0.26f) }),
            elevated = ground.withHsl({ it.coerceIn(0.20f, 0.62f) }, { 0.22f }),
            accent = accent,
            content = Color.White,
            // 0.80, not the usual 0.60: a tint is a colored ground, not black,
            // so secondary text needs more of the content color to separate.
            contentVariant = Color.White.copy(alpha = 0.80f),
            divider = Color.White.copy(alpha = 0.12f),
            chromeSurface = chromeSurface,
            chromeBar = chromeBar,
            panelSurface = panelSurface,
            chromeButton = chromeButton,
            coverBackground = coverBackground
        )
    } else {
        ArtworkColors(
            background = ground.withHsl({ it.coerceIn(0.16f, 0.52f) }, { 0.91f }),
            wash = edge.withHsl({ it.coerceIn(0.14f, 0.48f) }, { it.coerceIn(0.78f, 0.90f) }),
            elevated = ground.withHsl({ it.coerceIn(0.16f, 0.52f) }, { 0.83f }),
            accent = accent,
            content = Color(0xFF101014),
            contentVariant = Color(0xFF101014).copy(alpha = 0.70f),
            divider = Color(0xFF101014).copy(alpha = 0.10f),
            chromeSurface = chromeSurface,
            chromeBar = chromeBar,
            panelSurface = panelSurface,
            chromeButton = chromeButton,
            coverBackground = coverBackground
        )
    }
}

/**
 * The flat mean of the cover's bottom 18%: what a blur wide enough to lose the
 * picture leaves at that edge. A mean, not a swatch, on purpose. A blur has no
 * idea which color matters, so the page under the cover has to match what the
 * blur produced, not what the picture is about.
 */
private fun Bitmap.bottomEdgeColor(): Color {
    val band = (height * 0.18f).toInt().coerceIn(1, height)
    val pixels = IntArray(width * band)
    getPixels(pixels, 0, width, 0, height - band, width, band)
    var r = 0L
    var g = 0L
    var b = 0L
    pixels.forEach {
        r += (it shr 16) and 0xFF
        g += (it shr 8) and 0xFF
        b += it and 0xFF
    }
    val n = pixels.size.coerceAtLeast(1)
    return Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
}

/**
 * The cover's background color, read from a band around its edges.
 *
 * Pixels go into 30° hue bins, plus one for neutrals. The top band counts
 * double (titles and author names sit lower, and the top is usually clear
 * ground) and the bottom band half (publisher marks and Audible's stripe live
 * there). Bins are read two neighbors at a time, so a color that straddles a
 * bin edge isn't split in half and beaten by something smaller. The winning
 * group has to cover 15% of the band to count, and chartreuse (65–100°) is
 * skipped: on a button it reads as a warning light, never as the book.
 */
private fun Bitmap.edgeBackground(): Color? {
    val w = width
    val h = height
    val band = (minOf(w, h) * 0.10f).toInt().coerceAtLeast(1)
    val pixels = IntArray(w * h)
    getPixels(pixels, 0, w, 0, 0, w, h)

    val weight = DoubleArray(13)
    val sums = Array(13) { DoubleArray(3) }
    var totalWeight = 0.0
    val hsl = FloatArray(3)
    for (y in 0 until h) {
        val rowWeight = when {
            y < band -> 2.0
            y >= h - band -> 0.5
            else -> 1.0
        }
        val edgeRow = y < band || y >= h - band
        for (x in 0 until w) {
            if (!edgeRow && x >= band && x < w - band) continue
            val p = pixels[y * w + x]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val chroma = (maxOf(r, g, b) - minOf(r, g, b)) / 255f
            val bin = if (chroma < NEUTRAL_CHROMA) 12 else {
                ColorUtils.RGBToHSL(r, g, b, hsl)
                (hsl[0] / 30f).toInt().coerceIn(0, 11)
            }
            weight[bin] += rowWeight
            sums[bin][0] += r * rowWeight
            sums[bin][1] += g * rowWeight
            sums[bin][2] += b * rowWeight
            totalWeight += rowWeight
        }
    }
    if (totalWeight <= 0.0) return null

    // Neutral on its own; colors in neighboring pairs, skipping chartreuse.
    val groups = mutableListOf(EdgeGroup(listOf(12), weight[12]))
    for (i in 0 until 12) {
        val pair = listOf(i, (i + 1) % 12)
        groups += EdgeGroup(pair, pair.sumOf { weight[it] })
    }
    val best = groups
        .filterNot { group -> group.bins.size == 2 && group.isChartreuse(sums) }
        .maxByOrNull { it.weight } ?: return null
    if (best.weight < totalWeight * 0.15) return null

    val n = best.weight.coerceAtLeast(1e-6)
    val r = best.bins.sumOf { sums[it][0] } / n
    val g = best.bins.sumOf { sums[it][1] } / n
    val b = best.bins.sumOf { sums[it][2] } / n
    return Color(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))
}

private class EdgeGroup(val bins: List<Int>, val weight: Double) {
    /** Whether the group's combined color sits between 65° and 100°. */
    fun isChartreuse(sums: Array<DoubleArray>): Boolean {
        if (weight <= 0.0) return false
        val r = bins.sumOf { sums[it][0] } / weight
        val g = bins.sumOf { sums[it][1] } / weight
        val b = bins.sumOf { sums[it][2] } / weight
        val hsl = FloatArray(3)
        ColorUtils.RGBToHSL(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255), hsl)
        return hsl[0] in 65f..100f
    }
}

/**
 * The palette's one color transform: new saturation and lightness, the hue
 * kept, with two guards.
 *
 * Saturation is capped so the result's chroma is at most 1.5× the source's,
 * and a neutral source stays under 0.08: a gray cover gets a gray page, not a
 * made-up tint. Yellows (45–75°) are turned toward gold, at every lightness.
 */
internal fun Color.withHsl(saturation: (Float) -> Float, lightness: (Float) -> Float): Color {
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(toArgb(), it) }
    val sourceChroma = chroma()
    val l = lightness(hsl[2]).coerceIn(0f, 1f)
    var s = saturation(hsl[1]).coerceIn(0f, 1f)
    val room = 1f - abs(2f * l - 1f)
    if (room > 0.001f) s = s.coerceAtMost(sourceChroma * 1.5f / room)
    if (sourceChroma < NEUTRAL_CHROMA) s = s.coerceAtMost(0.08f)
    var h = hsl[0]
    if (s * room >= 0.06f && h in 45f..75f) h = 40f + (h - 45f) * 0.3f
    return Color(ColorUtils.HSLToColor(floatArrayOf(h, s, l)))
}

internal fun Color.chroma(): Float = maxOf(red, green, blue) - minOf(red, green, blue)

/**
 * Near-black or white, whichever reads on [fill]. The crossover sits a little
 * above the point of equal contrast, so a saturated orange or blue keeps a
 * white glyph and only pale fills take a dark one.
 */
fun glyphOn(fill: Color): Color = if (fill.luminance() > 0.30f) Color(0xFF16161A) else Color.White

private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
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
fun rememberCoverTone(path: String?): CoverTone? {
    val store = LocalCoverStore.current
    val context = LocalContext.current
    var tone by remember(path) { mutableStateOf(path?.let { toneCache.get(it) }) }
    LaunchedEffect(path) {
        if (tone != null || path.isNullOrBlank()) return@LaunchedEffect
        val measured = withContext(Dispatchers.Default) {
            val bitmap = loadCover(context, store, path, 48) ?: return@withContext null
            runCatching { measureTone(bitmap) }.getOrNull()
        } ?: return@LaunchedEffect
        toneCache.put(path, measured)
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
fun rememberCardInk(path: String?): CoverInk {
    val themeDark = LocalIsDark.current
    val tone = rememberCoverTone(path)
    val (onDark, _) = rememberArtworkPalette(path, dark = true)
    val (onLight, _) = rememberArtworkPalette(path, dark = false)
    return remember(tone, onDark, onLight, themeDark) {
        val under = tone?.right ?: if (themeDark) Color(0xFF2C2C33) else Color(0xFFDCDCE2)
        val whiteText = under.luminance() < if (themeDark) 0.40f else 0.12f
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
fun rememberHeaderInk(path: String?, page: Color, share: Float): CoverInk {
    val themeDark = LocalIsDark.current
    val tone = rememberCoverTone(path)
    val (onDark, _) = rememberArtworkPalette(path, dark = true)
    val (onLight, _) = rememberArtworkPalette(path, dark = false)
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
    val la = accent.luminance()
    val ratio = (maxOf(la, against) + 0.05f) / (minOf(la, against) + 0.05f)
    if (ratio >= 1.8f) return accent to glyphOn(accent)
    return if (against > 0.4f) Color(0xFF16161A) to Color.White else Color.White to Color(0xFF16161A)
}

// ------------------------------------------------------------------ drawing

/**
 * A cover, never decoded during composition: a cache peek covers the first
 * frame, the load happens off the main thread, and the same Bitmap instance
 * comes back for the same path and size, so the row doesn't look changed to
 * Compose and decode again.
 */
@Composable
fun Artwork(
    path: String?,
    sizeDp: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 10.dp,
    /** Square that fills its parent's width. [sizeDp] is then only the decode hint. */
    fill: Boolean = false,
    onBitmap: (Bitmap?) -> Unit = {}
) {
    val store = LocalCoverStore.current
    val context = LocalContext.current
    val px = with(LocalDensity.current) { sizeDp.roundToPx() }
    var bitmap by remember(path, px) { mutableStateOf(peekCover(store, path, px)) }

    LaunchedEffect(path, px) {
        if (bitmap == null && !path.isNullOrBlank()) {
            bitmap = loadCover(context, store, path, px)
        }
        onBitmap(bitmap)
    }

    Box(
        modifier
            .then(if (fill) Modifier.fillMaxWidth().aspectRatio(1f) else Modifier.size(sizeDp))
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CoverPlaceholder(Modifier.fillMaxSize().padding(sizeDp * 0.18f))
        }
    }
}

/** The app's mark, quiet, where a book has no cover. */
@Composable
fun CoverPlaceholder(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.mipmap.ic_launcher_foreground),
        contentDescription = null,
        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
        modifier = modifier
    )
}

private const val BACKDROP_PX = 200

/**
 * The cover as a page's backdrop: cropped to the header band, blurred hard,
 * and dissolved toward [ArtworkColors.wash], which the page ground starts
 * from, so there's no line where the picture stops.
 *
 * The blur is made once per cover, off the main thread, as a tiny softened
 * bitmap stretched to size (SoftBitmaps.kt). It used to be a live
 * Modifier.blur that scrolled with the page and was recomputed every frame.
 *
 * The fade masks the image's own alpha rather than painting a color over it.
 * A painted gradient runs 0→1 over the header while the page behind runs 0→1
 * over the screen; two gradients in different spaces can't agree at their
 * shared edge, which is where the old hard line came from.
 */
@Composable
fun ArtworkBackdrop(
    path: String?,
    modifier: Modifier = Modifier,
    /** Dissolve toward the bottom (a page header). Off for a card that's the blur all over. */
    fade: Boolean = true
) {
    val store = LocalCoverStore.current
    val context = LocalContext.current
    var soft by remember(path) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(path) {
        if (path.isNullOrBlank()) return@LaunchedEffect
        soft = withContext(Dispatchers.Default) {
            val source = peekCover(store, path, BACKDROP_PX) ?: loadCover(context, store, path, BACKDROP_PX) ?: return@withContext null
            softened(source, width = 40).asImageBitmap()
        }
    }

    Box(
        modifier
            .clipToBounds()
            .graphicsLayer { if (fade) compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (fade) drawRect(
                    brush = Brush.verticalGradient(
                        0.00f to Color.Black,
                        0.42f to Color.Black,
                        0.66f to Color.Black.copy(alpha = 0.80f),
                        0.86f to Color.Black.copy(alpha = 0.34f),
                        1.00f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    ) {
        soft?.let { image ->
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,   // bilinear: the stretch is the blur
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.35f)
            )
        }
    }
}

/**
 * The page ground under a book: the cover's edge color settling into the
 * pinned background. Two colors that already agree with the artwork need no
 * clamping and cost nothing per frame. This replaced the drifting four-blob
 * mesh, whose fields averaged toward mud.
 */
fun artworkGround(colors: ArtworkColors): Brush = Brush.verticalGradient(
    0.00f to colors.wash,
    0.34f to colors.wash,
    0.72f to colors.background,
    1.00f to colors.background
)
