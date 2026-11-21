package com.glassbook.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.data.Book
import com.glassbook.app.data.CollectionArt
import com.glassbook.app.data.GridSize
import com.glassbook.app.data.LibraryStore
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.seaglass.chromePill
import com.glassbook.app.ui.theme.ErrorRed
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Collections (1.0): Library's folders, from GlassCast 2.1. A book can be in
 * one collection, kept on the book by name ([Book.collection]); a collection
 * is just the books that share a name, so there is nothing to create or
 * delete on its own. It sits in the grid where its first book would, as a
 * pane of its first four covers (or a picture of its own, CollectionArt),
 * and opens into a page of its books. Long-pressing a book or a collection
 * opens its menu (LibraryMenuSheet). Collections only show in the All view;
 * grouped by author or genre, every book is in its group.
 */

/** One place in Library's grid: a book, or a collection of them. */
internal sealed interface LibraryItem {
    val key: String

    data class Single(val book: Book) : LibraryItem {
        override val key: String get() = book.id
    }

    data class Collection(val name: String, val books: List<Book>) : LibraryItem {
        override val key: String get() = "collection:$name"
    }
}

/** [books] (already sorted) as the grid shows them: a collection where its first book falls. */
internal fun libraryItems(books: List<Book>): List<LibraryItem> {
    val byName = books.filter { it.collection.isNotBlank() }.groupBy { it.collection }
    val placed = HashSet<String>()
    val out = ArrayList<LibraryItem>(books.size)
    for (book in books) {
        if (book.collection.isBlank()) {
            out += LibraryItem.Single(book)
        } else if (placed.add(book.collection)) {
            out += LibraryItem.Collection(book.collection, byName[book.collection].orEmpty())
        }
    }
    return out
}

/** Every collection's name, A to Z. */
internal fun collectionNames(books: List<Book>): List<String> =
    books.asSequence().map { it.collection }.filter { it.isNotBlank() }.distinct()
        .sortedWith(String.CASE_INSENSITIVE_ORDER).toList()

/** A typed name, as an existing collection's when only the case differs, so "fantasy" joins "Fantasy". */
internal fun resolveCollectionName(typed: String, existing: List<String>): String {
    val name = typed.trim()
    return existing.firstOrNull { it.equals(name, ignoreCase = true) } ?: name
}

/** A name for a book's new collection: its series, or its genre. */
internal fun suggestCollectionName(book: Book): String =
    book.series?.substringBefore(",")?.substringBefore("#")?.trim()?.takeIf { it.isNotBlank() }
        ?: book.genre?.trim().orEmpty()

internal fun bookCount(n: Int): String = if (n == 1) tr("1 book") else tr("{0} books", n)

// ------------------------------------------------------------- grid size

internal fun GridSize.cell(): Dp = if (this == GridSize.SMALL) 96.dp else 160.dp
internal fun GridSize.columnGap(): Dp = if (this == GridSize.SMALL) 12.dp else 16.dp
internal fun GridSize.rowGap(): Dp = if (this == GridSize.SMALL) 16.dp else 20.dp

/**
 * The grid between sizes. [shown] is the size the grid is laid out at; when
 * the setting changes, it switches at once and every tile starts at the size
 * it was ([scale] = old cell / new cell), then grows or shrinks into its new
 * cell while animateItem carries it to its new place. Read in graphicsLayer
 * only, so the morph never recomposes the grid.
 */
@Stable
internal class GridMorph(initial: GridSize) {
    var shown by mutableStateOf(initial)
    val scale = Animatable(1f)

    /** The grid's width, for working out a cell's size. Not state: only read when the size changes. */
    var widthPx = 0
}

@Composable
internal fun rememberGridMorph(target: GridSize, sidePadding: Dp = 40.dp): GridMorph {
    val density = LocalDensity.current
    val morph = remember { GridMorph(target) }
    LaunchedEffect(target) {
        if (morph.shown == target) return@LaunchedEffect
        // From what's on screen now, so a pinch mid-morph carries on from there.
        val from = cellPx(morph.shown, morph.widthPx, density, sidePadding) * morph.scale.value
        val to = cellPx(target, morph.widthPx, density, sidePadding)
        morph.shown = target
        if (from > 0f && to > 0f) {
            morph.scale.snapTo(from / to)
            morph.scale.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 380f))
        }
    }
    return morph
}

