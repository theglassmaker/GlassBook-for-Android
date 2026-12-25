package com.glassbook.app.ui

import com.glassbook.app.data.CatalogGenre
import com.glassbook.app.ui.liquid.liquidGlass
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.liquid.LiquidMaterial
import com.glassbook.app.ui.liquid.LiquidBackdrop
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawWithCache
import com.glassbook.app.ui.seaglass.rowCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import com.glassbook.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.data.Book
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.data.normalizedTitle
import com.glassbook.app.player.SamplePlayer
import com.glassbook.app.ui.seaglass.seaCoverPool
import java.util.Locale

/** The star yellow, a touch toward the app's orange. */
private val StarColor = Color(0xFFFFB020)

/**
 * Which store books you already have, by Audible id when a book was matched,
 * otherwise by title with the author's last name to break ties. Discover and
 * Search leave those out; the store page offers to open yours instead.
 */
@Immutable
class LibraryIndex(books: List<Book>) {
    private val byAsin = books.filter { it.asin != null }.associateBy { it.asin!! }
    private val byTitle = books.groupBy { normalizedTitle(it.title) }

    fun find(item: CatalogBook): Book? {
        item.asin?.let { asin -> byAsin[asin]?.let { return it } }
        val candidates = byTitle[normalizedTitle(item.title)] ?: return null
        val wanted = lastName(item.author)
        return candidates.firstOrNull { book ->
            val have = lastName(book.author)
            wanted.isEmpty() || have.isEmpty() || book.author == "Unknown author" || have == wanted
        }
    }

    fun owns(item: CatalogBook): Boolean = find(item) != null

    private fun lastName(author: String): String =
        author.split(',').first().trim().split(' ').lastOrNull().orEmpty().lowercase().filter { it.isLetter() }
}

/** A store book's flight key on the current tab, for the tile in [slot]. */
@Composable
fun storeSlotKey(book: CatalogBook, slot: String): String = slotKey("store:${book.key}", slot)

/** The genres the best sellers come in (Catalog.top), by the chart's own numbers. */
internal fun topGenres(): List<CatalogGenre> = listOf(
    CatalogGenre("50000040", tr("Fiction")),
    CatalogGenre("50000051", tr("Mysteries & Thrillers")),
    CatalogGenre("50000055", tr("Sci-Fi & Fantasy")),
    CatalogGenre("50000069", tr("Romance")),
    CatalogGenre("50000052", tr("Nonfiction")),
    CatalogGenre("50000042", tr("Biographies & Memoirs")),
    CatalogGenre("50000056", tr("Self-Development")),
    CatalogGenre("50000043", tr("Business & Money")),
    CatalogGenre("50000049", tr("History")),
    CatalogGenre("50000054", tr("Science & Nature")),
    CatalogGenre("50000044", tr("Kids & Young Adults")),
    CatalogGenre("50000045", tr("Classics")),
    CatalogGenre("50000046", tr("Comedy")),
    CatalogGenre("50000053", tr("Religion & Spirituality")),
    CatalogGenre("50000057", tr("Sports & Outdoors")),
    CatalogGenre("50000059", tr("Travel & Adventure"))
)

/** 11h 32m, 47m. */
fun runtimeLabel(minutes: Int): String = when {
    minutes <= 0 -> ""
    minutes >= 60 -> "${minutes / 60}h ${minutes % 60}m"
    else -> "${minutes}m"
}

/** 950, 1.2K, 12K, 1.3M. */
fun compactCount(n: Int): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000f).replace(".0M", "M")
    n >= 10_000 -> "${n / 1000}K"
    n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1000f).replace(".0K", "K")
    else -> n.toString()
}

