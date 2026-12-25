package com.glassbook.app.ui

import dev.chrisbanes.haze.hazeSource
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.glassbook.app.ui.Icon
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
    val corner = if (small) 12.dp else 14.dp
    // Held, its pane lifts and the collection's tray grows out of it (1.4).
    val pane = rememberMenuAnchor()
    Column(
        modifier
            .fillMaxWidth()
            .holdForMenu(pane, onClick = onClick, onHold = onLongClick)
    ) {
        CollectionCovers(
            books = books,
            corner = corner,
            coverPath = coverPath,
            modifier = Modifier
                .menuAnchor(pane, corner)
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
            Artwork(url = path, sizeDp = 180.dp, corner = corner, fill = true)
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
                                    Artwork(url = book.coverPath, sizeDp = cell, corner = cell * 0.16f)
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
    onBack: () -> Unit,
    onOpenBook: (Book) -> Unit,
    onPlayBook: (Book) -> Unit,
    /** The collection's tray, growing out of the ⋯ at the top (1.4). */
    onCollectionActions: (MenuAnchor) -> Unit
) {
    val gridState = rememberLazyGridState()
    val haptics = rememberHaptics()
    val nowPlaying = LocalNowPlaying.current
    val morph = rememberGridMorph(gridSize)
    val small = morph.shown == GridSize.SMALL
    val collapse = rememberTitleCollapse({ gridState.firstVisibleItemIndex }, { gridState.firstVisibleItemScrollOffset })
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(MaterialTheme.colorScheme.background)
    val pageHaze = rememberPageHaze()
    OnTabAgain(gridState)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = morph.shown.cell()),
            state = gridState,
            modifier = Modifier
                .followTheme()
                .fillMaxSize()
                .hazeSource(pageHaze)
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
                    Spacer(Modifier.statusRoomPadding().height(PageTitleTop + 8.dp))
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
            hazeState = pageHaze,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )

        // The bar: back on the left, the collection's name arriving beside it
        // as the big title scrolls away, ⋯ on the right. Library's pills.
        BackBar(name, collapse, pageGlass, onBack) {
            val more = rememberMenuAnchor()
            BarButton(Icons.Filled.MoreHoriz, tr("Collection options"), modifier = Modifier.menuAnchor(more, 20.dp)) { onCollectionActions(more) }
        }
    }
}

// ------------------------------------------------------------- the menu

/**
 * Library's menus for collections (1.4). A collection's actions are a tray,
 * like every ⋯, growing out of the collection that was held or the ⋯ that
 * was tapped ([CollectionActions.from]). What needs typing (naming a new
 * collection, renaming one) is still a sheet. A book's own actions, moving
 * it included, are the book menu (BookMenu.kt).
 */
internal sealed interface LibraryMenu {
    /** How deep the page is, for which way it slides. */
    val depth: Int

    data class NewCollection(val book: Book) : LibraryMenu {
        override val depth: Int get() = 2
    }

    /** [from]: where the tray grows out of: the held tile, or the collection page's ⋯. */
    data class CollectionActions(val name: String, val from: MenuAnchor = PressedAnchor) : LibraryMenu {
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
    /** Collections' own covers. */
    art: CollectionArt
) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val covers by art.covers.collectAsStateWithLifecycle()
    // The photo picker outlives the tray (it closes as the picker opens), so
    // it's held here, with the collection it's for.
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
    val names = remember(books) { collectionNames(books) }
    val close = { onMenu(null) }