/** One cell's width, the way GridCells.Adaptive works it out. */
private fun cellPx(size: GridSize, widthPx: Int, density: Density, side: Dp): Float = with(density) {
    val avail = widthPx - side.toPx()
    if (avail <= 0f) return 0f
    val gap = size.columnGap().toPx()
    val n = ((avail + gap) / (size.cell().toPx() + gap)).toInt().coerceAtLeast(1)
    (avail - gap * (n - 1)) / n
}

/** Feeds the grid's width to [morph]. */
internal fun Modifier.measuredBy(morph: GridMorph): Modifier = onSizeChanged { morph.widthPx = it.width }

/** A tile, at the morph's scale, held by its leading top corner. */
@Composable
internal fun Modifier.morphing(morph: GridMorph): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return graphicsLayer {
        val s = morph.scale.value
        scaleX = s
        scaleY = s
        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
    }
}

/** The springs every Library tile moves by. */
internal fun <T> tileFadeIn() = tween<T>(durationMillis = 220, delayMillis = 60)
internal fun <T> tileFadeOut() = tween<T>(durationMillis = 160)
internal fun <T> tilePlacement() = spring<T>(dampingRatio = 0.9f, stiffness = 380f)

/**
 * Pinch the grid: apart for Large, together for Small. Once per gesture, with
 * a tick, at a quarter of a zoom either way. Watches before the grid does
 * (the Initial pass) and takes the two-finger movement for itself, so the
 * grid doesn't scroll under a pinch and a cover doesn't take it as a press.
 */
@Composable
internal fun Modifier.pinchToResize(current: GridSize, onChange: (GridSize) -> Unit): Modifier {
    val haptics = rememberHaptics()
    val now by rememberUpdatedState(current)
    val change by rememberUpdatedState(onChange)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var zoom = 1f
            var decided = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val down = event.changes.count { it.pressed }
                if (down == 0) break
                if (down >= 2) {
                    zoom *= event.calculateZoom()
                    if (!decided) {
                        val next = when {
                            zoom > 1.25f -> GridSize.LARGE
                            zoom < 0.8f -> GridSize.SMALL
                            else -> null
                        }
                        if (next != null) {
                            decided = true
                            if (next != now) {
                                haptics.play(Haptic.Select)
                                change(next)
                            }
                        }
                    }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            }
        }
    }
}

// ------------------------------------------------------------- tiles

/** A collection in the grid: up to four of its covers in a rounded pane the size of a cover, its name and how many books. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CollectionTile(
    name: String,
    books: List<Book>,
    small: Boolean,
    coverPath: String = "",
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sea = com.glassbook.app.ui.seaglass.LocalSea.current != null
    Column(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        CollectionCovers(
            books = books,
            corner = if (small) 12.dp else 14.dp,
            coverPath = coverPath,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        )
        Spacer(Modifier.height(if (small) 6.dp else if (sea) 12.dp else 8.dp))
        val base = com.glassbook.app.ui.seaglass.rowTitleStyle()
        Text(
            text = name,
            style = if (small) base.copy(fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp)) else base,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = if (small) 1 else 2,
            overflow = TextOverflow.Ellipsis
        )
        if (!small) {
            Text(
                text = bookCount(books.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/**
 * The collection's pane: its first four covers in a square of two by two. A
 * raised fill in Original, a groove in the paper in Sea Glass, frosted glass
 * in Glass. Empty places stay empty, as on a home screen.
 */
