package com.glassbook.app.tv

import com.glassbook.app.ui.TOP_BOOKS
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.Catalog
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.ui.Artwork
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.Icon
import com.glassbook.app.ui.LibraryIndex
import com.glassbook.app.ui.Spinner
import com.glassbook.app.ui.StoreMeta
import com.glassbook.app.ui.chromeButton
import com.glassbook.app.ui.liquid.pagePiece
import com.glassbook.app.ui.scenery.cover
import com.glassbook.app.ui.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Search on the TV: your own books as you type, and under them the store's, a
 * moment after you stop. With nothing typed, the store's best sellers by genre.
 *
 * The field is where the remote comes in, and the TV's own keyboard comes up
 * for it, the one with a microphone, since nobody likes typing with arrows.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvSearchScreen(
    books: List<Book>,
    library: LibraryIndex,
    wanted: Set<String>,
    colors: ArtworkColors,
    focusRequester: FocusRequester,
    onOpenBook: (Book) -> Unit,
    onBookMenu: (Book) -> Unit,
    onOpenStore: (CatalogBook) -> Unit,
    onStoreMenu: (TvStoreMenuRequest) -> Unit
) {
    // Kept: Back from a book finds the words still there, and what they found.
    val kept = LocalTvKept.current
    val search = kept.search
    val model = kept.discover
    val query = search.query
    val scope = rememberCoroutineScope()
    val cameFrom = remember { kept.opened(TvKept.SEARCH) }
    var busy by remember { mutableStateOf(false) }
    val asked = query.trim().length >= 2

    LaunchedEffect(Unit) { model.browseOnly() }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            search.results = emptyList()
            search.resultsFor = ""
            return@LaunchedEffect
        }
        if (search.resultsFor == q) return@LaunchedEffect
        delay(450)
        busy = true
        search.results = Catalog.search(q)
        search.resultsFor = q
        busy = false
    }

    val mine = remember(books, query) {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) emptyList()
        else books.filter { book ->
            val text = listOfNotNull(book.title, book.author, book.narrator, book.series, book.genre).joinToString(" ").lowercase()
            words.all { it in text }
        }.take(12)
    }
    val store = remember(asked, search.results, model.genreBooks, library) {
        // The best sellers are a chart: yours are in their places too.
        if (asked) search.results.filterNot { library.owns(it) } else model.genreBooks.orEmpty().take(TOP_BOOKS)
    }
    val home = remember(mine, store) { cameFrom?.takeIf { from -> mine.any { it.id == from } || store.any { it.key == from } } }

    val list = kept.list(TvKept.SEARCH)
    val top = rememberTvTop { list.animateScrollToItem(0) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides top.spec) {
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(top = TvSpacing.overscanV, bottom = bottomRoom()),
            verticalArrangement = Arrangement.spacedBy(tvRowGap()),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "field") {
                Column(Modifier.padding(horizontal = TvSpacing.overscanH)) {
                    TvHeading(tr("Search"), null, colors)
                    TvSearchField(query, colors, top.first("field"), if (home == null) Modifier.focusRequester(focusRequester) else Modifier) { search.query = it }
                    Spacer(Modifier.height(18.dp))
                }
            }
            if (!asked && model.genres.isNotEmpty()) item(key = "genres") {
                Column {
                    TvGenres(model.genres, model.genre, colors) { scope.launch { model.chooseGenre(it) } }
                    Spacer(Modifier.height(10.dp))
                    val genre = model.genre
                    TvShelfTitle(
                        if (genre == null) tr("Top {0} books", TOP_BOOKS) else tr("Top {0} in {1}", TOP_BOOKS, genre.name), colors,
                        Modifier.padding(horizontal = TvSpacing.overscanH).padding(bottom = 8.dp)
                    )
                }
            }
            if (asked && mine.isNotEmpty()) {
                item(key = "mine") { TvShelfTitle(tr("In your library"), colors, Modifier.padding(horizontal = TvSpacing.overscanH).padding(bottom = 8.dp)) }
                itemsIndexed(mine, key = { _, b -> b.id }, contentType = { _, _ -> "book" }) { i, book ->
                    TvSearchRow(
                        book.coverPath, book.title, listOfNotNull(book.author, book.narrator?.let { tr("read by {0}", it) }).joinToString(", "), colors,
                        first = i == 0, last = i == mine.lastIndex,
                        modifier = if (home == book.id) Modifier.focusRequester(focusRequester) else Modifier,
                        onLongClick = { onBookMenu(book) }, end = {
                            Text(book.standing(), style = MaterialTheme.typography.bodySmall, color = colors.contentVariant, maxLines = 1)
                        }
                    ) {
                        kept.open(TvKept.SEARCH, book.id)
                        onOpenBook(book)
                    }
                }
            }
            if (asked && store.isNotEmpty()) item(key = "store") {
                TvShelfTitle(
                    tr("Audiobooks"), colors,
                    Modifier.padding(horizontal = TvSpacing.overscanH).padding(top = if (mine.isEmpty()) 0.dp else 18.dp, bottom = 8.dp)
                )
            }
            if (store.isEmpty() && (busy || (!asked && model.genreBooks == null))) item(key = "looking") {
                Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) { Spinner(40.dp, colors.chromeButton) }
            } else if (asked && store.isEmpty() && mine.isEmpty() && search.resultsFor == query.trim()) item(key = "none") {
                Text(
                    tr("No matches"), style = MaterialTheme.typography.titleMedium, color = colors.contentVariant,
                    modifier = Modifier.padding(horizontal = TvSpacing.overscanH, vertical = 20.dp)
                )
            }
            itemsIndexed(store, key = { _, b -> "store" + b.key }, contentType = { _, _ -> "store" }) { i, book ->
                TvSearchRow(
                    book.coverUrl, book.title,
                    listOfNotNull(book.author.takeIf { it.isNotEmpty() }, book.narrators.firstOrNull()?.let { tr("read by {0}", it) }).joinToString(", "), colors,
                    first = i == 0, last = i == store.lastIndex,
                    modifier = if (home == book.key) Modifier.focusRequester(focusRequester) else Modifier,
                    rank = if (asked) 0 else i + 1,
                    onLongClick = { onStoreMenu(TvStoreMenuRequest(book, canHide = false)) }, end = {
                        StoreMeta(book, colors.contentVariant)
                        if (!asked && library.owns(book)) {
                            Spacer(Modifier.width(16.dp))
                            Icon(Icons.Filled.Check, contentDescription = tr("In your library"), tint = colors.chromeButton, modifier = Modifier.size(24.dp))
                        }
                        if (book.key in wanted) {
                            Spacer(Modifier.width(16.dp))
                            Icon(Icons.Filled.Bookmark, contentDescription = tr("On Want to Listen"), tint = colors.chromeButton, modifier = Modifier.size(24.dp))
                        }
                    }
                ) {
                    kept.open(TvKept.SEARCH, book.key)
                    onOpenStore(book)
                }
            }
        }
    }
}