/** "★ 4.7 · 11h 32m", or the readers for an Open Library pick. */
@Composable
fun StoreMeta(book: CatalogBook, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (book.rating > 0f) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = StarColor, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(3.dp))
            Text(
                text = String.format(Locale.US, "%.1f", book.rating),
                style = MaterialTheme.typography.labelMedium,
                color = color
            )
        } else if (book.readers > 0) {
            Icon(Icons.Filled.People, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(compactCount(book.readers), style = MaterialTheme.typography.labelMedium, color = color)
        }
        val runtime = runtimeLabel(book.runtimeMin)
        val tail = runtime.ifEmpty { book.releaseYear?.toString().orEmpty() }
        if (tail.isNotEmpty()) {
            if (book.rating > 0f || book.readers > 0) {
                Text("  ·  ", style = MaterialTheme.typography.labelMedium, color = color)
            }
            Text(tail, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
        }
    }
}

/**
 * A store book in a grid: the cover (which flies to its page) with the
 * sample button on it, the title, the author, and the rating and length. A
 * book on your Want to Listen list wears a small ribbon in the corner; a long
 * press adds or removes it.
 */
@Composable
fun StoreTile(
    book: CatalogBook,
    onOpen: () -> Unit,
    slot: String,
    modifier: Modifier = Modifier,
    saved: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val flight = storeSlotKey(book, slot)
    // Sea Glass: the cover in a pool of its own color, so nothing clips it.
    val sea = com.glassbook.app.ui.seaglass.LocalSea.current != null
    // Held, the cover lifts and the book's tray grows out of it (1.4), as in
    // the library.
    val cover = rememberMenuAnchor()
    // Material Glass: the button on the cover is glass, and this is what's seen in it.
    val behind = rememberCoverGlass()
    Column(
        modifier
            .fillMaxWidth()
            .then(if (sea) Modifier else Modifier.clip(RoundedCornerShape(16.dp)))
            .holdForMenu(
                cover,
                onClick = {
                    CoverFlight.key = flight
                    onOpen()
                },
                onHold = onLongClick
            )
    ) {
        Box(Modifier.menuAnchor(cover, 14.dp)) {
            Artwork(
                url = book.coverUrl,
                sizeDp = 200.dp,
                corner = 14.dp,
                fill = true,
                modifier = Modifier
                    .liquidBackdrop(behind)
                    .seaCoverPool(book.coverUrl.orEmpty(), 14.dp, strength = 0.9f)
                    .flightSource(flight, RoundedCornerShape(14.dp))
            )
            if (saved) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(28.dp)
                        .buttonGlass(MaterialTheme.colorScheme.primary, CircleShape, ButtonGlass.Filled),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Bookmark, contentDescription = tr("On Want to Listen"), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(15.dp))
                }
            }
            book.sampleUrl?.let { url ->
                SampleButton(
                    url = url,
                    diameter = 38.dp,
                    fill = Color.Black.copy(alpha = 0.55f),
                    glyph = Color.White,
                    over = behind,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                )
            }
        }
        Spacer(Modifier.height(if (sea) 12.dp else 8.dp))
        Text(
            text = book.title,
            style = com.glassbook.app.ui.seaglass.rowTitleStyle(),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = book.author,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        StoreMeta(book)
        Spacer(Modifier.height(6.dp))
    }
}

/** A cover as what glass on it looks through at; null outside Material Glass, where nothing on one is. */
@Composable
internal fun rememberCoverGlass(): LiquidBackdrop? {
    val look = com.glassbook.app.ui.liquid.LocalLiquid.current ?: return null
    val cover = remember { LiquidBackdrop() }
    cover.ground = MaterialTheme.colorScheme.surfaceContainerHigh
    androidx.compose.runtime.SideEffect { cover.tones = look.tones }
    return cover
}

