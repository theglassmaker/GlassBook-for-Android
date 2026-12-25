package com.glassbook.app.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.glassbook.app.ui.Icon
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.glassbook.app.R
import com.glassbook.app.data.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

val LocalImageStore = staticCompositionLocalOf<ImageStore> { error("No ImageStore") }

/**
 * A finished palette, not a bag of swatches for each caller to interpret.
 *
 * The previous version handed out raw extracted colors and let every screen
 * clamp them for its own background. That is unpredictable by construction: a
 * dark cover produced a legible page and a bright one produced highlighter red,
 * and each new failing cover earned another clamp bolted onto the last.
 *
 * Inverted here. **Hue and saturation carry the identity; lightness is pinned
 * by the theme.** Dark lands near L 0.13, light near L 0.91, always. The page is
 * legible by construction, and the hue is what makes it this book's page —
 * which is the part anyone actually recognizes.
 */
@Immutable
data class ArtworkColors(
    /** The page ground. */
    val background: Color,
    /** What the artwork's bottom edge blurs down to. See [bottomEdgeColor]. */
    val wash: Color,
    /** Pills, chips and glass buttons sitting on [background]. */
    val elevated: Color,
    /** Play, scrubber fill, links. */
    val accent: Color,
    val content: Color,
    val contentVariant: Color,
    val divider: Color,
    /**
     * Four colors for the player's mesh, kept near the cover's true lightness
     * rather than pinned by the theme.
     *
     * A book's page wants a theme-pinned ground: it has a list, it has to be
     * legible, and it sits next to the rest of the app. The player is a poster —
     * it fills the screen, it carries no list, and pinning its lightness flattens
     * exactly the thing that made it worth looking at. Different jobs, different
     * clamps.
     */
    val mesh: List<Color>,
    /** The mesh floor: the cover's dominant color, extremes pulled back only. */
    val meshBase: Color,
    /** Black or white, whichever reads on [meshBase]. */
    val onMesh: Color,
    /** [accent] re-clamped for contrast against [meshBase], not the app ground. */
    val meshAccent: Color,
    /** Cards on a book's page: kept apart from the cover's blur. Unspecified → [elevated]. */
    val card: Color = Color.Unspecified,
    /** The cover's bottom edge just as it is, before [wash] is made of it (see [bottomEdgeColor]). */
    val foot: Color = Color.Unspecified,
    /** And its top edge, which the player's status bar is over. */
    val head: Color = Color.Black,
    /** Material Glass on the TV: the tones all of these are, for what's drawn as chrome. */
    val tones: com.glassbook.app.ui.liquid.GlassTones? = null,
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

/** How far a Play button has to stand out from its page. */
private const val PLAY_CONTRAST = 1.6f

private const val PALETTE_PX = 160

/** Sized so the pre-extraction fallback and the real answer share a shape. */
private fun neutralColors(dark: Boolean, brand: Color): ArtworkColors = if (dark) {
    ArtworkColors(
        background = Color(0xFF17171B),
        wash = Color(0xFF202027),
        elevated = Color(0xFF2A2A31),
        accent = brand,
        content = Color.White,
        contentVariant = Color.White.copy(alpha = 0.80f),
        divider = Color.White.copy(alpha = 0.12f),
        mesh = List(4) { Color(0xFF1E1E23) },
        meshBase = Color(0xFF17171B),
        onMesh = Color.White,
        meshAccent = brand
    )
} else {
    ArtworkColors(
        background = Color(0xFFF4F4F6),
        wash = Color(0xFFE8E8EC),
        elevated = Color(0xFFDFDFE5),
        accent = brand,
        content = Color(0xFF101014),
        contentVariant = Color(0xFF101014).copy(alpha = 0.70f),
        divider = Color(0xFF101014).copy(alpha = 0.10f),
        mesh = List(4) { Color(0xFFE8E8EC) },
        meshBase = Color(0xFFF4F4F6),
        onMesh = Color(0xFF101014),
        meshAccent = brand
    )
}

private val paletteCache = object : LruCache<String, ArtworkColors>(64) {}

/**
 * Colors for a cover, cached for the session.
 *
 * [snapWhenKnown] reports whether the answer was already in the cache. There is
 * nothing to crossfade from when the colors were known up front, and animating
 * anyway just puts a delay in front of a surface that could already be right —
 * so callers snap in that case and only fade a genuinely new cover in.
 */
@Composable
fun rememberArtworkColors(
    url: String?,
    dark: Boolean,
    brand: Color
): Pair<ArtworkColors, Boolean> {
    val store = LocalImageStore.current
    val key = "${url.orEmpty()}@${if (dark) "d" else "l"}"
    val seed = remember(key) { paletteCache.get(key) }
    val knownUpFront = remember(key) { seed != null }

    var colors by remember(key) { mutableStateOf(seed ?: neutralColors(dark, brand)) }

    LaunchedEffect(key) {
        if (url.isNullOrBlank() || paletteCache.get(key) != null) return@LaunchedEffect
        val bitmap = store.load(url, PALETTE_PX) ?: return@LaunchedEffect
        val extracted = withContext(Dispatchers.Default) { extract(bitmap, dark, brand) }
        paletteCache.put(key, extracted)
        colors = extracted
    }

    return colors to knownUpFront
}

/** The common case: the theme decides light/dark and the brand supplies the fallback. */
@Composable
fun rememberArtworkColors(url: String?): Pair<ArtworkColors, Boolean> = rememberArtworkColors(
    url = url,
    dark = com.glassbook.app.ui.theme.LocalIsDark.current,
    brand = com.glassbook.app.ui.theme.LocalBrandAccent.current
)

/** The colors a cover would have that was all [color]. */
internal fun colorsOf(color: Color, dark: Boolean): ArtworkColors =
    extract(Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(color.toArgb()) }, dark, color)

