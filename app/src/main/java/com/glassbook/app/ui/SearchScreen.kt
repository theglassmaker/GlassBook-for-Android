package com.glassbook.app.ui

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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.Icon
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
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay

/**
 * Search your books and the store at once.
 *
 * Your library first: title, author, narrator, series and genre, every word
 * matched, as you type. Under it, audiobooks from Audible's catalog that you
 * don't have, a moment after you stop typing, each with its sample button and
 * its store page.
 */
@Composable
fun SearchScreen(
    books: List<Book>,
    library: LibraryIndex,
    bottomInset: Dp,
    onOpenBook: (Book) -> Unit,
    onOpenStore: (CatalogBook) -> Unit,
    hazeState: HazeState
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

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = ContentMaxWidth)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(bottom = bottomInset + 24.dp)
        ) {
            item(key = "header") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.statusBarsPadding().height(56.dp))
                    Text(
                        text = tr("Search"),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .searchField()
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text(
                                    text = tr("Books, authors, narrators"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (query.isNotEmpty()) {
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { query = "" },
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
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (results.isNotEmpty()) {
                item(key = "library-label") {
                    SectionHeader(tr("In your library"), Modifier.padding(horizontal = 20.dp).padding(bottom = 6.dp))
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

            items(results, key = { it.id }) { book ->
                val flight = slotKey(book.id, "search")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            focusManager.clearFocus()
                            CoverFlight.key = flight
                            onOpenBook(book)
                        }
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val corner = if (com.glassbook.app.ui.seaglass.LocalSea.current != null) 14.dp else 10.dp
                    Artwork(
                        path = book.coverPath,
                        sizeDp = 56.dp,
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
                            text = listOfNotNull(book.author, book.narrator?.let { tr("read by {0}", it) }).joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (query.trim().length >= 2) {
                if (store == null) {
                    item(key = "store-label") {
                        SectionHeader(tr("Audiobooks"), Modifier.padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 6.dp))
                    }
                    items(4, key = { "store-skeleton-$it" }) { ResultRowSkeleton(it) }
                } else if (store.isNotEmpty()) {
                    item(key = "store-label") {
                        SectionHeader(tr("Audiobooks"), Modifier.padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 6.dp))
                    }
                    items(store, key = { "store-${it.key}" }) { item ->
                        StoreRow(item, onOpen = {
                            focusManager.clearFocus()
                            onOpenStore(item)
                        })
                    }
                }
            }
        }

        TopGlassFade(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )
    }
}

/**
 * The search field's capsule: a quiet fill in Original, a groove in the paper
 * with a hairline in Sea Glass, a pane of frosted glass in Glass.
 */
@Composable
private fun Modifier.searchField(): Modifier {
    val sea = com.glassbook.app.ui.seaglass.LocalSea.current
    val shape = RoundedCornerShape(25.dp)
    return if (sea != null) {
        this
            .clip(shape)
            .background(com.glassbook.app.ui.seaglass.quietFill(sea))
            .border(0.75.dp, sea.hairline, shape)
    } else {
        glassField(MaterialTheme.colorScheme.surfaceContainerHigh, 25.dp)
    }
}
