package com.glassbook.app.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.data.Book
import com.glassbook.app.data.Catalog
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.data.CatalogGenre
import com.glassbook.app.player.SamplePlayer
import com.glassbook.app.ui.Artwork
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.Icon
import com.glassbook.app.ui.LibraryIndex
import com.glassbook.app.ui.Spinner
import com.glassbook.app.ui.StoreMeta
import com.glassbook.app.ui.chromeButton
import com.glassbook.app.ui.rememberBrowse
import com.glassbook.app.ui.rememberShelves
import com.glassbook.app.ui.requestWhenReady
import com.glassbook.app.ui.stripHtml
import com.glassbook.app.ui.tr
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Books you don't have yet, on the TV: Discover's shelves, a book's page from
 * the store with its sample, and a code to carry on with on your phone, since a
 * TV has no browser to buy one in.
 */

/**
 * Where focus should land when a menu closes: a card, by row and position.
 * [claimed] is a plain field on purpose: clearing a state here would
 * recompose the claiming card and cancel its own focus request mid-flight.
 */
internal class FocusSlot(val row: String, val index: Int) {
    var claimed = false
}

/** Holding OK on a store book: its menu, and what the page does once that closes. */
internal class TvStoreMenuRequest(
    val book: CatalogBook,
    /** Offer Not interested: it was suggested, not searched for. */
    val canHide: Boolean,
    /** True when it has left the page. */
    val onClosed: (gone: Boolean) -> Unit = {}
)

private const val LEAD = "lead"
private const val WANTED = "wanted"
private const val BROWSE = "browse"
private const val SEEDS = "seeds"

