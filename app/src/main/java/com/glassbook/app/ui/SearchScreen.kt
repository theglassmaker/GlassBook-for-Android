package com.glassbook.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.itemsIndexed
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import com.glassbook.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.Catalog
import com.glassbook.app.data.CatalogBook
import kotlinx.coroutines.delay

/**
 * Search your books and the store at once.
 *
 * Your library first: title, author, narrator, series and genre, every word
 * matched, as you type. Under it, audiobooks from Audible's catalog that you
 * don't have, a moment after you stop typing, each with its sample button and
 * its store page. Before you type, the twenty that are selling best.
 */
@Composable
fun SearchScreen(
    books: List<Book>,
    library: LibraryIndex,
    bottomInset: Dp,
    onOpenBook: (Book) -> Unit,
    onOpenStore: (CatalogBook) -> Unit,
    /** Plays a book of yours from its row. */
    onPlayBook: (Book) -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    // What the store said, and for which query. Coming back from a store page
    // reads it straight from the catalog's cache, so nothing flashes.
    var onlineFor by rememberSaveable { mutableStateOf("") }
    var online by remember { mutableStateOf(Catalog.cachedSearch(onlineFor)) }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }


    // The store, half a second after the last keystroke. Null while it's looking.
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            online = emptyList()
            onlineFor = q
            return@LaunchedEffect
        }
        if (q == onlineFor && online != null) return@LaunchedEffect
        if (q != onlineFor) {
            delay(450)
            online = null
        }
        online = Catalog.search(q)
        onlineFor = q
    }
    val store = remember(online, library) { online?.filterNot { library.owns(it) } }

    val results = remember(books, query) {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) emptyList()
        else books.filter { book ->
            val text = listOfNotNull(book.title, book.author, book.narrator, book.series, book.genre)
                .joinToString(" ").lowercase()
            words.all { it in text }
        }
    }

    /*
     * Before anything's typed, what's selling best: all of it, or one genre
     * (1.5). There was only the field, on an empty page. It's the list
     * Discover has at its foot, so whichever is opened first fetches it.
     */
    var genreId by rememberSaveable { mutableStateOf("") }
    val genres = remember { topGenres() }
    var top by remember(genreId) { mutableStateOf(Catalog.cachedTop(genreId.ifEmpty { null })) }
    LaunchedEffect(genreId) { if (top == null) top = Catalog.top(genreId.ifEmpty { null }) }
    val chart = top?.take(TOP_BOOKS)

    val haptics = rememberHaptics()
    val nowPlaying = LocalNowPlaying.current
    OnTabAgain(listState)
    // Reading on, the keyboard goes.
    LaunchedEffect(listState) { snapshotFlow { listState.isScrollInProgress }.collect { if (it) focusManager.clearFocus() } }
    val status = statusRoom.asPaddingValues().calculateTopPadding()

    /*
     * One list, whatever it's showing, running up behind the field. The title
     * goes up with it and the field stops at the top of the page.
     */
    Box(Modifier.fillMaxSize()) {
        val pageHaze = rememberPageHaze()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .followTheme()
                .fillMaxSize()
                .hazeSource(pageHaze)
                .widthIn(max = ContentMaxWidth)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(bottom = bottomInset + 24.dp)
        ) {
            item(key = "title") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(status + PageTitleTop))
                    Text(
                        text = tr("Search"),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.graphicsLayer {
                            alpha = if (listState.firstVisibleItemIndex > 0) 0f else 1f - (listState.firstVisibleItemScrollOffset / 56.dp.toPx()).coerceIn(0f, 1f)
                        }
                    )
                    // The field's own place, over the list (SearchField, below).
                    Spacer(Modifier.height(14.dp + SearchFieldHeight + SearchFieldFoot))
                }
            }

            // Offline there's none, and no more to say here than that field.
            if (query.isBlank() && chart?.isEmpty() != true) {
                item(key = "genres") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(top = 2.dp, bottom = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Pill(label = tr("All"), active = genreId.isEmpty(), onClick = {
                            haptics.play(Haptic.Select)
                            genreId = ""
                        })
                        genres.forEach { g ->
                            Pill(label = g.name, active = g.id == genreId, onClick = {
                                haptics.play(Haptic.Select)
                                genreId = g.id
                            })
                        }
                    }
                    val genre = genres.firstOrNull { it.id == genreId }
                    SearchLabel(if (genre == null) tr("Top {0} books", TOP_BOOKS) else tr("Top {0} in {1}", TOP_BOOKS, genre.name))
                }
                if (chart == null) items(8, key = { "top-skeleton-$it" }) { ResultRowSkeleton(it, first = it == 0, last = it == 7) }
                else itemsIndexed(chart, key = { _, it -> "top-${it.key}" }) { index, item ->
                    StoreRow(
                        item, first = index == 0, last = index == chart.lastIndex, rank = index + 1, owned = library.owns(item),
                        onOpen = {
                            focusManager.clearFocus()
                            onOpenStore(item)
                        }
                    )
                }
            }

            if (query.isNotBlank() && results.isEmpty() && store?.isEmpty() == true) {
                item(key = "none") {
                    Text(
                        text = tr("No matches"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                    )
                }
            }

            if (results.isNotEmpty()) {
                item(key = "library-label") { SearchLabel(tr("In your library")) }
                itemsIndexed(results, key = { _, book -> book.id }) { index, book ->
                    BookRow(
                        book, first = index == 0, last = index == results.lastIndex, slot = "search",
                        detail = listOfNotNull(book.author, book.narrator?.let { tr("read by {0}", it) }).joinToString(", "),
                        onOpen = {
                            focusManager.clearFocus()
                            haptics.play(Haptic.Tap)
                            onOpenBook(book)
                        },
                        onPlay = {
                            haptics.play(if (nowPlaying?.isPlaying(book.id) == true) Haptic.Pause else Haptic.Resume)
                            onPlayBook(book)
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = rowGap())
                    )
                }
            }

            if (query.trim().length >= 2 && (store == null || store.isNotEmpty())) {
                item(key = "store-label") {
                    if (results.isNotEmpty()) Spacer(Modifier.height(10.dp))
                    SearchLabel(tr("Audiobooks"))
                }
                if (store == null) items(6, key = { "store-skeleton-$it" }) { ResultRowSkeleton(it, first = it == 0, last = it == 5) }
                else itemsIndexed(store, key = { _, it -> "store-${it.key}" }) { index, item ->
                    StoreRow(item, first = index == 0, last = index == store.lastIndex, onOpen = {
                        focusManager.clearFocus()
                        onOpenStore(item)
                    })
                }
            }
        }

        TopGlassFade(
            hazeState = pageHaze,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )
        SearchField(
            value = query,
            onValueChange = { query = it },
            onClear = { query = "" },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = ContentMaxWidth)
                // Under the title until that's gone, then at the top of the page.
                .offset {
                    val top = (status + 4.dp).roundToPx()
                    val title = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "title" }
                    IntOffset(0, if (title == null) top else maxOf(top, title.offset + title.size - (SearchFieldHeight + SearchFieldFoot).roundToPx()))
                }
                .padding(horizontal = 20.dp)
        )
    }
}

/** How many best sellers it lists. */
internal const val TOP_BOOKS = 20

private val SearchFieldHeight = 54.dp
private val SearchFieldFoot = 12.dp

/** A heading like the other pages' shelves have. */
@Composable
private fun SearchLabel(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.headlineMedium,
    color = MaterialTheme.colorScheme.onBackground,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
)

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focused = remember { MutableInteractionSource() }
    val isFocused by focused.collectIsFocusedAsState()
    val focus = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        interactionSource = focused,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(SearchFieldHeight)
                    .glassField(MaterialTheme.colorScheme.surfaceContainerHigh, 27.dp, typing = isFocused)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = if (isFocused) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(23.dp)
                )
                Spacer(Modifier.size(14.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = tr("Books, authors, narrators"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClear),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = tr("Clear"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    )
}