@Composable
internal fun CollectionCovers(
    books: List<Book>,
    corner: Dp,
    modifier: Modifier = Modifier,
    /** The collection's own cover (CollectionArt), in place of the four; blank for none. */
    coverPath: String = ""
) {
    val shape = RoundedCornerShape(corner)
    val sea = com.glassbook.app.ui.seaglass.LocalSea.current
    val ground = if (sea != null) {
        Modifier
            .clip(shape)
            .background(com.glassbook.app.ui.seaglass.quietFill(sea))
            .border(0.75.dp, sea.hairline, shape)
    } else {
        Modifier.glassField(MaterialTheme.colorScheme.surfaceContainerHigh, corner)
    }
    // A cover set or taken off crossfades with the four, rather than swapping.
    androidx.compose.animation.Crossfade(
        targetState = coverPath,
        animationSpec = tween(280),
        modifier = modifier.then(ground),
        label = "collectionCover"
    ) { path ->
        if (path.isNotBlank()) {
            Artwork(path = path, sizeDp = 180.dp, corner = corner, fill = true)
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Margins and gaps scale with the pane, so a small tile is the same picture.
                val pad = maxWidth * 0.09f
                val gap = maxWidth * 0.06f
                val cell = (maxWidth - pad * 2 - gap) / 2
                val covers = books.take(4)
                Column(
                    Modifier.padding(pad),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    for (row in 0 until 2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            for (col in 0 until 2) {
                                val book = covers.getOrNull(row * 2 + col)
                                if (book != null) {
                                    Artwork(path = book.coverPath, sizeDp = cell, corner = cell * 0.16f)
                                } else {
                                    Spacer(Modifier.size(cell))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------- the page

/** A collection's page: its books, at Library's grid size, with the collection's menu at the top. */
@Composable
internal fun CollectionScreen(
    name: String,
    books: List<Book>,
    gridSize: GridSize,
    onGridSize: (GridSize) -> Unit,
    bottomInset: Dp,
    hazeState: HazeState,
    onBack: () -> Unit,
    onOpenBook: (Book) -> Unit,
    onPlayBook: (Book) -> Unit,
    onBookActions: (Book) -> Unit,
    onCollectionActions: () -> Unit
) {
    val gridState = rememberLazyGridState()
    val haptics = rememberHaptics()
    val nowPlaying = LocalNowPlaying.current
    val morph = rememberGridMorph(gridSize)
    val small = morph.shown == GridSize.SMALL
    val collapse = rememberTitleCollapse({ gridState.firstVisibleItemIndex }, { gridState.firstVisibleItemScrollOffset })
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(MaterialTheme.colorScheme.background)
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
                // Glass: recorded for the bar buttons' glass.
                .liquidBackdrop(pageGlass),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomInset + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(morph.shown.columnGap()),
            verticalArrangement = Arrangement.spacedBy(morph.shown.rowGap())
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "title", contentType = "title") {
                Column {
                    Spacer(Modifier.statusBarsPadding().height(56.dp))
                    Text(
                        text = name,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.bigTitleFade { collapse.value }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = bookCount(books.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.bigTitleFade { collapse.value }
                    )
                    Spacer(Modifier.height(18.dp))
                }
            }
            items(books, key = { it.id }, contentType = { "book" }) { book ->
                BookTile(
                    book = book,
                    small = small,
                    slot = "collection",
                    onOpen = {
                        haptics.play(Haptic.Tap)
                        onOpenBook(book)
                    },
                    onPlay = {
                        haptics.play(if (nowPlaying?.isPlaying(book.id) == true) Haptic.Pause else Haptic.Resume)
                        onPlayBook(book)
                    },
                    onLongClick = {
                        haptics.play(Haptic.ToggleOn)
                        onBookActions(book)
                    },
                    modifier = Modifier
                        .animateItem(fadeInSpec = tileFadeIn(), placementSpec = tilePlacement(), fadeOutSpec = tileFadeOut())
                        .morphing(morph)
                )
            }
        }

        val scrolled by remember {
            derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
        }
        TopGlassFade(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )

        // The bar: back on the left, the collection's name arriving beside it
        // as the big title scrolls away, ⋯ on the right. Library's pills.
        val pillColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = 14.dp)
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .chromePill(pillColor, seed = 14, backdrop = pageGlass)
                    .padding(2.dp)
            ) {
                CircleBarButton(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), onBack)
            }
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 54.dp)
                    .graphicsLayer {
                        val shown = ((collapse.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
                        alpha = shown
                        translationY = (1f - shown) * 8.dp.toPx()
                    }
                    .then(
                        if (com.glassbook.app.ui.liquid.LocalLiquid.current != null) Modifier.padding(horizontal = 8.dp, vertical = 11.dp)
                        else Modifier.chromePill(pillColor, seed = 15).padding(horizontal = 20.dp, vertical = 11.dp)
                    )
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .chromePill(pillColor, seed = 16, backdrop = pageGlass)
                    .padding(2.dp)
            ) {
                CircleBarButton(Icons.Filled.MoreHoriz, tr("Collection options"), onCollectionActions)
            }
        }
    }
}

@Composable
private fun CircleBarButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(22.dp))
    }
}

// ------------------------------------------------------------- the menu