private fun extract(bitmap: Bitmap, dark: Boolean, brand: Color): ArtworkColors {
    /*
     * Filters cleared from the start, not only as a retry. Palette's default
     * filter drops near-black and near-white, which is how a cover four fifths
     * black came out "mostly blue", and it also drops a band of oranges and
     * browns near skin tone, which on audiobook jackets is often the title.
     * Every pixel counts toward a family's share here.
     */
    val generated = Palette.from(bitmap).clearFilters().maximumColorCount(24).generate()

    val found = generated.swatches
    if (found.isEmpty()) return neutralColors(dark, brand)

    /*
     * Colorfulness is chroma, not HSL saturation.
     *
     * HSL calls a pale cream about 50% saturated — its saturation is measured
     * against how little room there is near white. Ranked by that, the cream
     * background of a cream-and-teal cover won the accent, and carried to an
     * accent's lightness at the same saturation it turned olive: dark yellow
     * reads as green. That was the chartreuse. Chroma (the RGB spread) says the
     * same cream is nearly gray, which is what the eye sees.
     *
     * Swatches under [NEUTRAL_CHROMA] are neutrals — pooled into one family of
     * their own, never the accent. The rest pool into 30° hue families.
     *
     * The ground (dominant) is now the biggest *family*, not the biggest single
     * swatch. A flat color — a line of lime lettering — lands in one swatch,
     * while a textured wall of grays is split across a dozen; the letters won
     * and the whole page went lime. Pooled, a family's whole area counts.
     *
     * The accent is still chroma × √population per family (the square root
     * lets a small vivid mark beat a large dull area without letting noise
     * beat either), a family needs 4% of the cover to qualify, and with none
     * that large, 1.5% — below that the cover is treated as having no accent
     * color and stays neutral rather than promoting a speck.
     */
    val total = found.sumOf { it.population }.coerceAtLeast(1)
    class Family(
        var population: Int,
        var best: Palette.Swatch,
        var bestScore: Float,
        var chroma: Float,
        var biggest: Palette.Swatch
    ) {
        var r = 0.0
        var g = 0.0
        var b = 0.0

        fun count(swatch: Palette.Swatch) {
            val c = Color(swatch.rgb)
            r += c.red.toDouble() * swatch.population
            g += c.green.toDouble() * swatch.population
            b += c.blue.toDouble() * swatch.population
        }

        /** The family's average, weighted by area: what it looks like as a whole. */
        fun mean(): Color {
            val n = population.coerceAtLeast(1).toDouble()
            return Color((r / n).toFloat(), (g / n).toFloat(), (b / n).toFloat())
        }
    }
    val families = HashMap<Int, Family>() // -1 holds the neutrals
    found.forEach { swatch ->
        val c = Color(swatch.rgb).chroma()
        val hsl = FloatArray(3).also { ColorUtils.colorToHSL(swatch.rgb, it) }
        val bin = if (c < NEUTRAL_CHROMA) -1 else (hsl[0] / 30f).toInt().coerceIn(0, 11)
        val score = c * sqrt(swatch.population.toFloat())
        val f = families[bin]
        if (f == null) {
            families[bin] = Family(swatch.population, swatch, score, c, swatch).also { it.count(swatch) }
        } else {
            f.count(swatch)
            f.population += swatch.population
            if (score > f.bestScore) { f.best = swatch; f.bestScore = score; f.chroma = c }
            if (swatch.population > f.biggest.population) f.biggest = swatch
        }
    }
    fun Family.rank() = chroma * sqrt(population.toFloat())
    val colored = families.filterKeys { it >= 0 }.values
    // The ground is a color whenever color is at least a fifth of the cover
    // (neutrals no more than four times all the colors together): the
    // largest color family. Only a cover that is overwhelmingly neutral — The
    // Broski Report is ~90% cream and teal-gray — gets a neutral page. Letting
    // neutrals win whenever they were the biggest family (first 1.4 build)
    // turned red-and-black-and-white covers griege and The Toast gray.
    val neutralPopulation = families[-1]?.population ?: 0
    val coloredPopulation = colored.sumOf { it.population }
    val groundFamily = if (colored.isNotEmpty() && coloredPopulation * 4 >= neutralPopulation) {
        colored.maxByOrNull { it.population }
    } else {
        families[-1] ?: colored.maxByOrNull { it.population }
    }
    val dominantSwatch = groundFamily?.biggest ?: generated.dominantSwatch ?: found.first()
    val dominant = groundFamily?.mean() ?: Color(dominantSwatch.rgb)
    val vibrantSwatch = colored.filter { it.population >= total * 0.04f }.maxByOrNull { it.rank() }?.best
        ?: colored.filter { it.population >= total * 0.015f }.maxByOrNull { it.rank() }?.best
    val vibrant = vibrantSwatch?.let { Color(it.rgb) } ?: dominant

    // What the cover averages to — its white and black included, which the
    // palette discards. The show page's blur is this color, more or less.
    val average = bitmap.averageColor()
    val averageL = FloatArray(3).also { ColorUtils.colorToHSL(average.toArgb(), it) }[2]

    val edge = bitmap.bottomEdgeColor()
    val head = bitmap.bandColor(0f, 0.10f)
    val coverBackground = bitmap.edgeBackground()

    // A neutral source gives a neutral color at any lightness. The ranges
    // below put a floor under saturation, which on a gray or a cream lifted
    // its faint cast into a real tint — usually yellow-green.
    val dominantNeutral = dominant.chroma() < NEUTRAL_CHROMA
    val vibrantNeutral = vibrant.chroma() < NEUTRAL_CHROMA
    val edgeNeutral = edge.chroma() < NEUTRAL_CHROMA

    // The player's set. Distinct swatches, nudged rather than clamped, over a
    // base that keeps the cover's own lightness.
    val meshBase = dominant.tinted(dominantNeutral, { it.coerceAtMost(0.92f) }, { it.coerceIn(0.08f, 0.93f) })
    val distinct = found.map { Color(it.rgb) }.distinctEnough()
    val meshColors = (if (distinct.size >= 4) distinct.take(4) else (distinct + distinct + distinct + distinct).take(4))
        .map { it.withHsl({ s -> (s * 1.12f).coerceAtMost(1f) }, { l -> l.coerceIn(0.12f, 0.90f) }) }
    val onMesh = if (meshBase.luminance() > 0.52f) Color(0xFF14141A) else Color(0xFFF7F7F9)
    val meshAccent = vibrant.tinted(vibrantNeutral, 
        { it.coerceAtLeast(0.42f) },
        { if (meshBase.luminance() > 0.52f) it.coerceIn(0.26f, 0.46f) else it.coerceIn(0.58f, 0.76f) }
    )

    return if (dark) {
        ArtworkColors(
            background = dominant.tinted(dominantNeutral, { it.coerceIn(0.20f, 0.62f) }, { 0.13f }),
            wash = edge.tinted(edgeNeutral, { it.coerceIn(0.18f, 0.58f) }, { it.coerceIn(0.14f, 0.26f) }),
            elevated = dominant.tinted(dominantNeutral, { it.coerceIn(0.20f, 0.62f) }, { 0.22f }),
            // A cover with no color of its own: GlassBook's orange.
            accent = if (vibrantSwatch == null) brand else vibrant.tinted(vibrantNeutral, { it.coerceAtLeast(0.55f) }, { it.coerceIn(0.62f, 0.78f) }),
            content = Color.White,
            // 0.80, not the usual 0.60: a tint is a colored ground, not black,
            // so secondary text needs more of the content color to separate.
            contentVariant = Color.White.copy(alpha = 0.80f),
            divider = Color.White.copy(alpha = 0.12f),
            mesh = meshColors,
            meshBase = meshBase,
            onMesh = onMesh,
            meshAccent = meshAccent,
            // Lifted clear of a dark blur; otherwise the usual dark card.
            card = dominant.tinted(dominantNeutral, 
                { it.coerceIn(0.20f, 0.62f) },
                { if (averageL < 0.42f) (averageL + 0.16f).coerceIn(0.24f, 0.40f) else 0.22f }
            ),
            foot = edge,
            head = head,
            coverBackground = coverBackground
        )
    } else {
        ArtworkColors(
            background = dominant.tinted(dominantNeutral, { it.coerceIn(0.16f, 0.52f) }, { 0.91f }),
            wash = edge.tinted(edgeNeutral, { it.coerceIn(0.14f, 0.48f) }, { it.coerceIn(0.78f, 0.90f) }),
            elevated = dominant.tinted(dominantNeutral, { it.coerceIn(0.16f, 0.52f) }, { 0.83f }),
            accent = if (vibrantSwatch == null) brand else vibrant.tinted(vibrantNeutral, { it.coerceAtLeast(0.50f) }, { it.coerceIn(0.30f, 0.44f) }),
            content = Color(0xFF101014),
            contentVariant = Color(0xFF101014).copy(alpha = 0.70f),
            divider = Color(0xFF101014).copy(alpha = 0.10f),
            mesh = meshColors,
            meshBase = meshBase,
            onMesh = onMesh,
            meshAccent = meshAccent,
            // A light pastel, a little under a light blur so it never dissolves
            // into it. It used to sit 16% under, which on a light cover made
            // mid-tone cards (The Toast's slate, Trixie & Katya's brick red).
            card = dominant.tinted(dominantNeutral, 
                { it.coerceIn(0.14f, 0.40f) },
                { if (averageL > 0.60f) (averageL - 0.06f).coerceIn(0.78f, 0.84f) else 0.83f }
            ),
            foot = edge,
            head = head,
            coverBackground = coverBackground
        )
    }
}