    /*
     * A collection's actions are a tray (1.4), growing out of what was held
     * or tapped. It's kept composed after it closes, so it can fold back
     * into where it came from rather than vanish.
     */
    val trayFor = menu as? LibraryMenu.CollectionActions
    var lastTray by remember { mutableStateOf<LibraryMenu.CollectionActions?>(null) }
    androidx.compose.runtime.SideEffect { if (trayFor != null) lastTray = trayFor }
    (trayFor ?: lastTray)?.let { t ->
        val members = books.filter { it.collection == t.name }
        val coverPath = art.urlFor(t.name, covers)
        GlassMenu(
            expanded = trayFor != null,
            onDismiss = close,
            anchor = t.from,
            content = MenuContent(
                header = MenuHeader(
                    title = t.name,
                    subtitle = bookCount(members.size),
                    artUrl = coverPath.ifBlank { members.firstOrNull()?.coverPath.orEmpty() }
                ),
                groups = listOf(
                    buildList {
                        add(MenuItem(tr("Rename"), Icons.Filled.Edit) { onMenu(LibraryMenu.Rename(t.name)) })
                        add(
                            MenuItem(tr("Choose cover"), Icons.Filled.Image) {
                                coverFor = t.name
                                pickCover.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            }
                        )
                        if (coverPath.isNotBlank()) {
                            add(MenuItem(tr("Remove cover"), Icons.Filled.HideImage) { art.remove(t.name) })
                        }
                    },
                    listOf(
                        MenuItem(tr("Ungroup"), Icons.Filled.FolderOff) {
                            haptics.play(Haptic.ToggleOff)
                            onUngrouped(t.name)
                            art.remove(t.name)
                            scope.launch {
                                delay(120)
                                store.renameCollection(t.name, "")
                            }
                            toast.show(text = tr("Ungrouped {0}", t.name), icon = Icons.Outlined.GridView)
                        }
                    )
                )
            )
        )
    }

    // What needs typing is a panel at the top of the screen, clear of the keyboard.
    when (val page = menu) {
        is LibraryMenu.NewCollection -> NamePanel(
            title = tr("New collection"),
            subtitle = page.book.title,
            artUrl = page.book.coverPath.orEmpty(),
            initial = suggestCollectionName(page.book),
            action = tr("Create"),
            onDismiss = close,
            onDone = { typed ->
                val name = resolveCollectionName(typed, names)
                haptics.play(Haptic.Tap)
                // Just after the panel has gone, so the grid's reflow is seen
                // rather than finished behind it.
                scope.launch {
                    delay(120)
                    store.moveToCollection(page.book.id, name)
                }
                toast.show(text = tr("Moved to {0}", name), artUrl = page.book.coverPath.orEmpty(), icon = Icons.Outlined.Folder)
            }
        )

        is LibraryMenu.Rename -> NamePanel(
            title = tr("Rename collection"),
            subtitle = page.name,
            artUrl = art.urlFor(page.name, covers).ifBlank { books.firstOrNull { it.collection == page.name }?.coverPath.orEmpty() },
            initial = page.name,
            action = tr("Save"),
            onDismiss = close,
            onDone = { typed ->
                val to = resolveCollectionName(typed, names - page.name)
                if (to != page.name) {
                    store.renameCollection(page.name, to)
                    art.rename(page.name, to)
                    onRenamed(page.name, to)
                }
            }
        )

        else -> Unit
    }
}

/**
 * A collection's name, typed: the field with [initial] selected (so typing
 * replaces a suggestion, or the old name), and the button. The keyboard comes
 * up once the panel has grown, not while it does.
 */
@Composable
private fun NamePanel(
    title: String,
    subtitle: String,
    artUrl: String,
    initial: String,
    action: String,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit
) = SheetPanel(onDismiss = onDismiss, title = title, subtitle = subtitle, artUrl = artUrl, typing = true) { c, close ->
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(260)
        focus.requestWhenReady()
    }
    val ready = value.text.isNotBlank()
    val submit = {
        if (ready) {
            onDone(value.text)
            close()
        }
    }
    PanelField(
        value = value,
        onChange = { if (it.text.length <= 40) value = it },
        hint = tr("Collection name"),
        c = c,
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        actions = KeyboardActions(onDone = { submit() }),
        focus = focus
    )
    Spacer(Modifier.height(10.dp))
    PanelButton(action, c, fill = c.accent, enabled = ready, onClick = submit)
    Spacer(Modifier.height(4.dp))
}
