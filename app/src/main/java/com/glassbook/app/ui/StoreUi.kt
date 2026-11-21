package com.glassbook.app.ui

import com.glassbook.app.ui.seaglass.seaCoverPool
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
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
@OptIn(ExperimentalFoundationApi::class)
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
    Column(
        modifier
            .fillMaxWidth()
            .then(if (sea) Modifier else Modifier.clip(RoundedCornerShape(16.dp)))
            .combinedClickable(
                onClick = {
                    CoverFlight.key = flight
                    onOpen()
                },
                onLongClick = onLongClick
            )
    ) {
        Box {
            Artwork(
                path = book.coverUrl,
                sizeDp = 200.dp,
                corner = 14.dp,
                fill = true,
                modifier = Modifier
                    .seaCoverPool(book.coverUrl.orEmpty(), 14.dp, strength = 0.9f)
                    .flightSource(flight, RoundedCornerShape(14.dp))
            )
            if (saved) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(28.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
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
                    shadow = true,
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

/** A store book as a search result: cover, title, author and narrator, rating, and a sample button. */
@Composable
fun StoreRow(book: CatalogBook, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val flight = storeSlotKey(book, "row")
    Row(
        modifier
            .fillMaxWidth()
            .clickable {
                CoverFlight.key = flight
                onOpen()
            }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val corner = if (com.glassbook.app.ui.seaglass.LocalSea.current != null) 14.dp else 10.dp
        Artwork(
            path = book.coverUrl,
            sizeDp = 64.dp,
            corner = corner,
            modifier = Modifier.flightSource(flight, RoundedCornerShape(corner))
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = com.glassbook.app.ui.seaglass.rowTitleStyle(),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(
                    book.author.takeIf { it.isNotEmpty() },
                    book.narrators.firstOrNull()?.let { tr("read by {0}", it) }
                ).joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            StoreMeta(book)
        }
        book.sampleUrl?.let { url ->
            Spacer(Modifier.width(12.dp))
            SampleButton(
                url = url,
                diameter = 42.dp,
                fill = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                glyph = MaterialTheme.colorScheme.primary
            )
        }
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
    shadow: Boolean = false
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val sample = SamplePlayer.state.collectAsStateWithLifecycle()
    val mine by remember(url) { derivedStateOf { sample.value.url == url } }
    val playing by remember(url) { derivedStateOf { sample.value.url == url && sample.value.playing } }
    val loading by remember(url) { derivedStateOf { sample.value.url == url && sample.value.loading && !sample.value.playing } }

    Box(
        modifier
            .size(diameter)
            .then(if (shadow) Modifier.shadow(6.dp, CircleShape) else Modifier)
            .clip(CircleShape)
            .background(fill)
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