/**
 * Library's long-press menu, as pages of one sheet: a book's actions, where
 * to move it, a new collection's name; a collection's actions and its new
 * name. Going deeper slides the next page in from the side and the sheet
 * grows or shrinks to fit, instead of one sheet dropping and another rising.
 */
internal sealed interface LibraryMenu {
    /** How deep the page is, for which way it slides. */
    val depth: Int

    data class BookActions(val book: Book) : LibraryMenu {
        override val depth: Int get() = 0
    }

    data class MoveTo(val book: Book) : LibraryMenu {
        override val depth: Int get() = 1
    }

    data class NewCollection(val book: Book) : LibraryMenu {
        override val depth: Int get() = 2
    }

    data class CollectionActions(val name: String) : LibraryMenu {
        override val depth: Int get() = 0
    }

    data class Rename(val name: String) : LibraryMenu {
        override val depth: Int get() = 1
    }
}

@Composable
internal fun LibraryMenuSheet(
    menu: LibraryMenu?,
    onMenu: (LibraryMenu?) -> Unit,
    store: LibraryStore,
    books: List<Book>,
    /** A collection was renamed (or joined another): the open one follows it. */
    onRenamed: (from: String, to: String) -> Unit,
    onUngrouped: (String) -> Unit,
    /** Remove from library: the sheet that asks first (RemoveBookSheet). */
    onRemoveBook: (Book) -> Unit,
    /** Collections' own covers. */
    art: CollectionArt,
    /** Find details online: the Match sheet (1.2). */
    onMatch: (Book) -> Unit = {},
    /** A book's cover from your photos (1.2). */
    onBookCover: (Book, android.net.Uri) -> Unit = { _, _ -> }
) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val covers by art.covers.collectAsStateWithLifecycle()
    // The photo picker outlives the sheet (it closes as the picker opens),
    // so it's held here, above the sheet, with the collection it's for.
    var coverFor by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val pickCover = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val name = coverFor
        coverFor = null
        if (uri != null && name != null) {
            scope.launch {
                if (art.set(name, uri)) {
                    haptics.play(Haptic.ToggleOn)
                    toast.show(text = tr("Cover set"), artUrl = art.urlFor(name), icon = Icons.Outlined.Image)
                } else {
                    toast.show(text = tr("Couldn't use that picture"), icon = Icons.Outlined.Image)
                }
            }
        }
    }
    // The same for a book's cover (1.2).
    var bookCoverFor by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val pickBookCover = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val id = bookCoverFor
        bookCoverFor = null
        val book = books.firstOrNull { it.id == id }
        if (uri != null && book != null) onBookCover(book, uri)
    }
    val current = menu ?: return
    val names = remember(books) { collectionNames(books) }
    val close = { onMenu(null) }

    // A move lands just after the sheet has gone, so the grid's reflow is
    // seen rather than finished behind the sheet.
    fun move(book: Book, name: String) {
        val from = book.collection
        close()
        if (name == from) return
        haptics.play(Haptic.Tap)
        scope.launch {
            delay(120)
            store.moveToCollection(book.id, name)
        }
        toast.show(
            text = if (name.isBlank()) tr("Removed from {0}", from) else tr("Moved to {0}", name),
            artUrl = book.coverPath,
            icon = if (name.isBlank()) Icons.Outlined.GridView else Icons.Outlined.Folder
        )
    }

    GlassSheet(onDismiss = close) {
        AnimatedContent(
            targetState = current,
            transitionSpec = {
                val deeper = targetState.depth >= initialState.depth
                (slideInHorizontally(spring(dampingRatio = 0.92f, stiffness = 420f)) { w -> if (deeper) w / 5 else -w / 5 } +
                    fadeIn(tween(200, delayMillis = 50))) togetherWith
                    (slideOutHorizontally(spring(dampingRatio = 0.92f, stiffness = 420f)) { w -> if (deeper) -w / 5 else w / 5 } +
                        fadeOut(tween(130))) using
                    SizeTransform(clip = true) { _, _ ->
                        spring(dampingRatio = 0.9f, stiffness = 420f, visibilityThreshold = IntSize(1, 1))
                    }
            },
            label = "libraryMenu"
        ) { page ->
            /*
             * 1.1: the same build as the other book sheets (the book large at
             * the top, then a card of rows with colored badges), in place of
             * 1.0's plain list, which also had its margins doubled by the
             * wrong GlassSheet and sat small in the middle of the sheet.
             */
            Column(
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                when (page) {
                    is LibraryMenu.BookActions -> {
                        SheetHeader(
                            art = { Artwork(path = page.book.coverPath, sizeDp = 76.dp, corner = 14.dp) },
                            title = page.book.title,
                            subtitle = page.book.author,
                            meta = {
                                SheetMeta(
                                    listOfNotNull(
                                        page.book.collection.takeIf { it.isNotBlank() },
                                        page.book.durationMs.takeIf { it > 0 }?.let { timeLeft(it) }
                                    ).joinToString("  ·  ")
                                )
                            }
                        )
                        SettingsGroup(null) {
                            GroupRow(
                                icon = Icons.Filled.Folder,
                                color = Badge.Blue,
                                label = tr("Move to collection"),
                                onClick = { onMenu(LibraryMenu.MoveTo(page.book)) },
                                trailing = { Chevron() }
                            )
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Filled.Search,
                                color = Badge.Teal,
                                label = tr("Find details online"),
                                onClick = {
                                    close()
                                    onMatch(page.book)
                                }
                            )
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Filled.Image,
                                color = Badge.Purple,
                                label = tr("Choose cover"),
                                onClick = {
                                    bookCoverFor = page.book.id
                                    close()
                                    pickBookCover.launch(
                                        androidx.activity.result.PickVisualMediaRequest(
                                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                }
                            )
                            // A book from Drive (1.3): keep all of it on the
                            // phone, or give the space back.
                            if (page.book.fromDrive) {
                                val progress by com.glassbook.app.player.DriveMedia.progress.collectAsStateWithLifecycle()
                                val have = com.glassbook.app.player.DriveMedia.downloaded(page.book, progress) ?: 0f
                                GroupDivider()
                                if (have >= 0.999f) {
                                    GroupRow(
                                        icon = Icons.Filled.CloudOff,
                                        color = Badge.Gray,
                                        label = tr("Remove download"),
                                        onClick = {
                                            close()
                                            haptics.play(Haptic.ToggleOff)
                                            com.glassbook.app.player.DriveMedia.removeDownload(page.book)
                                            toast.show(text = tr("Download removed"), artUrl = page.book.coverPath, icon = Icons.Filled.CloudOff)
                                        }
                                    )
                                } else {
                                    GroupRow(
                                        icon = Icons.Filled.CloudDownload,
                                        color = Badge.Blue,
                                        label = tr("Download"),
                                        detail = if (have > 0.001f) tr("{0}% downloaded", (have * 100).toInt()) else null,
                                        onClick = {
                                            close()
                                            haptics.play(Haptic.ToggleOn)
                                            com.glassbook.app.player.DriveMedia.download(page.book)
                                            toast.show(text = tr("Downloading"), artUrl = page.book.coverPath, icon = Icons.Filled.CloudDownload)
                                        }
                                    )
                                }
                            }
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Filled.Delete,
                                color = Badge.Red,
                                label = tr("Remove from library"),
                                labelColor = ErrorRed,
                                onClick = {
                                    close()
                                    onRemoveBook(page.book)
                                }
                            )
                        }
                    }

                    is LibraryMenu.MoveTo -> {
                        PageTitle(tr("Move to collection")) { onMenu(LibraryMenu.BookActions(page.book)) }
                        Column(
                            Modifier
                                .heightIn(max = 460.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            SettingsGroup(null) {
                                GroupRow(
                                    icon = Icons.Filled.GridView,
                                    color = Badge.Gray,
                                    label = tr("No collection"),
                                    onClick = { move(page.book, "") },
                                    trailing = { if (page.book.collection.isBlank()) MenuCheck() }
                                )
                                names.forEach { name ->
                                    val members = books.filter { it.collection == name }
                                    GroupDivider()
                                    GroupRow(
                                        icon = Icons.Filled.Folder,
                                        color = Badge.Blue,
                                        label = name,
                                        detail = bookCount(members.size),
                                        leading = {
                                            CollectionCovers(members, corner = 8.dp, modifier = Modifier.size(32.dp), coverPath = art.urlFor(name, covers))
                                        },
                                        onClick = { move(page.book, name) },
                                        trailing = { if (page.book.collection == name) MenuCheck() }
                                    )
                                }
                            }
                            SettingsGroup(null) {
                                GroupRow(
                                    icon = Icons.Filled.CreateNewFolder,
                                    color = Badge.Orange,
                                    label = tr("New collection"),
                                    onClick = { onMenu(LibraryMenu.NewCollection(page.book)) },
                                    trailing = { Chevron() }
                                )
                            }
                        }
                    }

                    is LibraryMenu.NewCollection -> NamePage(
                        title = tr("New collection"),
                        initial = suggestCollectionName(page.book),
                        action = tr("Create"),
                        onBack = { onMenu(LibraryMenu.MoveTo(page.book)) },
                        onDone = { typed -> move(page.book, resolveCollectionName(typed, names)) }
                    )

                    is LibraryMenu.CollectionActions -> {
                        val members = books.filter { it.collection == page.name }
                        val coverPath = art.urlFor(page.name, covers)
                        SheetHeader(
                            art = { CollectionCovers(members, corner = 14.dp, modifier = Modifier.size(76.dp), coverPath = coverPath) },
                            title = page.name,
                            subtitle = bookCount(members.size)
                        )
                        SettingsGroup(null) {
                            GroupRow(
                                icon = Icons.Filled.Edit,
                                color = Badge.Blue,
                                label = tr("Rename"),
                                onClick = { onMenu(LibraryMenu.Rename(page.name)) },
                                trailing = { Chevron() }
                            )
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Filled.Image,
                                color = Badge.Purple,
                                label = tr("Choose cover"),
                                onClick = {
                                    coverFor = page.name
                                    close()
                                    pickCover.launch(
                                        androidx.activity.result.PickVisualMediaRequest(
                                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                }
                            )
                            if (coverPath.isNotBlank()) {
                                GroupDivider()
                                GroupRow(
                                    icon = Icons.Filled.HideImage,
                                    color = Badge.Gray,
                                    label = tr("Remove cover"),
                                    onClick = {
                                        close()
                                        art.remove(page.name)
                                    }
                                )
                            }
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Filled.FolderOff,
                                color = Badge.Orange,
                                label = tr("Ungroup"),
                                onClick = {
                                    close()
                                    haptics.play(Haptic.ToggleOff)
                                    onUngrouped(page.name)
                                    art.remove(page.name)
                                    scope.launch {
                                        delay(120)
                                        store.renameCollection(page.name, "")
                                    }
                                    toast.show(text = tr("Ungrouped {0}", page.name), icon = Icons.Outlined.GridView)
                                }
                            )
                        }
                    }

                    is LibraryMenu.Rename -> NamePage(
                        title = tr("Rename collection"),
                        initial = page.name,
                        action = tr("Save"),
                        onBack = { onMenu(LibraryMenu.CollectionActions(page.name)) },
                        onDone = { typed ->
                            val to = resolveCollectionName(typed, names - page.name)
                            close()
                            if (to != page.name) {
                                store.renameCollection(page.name, to)
                                art.rename(page.name, to)
                                onRenamed(page.name, to)
                            }
                        }
                    )
                }
            }
        }
    }
}