/** The mean color of the whole bitmap, from an 8×8 reduction. */
private fun android.graphics.Bitmap.averageColor(): Color {
    val small = android.graphics.Bitmap.createScaledBitmap(this, 8, 8, true)
    var r = 0L
    var g = 0L
    var b = 0L
    for (y in 0 until 8) for (x in 0 until 8) {
        val px = small.getPixel(x, y)
        r += android.graphics.Color.red(px)
        g += android.graphics.Color.green(px)
        b += android.graphics.Color.blue(px)
    }
    if (small !== this) small.recycle()
    return Color(r / 64f / 255f, g / 64f / 255f, b / 64f / 255f)
}

/** Drop near-duplicates, so the mesh's blobs don't collapse into one wash. */
private fun List<Color>.distinctEnough(): List<Color> {
    val kept = mutableListOf<Color>()
    forEach { candidate ->
        if (kept.none { it.isCloseTo(candidate) }) kept += candidate
    }
    return kept
}

private fun Color.isCloseTo(other: Color): Boolean {
    val a = FloatArray(3).also { ColorUtils.colorToHSL(toArgb(), it) }
    val b = FloatArray(3).also { ColorUtils.colorToHSL(other.toArgb(), it) }
    val hueGap = kotlin.math.abs(a[0] - b[0]).let { minOf(it, 360f - it) }
    return hueGap < 15f && kotlin.math.abs(a[2] - b[2]) < 0.12f
}

