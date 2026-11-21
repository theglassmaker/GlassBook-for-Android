package com.glassbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.CatalogBook
import dev.chrisbanes.haze.HazeState
import com.glassbook.app.ui.seaglass.chromePill

/**
 * Want to Listen, as its own page: opened from the bookmark button beside
 * Discover's refresh, laid out like the rest of Discover. The books you've
 * saved, newest first, each opening its store page, and Back brings you here
 * rather than to Discover. Hold a cover for the same menu as anywhere else.
 * Books you've since added to your library drop off.
 */
@Composable
fun WantToListenScreen(
    books: List<CatalogBook>,
    library: LibraryIndex,
    bottomInset: Dp,
    onOpenStore: (CatalogBook) -> Unit,
    onBookMenu: (CatalogBook) -> Unit,
    onBack: () -> Unit,
    hazeState: HazeState
) {
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    val shown = remember(books, library) { books.filterNot { library.owns(it) } }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Read at the top of the scope; nested layouts can't see it.
            val columns = tileColumns(maxWidth)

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
                        Spacer(Modifier.statusBarsPadding().height(64.dp))
                        Text(
                            text = tr("Want to Listen"),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (shown.isNotEmpty()) {
                            Text(
                                text = bookCount(shown.size),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                }

                if (shown.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 80.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Filled.BookmarkBorder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = tr("Nothing saved yet"),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                } else {
                    storeTileRows("want", shown, columns) { book ->
                        StoreTile(
                            book = book,
                            slot = "want",
                            onOpen = { onOpenStore(book) },
                            saved = true,
                            onLongClick = { onBookMenu(book) }
                        )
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

        // The page's back button: a pill like the bars' (clear glass in Sea Glass, frosted in Glass).
        Box(
            Modifier
                .statusBarsPadding()
                .padding(start = 14.dp, top = 6.dp)
                .size(44.dp)
                .chromePill(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f), seed = 14)
                .clip(CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = tr("Back"),
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