/** The tick on the collection a book is in. */
@Composable
private fun MenuCheck() {
    Icon(
        Icons.Filled.Check,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp)
    )
}

/** A deeper page's title, with the way back beside it. */
@Composable
private fun PageTitle(text: String, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .offset(x = (-8).dp)
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = tr("Back"),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * A collection's name, typed: the field with [initial] selected (so typing
 * replaces a suggestion, or the old name), and the button. The keyboard comes
 * up once the page has slid in, not during the slide.
 */
@Composable
private fun NamePage(
    title: String,
    initial: String,
    action: String,
    onBack: () -> Unit,
    onDone: (String) -> Unit
) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(260)
        focus.requestWhenReady()
    }
    val ready = value.text.isNotBlank()
    val submit = { if (ready) onDone(value.text) }
    PageTitle(title, onBack)
    Column(Modifier.padding(top = 12.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = { if (it.text.length <= 40) value = it },
            singleLine = true,
            placeholder = {
                Text(
                    tr("Collection name"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                cursorColor = MaterialTheme.colorScheme.primary
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
        )
        Spacer(Modifier.height(16.dp))
        val accent = MaterialTheme.colorScheme.primary
        SheetPillButton(
            label = action,
            icon = null,
            fill = accent.copy(alpha = if (ready) 0.18f else 0.08f),
            ink = if (ready) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = submit
        )
    }
}
