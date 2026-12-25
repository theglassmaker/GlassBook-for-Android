package com.glassbook.app.ui

import com.glassbook.app.ui.liquid.quiet
import com.glassbook.app.ui.liquid.pagePiece
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowOverflow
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.Catalog
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.data.CatalogGenre
import com.glassbook.app.ui.Icon
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.liquid.rememberPageBackdrop
import com.glassbook.app.ui.seaglass.rowCard
import com.glassbook.app.ui.seaglass.sea
import com.glassbook.app.ui.seaglass.seaCoverPool
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * What Discover has found, kept by the app rather than by the page: the page
 * is dropped when you change tabs, and coming back shouldn't refetch or flash
 * placeholders. Null lists are still loading; empty ones are hidden.
 *
 * Each list is fetched long (up to 48 books) and shown a few at a time.
 * [picks] is how many times you've asked for new picks: every shelf turns
 * past what it showed, so refresh deals a fresh hand straight from what's
 * already here instead of fetching the same lists again.
 */
@Stable
class DiscoverModel {
    var seedId by mutableStateOf<String?>(null)
    var picks by mutableIntStateOf(0)
        private set
    private var attempt by mutableIntStateOf(0)

    var because by mutableStateOf<List<CatalogBook>?>(null)
        private set
    var byAuthor by mutableStateOf<List<CatalogBook>?>(null)
        private set
    var series by mutableStateOf<List<CatalogBook>?>(null)
        private set
    var seriesName by mutableStateOf<String?>(null)
        private set
    var popular by mutableStateOf<List<CatalogBook>?>(null)
        private set
    var popularName by mutableStateOf<String?>(null)
        private set
    val genres: List<CatalogGenre> = topGenres()
    var genre by mutableStateOf<CatalogGenre?>(null)
        private set
    var genreBooks by mutableStateOf<List<CatalogBook>?>(null)
        private set

    /** Sections opened past their first few. */
    val expanded = mutableStateMapOf<String, Boolean>()

    private var loadedFor: String? = null

    /** The key [load] runs under: the seed, and a retry count after going offline. */
    fun loadKey(seed: Book?) = "${seed?.id}#$attempt"

    /** Everything that hangs off [seed], plus the parts that don't. Does nothing if it's already loaded. */
    suspend fun load(seed: Book?) {
        val key = loadKey(seed)
        if (key == loadedFor) return
        loadedFor = key
        try {
            coroutineScope {
                because = null
                byAuthor = null
                series = null
                popular = null
                if (genreBooks.isNullOrEmpty()) launch { genreBooks = Catalog.top(genre?.id) }

                if (seed == null) {
                    because = emptyList()
                    byAuthor = emptyList()
                    series = emptyList()
                    popular = emptyList()
                    return@coroutineScope
                }
                launch {
                    byAuthor = if (seed.author.isBlank() || seed.author == "Unknown author") emptyList()
                    else Catalog.byAuthor(seed.author, limit = 24)
                }
                // A book that was never matched online is looked up by title first.
                val asin = seed.asin ?: Catalog.find(seed.title, seed.author)?.asin
                if (asin == null) {
                    because = emptyList()
                    series = emptyList()
                    popular = emptyList()
                    return@coroutineScope
                }
                launch { because = Catalog.similar(asin, limit = 48) }
                val product = Catalog.product(asin)
                seriesName = product?.series?.substringBefore(", Book")
                launch {
                    series = if (product?.series != null) Catalog.similar(asin, "InTheSameSeries") else emptyList()
                }
                popularName = product?.categoryName
                popular = product?.categoryId?.let { Catalog.bestSellers(it, limit = 48) }.orEmpty()
            }
        } catch (e: CancellationException) {
            // Left mid-load: start over next time rather than keep the gaps.
            loadedFor = null
            throw e
        }
    }

    /** Only the best sellers: what Search on the TV shows before you type. */
    suspend fun browseOnly() {
        if (genreBooks.isNullOrEmpty()) genreBooks = Catalog.top(genre?.id)
    }

    suspend fun chooseGenre(choice: CatalogGenre?) {
        if (choice?.id == genre?.id && genreBooks != null) return
        genre = choice
        genreBooks = null
        // Chosen again while this was looking, it's no longer what's wanted.
        val found = Catalog.top(choice?.id)
        if (genre?.id == choice?.id) genreBooks = found
    }

    /** New picks from what's already loaded. */
    fun newPicks() {
        expanded.clear()
        picks += 1
    }