/**
 * The flat mean of the artwork's bottom 18% — what a blur wide enough to lose
 * the picture actually leaves behind at that edge.
 *
 * A mean and not a quantised swatch, deliberately: a blur has no notion of
 * which color is important, so the page has to match what the blur *produced*,
 * not what the picture is about. Start the page from this where the artwork
 * ends and it reads as the blur carrying on rather than a second surface
 * starting.
 */
private fun Bitmap.bottomEdgeColor(): Color = bandColor(0.82f, 0.18f)

/** The mean of the band across this that starts [from] of the way down and is [tall] of its height. */
private fun Bitmap.bandColor(from: Float, tall: Float): Color {
    val band = (height * tall).toInt().coerceIn(1, height)
    val top = (height * from).roundToInt().coerceIn(0, height - band)
    val pixels = IntArray(width * band)
    getPixels(pixels, 0, width, 0, top, width, band)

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

internal fun Color.withHsl(
    saturation: (Float) -> Float,
    lightness: (Float) -> Float
): Color {
    val hsl = FloatArray(3).also { ColorUtils.colorToHSL(toArgb(), it) }
    val sourceChroma = chroma()
    val l = lightness(hsl[2]).coerceIn(0f, 1f)
    var s = saturation(hsl[1]).coerceIn(0f, 1f)
    // Keep the result's chroma near the source's. Moving a light color toward
    // mid lightness at the same saturation multiplies its chroma — a cream at
    // 0.9 becomes a strong khaki at 0.4. Up to 1.5× is allowed, so real colors
    // still get their lift; a near-gray can't be inflated into a hue.
    val room = 1f - abs(2f * l - 1f)
    if (room > 0.001f) s = s.coerceAtMost(sourceChroma * 1.5f / room)
    // Yellows turn toward gold at every lightness. Dark, a yellow reads as
    // olive-green; light, on the dark theme, a lemon is a highlighter, and the
    // containers tinted from it go olive on dark gray. Gold stays warm.
    var h = hsl[0]
    if (s * room >= 0.06f && h in 45f..75f) h = 40f + (h - 45f) * 0.3f
    return Color(ColorUtils.HSLToColor(floatArrayOf(h, s, l)))
}

/** [withHsl], but a [neutral] source keeps at most a faint cast. */
private fun Color.tinted(
    neutral: Boolean,
    saturation: (Float) -> Float,
    lightness: (Float) -> Float
): Color = withHsl({ if (neutral) it.coerceAtMost(0.08f) else saturation(it) }, lightness)

/** The RGB spread, 0–1: how far from gray a color actually looks. */
internal fun Color.chroma(): Float = maxOf(red, green, blue) - minOf(red, green, blue)

/** Below this chroma a swatch is treated as a neutral (a cream is ~0.09). */
private const val NEUTRAL_CHROMA = 0.14f

fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/*
 * Chrome colors — the mini player, tab bar and player panel.
 *
 * Dark: they're the player's surfaces, and the player is
 * dark. Over a dark page the mini player and tab bar turn to their pale
 * versions ([chromeButton], [chromeBarPale]) so they still stand out (see
 * GlassBookRoot, chromeMix). What changes with the episode is the hue. Each is the
 * cover's own color pushed to a fixed lightness, so a red cover gives a deep
 * red bar and a gray one a neutral charcoal — the same rule that makes the
 * pages legible, applied to the chrome.
 */
/** The mini player's card: light enough to sit above the bar. */
val ArtworkColors.chromeSurface: Color
    get() = tones?.cardHigh ?: meshBase.withHsl({ it.coerceAtMost(0.36f) }, { 0.22f })

/** The tab bar: the same hue a step darker, so the two stack as one object. */
val ArtworkColors.chromeBar: Color
    get() = tones?.card ?: meshBase.withHsl({ it.coerceAtMost(0.32f) }, { 0.14f })

/** A pale tone of the accent for filled buttons on the chrome. */
val ArtworkColors.chromeButton: Color
    get() = tones?.primary ?: meshAccent.withHsl({ it.coerceIn(0.22f, 0.62f) }, { 0.82f })

/**
 * The tab bar's pale version, for a dark page (see GlassBookRoot, chromeMix):
 * the mini player's pale card is [chromeButton], and the bar sits a step
 * lighter under it, so the two still stack as one object.
 */
val ArtworkColors.chromeBarPale: Color
    get() = meshAccent.withHsl({ it.coerceIn(0.16f, 0.48f) }, { 0.90f })

/** What reads on the pale chrome. */
val ChromeInk = Color(0xFF16141A)

/** The chrome's colors for a cover whose color is [color], by the rules above. */
internal class ChromeColors(val surface: Color, val bar: Color, val button: Color)

/** For the welcome tour's made-up covers, which have a color rather than a picture to read one from. */
internal fun chromeColorsFor(color: Color) = ChromeColors(
    surface = color.withHsl({ it.coerceAtMost(0.36f) }, { 0.22f }),
    bar = color.withHsl({ it.coerceAtMost(0.32f) }, { 0.14f }),
    button = color.withHsl({ it.coerceIn(0.22f, 0.62f) }, { 0.82f })
)

/** The player's pull-up panel: darker again, and opaque enough to read on. */
val ArtworkColors.panelSurface: Color
    get() = meshBase.withHsl({ it.coerceAtMost(0.30f) }, { 0.12f })

/*
 * The ⋯ menu's tray in the cover's colors (2.3, with dynamic color on): at
 * night the cover's hue deep and quiet, between the panel and the mini
 * player; by day a pale wash of it, the tiles and buttons
 * a step and two deeper. A gray cover gives a gray tray either way (withHsl
 * keeps a near-gray from turning into a hue).
 */
val ArtworkColors.menuTray: Color
    get() = meshBase.withHsl({ it.coerceAtMost(0.34f) }, { 0.165f })

/** The tray's accent at night: the cover's accent, light enough to read on [menuTray]. */
val ArtworkColors.menuAccentDark: Color
    get() = meshAccent.withHsl({ it.coerceIn(0.30f, 0.70f) }, { 0.76f })

// By day (2.3's last round): a step more of the cover than the first
// round's, which read as white on most covers, about as much color as
// Glass's pale pane carries.
val ArtworkColors.menuTrayLight: Color
    get() = meshBase.withHsl({ it.coerceAtMost(0.55f) }, { 0.945f })

val ArtworkColors.menuTileLight: Color
    get() = meshBase.withHsl({ it.coerceAtMost(0.50f) }, { 0.90f })

val ArtworkColors.menuButtonLight: Color
    get() = meshBase.withHsl({ it.coerceAtMost(0.48f) }, { 0.85f })

val ArtworkColors.menuButtonOnLight: Color
    get() = meshAccent.withHsl({ it.coerceIn(0.25f, 0.55f) }, { 0.78f })

/** Type on the pale tray: near-black with a little of the cover in it. */
val ArtworkColors.menuInkLight: Color
    get() = meshBase.withHsl({ it.coerceAtMost(0.30f) }, { 0.10f })

/** The tray's accent by day: the cover's accent, dark enough to read on [menuTrayLight]. */
val ArtworkColors.menuAccentLight: Color
    get() = meshAccent.withHsl({ it.coerceIn(0.35f, 0.80f) }, { 0.36f })

/**
 * Re-clamp an artwork accent for the app's own ground, which is not the
 * player's. Skipping this puts a 0.7-lightness yellow tuned for a dark player
 * onto a white library screen, where it is a highlighter.
 */
fun themeAccent(accent: Color, darkTheme: Boolean): Color = accent.withHsl(
    saturation = { it.coerceIn(0.50f, 0.95f) },
    lightness = { if (darkTheme) it.coerceIn(0.56f, 0.74f) else it.coerceIn(0.28f, 0.42f) }
)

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
    url: String?,
    modifier: Modifier = Modifier,
    /** Dissolve toward the bottom (a page header). Off for a card that's the blur all over. */
    fade: Boolean = true,
    /**
     * Dissolve toward the end instead (1.4): the left side of a page laid out
     * in two panes, where the blur has to give way to the page's ground
     * across the screen rather than down it.
     */
    fadeEnd: Boolean = false
) {
    val store = LocalImageStore.current
    var soft by remember(url) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        soft = withContext(Dispatchers.Default) {
            val source = store.peek(url, BACKDROP_PX) ?: store.load(url, BACKDROP_PX) ?: return@withContext null
            softened(source, width = 40).asImageBitmap()
        }
    }

    Box(
        modifier
            .clipToBounds()
            .graphicsLayer { if (fade || fadeEnd) compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (fadeEnd) drawRect(
                    brush = Brush.horizontalGradient(
                        0.00f to Color.Black,
                        0.55f to Color.Black,
                        0.78f to Color.Black.copy(alpha = 0.62f),
                        0.92f to Color.Black.copy(alpha = 0.18f),
                        1.00f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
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

private const val BACKDROP_PX = 200

/**
 * The page ground shared by the player and the show page: the artwork's edge
 * color settling into the theme-pinned background.
 *
 * This replaces the four-blob mesh. Four fields at any real alpha average
 * toward one muddy tone, and every fix was another clamp on the blobs; two
 * colors that already agree with the artwork need no clamping, cost nothing
 * per frame, and remove the seam the mesh existed to hide.
 */
fun artworkGround(colors: ArtworkColors): Brush = Brush.verticalGradient(
    0.00f to colors.wash,
    0.34f to colors.wash,
    0.72f to colors.background,
    1.00f to colors.background
)

/** From how many pixels across a cover counts as big ([Artwork]). */
private const val BIG = 600

/**
 * Never decodes during composition — a synchronous cache peek covers the first
 * frame, then the load happens off the main thread. The same Bitmap instance
 * comes back for the same key, so the row doesn't look changed to Compose.
 */
@Composable
fun Artwork(
    /** Where it is: a file's path or an address. */
    url: String?,
    sizeDp: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 10.dp,
    /** Square that fills its parent's width. [sizeDp] is then only the decode hint. */
    fill: Boolean = false,
    onBitmap: (Bitmap?) -> Unit = {}
) {
    val store = LocalImageStore.current
    val px = with(LocalDensity.current) { sizeDp.roundToPx() }
    val url = url.orEmpty()

    // A big one starts as whatever size of it is there already, so a page that
    // opens out of a cover is never without it.
    val there = remember(url, px) { store.peek(url, px) }
    var bitmap by remember(url, px) { mutableStateOf(there ?: if (px >= BIG) store.peekLargest(url) else null) }

    LaunchedEffect(url, px) {
        if (there == null && url.isNotBlank()) store.load(url, px)?.let { bitmap = it }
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
            Icon(
                painter = painterResource(R.drawable.ic_mark),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(sizeDp * 0.28f)
            )
        }
    }
}
