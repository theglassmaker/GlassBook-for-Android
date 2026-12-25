package com.glassbook.app.ui

import androidx.compose.ui.graphics.Brush
import dev.chrisbanes.haze.hazeSource
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import com.glassbook.app.ui.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.data.Book
import com.glassbook.app.data.Catalog
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.player.SamplePlayer
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.seaglass.coverPool
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * A book from the store: its page, laid out like one of yours.
 *
 * The cover over its own blur, the title, author and narrator, rating,
 * length and year, then three buttons: Goodreads (its reviews, in the
 * browser), the sample in the wide middle, and Audible. A book you already
 * have swaps the sample for In library, which opens your copy. Below: the
 * series and genre, the publisher's summary, then "Listeners also enjoyed"
 * and the author's other books, each opening another of these pages.
 *
 * A pick from Open Library has no Audible id yet; the page looks it up by
 * title and author when it opens, and says so if Audible doesn't have it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoreBookScreen(
    initial: CatalogBook,
    library: LibraryIndex,
    /** Books already open beneath this page, kept out of its lists. */
    exclude: Set<String>,
    /** What's on Want to Listen, by [CatalogBook.key]. */
    wantedKeys: Set<String>,
    onToggleWant: (CatalogBook) -> Unit,
    /** Not interested, by [CatalogBook.key]: kept out of this page's lists. */
    hidden: Set<String>,
    /** Holding a cover in this page's lists: Want to Listen or Not interested. */
    onBookMenu: (CatalogBook) -> Unit,
    bottomInset: Dp,
    onOpenStore: (CatalogBook) -> Unit,
    onOpenLibraryBook: (Book) -> Unit,
    onBack: () -> Unit,
    fullCover: Boolean = true
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var book by remember(initial.key) { mutableStateOf(initial) }
    var notOnAudible by remember(initial.key) { mutableStateOf(false) }
    var similar by remember(initial.key) { mutableStateOf<List<CatalogBook>?>(null) }
    var byAuthor by remember(initial.key) { mutableStateOf<List<CatalogBook>?>(null) }
    var expanded by remember(initial.key) { mutableStateOf(false) }

    LaunchedEffect(initial.key) {
        val asin = initial.asin ?: Catalog.find(initial.title, initial.author)?.asin
        if (asin == null) {
            notOnAudible = true
            similar = emptyList()
            byAuthor = emptyList()
            return@LaunchedEffect
        }
        coroutineScope {
            val sims = async { Catalog.similar(asin) }
            val more = async { if (initial.author.isBlank()) emptyList() else Catalog.byAuthor(initial.author) }
            Catalog.product(asin)?.let { detail ->
                book = detail.copy(coverUrl = detail.coverUrl ?: initial.coverUrl)
            }
            similar = sims.await()
            byAuthor = more.await()
        }
    }

    val owned = remember(book, library) { library.find(book) }
    val cover = rememberFadingColors(book.coverUrl)
    // Sea Glass swaps the page's colors for paper and the cover's glass (see SeaPage).
    val page = rememberSeaPage(cover)
    val colors = page.colors
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val tones = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones
    val pageHaze = rememberPageHaze()
    // Material Glass: the back button is real glass over the page.
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(colors.wash)
    val glassDark = colors.wash.luminance() < 0.5f
    // Each header line's ink from what's under it (see rememberHeaderInk);
    // on Sea Glass's paper, the page's own ink.
    val titleInk = rememberHeaderInk(book.coverUrl, colors.wash, share = 0.45f).let { if (tokens != null || tones != null) it.copy(content = colors.content, contentVariant = colors.contentVariant, accent = colors.accent) else it }
    val authorInk = rememberHeaderInk(book.coverUrl, colors.wash, share = 0.30f).let { if (tokens != null || tones != null) it.copy(content = colors.content, contentVariant = colors.contentVariant, accent = colors.accent) else it }
    val metaInk = rememberHeaderInk(book.coverUrl, colors.wash, share = 0.15f).let { if (tokens != null || tones != null) it.copy(content = colors.content, contentVariant = colors.contentVariant, accent = colors.accent) else it }
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }

    val skip = remember(exclude, book) { exclude + book.key + initial.key }
    val alsoEnjoyed = remember(similar, library, skip, hidden) {
        similar?.filter { it.key !in skip && it.key !in hidden && !library.owns(it) }
    }
    val moreByAuthor = remember(byAuthor, alsoEnjoyed, library, skip, hidden) {
        val shown = alsoEnjoyed.orEmpty().map { it.key }.toSet()
        byAuthor?.filter { it.key !in skip && it.key !in shown && it.key !in hidden && !library.owns(it) }
    }

    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    CompositionLocalProvider(
        LocalContentColor provides colors.content,
        com.glassbook.app.ui.seaglass.LocalSeaTint provides page.glass
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // The page's ground, for the blur at its top to look at with the
            // rest: beside that blur, not round it.
            Box(
                Modifier
                    .matchParentSize()
                    .hazeSource(pageHaze, zIndex = -1f)
                    .background(colors.background)
                    .then(if (tones == null) Modifier.background(artworkGround(colors)) else Modifier)
                    .seaPageWash(page) { Offset(size.width / 2f, 240.dp.toPx()) }
            )
            // Read at the top of the scope; nested layouts can't see these.
            // The page is the full width, under the rail (1.4); its content
            // is what's left beside the rail and any cutout.
            val insets = LocalPageInsets.current
            val pageWidth = maxWidth - insets.start - insets.end
            val columns = tileColumns(pageWidth.coerceAtMost(ContentMaxWidth))
            // On a phone on its side, small enough to leave room for the title.
            val coverSize = minOf(248.dp, pageWidth - 120.dp, maxHeight * 0.48f)

            /*
             * The cover's blur behind the header, the page's full width and
             * scrolled with it (1.4). It was the header item's own, so where
             * the list stops at 720dp wide (a phone on its side) the blur
             * stopped in a line on both sides.
             */
            // Only where the list is narrower than the page: elsewhere the
            // header keeps its own, which Glass's back button refracts.
            val wideBackdrop = insets.start > 0.dp || maxWidth > ContentMaxWidth
            // Material Glass, upright: the cover edge to edge, as on your own books' pages.
            val large = tones != null && fullCover && !wideBackdrop && maxHeight > maxWidth
            var headerHeight by remember { androidx.compose.runtime.mutableIntStateOf(0) }
            if (tokens == null && wideBackdrop && headerHeight > 0) {
                ArtworkBackdrop(
                    url = book.coverUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(with(LocalDensity.current) { headerHeight.toDp() })
                        .graphicsLayer {
                            translationY = if (listState.firstVisibleItemIndex == 0) {
                                -listState.firstVisibleItemScrollOffset.toFloat()
                            } else {
                                -headerHeight.toFloat()
                            }
                        }
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .followTheme()
                    .fillMaxSize()
                    .padding(start = insets.start, end = insets.end)
                    .hazeSource(pageHaze)
                    .liquidBackdrop(pageGlass)
                    .widthIn(max = ContentMaxWidth)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(bottom = bottomInset + 24.dp)
            ) {
                item(key = "header") {
                    if (large && tones != null) {
                        Column(Modifier.background(Brush.verticalGradient(0f to tones.wash, 0.70f to tones.wash, 1f to tones.surface))) {
                            GlassCoverHeader(
                                cover = book.coverUrl,
                                author = book.authors.joinToString(", "),
                                title = book.title,
                                meta = listOfNotNull(book.subtitle, storeMetaLine(book).takeIf { it.isNotBlank() }).joinToString("\n"),
                                tones = tones,
                                ground = colors.wash,
                                scrolled = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f }
                            )
                        }
                    } else Box(
                        Modifier
                            .fillMaxWidth()
                            .onSizeChanged { headerHeight = it.height }
                    ) {
                        if (tokens == null && !wideBackdrop) ArtworkBackdrop(url = book.coverUrl, modifier = Modifier.matchParentSize())
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.statusRoomPadding().height(60.dp))
                            Artwork(
                                url = book.coverUrl,
                                sizeDp = coverSize,
                                corner = 22.dp,
                                modifier = Modifier
                                    .then(
                                        if (tokens != null && page.glass != null) Modifier.coverPool(page.glass, 22f, tokens.dark)
                                        else Modifier
                                    )
                                    .flightTarget(RoundedCornerShape(22.dp))
                            )
                            Spacer(Modifier.height(20.dp))
                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = titleInk.content,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            book.subtitle?.let { subtitle ->
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = authorInk.contentVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = book.authors.joinToString(", "),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = authorInk.accent,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = storeMetaLine(book)
                            if (meta.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = metaInk.contentVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                item(key = "actions") {
                    StoreActions(
                        book = book,
                        owned = owned,
                        notOnAudible = notOnAudible,
                        colors = colors,
                        onGoodreads = {
                            haptics.play(Haptic.Tap)
                            openUrl(book.goodreadsUrl)
                        },
                        onAudible = {
                            haptics.play(Haptic.Tap)
                            book.storeUrl?.let(::openUrl)
                        },
                        onOpenOwned = { mine ->
                            haptics.play(Haptic.Tap)
                            onOpenLibraryBook(mine)
                        },
                        saved = book.key in wantedKeys || initial.key in wantedKeys,
                        onToggleWant = {
                            haptics.play(if (book.key in wantedKeys) Haptic.ToggleOff else Haptic.ToggleOn)
                            onToggleWant(book)
                        }
                    )
                }

                val facts = listOfNotNull(
                    book.series,
                    book.categoryName,
                    book.narrators.takeIf { it.isNotEmpty() }?.let { tr("Read by {0}", it.joinToString(", ")) },
                    tr("Not on Audible").takeIf { notOnAudible }
                )
                if (facts.isNotEmpty()) {
                    item(key = "facts") {
                        FlowRow(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            facts.forEach { fact ->
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(colors.content.copy(alpha = 0.10f))
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(fact, style = MaterialTheme.typography.titleSmall, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                book.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                    item(key = "summary") {
                        Column(
                            Modifier
                                .padding(horizontal = 14.dp)
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { expanded = !expanded }
                                .padding(10.dp)
                        ) {
                            BookNotes(
                                text = summary,
                                accent = colors.accent,
                                color = colors.content.copy(alpha = 0.86f),
                                maxLines = if (expanded) Int.MAX_VALUE else 5
                            )
                            Text(
                                text = if (expanded) tr("Less") else tr("More"),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }

                when {
                    alsoEnjoyed == null -> {
                        item(key = "similar-label") {
                            SectionHeader(tr("Listeners also enjoyed"), Modifier.padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 10.dp), color = colors.content)
                        }
                        skeletonTileRows("similar", columns * 2, columns)
                    }
                    alsoEnjoyed.isNotEmpty() -> {
                        item(key = "similar-label") {
                            SectionHeader(tr("Listeners also enjoyed"), Modifier.padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 10.dp), color = colors.content)
                        }
                        storeTileRows("similar", alsoEnjoyed.take(columns * 3), columns) { other ->
                            StoreTile(
                                book = other,
                                slot = "similar",
                                onOpen = { onOpenStore(other) },
                                saved = other.key in wantedKeys,
                                onLongClick = { onBookMenu(other) }
                            )
                        }
                    }
                }

                if (!moreByAuthor.isNullOrEmpty()) {
                    item(key = "author-label") {
                        SectionHeader(tr("More from {0}", book.author), Modifier.padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 10.dp), color = colors.content)
                    }
                    storeTileRows("author", moreByAuthor.take(columns * 2), columns) { other ->
                        StoreTile(
                            book = other,
                            slot = "author",
                            onOpen = { onOpenStore(other) },
                            saved = other.key in wantedKeys,
                            onLongClick = { onBookMenu(other) }
                        )
                    }
                }
            }

            TopGlassFade(
                hazeState = pageHaze,
                pageColor = colors.wash,
                active = scrolled,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            if (!large) PageButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                description = tr("Back"),
                page = page,
                pageGlass = pageGlass,
                glassDark = glassDark,
                modifier = Modifier
                    .aboveFlyingArtwork(LocalNavScope.current)
                    .statusRoomPadding()
                    .padding(start = LocalPageInsets.current.start + 14.dp, top = 6.dp),
                onClick = onBack
            )
        }
    }
}

/**
 * Goodreads, the sample (or In library), Audible: the book page's connected
 * group. While the sample plays, a thin bar under the group shows how far in
 * it is.
 */
@Composable
private fun StoreActions(
    book: CatalogBook,
    owned: Book?,
    notOnAudible: Boolean,
    colors: ArtworkColors,
    onGoodreads: () -> Unit,
    onAudible: () -> Unit,
    onOpenOwned: (Book) -> Unit,
    saved: Boolean,
    onToggleWant: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val sample by SamplePlayer.state.collectAsStateWithLifecycle()
    val url = book.sampleUrl
    val mine = url != null && sample.url == url
    val playing = mine && sample.playing
    val (playFill, playGlyph) = remember(colors) { colors.playButton(page = colors.wash) }
    val quiet = colors.content.copy(alpha = 0.12f)

    val glass = com.glassbook.app.ui.liquid.LocalLiquid.current != null
    Column(
        Modifier
            .padding(horizontal = if (glass) 20.dp else 40.dp)
            .padding(top = 4.dp, bottom = 18.dp)
    ) {
        ButtonGroup(height = if (glass) 72.dp else 62.dp) {
            GroupButton(
                position = GroupPosition.Start,
                container = quiet,
                content = colors.content,
                icon = Icons.Filled.AutoStories,
                description = "Goodreads",
                iconSize = 24.dp,
                onClick = onGoodreads
            )
            when {
                owned != null -> GroupButton(
                    position = GroupPosition.Middle,
                    container = playFill,
                    content = playGlyph,
                    icon = Icons.Filled.Check,
                    label = tr("In library"),
                    weight = 2.1f,
                    iconSize = 24.dp
                ) { onOpenOwned(owned) }
                url != null -> GroupButton(
                    position = GroupPosition.Middle,
                    container = playFill,
                    content = playGlyph,
                    icon = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    label = if (playing) tr("Pause") else tr("Sample"),
                    weight = 2.1f,
                    iconSize = 24.dp
                ) {
                    haptics.play(if (playing) Haptic.Pause else Haptic.Resume)
                    SamplePlayer.toggle(context, url)
                }
                else -> GroupButton(
                    position = GroupPosition.Middle,
                    container = quiet,
                    content = colors.content.copy(alpha = 0.5f),
                    icon = Icons.Filled.PlayArrow,
                    label = tr("No sample"),
                    weight = 2.1f,
                    iconSize = 24.dp,
                    enabled = false
                ) {}
            }
            GroupButton(
                position = GroupPosition.End,
                container = quiet,
                content = colors.content,
                icon = Icons.Filled.Headphones,
                description = "Audible",
                iconSize = 24.dp,
                enabled = !notOnAudible && book.storeUrl != null,
                onClick = onAudible
            )
        }
        if (mine) {
            Spacer(Modifier.height(10.dp))
            HowFar(
                sample.progress, colors.accent, colors.content.copy(alpha = 0.14f),
                Modifier.fillMaxWidth().padding(horizontal = 24.dp), thick = 4.dp
            )
        }
        // Want to Listen, for a book you don't have yet: under the group,
        // filled in the accent once it's on the list.
        if (owned == null) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .buttonGlass(
                        if (saved) colors.accent else colors.content.copy(alpha = 0.10f),
                        RoundedCornerShape(percent = 50),
                        if (saved) ButtonGlass.Filled else ButtonGlass.Quiet
                    )
                    .clickable(onClick = onToggleWant)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    contentDescription = null,
                    tint = if (saved) colors.onAccent else colors.content,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = tr("Want to Listen"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (saved) colors.onAccent else colors.content
                )
            }
        }
    }
}

private fun storeMetaLine(book: CatalogBook): String = listOfNotNull(
    book.rating.takeIf { it > 0f }?.let {
        ("★ " + String.format(Locale.US, "%.1f", it) + (book.ratingCount.takeIf { n -> n > 0 }?.let { n -> " (${compactCount(n)})" } ?: ""))
            .replace(' ', '\u00A0')
    },
    // Never "7H" on one line and "20M" on the next (see metaLine in BookScreen).
    runtimeLabel(book.runtimeMin).takeIf { it.isNotEmpty() }?.uppercase()?.replace(' ', '\u00A0'),
    book.releaseYear?.toString()
).joinToString("  ·  ")