    /** Offline, then Try again: forget what failed and fetch it all again. */
    fun retry() {
        Catalog.clear()
        genreBooks = null
        expanded.clear()
        attempt += 1
    }
}

/** One shelf, already filtered: nothing you own, nothing shown higher up. */
internal class Shelf(val key: String, val title: String, val books: List<CatalogBook>?, val shown: Int, val max: Int)

/** The list turned [by] places, wrapping round, so new picks come from further down it. */
private fun <T> List<T>.turned(by: Int): List<T> {
    if (size < 2) return this
    val k = by.mod(size)
    return drop(k) + take(k)
}

/**
 * The shelves in page order, each without what you own, what's on your list,
 * what you're not interested in, or what's already higher up, so the same book
 * never shows twice. The phone's page and the TV's are made of these.
 */
@Composable
internal fun rememberShelves(model: DiscoverModel, seed: Book?, library: LibraryIndex, wantedKeys: Set<String>, hidden: Set<String>): List<Shelf> {
    val seedKey = seed?.asin
    val picks = model.picks
    return remember(model.because, model.byAuthor, model.series, model.popular, library, seedKey, wantedKeys, hidden, picks) {
        val seen = HashSet<String>(wantedKeys + hidden)
        seedKey?.let { seen += it }
        fun clean(list: List<CatalogBook>?, step: Int) =
            list?.filter { !library.owns(it) && it.key !in seen }
                ?.turned(picks * step)
                ?.filter { seen.add(it.key) }
        listOf(
            Shelf("because", "", clean(model.because, 7), shown = 7, max = 19),
            Shelf("author", seed?.author?.let { tr("More from {0}", it) }.orEmpty(), clean(model.byAuthor, 4), shown = 4, max = 12),
            Shelf("series", model.seriesName.orEmpty(), clean(model.series, 4), shown = 4, max = 12),
            Shelf("popular", model.popularName?.let { tr("Popular in {0}", it) }.orEmpty(), clean(model.popular, 4), shown = 4, max = 12)
            // Trending with readers is gone (1.4): Open Library's list rarely loaded.
        )
    }
}

/** The best sellers under them. They can repeat a book from a shelf above; a book appears once per page. */
@Composable
internal fun rememberBrowse(
    model: DiscoverModel, shelves: List<Shelf>, seed: Book?, library: LibraryIndex, wantedKeys: Set<String>, hidden: Set<String>
): List<CatalogBook>? = remember(model.genreBooks, library, shelves, hidden, model.picks) {
    val above = shelves.flatMap { it.books.orEmpty() }.map { it.key }.toSet() + wantedKeys + hidden + listOfNotNull(seed?.asin)
    model.genreBooks?.filter { !library.owns(it) && it.key !in above }?.turned(model.picks * 8)
}

