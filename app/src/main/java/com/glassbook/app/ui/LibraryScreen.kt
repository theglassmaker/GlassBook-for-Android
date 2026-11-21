package com.glassbook.app.ui

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.outlined.Cloud
import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.GroupMode
import com.glassbook.app.data.GridSize
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.data.groupKey
import dev.chrisbanes.haze.HazeState
import com.glassbook.app.ui.seaglass.chromePill
import com.glassbook.app.ui.seaglass.seaCoverPool
import androidx.compose.ui.unit.sp

/**
 * The library: a grid of covers, two columns on a phone and more on a tablet
 * (160dp minimum per tile), under a Cider-style bar whose controls sit in
 * pills so they read over any cover scrolling beneath.
 *
 * Nothing happens on a pull down. Adding books is the + button, and looking
 * for new books in your folders is in the sheet it opens.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryScreen(
    books: List<Book>,
    loaded: Boolean,
    importing: Boolean,
    importLabel: String,
    groupMode: GroupMode,
    onGroupChange: (GroupMode) -> Unit,
    bottomInset: Dp,
    onAddBook: () -> Unit,
    onSearch: () -> Unit,
    onOpenBook: (Book) -> Unit,
    onPlayBook: (Book) -> Unit,
    /** Long-press: a book's or a collection's menu (LibraryMenuSheet, held by the root). */
    onMenu: (LibraryMenu) -> Unit,
    onOpenCollection: (String) -> Unit,
    /** A collection's own cover (CollectionArt), blank for none. */
    collectionCover: (String) -> String,
    gridSize: GridSize,
    onGridSize: (GridSize) -> Unit,
    hazeState: HazeState
) {
    val gridState = rememberLazyGridState()
    val haptics = rememberHaptics()
    val nowPlaying = LocalNowPlaying.current
    val morph = rememberGridMorph(gridSize)
    val small = morph.shown == GridSize.SMALL
    // Glass: the page, recorded for the bar's buttons to be glass over it.
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(MaterialTheme.colorScheme.background)

    // How far the big title has scrolled away. Read in layers, not in
    // composition, so scrolling doesn't rebuild the screen.
    val collapse = rememberTitleCollapse({ gridState.firstVisibleItemIndex }, { gridState.firstVisibleItemScrollOffset })
    val scrolled by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
    }

    // All: books and collections, a collection where its first book falls.
    // By author or genre: every book in its group, collections set aside.
    val sections = remember(books, groupMode) {
        if (groupMode == GroupMode.NONE) listOf("" to libraryItems(books))
        else books.groupBy { it.groupKey(groupMode) }
            .toSortedMap(compareBy({ it == "No genre" || it == "Unknown author" }, { it }))
            .map { (key, value) -> key to value.map { LibraryItem.Single(it) } }
    }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = morph.shown.cell()),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = ContentMaxWidth)
                .align(Alignment.TopCenter)
                .measuredBy(morph)
                .pinchToResize(gridSize, onGridSize)
                .liquidBackdrop(pageGlass),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomInset + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(morph.shown.columnGap()),
            verticalArrangement = Arrangement.spacedBy(morph.shown.rowGap())
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                Column {
                    Spacer(Modifier.statusBarsPadding().height(56.dp))
                    Text(
                        text = tr("Library"),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.bigTitleFade { collapse.value }
                    )
                    if (books.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GroupMode.entries.forEach { mode ->
                                Pill(
                                    label = tr(mode.label),
                                    active = mode == groupMode,
                                    onClick = {
                                        if (mode != groupMode) haptics.play(Haptic.Select)
                                        onGroupChange(mode)
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }

            if (!loaded) {
                items(6, key = { "skeleton-$it" }) { BookTileSkeleton(it) }
            } else if (books.isEmpty() && !importing) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                    EmptyLibrary(onAdd = onAddBook)
                }
            }

            if (importing) {
                item(key = "importing") { ImportingTile(importLabel) }
            }

            sections.forEach { (heading, entries) ->
                if (heading.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "h-$heading", contentType = "heading") {
                        SectionLabel(tr(heading).uppercase(), modifier = Modifier.padding(top = 6.dp))
                    }
                }
                items(
                    entries,
                    key = { it.key },
                    contentType = { if (it is LibraryItem.Collection) "collection" else "book" }
                ) { item ->
                    val tile = Modifier
                        .animateItem(fadeInSpec = tileFadeIn(), placementSpec = tilePlacement(), fadeOutSpec = tileFadeOut())
                        .morphing(morph)
                    when (item) {
                        is LibraryItem.Single -> BookTile(
                            book = item.book,
                            small = small,
                            onOpen = {
                                haptics.play(Haptic.Tap)
                                onOpenBook(item.book)
                            },
                            onPlay = {
                                haptics.play(if (nowPlaying?.isPlaying(item.book.id) == true) Haptic.Pause else Haptic.Resume)
                                onPlayBook(item.book)
                            },
                            onLongClick = {
                                haptics.play(Haptic.ToggleOn)
                                onMenu(LibraryMenu.BookActions(item.book))
                            },
                            modifier = tile
                        )
                        is LibraryItem.Collection -> CollectionTile(
                            name = item.name,
                            books = item.books,
                            small = small,
                            coverPath = collectionCover(item.name),
                            onClick = {
                                haptics.play(Haptic.Tap)
                                onOpenCollection(item.name)
                            },
                            onLongClick = {
                                haptics.play(Haptic.ToggleOn)
                                onMenu(LibraryMenu.CollectionActions(item.name))
                            },
                            modifier = tile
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

        TopBar(
            title = tr("Library"),
            collapse = { collapse.value },
            actions = listOfNotNull(
                BarAction(Icons.Filled.Search, tr("Search"), onSearch).takeIf { books.isNotEmpty() },
                BarAction(Icons.Filled.Add, tr("Add books"), onAddBook)
            ),
            backdrop = pageGlass
        )
    }
}

class BarAction(val icon: ImageVector, val description: String, val onClick: () -> Unit)

/**
 * How far a page's big title has gone up under the bar: 0 at rest, 1 once
 * the page has scrolled 100dp. Measured in dp, so it's the same on every
 * screen (0.6 counted raw pixels, which on a dense phone is only about 70dp).
 */
@Composable
fun rememberTitleCollapse(index: () -> Int, offset: () -> Int): State<Float> {
    val travel = with(LocalDensity.current) { 100.dp.toPx() }
    return remember(travel) {
        derivedStateOf { if (index() > 0) 1f else (offset() / travel).coerceIn(0f, 1f) }
    }
}

/**
 * The big title fades out over the first half of that, so it's gone before
 * the bar's small title fades in (from 0.55). In 0.6 both showed at once for a
 * moment, one on top of the other.
 */
fun Modifier.bigTitleFade(collapse: () -> Float): Modifier =
    graphicsLayer { alpha = (1f - collapse() / 0.5f).coerceIn(0f, 1f) }

/**
 * The bar, as Cider draws it: controls in pills rather than straight on the
 * content. Left, the page's name in its own pill, arriving only once the big
 * heading has scrolled away. Right, the icons, always in theirs.
 */
@Composable
fun TopBar(
    title: String,
    collapse: () -> Float,
    actions: List<BarAction>,
    modifier: Modifier = Modifier,
    /** Glass: the page's own backdrop, for the buttons' pill to be real glass over it (rememberPageBackdrop). */
    backdrop: com.glassbook.app.ui.liquid.LiquidBackdrop? = null
) {
    val pillColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
    Row(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(60.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    val shown = ((collapse() - 0.55f) / 0.45f).coerceIn(0f, 1f)
                    alpha = shown
                    translationY = (1f - shown) * 8.dp.toPx()
                }
                // Glass: Apple's bar title, plain on the page's fade, no pill.
                // Sea Glass: a capsule of clear glass.
                .then(
                    if (com.glassbook.app.ui.liquid.LocalLiquid.current != null) Modifier.padding(horizontal = 8.dp, vertical = 11.dp)
                    else Modifier.chromePill(pillColor, seed = 12).padding(horizontal = 20.dp, vertical = 11.dp)
                )
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.weight(1f))
        if (actions.isNotEmpty()) Row(
            Modifier
                .chromePill(pillColor, seed = 13, backdrop = backdrop)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions.forEach { action ->
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = action.onClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = action.description,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/**
 * One book: the cover (which flies into the book page), a play button in its
 * corner, the title, the author, and how far through you are.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookTile(
    book: Book,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Which part of the page the tile is in, so the same book twice on a page has two flight keys. */
    slot: String = "grid",
    /** Library's Small grid (1.0): the cover, a smaller play button, the title on one line. */
    small: Boolean = false
) {
    val (colors, _) = rememberArtworkPalette(book.coverPath)
    var cover by remember(book.coverPath) { mutableStateOf<Bitmap?>(null) }
    val flight = slotKey(book.id, slot)
    val sea = com.glassbook.app.ui.seaglass.LocalSea.current != null
    val corner = if (small) 12.dp else 14.dp

    Column(
        modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = {
                    CoverFlight.key = flight
                    onOpen()
                },
                onLongClick = onLongClick
            )
    ) {
        Box {
            // Sea Glass: each cover lying in a pool of its own color.
            Artwork(
                path = book.coverPath,
                sizeDp = if (small) 120.dp else 200.dp,
                corner = corner,
                fill = true,
                onBitmap = { cover = it },
                modifier = Modifier
                    .seaCoverPool(book.coverPath.orEmpty(), corner, strength = 0.9f)
                    .flightSource(flight, RoundedCornerShape(corner))
            )
            // Checked against the corner it actually covers: an Audible
            // stripe there would otherwise hide an accent-colored button.
            val (fill, glyph) = remember(colors.accent, cover) { visibleOn(colors.accent, cornerLuminance(cover)) }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(if (small) 5.dp else 8.dp)
                    .size(if (small) 30.dp else 38.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(fill)
                    .clickable(onClick = onPlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    playPauseIcon(book.id),
                    contentDescription = if (isPlayingNow(book.id)) tr("Pause") else tr("Play {0}", book.title),
                    tint = glyph,
                    modifier = Modifier.size(if (small) 18.dp else 22.dp)
                )
            }
            // A book from Drive that isn't all on the phone yet (1.3).
            if (book.fromDrive) {
                DriveBadge(
                    book = book,
                    small = small,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(if (small) 5.dp else 8.dp)
                )
            }
        }
        Spacer(Modifier.height(if (small) 6.dp else if (sea) 12.dp else 8.dp))
        val titleStyle = com.glassbook.app.ui.seaglass.rowTitleStyle()
        Text(
            text = book.title,
            style = if (small) titleStyle.copy(fontSize = 13.sp, lineHeight = 17.sp) else titleStyle,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = if (small) 1 else 2,
            overflow = TextOverflow.Ellipsis
        )
        if (small) return@Column
        Text(
            text = book.author,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (book.progress > 0f) {
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { book.progress },
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = colors.accent,
                    trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = if (book.progress >= 0.99f) tr("Done") else timeLeft(book.durationMs - book.positionMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** A book arriving: the tile's shape, shimmering, with what's being read under it. */
@Composable
private fun ImportingTile(label: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ShimmerBox(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            RoundedCornerShape(14.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EmptyLibrary(onAdd: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CoverPlaceholder(Modifier.size(72.dp))
        Spacer(Modifier.height(12.dp))
        Text(
            text = tr("No books yet"),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(18.dp))
        Pill(label = tr("Add books"), active = true, onClick = onAdd)
    }
}

/**
 * A cloud in the corner of a book from Drive (1.3) until all of it is on the
 * phone, with how much is, drawn round it while it downloads. Gone once it's
 * downloaded: from then on it's like any other book.
 */
@Composable
private fun DriveBadge(book: Book, small: Boolean, modifier: Modifier = Modifier) {
    val progress by com.glassbook.app.player.DriveMedia.progress.collectAsStateWithLifecycle()
    val have = com.glassbook.app.player.DriveMedia.downloaded(book, progress) ?: return
    if (have >= 0.999f) return
    val size = if (small) 24.dp else 28.dp
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .drawBehind {
                if (have > 0.001f) {
                    val w = 2.dp.toPx()
                    drawArc(
                        color = Color.White,
                        startAngle = -90f,
                        sweepAngle = 360f * have,
                        useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(w / 2f, w / 2f),
                        size = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Outlined.Cloud,
            contentDescription = tr("In Google Drive"),
            tint = Color.White,
            modifier = Modifier.size(if (small) 13.dp else 15.dp)
        )
    }
}