/** A store book as a search result: cover, title, author and narrator, rating, and a sample button. */
@Composable
fun StoreRow(
    book: CatalogBook,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    first: Boolean = true,
    last: Boolean = true,
    /** Its place among the best sellers, where it's one of those. */
    rank: Int = 0,
    /** It's in your library already. */
    owned: Boolean = false
) {
    val flight = storeSlotKey(book, "row")
    val (colors, _) = rememberArtworkColors(book.coverUrl)
    // One of a group, a hair apart, in its cover's color, as every list is.
    val card = groupedRow(rowColor(colors), playing = false, first = first, last = last) ?: Modifier.rowCard(colors.meshAccent, 20.dp)
    val ink = rowInk(colors)
    val quiet = rowQuiet(colors)
    Row(
        modifier
            .padding(horizontal = 12.dp, vertical = rowGap())
            .fillMaxWidth()
            .then(card)
            .clickable {
                CoverFlight.key = flight
                onOpen()
            }
            .padding(start = if (rank > 0) 9.dp else 11.dp, end = 11.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank > 0) {
            ChartPlace(rank, colors, quiet)
            Spacer(Modifier.width(8.dp))
        }
        val corner = if (com.glassbook.app.ui.seaglass.LocalSea.current != null) 14.dp else 10.dp
        Artwork(
            url = book.coverUrl,
            sizeDp = if (rank > 0) 58.dp else 64.dp,
            corner = corner,
            modifier = Modifier.flightSource(flight, RoundedCornerShape(corner))
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = com.glassbook.app.ui.seaglass.rowTitleStyle(),
                color = ink,
                maxLines = if (rank > 0) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(
                    book.author.takeIf { it.isNotEmpty() },
                    // Its place takes the room for this.
                    book.narrators.firstOrNull()?.takeIf { rank == 0 }?.let { tr("read by {0}", it) }
                ).joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                color = quiet,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            StoreMeta(book, color = quiet)
        }
        if (owned) {
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, contentDescription = tr("In your library"), tint = rowAccent(colors), modifier = Modifier.size(22.dp))
            }
        } else book.sampleUrl?.let { url ->
            Spacer(Modifier.width(12.dp))
            SampleButton(
                url = url,
                diameter = 42.dp,
                fill = rowAccent(colors).copy(alpha = 0.16f),
                glyph = rowAccent(colors),
                kind = ButtonGlass.Quiet
            )
        }
    }
}