/**
 * Discover: books you don't have yet, starting from the one you're listening
 * to.
 *
 * - Because you're listening to: Audible's "listeners also enjoyed" for that
 *   book, the first one large. The covers above the heading switch which of
 *   your books it starts from.
 * - More from the author, the rest of the series, and the best sellers in the
 *   book's own genre.
 * - Best sellers, overall or by genre, in the order of Apple's chart.
 *
 * Everything scrolls up and down; sections show a few and open with More.
 * The refresh button deals new picks in every section; the bookmark beside
 * it opens Want to Listen. Holding a cover offers Want to Listen or Not
 * interested.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(
    model: DiscoverModel,
    seeds: List<Book>,
    library: LibraryIndex,
    wanted: List<CatalogBook>,
    /** Not interested, by [CatalogBook.key]: left out everywhere on this page. */
    hidden: Set<String>,
    onToggleWant: (CatalogBook) -> Unit,
    /** Holding a cover: Want to Listen or Not interested. */
    onBookMenu: (CatalogBook) -> Unit,
    onOpenWantList: () -> Unit,
    bottomInset: Dp,
    onOpenStore: (CatalogBook) -> Unit
) {
    val listState = rememberLazyListState()
    // Glass: the page, recorded for the bar's buttons to be glass over it.
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(MaterialTheme.colorScheme.background)
    val pageHaze = rememberPageHaze()
    OnTabAgain(listState)
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val collapse = rememberTitleCollapse({ listState.firstVisibleItemIndex }, { listState.firstVisibleItemScrollOffset })
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }

    val seed = seeds.firstOrNull { it.id == model.seedId } ?: seeds.firstOrNull()
    LaunchedEffect(model.loadKey(seed)) { model.load(seed) }

    val wantedKeys = remember(wanted) { wanted.map { it.key }.toSet() }
    val shelves = rememberShelves(model, seed, library, wantedKeys, hidden)
    val browse = rememberBrowse(model, shelves, seed, library, wantedKeys, hidden)
    val offline = shelves.all { it.books?.isEmpty() == true } && browse?.isEmpty() == true

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Read at the top of the scope; nested layouts can't see it.
            val columns = tileColumns(maxWidth)

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .followTheme()
                    .fillMaxSize()
                    .hazeSource(pageHaze)
                    .widthIn(max = ContentMaxWidth)
                    .align(Alignment.TopCenter)
                    .liquidBackdrop(pageGlass),
                contentPadding = PaddingValues(bottom = bottomInset + 24.dp)
            ) {
                item(key = "header") {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        Spacer(Modifier.statusRoomPadding().height(PageTitleTop))
                        Text(
                            text = tr("Discover"),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.bigTitleFade { collapse.value }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }

                if (offline) {
                    item(key = "offline") {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 90.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Filled.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
                            Spacer(Modifier.height(12.dp))
                            Text(tr("You're offline"), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
                            Spacer(Modifier.height(18.dp))
                            Pill(label = tr("Try again"), active = true, onClick = {
                                haptics.play(Haptic.Select)
                                model.retry()
                            })
                        }
                    }
                    return@LazyColumn
                }

                // ---- because you're listening to ----
                if (seed != null) {
                    item(key = "seed") {
                        SeedPicker(
                            seeds = seeds,
                            selected = seed,
                            onSelect = { book ->
                                haptics.play(Haptic.Select)
                                model.seedId = book.id
                            }
                        )
                    }
                    val because = shelves[0].books
                    when {
                        because == null -> {
                            item(key = "lead-skeleton") {
                                Column {
                                    ShimmerBox(
                                        Modifier
                                            .padding(horizontal = 20.dp)
                                            .fillMaxWidth()
                                            .height(196.dp),
                                        RoundedCornerShape(28.dp)
                                    )
                                    Spacer(Modifier.height(16.dp))
                                }
                            }
                            skeletonTileRows("because", 2 * columns, columns)
                        }
                        because.isNotEmpty() -> {
                            item(key = "lead") {
                                val lead = because[0]
                                FeaturedBook(
                                    book = lead,
                                    saved = lead.key in wantedKeys,
                                    onOpen = { onOpenStore(lead) },
                                    onToggleWant = { onToggleWant(lead) },
                                    onHold = { onBookMenu(lead) }
                                )
                            }
                            shelfTiles(shelves[0], because.drop(1), columns, model, onOpenStore, wantedKeys, onBookMenu, offset = 1)
                        }
                    }
                }

                // ---- the other shelves ----
                shelves.drop(1).forEach { shelf ->
                    val books = shelf.books
                    if (books == null && shelf.key != "series" && shelf.key != "popular" && seed != null) {
                        item(key = "${shelf.key}-label") {
                            SectionHeader(shelf.title.ifBlank { " " }, Modifier.padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 10.dp))
                        }
                        skeletonTileRows(shelf.key, columns, columns)
                    } else if (!books.isNullOrEmpty() && shelf.title.isNotBlank()) {
                        item(key = "${shelf.key}-label") {
                            val expanded = model.expanded[shelf.key] == true
                            SectionHeader(
                                title = shelf.title,
                                modifier = Modifier.padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 10.dp),
                                trailing = if (books.size > baseCount(shelf, columns)) {
                                    {
                                        MorePill(expanded) {
                                            haptics.play(Haptic.Select)
                                            model.expanded[shelf.key] = !expanded
                                        }
                                    }
                                } else null
                            )
                        }
                        shelfTiles(shelf, books, columns, model, onOpenStore, wantedKeys, onBookMenu)
                    }
                }

                // ---- best sellers ----
                if (model.genres.isNotEmpty() || browse != null) {
                    item(key = "browse-label") {
                        SectionHeader(tr("Best sellers"), Modifier.padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 10.dp))
                    }
                    if (model.genres.isNotEmpty()) {
                        item(key = "genres") {
                            /*
                             * Two lines of genres, smaller, with More for the
                             * rest (1.4): all of them took seven lines, more
                             * than the books under them on a phone on its side.
                             */
                            var allGenres by rememberSaveable { mutableStateOf(false) }
                            val chip = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            FlowRow(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .padding(bottom = 16.dp)
                                    .animateContentSize(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                maxLines = if (allGenres) Int.MAX_VALUE else 2,
                                overflow = FlowRowOverflow.expandOrCollapseIndicator(
                                    expandIndicator = {
                                        Pill(label = tr("More"), contentPadding = chip, onClick = {
                                            haptics.play(Haptic.Tap)
                                            allGenres = true
                                        })
                                    },
                                    collapseIndicator = {
                                        Pill(label = tr("Less"), contentPadding = chip, onClick = {
                                            haptics.play(Haptic.Tap)
                                            allGenres = false
                                        })
                                    }
                                )
                            ) {
                                Pill(label = tr("All"), active = model.genre == null, contentPadding = chip, onClick = {
                                    haptics.play(Haptic.Select)
                                    scope.launch { model.chooseGenre(null) }
                                })
                                model.genres.forEach { g ->
                                    Pill(label = g.name, active = model.genre?.id == g.id, contentPadding = chip, onClick = {
                                        haptics.play(Haptic.Select)
                                        scope.launch { model.chooseGenre(g) }
                                    })
                                }
                            }
                        }
                    }
                    if (browse == null) {
                        skeletonTileRows("browse", 2 * columns, columns)
                    } else {
                        storeTileRows("browse-${model.genre?.id ?: "all"}", browse.take(24), columns) { book ->
                            StoreTile(
                                book = book,
                                slot = "browse",
                                onOpen = { onOpenStore(book) },
                                saved = book.key in wantedKeys,
                                onLongClick = { onBookMenu(book) }
                            )
                        }
                    }
                }
            }
        }

        TopGlassFade(
            hazeState = pageHaze,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )

        TopBar(
            title = tr("Discover"),
            collapse = collapse,
            page = pageGlass,
            actions = listOf(
                BarAction(Icons.Filled.BookmarkBorder, tr("Want to Listen")) {
                    haptics.play(Haptic.Tap)
                    onOpenWantList()
                },
                BarAction(Icons.Filled.Refresh, tr("New picks")) {
                    haptics.play(Haptic.Select)
                    if (offline) model.retry() else model.newPicks()
                    scope.launch { listState.animateScrollToItem(0) }
                }
            )
        )
    }
}

