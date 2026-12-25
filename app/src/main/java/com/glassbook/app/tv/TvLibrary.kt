package com.glassbook.app.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.Book
import com.glassbook.app.data.GroupMode
import com.glassbook.app.data.SavedBook
import com.glassbook.app.data.groupKey
import com.glassbook.app.ui.Artwork
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.CollectionCovers
import com.glassbook.app.ui.Icon
import com.glassbook.app.ui.LibraryItem
import com.glassbook.app.ui.cell
import com.glassbook.app.ui.chromeButton
import com.glassbook.app.ui.libraryItems
import com.glassbook.app.ui.requestWhenReady
import com.glassbook.app.ui.scenery.cover
import com.glassbook.app.ui.tr

/*
 * Library on the TV: every book and collection, five covers across, in the
 * order and the groups the phone has them in. A tile opens its book, and
 * holding OK on one opens its menu. What's in the library but only on the
 * phone comes last, dimmed, with what would bring it here.
 */

private sealed interface Cell {
    val key: String

    data class Head(val text: String, val detail: String = "") : Cell { override val key get() = "head:$text" }
    /** [column]: where it is in its row, for Left and the page's top. */
    data class Item(val item: LibraryItem, val column: Int, val row: Int) : Cell { override val key get() = item.key }
    data class Waiting(val record: SavedBook, val column: Int) : Cell { override val key get() = "waiting:" + record.key }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvLibraryScreen(
    /** In the order Settings has them. */
    books: List<Book>,
    group: GroupMode,
    onGroup: (GroupMode) -> Unit,
    /** Known to the account, with no file here or in Drive. */
    waiting: List<SavedBook>,
    colors: ArtworkColors,
    focusRequester: FocusRequester,
    collectionCover: (String) -> String,
    onOpen: (Book) -> Unit,
    onBookMenu: (Book) -> Unit,
    onOpenCollection: (String) -> Unit,
    onOpenWaiting: (SavedBook) -> Unit
) {
    // Back from a book or a collection comes in on it, with the page where it was.
    val kept = LocalTvKept.current
    val cameFrom = remember { kept.opened(TvKept.LIBRARY) }
    val here = tr("On your phone")
    val how = tr("Turn on Keep Books in Drive in GlassBook on your phone to play these here.")
    val cells = remember(books, group, waiting, here) {
        buildList {
            fun rows(items: List<LibraryItem>, from: Int) = items.forEachIndexed { i, it -> add(Cell.Item(it, i % TV_COLUMNS, from + i / TV_COLUMNS)) }
            if (group == GroupMode.NONE) rows(libraryItems(books), 0)
            else books.groupBy { it.groupKey(group) }
                .toSortedMap(compareBy({ it == "No genre" || it == "Unknown author" }, { it }))
                .entries.forEachIndexed { n, (name, inIt) ->
                    add(Cell.Head(tr(name)))
                    rows(inIt.map { LibraryItem.Single(it) }, if (n == 0) 0 else 100)
                }
            if (waiting.isNotEmpty()) {
                add(Cell.Head(here, how))
                waiting.forEachIndexed { i, it -> add(Cell.Waiting(it, i % TV_COLUMNS)) }
            }
        }
    }
    val home = remember(cells) { cells.indexOfFirst { it.key == cameFrom && it !is Cell.Head } }
    val start = if (home >= 0) home else cells.indexOfFirst { it !is Cell.Head }
    // Comes in at the pill that's lit when it's the groups that were changed.
    var regrouped by remember { mutableStateOf(false) }
    val grid = kept.grid(TvKept.LIBRARY)
    val top = rememberTvTop { grid.animateScrollToItem(0) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides top.spec) {
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Fixed(TV_COLUMNS),
            contentPadding = PaddingValues(start = TvTileMargin, end = TvTileMargin, top = TvSpacing.overscanV, bottom = bottomRoom()),
            horizontalArrangement = Arrangement.spacedBy(TvTileGap),
            verticalArrangement = Arrangement.spacedBy(TvTileGap),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "heading", span = { GridItemSpan(maxLineSpan) }, contentType = "heading") {
                Row(
                    Modifier.padding(start = TvSpacing.overscanH - TvTileMargin, end = TvSpacing.overscanH - TvTileMargin),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f)) { TvHeading(tr("Library"), if (books.size == 1) tr("1 book") else tr("{0} books", books.size), colors) }
                    if (books.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        GroupMode.entries.forEachIndexed { i, mode ->
                            TvChip(
                                label = tr(mode.label), selected = mode == group, accent = colors.chromeButton,
                                modifier = if (i == 0) Modifier.tvLeftIsRail().then(top.first("groups")) else top.first("groups$i")
                            ) {
                                regrouped = true
                                onGroup(mode)
                            }
                        }
                    }
                }
            }
            itemsIndexed(
                cells,
                key = { _, it -> it.key },
                span = { _, it -> if (it is Cell.Head) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
                contentType = { _, it -> it::class }
            ) { index, cell ->
                val door = if (index == start && !regrouped) Modifier.focusRequester(focusRequester) else Modifier
                when (cell) {
                    is Cell.Head -> TvShelfTitle(
                        cell.text, colors,
                        Modifier.padding(start = TvSpacing.overscanH - TvTileMargin, top = if (index == 0) 0.dp else 14.dp, bottom = 6.dp), cell.detail
                    )
                    is Cell.Item -> {
                        val edge = (if (cell.column == 0) Modifier.tvLeftIsRail() else Modifier)
                            .then(if (cell.row == 0 && books.size == 1) top.first(cell.key) else Modifier)
                            .then(door)
                        when (val item = cell.item) {
                            is LibraryItem.Single -> TvBookTile(item.book, colors, edge, onLongClick = { onBookMenu(item.book) }) {
                                kept.open(TvKept.LIBRARY, item.key)
                                onOpen(item.book)
                            }
                            is LibraryItem.Collection -> TvCollectionTile(item.name, item.books, colors, edge, collectionCover(item.name)) {
                                kept.open(TvKept.LIBRARY, item.key)
                                onOpenCollection(item.name)
                            }
                        }
                    }
                    is Cell.Waiting -> TvWaitingTile(cell.record, colors, (if (cell.column == 0) Modifier.tvLeftIsRail() else Modifier).then(door)) { onOpenWaiting(cell.record) }
                }
            }
        }
    }
}