/** A place in the chart, the first three on the seven-sided cookie. Sea Glass sets it in the serif, as a magazine does. */
@Composable
private fun ChartPlace(rank: Int, colors: ArtworkColors, quiet: Color) {
    if (com.glassbook.app.ui.seaglass.LocalSea.current != null) {
        Text(rank.toString(), style = MaterialTheme.typography.titleLarge, color = quiet, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.width(28.dp))
        return
    }
    val medal = rank <= 3
    val fill = rowAccent(colors)
    val on = if (com.glassbook.app.ui.liquid.LocalLiquid.current == null) colors.onAccent else MaterialTheme.colorScheme.onPrimary
    Box(
        Modifier
            .size(28.dp)
            .then(
                if (!medal) Modifier else Modifier.drawWithCache {
                    val path = Path()
                    cookie7Path(path, size.width / 2f, size.height / 2f, size.minDimension / 2f)
                    onDrawBehind { drawPath(path, fill) }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(rank.toString(), style = MaterialTheme.typography.titleSmall, color = if (medal) on else quiet, maxLines = 1, softWrap = false)
    }
}

/**
 * Play a book's sample. While it's the one playing, a ring round the button
 * fills with its progress; a spinner while it loads.
 *
 * Every tile has one, so each reads the shared sample state through derived
 * values: a tile recomposes when its own sample starts or stops, not on every
 * tick of someone else's, and the ring reads progress only while drawing.
 */
@Composable
fun SampleButton(
    url: String,
    diameter: Dp,
    fill: Color,
    glyph: Color,
    modifier: Modifier = Modifier,
    /** In Material Glass, which of its buttons it is there. Null, it's [fill] there too. */
    kind: ButtonGlass? = null,
    /** Or the cover it's on, and it's real glass over that ([rememberCoverGlass]). */
    over: LiquidBackdrop? = null
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val sample = SamplePlayer.state.collectAsStateWithLifecycle()
    val mine by remember(url) { derivedStateOf { sample.value.url == url } }
    val playing by remember(url) { derivedStateOf { sample.value.url == url && sample.value.playing } }
    val loading by remember(url) { derivedStateOf { sample.value.url == url && sample.value.loading && !sample.value.playing } }
    val look = com.glassbook.app.ui.liquid.LocalLiquid.current
    @Suppress("NAME_SHADOWING")
    val glyph = when {
        look == null -> glyph
        over != null -> look.tones.onContainer
        kind != null -> buttonInk(glyph, kind)
        else -> glyph
    }

    // No shadow on a cover: the fill is see-through, and Android's shadow of a
    // circle, seen through it, is an octagon.
    Box(
        modifier
            .size(diameter)
            .then(
                when {
                    look != null && over != null -> Modifier
                        .liquidGlass(over, LiquidMaterial.regular(look.tones).copy(shadow = false), dark = look.dark, kept = true)
                        .clip(CircleShape)
                    look != null && kind != null -> Modifier.buttonGlass(fill, CircleShape, kind)
                    else -> Modifier.clip(CircleShape).background(fill)
                }
            )
            .clickable {
                haptics.play(if (playing) Haptic.Pause else Haptic.Resume)
                SamplePlayer.toggle(context, url)
            }
            .drawWithContent {
                drawContent()
                if (mine) {
                    val stroke = 2.5.dp.toPx()
                    val inset = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(
                        color = glyph.copy(alpha = 0.25f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(stroke)
                    )
                    drawArc(
                        color = glyph,
                        startAngle = -90f,
                        sweepAngle = 360f * sample.value.progress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = glyph,
                modifier = Modifier.size(diameter * 0.46f)
            )
        } else {
            Icon(
                imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (playing) tr("Pause sample") else tr("Play sample"),
                tint = glyph,
                modifier = Modifier.size(diameter * 0.55f)
            )
        }
    }
}

/**
 * Store books as rows of tiles in a LazyColumn, so a page can mix full-width
 * pieces (a backdrop edge to edge) with a grid. [columns] comes from the
 * page's width: two on a phone, more on a tablet.
 */
fun LazyListScope.storeTileRows(
    key: String,
    books: List<CatalogBook>,
    columns: Int,
    content: @Composable (CatalogBook) -> Unit
) {
    val rows = books.chunked(columns.coerceAtLeast(1))
    items(rows.size, key = { "$key-$it" }, contentType = { "tiles" }) { index ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val row = rows[index]
            row.forEach { book -> Box(Modifier.weight(1f)) { content(book) } }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Placeholder rows of tiles while a section loads. */
fun LazyListScope.skeletonTileRows(key: String, count: Int, columns: Int) {
    val rows = (0 until count).chunked(columns.coerceAtLeast(1))
    items(rows.size, key = { "$key-skeleton-$it" }, contentType = { "skeleton" }) { index ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            rows[index].forEach { i -> Box(Modifier.weight(1f)) { BookTileSkeleton(i) } }
            repeat(columns - rows[index].size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** How many tile columns fit: 160dp each at least, with the page's gutters. */
@Composable
fun tileColumns(pageWidth: Dp): Int {
    // On a phone on its side, smaller covers and more of them in a row.
    val short = isShortLandscape()
    val tile = if (short) 128.dp else 160.dp
    return ((minOf(pageWidth, ContentMaxWidth) - 40.dp + 16.dp) / (tile + 16.dp)).toInt().coerceIn(2, if (short) 8 else 5)
}

/** "More" and "Less" for a section that shows a few until asked. */
@Composable
fun MorePill(expanded: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
            .clickable(onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = if (expanded) tr("Less") else tr("More"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