/** A shelf's tiles: the first few, or up to its max once opened. Holding one opens its menu. */
private fun LazyListScope.shelfTiles(
    shelf: Shelf,
    books: List<CatalogBook>,
    columns: Int,
    model: DiscoverModel,
    onOpenStore: (CatalogBook) -> Unit,
    wantedKeys: Set<String>,
    onBookMenu: (CatalogBook) -> Unit,
    offset: Int = 0
) {
    val expanded = model.expanded[shelf.key] == true
    val base = baseCount(shelf, columns, offset)
    val count = if (expanded) shelf.max - offset else base
    storeTileRows(shelf.key, books.take(count), columns) { book ->
        StoreTile(
            book = book,
            slot = shelf.key,
            onOpen = { onOpenStore(book) },
            saved = book.key in wantedKeys,
            onLongClick = { onBookMenu(book) }
        )
    }
    if (shelf.key == "because" && books.size > base) {
        item(key = "because-more") {
            Box(Modifier.fillMaxWidth().padding(bottom = 6.dp), contentAlignment = Alignment.Center) {
                MorePill(expanded) { model.expanded[shelf.key] = !expanded }
            }
        }
    }
}

/** How many tiles a shelf shows before More: whole rows only, so it never ends on a lone tile. */
private fun baseCount(shelf: Shelf, columns: Int, offset: Int = 0): Int =
    ((shelf.shown - offset) / columns).coerceAtLeast(1) * columns

/**
 * Which of your books the recommendations start from: the heading, then the
 * covers of up to five books (the one playing first), the chosen one ringed
 * and the rest set back.
 *
 * Every cover is decoded at one size. In 0.6 the chosen one was drawn
 * smaller, so choosing a book decoded both covers again at their new sizes
 * and they blinked to the placeholder in between.
 */
@Composable
private fun SeedPicker(seeds: List<Book>, selected: Book, onSelect: (Book) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val glass = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 14.dp)) {
        Caption(tr("Because you're listening to"))
        Spacer(Modifier.height(4.dp))
        val sea = com.glassbook.app.ui.seaglass.LocalSea.current != null
        Text(
            text = selected.title,
            style = if (sea) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
            fontWeight = if (sea) null else FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (seeds.size > 1) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                seeds.take(5).forEach { book ->
                    val chosen = book.id == selected.id
                    Box(
                        Modifier
                            .graphicsLayer {
                                val s = if (chosen) 1f else 0.88f
                                scaleX = s
                                scaleY = s
                                alpha = if (chosen) 1f else 0.6f
                            }
                            // Material Glass: the chosen one lies on a piece of it.
                            .then(
                                if (glass == null) Modifier.border(2.5.dp, if (chosen) accent else accent.copy(alpha = 0f), RoundedCornerShape(13.dp))
                                else if (chosen) Modifier.pagePiece(glass.quiet(), 15.dp) else Modifier
                            )
                            .clip(RoundedCornerShape(if (glass == null) 13.dp else 15.dp))
                            .clickable { onSelect(book) }
                            .padding(if (glass == null) 4.dp else 6.dp)
                    ) {
                        Artwork(url = book.coverPath, sizeDp = 48.dp, corner = 9.dp)
                    }
                }
            }
        }
    }
}