/**
 * Discover, for the sofa: the phone's shelves (rememberShelves), each a row the
 * remote moves along. It starts from the book you're listening to; the covers
 * under the heading start it from another. OK opens a book's page, and holding
 * OK saves it to Want to Listen or leaves it out from then on.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvDiscoverScreen(
    seeds: List<Book>,
    library: LibraryIndex,
    wanted: List<CatalogBook>,
    hidden: Set<String>,
    colors: ArtworkColors,
    focusRequester: FocusRequester,
    onOpen: (CatalogBook) -> Unit,
    onMenu: (TvStoreMenuRequest) -> Unit
) {
    val kept = LocalTvKept.current
    val model = kept.discover
    val scope = rememberCoroutineScope()
    val seed = seeds.firstOrNull { it.id == model.seedId } ?: seeds.firstOrNull()
    LaunchedEffect(model.loadKey(seed)) { model.load(seed) }

    val wantedKeys = remember(wanted) { wanted.map { it.key }.toSet() }
    val shelves = rememberShelves(model, seed, library, wantedKeys, hidden)
    val browse = rememberBrowse(model, shelves, seed, library, wantedKeys, hidden)
    val mine = remember(wanted, library) { wanted.filterNot { library.owns(it) } }

    // Everything at once, not a shelf at a time over the one the remote is on.
    val found = model.because != null && browse != null
    var up by remember { mutableStateOf(found) }
    val cameUp = remember { found }
    LaunchedEffect(found) {
        if (found && !up) {
            up = true
            focusRequester.requestWhenReady(attempts = 24)
        }
    }
    val offline = shelves.all { it.books?.isEmpty() == true } && browse?.isEmpty() == true

    var returnTo by remember { mutableStateOf<FocusSlot?>(null) }
    // A card claims [returnTo] if it's there; if its whole row went, nothing
    // can, and focus goes to the page's first.
    LaunchedEffect(returnTo) {
        val slot = returnTo ?: return@LaunchedEffect
        delay(200)
        if (!slot.claimed) {
            slot.claimed = true
            focusRequester.requestWhenReady()
        }
    }

    /** Focus for one card: claims [returnTo] when it names this slot. */
    @Composable
    fun cardFocus(row: String, index: Int, rowSize: Int): FocusRequester {
        val me = remember { FocusRequester() }
        val slot = returnTo
        LaunchedEffect(slot) {
            if (slot != null && !slot.claimed && slot.row == row && index == slot.index.coerceAtMost(rowSize - 1)) {
                slot.claimed = true
                me.requestWhenReady()
            }
        }
        return me
    }

    if (!up) {
        TvEmpty(tr("Finding books…"), seed?.let { tr("Starting from {0}.", it.title) }.orEmpty(), colors, focusRequester)
        return
    }
    if (offline) {
        TvEmpty(tr("You're offline"), tr("Discover needs the internet to look for books."), colors, focusRequester) { first ->
            TvPillButton(tr("Try again"), Icons.Filled.Refresh, colors, first, filled = true) {
                up = false
                model.retry()
            }
        }
        LaunchedEffect(Unit) { focusRequester.requestWhenReady(attempts = 24) }
        return
    }

    val because = shelves[0].books
    val lead = because?.firstOrNull()
    val rows = shelves.drop(1).filter { !it.books.isNullOrEmpty() && it.title.isNotBlank() }
    val sellers = remember(browse) { browse.orEmpty().take(TV_COLUMNS * 5).chunked(TV_COLUMNS) }

    // Where the remote comes in: the book that was opened from here, if it's
    // still there, or the page's first.
    fun name(row: String, b: CatalogBook) = row + "|" + b.key
    val cameFrom = remember { kept.opened(TvKept.DISCOVER) }
    val names = buildList {
        lead?.let { add(name(LEAD, it)) }
        because?.drop(1)?.forEach { add(name("because", it)) }
        mine.forEach { add(name(WANTED, it)) }
        rows.forEach { row -> row.books.orEmpty().forEach { add(name(row.key, it)) } }
        browse.orEmpty().forEach { add(name(BROWSE, it)) }
    }
    // (With no picks to lead with, the covers they'd start from: the page opens at its top.)
    val home = cameFrom?.takeIf { it in names && cameUp } ?: SEEDS.takeIf { lead == null && seeds.size > 1 } ?: names.firstOrNull()

    /** A book in [row], at [index] of [of]: what every one of them does. */
    @Composable
    fun Modifier.inRow(row: String, book: CatalogBook, index: Int, of: Int): Modifier = this
        .then(if (index == 0) Modifier.tvLeftIsRail() else Modifier)
        .focusRequester(cardFocus(row, index, of))
        .then(if (name(row, book) == home) Modifier.focusRequester(focusRequester) else Modifier)

    fun open(row: String, book: CatalogBook) {
        kept.open(TvKept.DISCOVER, name(row, book))
        onOpen(book)
    }
    fun menu(row: String, book: CatalogBook, index: Int) =
        onMenu(TvStoreMenuRequest(book, canHide = true) { returnTo = FocusSlot(row, index) })

    val list = kept.list(TvKept.DISCOVER)
    val top = rememberTvTop { list.animateScrollToItem(0) }
    val wide = remember { TvWide() }
    CompositionLocalProvider(LocalBringIntoViewSpec provides top.spec) {
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(top = TvSpacing.overscanV, bottom = bottomRoom()),
            verticalArrangement = Arrangement.spacedBy(22.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "heading") {
                Row(Modifier.padding(horizontal = TvSpacing.overscanH), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        TvHeading(tr("Discover"), if (seed == null) null else tr("Because you're listening to {0}", seed.title), colors)
                    }
                    Spacer(Modifier.width(18.dp))
                    TvIconButton(Icons.Filled.Refresh, tr("New picks"), colors, top.first("new")) { model.newPicks() }
                }
            }
            if (seeds.size > 1 && seed != null) item(key = "seeds") {
                TvSeeds(seeds, seed, colors, top.first("seeds"), focusRequester.takeIf { home == SEEDS }) { model.seedId = it.id }
            }
            if (because == null) item(key = "looking") {
                // The heading's covers were changed: the shelves are on their way.
                Box(Modifier.fillMaxWidth().height(270.dp), contentAlignment = Alignment.Center) { Spinner(44.dp, colors.chromeButton) }
            }
            if (lead != null) item(key = LEAD) {
                TvStoreLead(
                    lead, colors, lead.key in wantedKeys,
                    (if (seeds.size > 1) Modifier else top.first(LEAD)).then(wide.card(LEAD)).inRow(LEAD, lead, 0, 1),
                    onLongClick = { menu(LEAD, lead, 0) }
                ) { open(LEAD, lead) }
            }
            fun shelf(key: String, title: String, books: List<CatalogBook>) {
                if (books.isEmpty()) return
                item(key = key) {
                    val row = kept.list(TvKept.DISCOVER + key)
                    val doors = remember(row) { TvDoors(row, wide) }
                    TvShelf(title, colors, row, doors = doors) {
                        itemsIndexed(books, key = { _, b -> b.key }) { i, book ->
                            TvStoreTile(
                                book, colors, Modifier.width(TvStoreTileWidth).then(doors.at(i)).inRow(key, book, i, books.size), book.key in wantedKeys,
                                onLongClick = { menu(key, book, i) }
                            ) { open(key, book) }
                        }
                    }
                }
            }
            shelf("because", tr("Listeners also enjoyed"), because.orEmpty().drop(1).take(18))
            shelf(WANTED, tr("Want to Listen"), mine)
            rows.forEach { shelf(it.key, it.title, it.books.orEmpty()) }

            if (model.genres.isNotEmpty() || sellers.isNotEmpty()) item(key = "sellers") {
                Column {
                    TvShelfTitle(tr("Best sellers"), colors, Modifier.padding(horizontal = TvSpacing.overscanH))
                    Spacer(Modifier.height(4.dp))
                    TvGenres(model.genres, model.genre, colors) { scope.launch { model.chooseGenre(it) } }
                }
            }
            if (browse == null) item(key = "sellers-looking") {
                Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) { Spinner(40.dp, colors.chromeButton) }
            }
            itemsIndexed(sellers, key = { i, _ -> "sellers$i" }, contentType = { _, _ -> "sellers" }) { r, row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = TvTileMargin), horizontalArrangement = Arrangement.spacedBy(TvTileGap)) {
                    row.forEachIndexed { i, book ->
                        val at = r * TV_COLUMNS + i
                        TvStoreTile(
                            book, colors,
                            Modifier.weight(1f).inRow(BROWSE, book, at, browse?.size ?: 0).then(if (i == 0) Modifier.tvLeftIsRail() else Modifier),
                            book.key in wantedKeys, onLongClick = { menu(BROWSE, book, at) }
                        ) { open(BROWSE, book) }
                    }
                    repeat(TV_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** One of a shelf's, in width. */
internal val TvStoreTileWidth = 166.dp + TvTilePad * 2

/** Which of your books the picks start from: their covers, the one it is with its name. */
@Composable
private fun TvSeeds(
    seeds: List<Book>,
    seed: Book,
    colors: ArtworkColors,
    modifier: Modifier,
    /** Goes to the chosen one, where the remote comes in on these. */
    door: FocusRequester?,
    onPick: (Book) -> Unit
) {
    LazyRow(
        modifier,
        contentPadding = PaddingValues(horizontal = TvSpacing.overscanH, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(seeds, key = { _, b -> b.id }) { i, book ->
            val on = book.id == seed.id
            val rest = if (on) tvPlainCard(colors) else Color.Transparent
            Row(
                Modifier
                    .animateItem()
                    .then(if (i == 0) Modifier.tvLeftIsRail() else Modifier)
                    .then(if (on && door != null) Modifier.focusRequester(door) else Modifier)
                    .tvFocusable(
                        shape = RoundedCornerShape(24.dp), accent = colors.chromeButton, scale = 1.05f,
                        rest = rest, lift = tvLift(colors.chromeButton, tvPlainCard(colors))
                    ) { onPick(book) }
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(url = book.coverPath, sizeDp = 54.dp, corner = 14.dp)
                if (on) {
                    Spacer(Modifier.width(14.dp))
                    Text(
                        book.title, style = MaterialTheme.typography.titleSmall, color = colors.content,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 260.dp).padding(end = 10.dp)
                    )
                }
            }
        }
    }
}

/** The store's genres, in a row that runs off the screen's edge. */
@Composable
internal fun TvGenres(genres: List<CatalogGenre>, on: CatalogGenre?, colors: ArtworkColors, onPick: (CatalogGenre?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = TvSpacing.overscanH, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "all") {
            TvChip(tr("All"), on == null, colors.chromeButton, Modifier.tvLeftIsRail()) { onPick(null) }
        }
        items(genres, key = { it.id }) { g ->
            TvChip(g.name, on?.id == g.id, colors.chromeButton) { onPick(g) }
        }
    }
}

/** The first pick, across the page in its cover's color, with a few lines of what it's about. */
@Composable
private fun TvStoreLead(book: CatalogBook, colors: ArtworkColors, saved: Boolean, modifier: Modifier, onLongClick: () -> Unit, onClick: () -> Unit) {
    val ring = colors.chromeButton
    val rest = tvCard(colors, book.coverUrl)
    Row(
        modifier
            .padding(horizontal = TvTileMargin)
            .fillMaxWidth()
            .tvFocusable(
                shape = RoundedCornerShape(TvCardCorner + 6.dp), accent = ring, scale = 1.02f,
                rest = rest, lift = tvLift(ring, rest), onLongClick = onLongClick, onClick = onClick
            )
            .padding(TvTilePad + 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            Artwork(url = book.coverUrl, sizeDp = 212.dp, corner = 24.dp)
            if (saved) TvRibbon(colors)
        }
        Spacer(Modifier.width(30.dp))
        Column(Modifier.weight(1f).padding(end = 18.dp)) {
            Text(book.title, style = MaterialTheme.typography.headlineMedium, color = colors.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(book.authors.joinToString(", "), style = MaterialTheme.typography.titleMedium, color = ring, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            StoreMeta(book, colors.contentVariant)
            val about = remember(book.summary) { stripHtml(book.summary.orEmpty()) }
            if (about.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(about, style = MaterialTheme.typography.bodyMedium, color = colors.contentVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** On a cover: it's on Want to Listen. */
@Composable
private fun BoxScope.TvRibbon(colors: ArtworkColors) {
    Box(
        Modifier.align(Alignment.TopStart).padding(9.dp).size(32.dp).clip(CircleShape).background(colors.chromeButton),
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Filled.Bookmark, contentDescription = tr("On Want to Listen"), tint = inkOn(colors.chromeButton), modifier = Modifier.size(18.dp)) }
}

/** A book from the store on a shelf: its cover, name and author, its rating and length. */
@Composable
internal fun TvStoreTile(
    book: CatalogBook,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    saved: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Column(modifier.tvFocusable(accent = colors.chromeButton, onLongClick = onLongClick, onClick = onClick).padding(TvTilePad)) {
        Box {
            Artwork(url = book.coverUrl, sizeDp = 180.dp, corner = TvCoverCorner, fill = true)
            if (saved) TvRibbon(colors)
        }
        Spacer(Modifier.height(10.dp))
        TvTileWords(book.title, book.author, colors) {
            Spacer(Modifier.height(5.dp))
            StoreMeta(book, colors.contentVariant)
        }
    }
}

/**
 * A book from the store: what it's about, a few minutes of it read to you, and
 * Want to Listen. Getting it happens on your phone: a code there opens its page.
 */
@Composable
internal fun TvStoreScreen(
    initial: CatalogBook,
    library: LibraryIndex,
    wantedKeys: Set<String>,
    hidden: Set<String>,
    /** Store pages already open under this one, kept out of its shelves. */
    exclude: Set<String>,
    focusRequester: FocusRequester,
    onToggleWant: (CatalogBook) -> Unit,
    onOpen: (CatalogBook) -> Unit,
    onOpenOwned: (Book) -> Unit,
    onMenu: (TvStoreMenuRequest) -> Unit,
    onPhone: (CatalogBook) -> Unit,
    leadingInset: Dp
) {
    val context = LocalContext.current
    val kept = LocalTvKept.current
    var book by remember(initial.key) { mutableStateOf(initial) }
    var similar by remember(initial.key) { mutableStateOf<List<CatalogBook>>(emptyList()) }
    var byAuthor by remember(initial.key) { mutableStateOf<List<CatalogBook>>(emptyList()) }
    LaunchedEffect(initial.key) {
        val asin = initial.asin ?: Catalog.find(initial.title, initial.author)?.asin ?: return@LaunchedEffect
        coroutineScope {
            launch { similar = Catalog.similar(asin) }
            launch { byAuthor = if (initial.author.isBlank()) emptyList() else Catalog.byAuthor(initial.author) }
            Catalog.product(asin)?.let { detail -> book = detail.copy(coverUrl = detail.coverUrl ?: initial.coverUrl) }
        }
    }
    // A sample is this page's: it stops with it.
    DisposableEffect(initial.key) { onDispose { SamplePlayer.stop() } }
    val sample by SamplePlayer.state.collectAsStateWithLifecycle()
    val owned = remember(book, library) { library.find(book) }
    val skip = remember(exclude, book) { exclude + book.key + initial.key }
    val also = remember(similar, library, skip, hidden) { similar.filter { it.key !in skip && it.key !in hidden && !library.owns(it) } }
    val more = remember(byAuthor, also, library, skip, hidden) {
        val shown = also.map { it.key }.toSet()
        byAuthor.filter { it.key !in skip && it.key !in shown && it.key !in hidden && !library.owns(it) }
    }
    val own = rememberTvColors(book.coverUrl.orEmpty())
    val pc = rememberPageInk(own)
    val saved = book.key in wantedKeys || initial.key in wantedKeys
    val url = book.sampleUrl
    val heard = url != null && sample.url == url
    val line = listOfNotNull(
        book.narrators.takeIf { it.isNotEmpty() }?.let { tr("Read by {0}", it.take(3).joinToString(", ")) },
        book.series, book.releaseYear?.toString()
    ).joinToString(" · ")

    TvCoverTones(pc) {
        TvBookFrame(
            key = initial.key, cover = book.coverUrl, title = book.title, author = book.authors.joinToString(", "), line = line,
            about = remember(book.summary) { stripHtml(book.summary.orEmpty()) },
            own = own, leadingInset = leadingInset,
            standing = { Box(Modifier.padding(top = 8.dp)) { StoreMeta(book, pc.contentVariant) } },
            buttons = {
                val first = Modifier.tvLeftIsRail().focusRequester(focusRequester)
                when {
                    owned != null -> TvPillButton(tr("In library"), Icons.Filled.Check, pc, first, filled = true) { onOpenOwned(owned) }
                    url != null -> TvPillButton(
                        if (heard && sample.playing) tr("Pause") else tr("Sample"),
                        if (heard && sample.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        pc, first, filled = true, busy = heard && sample.loading && !sample.playing
                    ) { SamplePlayer.toggle(context, url) }
                }
                if (owned == null) TvPillButton(
                    if (saved) tr("On Want to Listen") else tr("Want to Listen"), if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd,
                    pc, if (url == null) first else Modifier, filled = saved
                ) { onToggleWant(if (saved && initial.key in wantedKeys) initial else book) }
                TvIconButton(Icons.Filled.Smartphone, tr("On your phone"), pc) { onPhone(book) }
            },
            foot = {
                // As much of the sample as has been read.
                Box(Modifier.padding(top = 14.dp).height(4.dp).widthIn(max = 340.dp).fillMaxWidth()) {
                    if (heard) TvHowFar(sample.progress, pc.accent, pc.content.copy(alpha = 0.18f), Modifier.fillMaxWidth())
                }
            }
        ) {
            fun shelf(key: String, title: String, books: List<CatalogBook>) {
                if (books.isEmpty()) return
                item(key = key) {
                    TvShelf(title, pc, kept.list(TvKept.DISCOVER + initial.key + key), Modifier.padding(top = 10.dp)) {
                        itemsIndexed(books, key = { _, b -> b.key }) { i, other ->
                            TvStoreTile(
                                other, pc, Modifier.width(TvStoreTileWidth).then(if (i == 0) Modifier.tvLeftIsRail() else Modifier), other.key in wantedKeys,
                                onLongClick = { onMenu(TvStoreMenuRequest(other, canHide = true)) }
                            ) { onOpen(other) }
                        }
                    }
                }
            }
            shelf("similar", tr("Listeners also enjoyed"), also.take(18))
            shelf("author", tr("More from {0}", book.author), more.take(12))
        }
    }
}

/** A store book's page, for the phone in your hand: a code to point its camera at. */
@Composable
internal fun TvPhonePanel(book: CatalogBook, onDismiss: () -> Unit) {
    val own = rememberTvColors(book.coverUrl.orEmpty())
    val url = book.storeUrl ?: book.goodreadsUrl
    val close = remember { FocusRequester() }
    LaunchedEffect(Unit) { close.requestWhenReady() }
    BackHandler { onDismiss() }
    TvCoverTones(own) {
        Box(Modifier.fillMaxSize().ignoreHeldSelect().tvKeepsIn().background(tvScrim()), contentAlignment = Alignment.Center) {
            Row(
                Modifier.width(760.dp).tvPanel(34.dp, container = tvSheet(own)).padding(32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(232.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).padding(16.dp)) { QrPicture(url, Modifier.fillMaxSize()) }
                Spacer(Modifier.width(32.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("On your phone"), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        tr("Point your phone's camera at this code to open {0} there.", book.title),
                        style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.75f)
                    )
                    Spacer(Modifier.height(24.dp))
                    TvDialogButton(tr("Done"), own.chromeButton, filled = true, modifier = Modifier.focusRequester(close), onClick = onDismiss)
                }
            }
        }
    }
}