/** A book it found: its cover, its name and who by, in the cover's color. */
@Composable
private fun TvSearchRow(
    cover: String?,
    title: String,
    line: String,
    colors: ArtworkColors,
    first: Boolean,
    last: Boolean,
    modifier: Modifier,
    onLongClick: () -> Unit,
    end: @Composable RowScope.() -> Unit,
    /** Its place among the best sellers, where it's one of those. */
    rank: Int = 0,
    onClick: () -> Unit
) {
    val rest = tvCard(colors, cover)
    Row(
        modifier
            .padding(horizontal = TvSpacing.overscanH)
            .fillMaxWidth()
            .tvLeftIsRail()
            .tvFocusableRow(
                accent = colors.chromeButton, shape = tvRowShape(first, last), rest = rest, lift = tvLift(colors.chromeButton, rest),
                onLongClick = onLongClick, onClick = onClick
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank > 0) Text(
            rank.toString(), style = MaterialTheme.typography.titleLarge, color = if (rank <= 3) colors.chromeButton else colors.contentVariant,
            textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.padding(end = 14.dp).width(44.dp)
        )
        Artwork(url = cover, sizeDp = 82.dp, corner = 16.dp)
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, style = MaterialTheme.typography.bodySmall, color = colors.contentVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(18.dp))
        Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically, content = end)
    }
}

/**
 * The field, which is itself where the remote lands: a stop around it would
 * keep the remote for itself, and the keyboard would have no reason to come.
 */
@Composable
private fun TvSearchField(query: String, colors: ArtworkColors, modifier: Modifier, field: Modifier, onChange: (String) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(focused) { if (focused) keyboard?.show() }

    // It turns to the color everything does with the remote on it, and there's no line round it.
    val lift = tvLift(colors.accent).fill
    val rest = tvPlainCard(colors)
    val ground by animateColorAsState(if (focused) lift else rest, tween(180), label = "searchField")
    Row(
        modifier
            .fillMaxWidth(0.62f)
            .then(if (tvLiquid()) Modifier.pagePiece(ground) else Modifier.clip(RoundedCornerShape(percent = 50)).background(ground))
            // Some remotes (a phone's, say) are keyboards to a text field,
            // which keeps the arrows for its cursor, and there was no way out.
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                    Key.DirectionLeft -> query.isEmpty() && focusManager.moveFocus(FocusDirection.Left)
                    else -> false
                }
            }
            .padding(horizontal = 26.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Search, contentDescription = null,
            tint = if (focused) colors.accent else colors.contentVariant, modifier = Modifier.size(26.dp)
        )
        Spacer(Modifier.width(16.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text(tr("Books, authors, narrators"), style = MaterialTheme.typography.bodyMedium, color = colors.contentVariant)
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.content),
                cursorBrush = SolidColor(colors.accent),
                interactionSource = interaction,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().then(field)
            )
        }
    }
}