/**
 * The first recommendation, large: a card in its cover's colors with the
 * cover's blur behind it, the cover, the title, author, narrator, rating and
 * length, the sample button, and a ribbon button for Want to Listen.
 */
@Composable
private fun FeaturedBook(
    book: CatalogBook,
    saved: Boolean,
    onOpen: () -> Unit,
    onToggleWant: () -> Unit,
    /** Held, the card lifts and the book's tray grows out of it (1.4), as every cover's does. */
    onHold: (() -> Unit)? = null
) {
    // Text colors from what's actually under the text: in 0.7 light mode put
    // dark text on The Wax Child's black blur.
    // Sea Glass and Material Glass: a card with the cover's color in it, and
    // the theme's ink, as Listen Now's big one is.
    val glass = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones
    val glassLook = com.glassbook.app.ui.seaglass.LocalSea.current != null || glass != null
    val colors = rememberFadingColors(book.coverUrl)
    val coverInk = rememberCardInk(book.coverUrl)
    val scheme = MaterialTheme.colorScheme
    val ink = if (glassLook) coverInk.copy(
        ground = scheme.background,
        content = scheme.onSurface,
        contentVariant = scheme.onSurfaceVariant,
        accent = if (glass != null) scheme.primary else colors.accent,
        onAccent = if (glass != null) scheme.onPrimary else colors.onAccent
    ) else coverInk
    val haptics = rememberHaptics()
    val flight = storeSlotKey(book, "lead")
    val card = rememberMenuAnchor()
    Box(
        Modifier
            .padding(horizontal = 20.dp)
            .padding(bottom = 18.dp)
            .fillMaxWidth()
            .menuAnchor(card, 28.dp)
            .then(
                if (glass != null) groupedRow(rowColor(colors), playing = false, first = true, last = true) ?: Modifier
                else if (glassLook) Modifier.rowCard(colors.meshAccent, 28.dp)
                else Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(ink.ground)
            )
            .holdForMenu(
                card,
                onClick = {
                    CoverFlight.key = flight
                    onOpen()
                },
                onHold = onHold
            )
    ) {
        if (!glassLook) {
            ArtworkBackdrop(url = book.coverUrl, modifier = Modifier.matchParentSize(), fade = false)
            Box(Modifier.matchParentSize().background(ink.veil))
        }
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(
                url = book.coverUrl,
                sizeDp = 140.dp,
                corner = 18.dp,
                modifier = Modifier
                    .seaCoverPool(book.coverUrl.orEmpty(), 18.dp, strength = 0.8f)
                    .flightSource(flight, RoundedCornerShape(18.dp))
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = if (com.glassbook.app.ui.seaglass.LocalSea.current != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                    fontWeight = if (com.glassbook.app.ui.seaglass.LocalSea.current != null) null else FontWeight.Bold,
                    color = ink.content,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (glassLook && glass == null) ink.content else ink.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                book.narrators.firstOrNull()?.let { narrator ->
                    Text(
                        text = tr("Read by {0}", narrator),
                        style = MaterialTheme.typography.bodySmall,
                        color = ink.contentVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                StoreMeta(book, color = ink.contentVariant)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    book.sampleUrl?.let { url ->
                        SampleButton(url = url, diameter = 46.dp, fill = ink.accent, glyph = ink.onAccent, kind = ButtonGlass.Filled)
                    }
                    Box(
                        Modifier
                            .size(46.dp)
                            .buttonGlass(ink.content.copy(alpha = 0.12f), CircleShape, ButtonGlass.Quiet)
                            .clickable {
                                haptics.play(if (saved) Haptic.ToggleOff else Haptic.ToggleOn)
                                onToggleWant()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = if (saved) tr("Remove from Want to Listen") else tr("Want to Listen"),
                            tint = if (glass != null) glass.onContainer else if (saved) ink.accent else ink.content,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