/** A collection in the grid: four of its covers in a pane, or its own; its name and how many books. */
@Composable
internal fun TvCollectionTile(name: String, books: List<Book>, colors: ArtworkColors, modifier: Modifier = Modifier, cover: String = "", onClick: () -> Unit) {
    Column(modifier.tvFocusable(accent = colors.chromeButton, onClick = onClick).padding(TvTilePad)) {
        CollectionCovers(books = books, corner = TvCoverCorner, coverPath = cover, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(10.dp))
        TvTileWords(name, if (books.size == 1) tr("1 book") else tr("{0} books", books.size), colors)
    }
}

/** A book that's only on the phone: there, and not here. */
@Composable
private fun TvWaitingTile(record: SavedBook, colors: ArtworkColors, modifier: Modifier, onClick: () -> Unit) {
    val cover = rememberWaitingCover(record)
    Column(modifier.tvFocusable(accent = colors.chromeButton, onClick = onClick).padding(TvTilePad)) {
        Box {
            Box(Modifier.graphicsLayer { alpha = 0.42f }) { Artwork(url = cover, sizeDp = 180.dp, corner = TvCoverCorner, fill = true) }
            Box(
                Modifier.align(Alignment.BottomEnd).padding(9.dp).size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Smartphone, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp)) }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.graphicsLayer { alpha = 0.66f }) { TvTileWords(record.title, record.author, colors) }
    }
}

/** The small cover the phone sent for a book it hasn't put in Drive. */
@Composable
internal fun rememberWaitingCover(record: SavedBook): String? {
    val app = LocalContext.current.applicationContext as GlassBookApp
    val cover by produceState<String?>(null, record.driveCover) { value = app.drive.waitingCover(record.driveCover) }
    return cover
}

/** What a book that's only on the phone says when it's pressed: what it needs. */
@Composable
internal fun TvWaitingPanel(record: SavedBook, onDismiss: () -> Unit) {
    val cover = rememberWaitingCover(record)
    val own = rememberTvColors(cover.orEmpty())
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady() }
    TvCoverTones(own) {
        TvMenuPanel(
            cover.orEmpty(), record.title, record.author, own, onDismiss,
            text = tr("This book is only on your phone. In GlassBook there, turn on Settings › Sync & Backup › Keep Books in Drive, and it plays here once it's uploaded."),
            lines = 6
        ) { TvMenuPiece(Icons.Filled.Check, tr("OK"), Modifier.fillMaxWidth().focusRequester(first)) { onDismiss() } }
    }
}

/** Inside a collection: its name, and its books in the library's grid. Back returns to Library. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvCollectionScreen(
    name: String,
    books: List<Book>,
    colors: ArtworkColors,
    focusRequester: FocusRequester,
    onOpen: (Book) -> Unit,
    onBookMenu: (Book) -> Unit
) {
    if (books.isEmpty()) {
        // Something has to hold the remote while the collection closes itself.
        Box(Modifier.fillMaxSize().focusRequester(focusRequester).focusable())
        return
    }
    val kept = LocalTvKept.current
    val page = TvKept.LIBRARY + ":" + name
    val home = remember(books) { books.indexOfFirst { it.id == kept.opened(page) }.coerceAtLeast(0) }
    val grid = kept.grid(page)
    val top = rememberTvTop { grid.animateScrollToItem(0) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides top.spec) {
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Fixed(TV_COLUMNS),
            contentPadding = PaddingValues(start = TvTileMargin, end = TvTileMargin, top = TvSpacing.overscanV, bottom = bottomRoom()),
            horizontalArrangement = Arrangement.spacedBy(TvTileGap),
            verticalArrangement = Arrangement.spacedBy(TvTileGap),
            modifier = Modifier.fillMaxSize()
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "heading") {
                Box(Modifier.padding(start = TvSpacing.overscanH - TvTileMargin)) {
                    TvHeading(name, if (books.size == 1) tr("1 book") else tr("{0} books", books.size), colors)
                }
            }
            itemsIndexed(books, key = { _, it -> it.id }, contentType = { _, _ -> "book" }) { index, book ->
                TvBookTile(
                    book, colors,
                    modifier = (if (index % TV_COLUMNS == 0) Modifier.tvLeftIsRail() else Modifier)
                        .then(if (index < TV_COLUMNS) top.first(book.id) else Modifier)
                        .then(if (index == home) Modifier.focusRequester(focusRequester) else Modifier),
                    onLongClick = { onBookMenu(book) }
                ) {
                    kept.open(page, book.id)
                    onOpen(book)
                }
            }
        }
    }
}
