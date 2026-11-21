package com.glassbook.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LibraryAddCheck
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.Audnexus
import com.glassbook.app.data.Book
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.data.Bookmark
import com.glassbook.app.data.Importer
import com.glassbook.app.data.MetadataReader
import com.glassbook.app.data.chapterAt
import com.glassbook.app.data.sortedBy
import com.glassbook.app.player.SamplePlayer
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.glassbook.app.ui.liquid.liquidBackdrop
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.height

private enum class Tab { LISTEN_NOW, LIBRARY, DISCOVER, SEARCH, SETTINGS }

/**
 * A page pushed over a tab: one of your books, or a book from the store.
 * [flight] is the key of the cover that was tapped to open it, if one was:
 * the page's own cover lands there, and going back sends it home.
 */
private sealed interface Page {
    val key: String
    val flight: String?

    data class Local(val bookId: String, override val flight: String?) : Page {
        override val key = "book:$bookId"
    }

    data class Store(val book: CatalogBook, override val flight: String?) : Page {
        override val key = "store:${book.key}"
    }

    /** Want to Listen, opened from the bookmark beside Discover's refresh. */
    data object WantList : Page {
        override val key = "want-list"
        override val flight: String? = null
    }

    /** A collection of your books (1.0), opened from Library. */
    data class Collection(val name: String) : Page {
        override val key = "collection:$name"
        override val flight: String? = null
    }
}

/**
 * Where the content area is. [tab] orders the horizontal slide between tabs;
 * [depth] tells a push (into a book) from a pop (back out).
 */
private sealed interface Dest {
    val tab: Int
    val depth: Int
    val key: String

    data object ListenNow : Dest { override val tab = 0; override val depth = 0; override val key = "listen" }
    data object Library : Dest { override val tab = 1; override val depth = 0; override val key = "library" }
    data object Discover : Dest { override val tab = 2; override val depth = 0; override val key = "discover" }
    data object Search : Dest { override val tab = 3; override val depth = 0; override val key = "search" }
    data object Settings : Dest { override val tab = 4; override val depth = 0; override val key = "settings" }

    /** A page [depth] deep in [tab]'s stack. Store pages open from store pages, so the stack can be deep. */
    data class Pushed(val page: Page, override val tab: Int, override val depth: Int) : Dest {
        override val key = "${page.key}@$tab#$depth"
    }
}

/** Nearly critically damped: pages arrive firmly, rather than bouncing like the tab pill. */
private fun <T> pageSpring() = spring<T>(dampingRatio = 0.92f, stiffness = 380f)

/**
 * The app: five tabs, a stack of pages over each (your books, and store books
 * that open more store books), the mini player that becomes a bubble beside
 * the tab bar, and the full player over everything.
 *
 * Plain state rather than navigation-compose: five tabs and their stacks
 * don't need a navigation library and a second source of truth about what's
 * on screen.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun GlassBookRoot(
    app: GlassBookApp,
    opened: Boolean,
    openPlayer: Int = 0,
    /** A launcher shortcut to act on (1.3; see Shortcuts). */
    shortcut: String? = null,
    onShortcutHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val library = app.library
    val settings = app.settings
    val player = app.player

    val allBooks by library.books.collectAsStateWithLifecycle()
    val loaded by library.loaded.collectAsStateWithLifecycle()
    val sort by settings.sort.collectAsStateWithLifecycle()
    val group by settings.group.collectAsStateWithLifecycle()
    val theme by settings.theme.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val shakeToRestart by settings.shakeToRestart.collectAsStateWithLifecycle()
    val skipSeconds by settings.skipSeconds.collectAsStateWithLifecycle()
    val skipSilence by settings.skipSilence.collectAsStateWithLifecycle()
    val voiceBoost by settings.voiceBoost.collectAsStateWithLifecycle()
    val folders by settings.watchedFolders.collectAsStateWithLifecycle()
    val gridSize by settings.gridSize.collectAsStateWithLifecycle()
    val collectionCovers by app.collectionArt.covers.collectAsStateWithLifecycle()
    val books = remember(allBooks, sort) { allBooks.sortedBy(sort) }

    val currentBook by player.currentBook.collectAsStateWithLifecycle()
    val isPlayingState = player.isPlaying.collectAsStateWithLifecycle()
    val isPlaying by isPlayingState
    val currentIdState = player.currentBookId.collectAsStateWithLifecycle()
    // For the play buttons on cards and covers: pause on the book that's playing.
    val nowPlaying = remember { NowPlaying(currentIdState, isPlayingState) }
    val buffering by player.buffering.collectAsStateWithLifecycle()
    val durationMs by player.durationMs.collectAsStateWithLifecycle()
    val speed by player.speed.collectAsStateWithLifecycle()
    // Position is deliberately not read here. It ticks four times a second
    // while playing; read at this level it would rebuild every page at that
    // rhythm. It's handed down as a State and read only where it's drawn.
    val position = player.positionMs.collectAsStateWithLifecycle()

    val updater = app.updates
    val updateBanner by updater.banner.collectAsStateWithLifecycle()
    var updateSheetOpen by remember { mutableStateOf(false) }
    // A quiet check once the opening animation has started to leave, at most twice a day.
    LaunchedEffect(opened) { if (opened) updater.checkIfDue() }

    var tab by remember { mutableStateOf(Tab.LISTEN_NOW) }
    val stacks = remember { mutableStateMapOf<Tab, List<Page>>() }
    val discover = remember { DiscoverModel() }
    val wanted by app.wishlist.books.collectAsStateWithLifecycle()
    val hidden by app.wishlist.hidden.collectAsStateWithLifecycle()
    var bookMenu by remember { mutableStateOf<CatalogBook?>(null) }
    // Library's long-press menu and the removal it can lead to.
    var libraryMenu by remember { mutableStateOf<LibraryMenu?>(null) }
    var pendingRemoval by remember { mutableStateOf<Book?>(null) }
    // Holding a book on Listen Now (1.1).
    var listenMenu by remember { mutableStateOf<Book?>(null) }
    var historyOpen by remember { mutableStateOf(false) }
    var goalOpen by remember { mutableStateOf(false) }
    val dailyGoal by settings.dailyGoal.collectAsStateWithLifecycle()
    val wantedKeys = remember(wanted) { wanted.map { it.key }.toSet() }
    val libraryIndex = remember(allBooks) { LibraryIndex(allBooks) }
    val pageState = rememberSaveableStateHolder()
    var playerOpen by remember { mutableStateOf(false) }

    var addSourceOpen by remember { mutableStateOf(false) }
    var bookmarksFor by remember { mutableStateOf<String?>(null) }
    var matchFor by remember { mutableStateOf<String?>(null) }


    val toast = remember { ToastState() }
    val hazeState = remember { HazeState() }

    // The chrome takes the playing cover's hue, animated so a new book
    // re-tints the bar rather than snapping it.
    val (nowColors, _) = rememberArtworkPalette(currentBook?.coverPath)
    val chromeTint = animateColorAsState(nowColors.chromeBar, tween(600), label = "chromeBar")
    val chromeTintPale = animateColorAsState(nowColors.chromeBarPale, tween(600), label = "chromeBarPale")
    val adaptiveTabBar by settings.adaptiveTabBar.collectAsStateWithLifecycle()
    // Glass: the page, recorded for the chrome's glass to refract.
    val liquidLook = com.glassbook.app.ui.liquid.LocalLiquid.current
    val liquidBackdrop = remember { com.glassbook.app.ui.liquid.LiquidBackdrop() }
    liquidBackdrop.ground = MaterialTheme.colorScheme.background

    // ---------------------------------------------------------------- importing

    var importing by remember { mutableStateOf(false) }
    var importLabel by remember { mutableStateOf(tr("Reading tags")) }
    var pendingFiles by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var scanResults by remember { mutableStateOf<List<Importer.Candidate>>(emptyList()) }
    var refreshing by remember { mutableStateOf(false) }
    var foldersUpToDate by remember { mutableStateOf(false) }

    fun store(imported: MetadataReader.Imported?): Book? {
        if (imported == null) return null
        val path = imported.cover?.let { app.covers.save(imported.book.id, it) }
        val book = imported.book.copy(coverPath = path)
        library.add(book)
        // Its details from the catalog, by itself, when it's plainly the same book (1.2).
        app.matcher.enqueue(book.id)
        return book
    }

    fun announce(added: List<Book>) {
        when {
            added.size == 1 -> toast.show(tr("Added to library"), added[0].coverPath, Icons.Outlined.LibraryAddCheck)
            added.size > 1 -> toast.show(tr("{0} books added", added.size), added[0].coverPath, Icons.Outlined.LibraryAddCheck)
        }
    }

    suspend fun importSeparately(uris: List<Uri>): List<Book> =
        uris.mapIndexedNotNull { index, uri ->
            importLabel = if (uris.size > 1) "Importing ${index + 1} of ${uris.size}" else "Reading tags"
            store(Importer.importOne(context, uri))
        }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        uris.forEach { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        if (uris.size == 1) {
            scope.launch {
                importing = true
                announce(importSeparately(uris))
                importing = false
            }
        } else {
            pendingFiles = uris
        }
    }

    /** Folders found in a scan whose files aren't in the library yet. */
    fun newOnly(found: List<Importer.Candidate>): List<Importer.Candidate> {
        val known = allBooks.flatMap { book -> book.playbackSources().map { docKey(it.uri) } }.toSet()
        return found.filter { candidate -> candidate.uris.none { docKey(it.toString()) in known } }
    }

    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        // One persistable grant covers everything beneath the folder, for
        // good. Adding a 40-part book file by file would spend 40 of the
        // system's limited permission slots instead.
        runCatching { context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        settings.addWatchedFolder(treeUri.toString())
        scope.launch {
            importing = true
            importLabel = "Scanning folder"
            scanResults = newOnly(Importer.scanTree(context, treeUri))
            importing = false
            if (scanResults.isEmpty()) toast.show(tr("Nothing new in that folder"))
        }
    }

    /** Add books > Check for new books: look through the watched folders for books that arrived since. */
    fun rescanFolders() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            foldersUpToDate = false
            val found = folders.flatMap { folder ->
                runCatching { Importer.scanTree(context, Uri.parse(folder)) }.getOrDefault(emptyList())
            }
            refreshing = false
            val fresh = newOnly(found)
            if (fresh.isEmpty()) {
                foldersUpToDate = true
            } else {
                addSourceOpen = false
                scanResults = fresh
            }
        }
    }

    // ---------------------------------------------------------------- playing

    fun openPlayer() { playerOpen = true }
    // From the widget or the notification: the player, once there's a book in it.
    val playerBook by player.currentBook.collectAsStateWithLifecycle()
    LaunchedEffect(openPlayer, playerBook != null) {
        if (openPlayer > 0 && playerBook != null) openPlayer()
    }

    fun playBook(book: Book) {
        player.play(book)
        openPlayer()
    }


    /*
     * The play buttons on cards and covers (1.1). On the book that's loaded
     * they play and pause where you are, the way the mini player's does, and
     * show which; on any other book, play starts it and opens the player, as
     * before.
     */
    fun playOrPause(book: Book) {
        if (book.id == currentBook?.id) player.togglePlayPause() else playBook(book)
    }

    fun addBookmark() {
        val book = currentBook ?: return
        val at = position.value
        val chapter = book.chapters.chapterAt(at)?.takeIf { book.hasChapters }
        library.addBookmark(
            book.id,
            Bookmark(id = UUID.randomUUID().toString(), positionMs = at, label = chapter?.title ?: clock(at))
        )
        toast.show(tr("Bookmark added"), book.coverPath, Icons.Filled.Bookmark)
    }

    // ---------------------------------------------------------------- chrome

    /*
     * The mini player gets out of the way while you scroll, as Cider's does:
     * scrolling down collapses it to a bubble beside the tab bar, scrolling
     * up brings the card back. It takes about 48dp of travel in one direction,
     * not every twitch, and changing direction starts the count over. Read
     * from the nested-scroll stream, so every page gets it without knowing.
     * It stays as it is across tabs.
     */
    var chromeCollapsed by remember { mutableStateOf(false) }
    val collapseThreshold = with(LocalDensity.current) { 48.dp.toPx() }
    val collapseOnScroll = remember(collapseThreshold) {
        object : NestedScrollConnection {
            var travel = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if ((dy < 0f && travel > 0f) || (dy > 0f && travel < 0f)) travel = 0f
                travel += dy
                if (travel < -collapseThreshold) {
                    chromeCollapsed = true
                    travel = 0f
                } else if (travel > collapseThreshold) {
                    chromeCollapsed = false
                    travel = 0f
                }
                return Offset.Zero
            }
        }
    }
    val collapsed = chromeCollapsed && currentBook != null
    // Critically damped: it must never overshoot. An underdamped spring dipped
    // below 0 on the way back, the bubble slot read that as a negative width,
    // and Compose crashed on it.
    val collapseAnim = animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f),
        label = "chromeCollapse"
    )
    var barBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // Glass: on the same scroll the mini player becomes a bubble beside the
    // bar, which narrows for it (only while something's playing).
    val liquidMinimize = animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f),
        label = "liquidMinimize"
    )
    // Wide (1.2): a phone on its side, an unfolded foldable, a tablet. The
    // tabs and what's playing move to a rail on the left (SideRail), and the
    // pages start after it with nothing floating over their foot.
    val wide = isWideLayout()
    val railStart = if (wide) {
        RailWidth + WindowInsets.displayCutout.union(WindowInsets.navigationBars).only(WindowInsetsSides.Start)
            .asPaddingValues().calculateStartPadding(LayoutDirection.Ltr)
    } else {
        0.dp
    }
    val pageEnd = if (wide) {
        WindowInsets.displayCutout.union(WindowInsets.navigationBars).only(WindowInsetsSides.End)
            .asPaddingValues().calculateEndPadding(LayoutDirection.Ltr)
    } else {
        0.dp
    }
    val bottomInset = if (wide) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp
    } else {
        glassBottomInset(miniPlayerVisible = currentBook != null)
    }

    // Samples are for browsing: they stop when you leave the store's tabs or open the player.
    LaunchedEffect(tab, playerOpen) {
        if (playerOpen || (tab != Tab.DISCOVER && tab != Tab.SEARCH)) SamplePlayer.stop()
    }

    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val stack = stacks[tab].orEmpty()
    val dest: Dest = stack.lastOrNull()?.let { Dest.Pushed(it, tab.ordinal, stack.size) } ?: when (tab) {
        Tab.LISTEN_NOW -> Dest.ListenNow
        Tab.LIBRARY -> Dest.Library
        Tab.DISCOVER -> Dest.Discover
        Tab.SEARCH -> Dest.Search
        Tab.SETTINGS -> Dest.Settings
    }
    // A Transition rather than a bare AnimatedContent, so the chrome can ask
    // whether a page change is running (see the bottom chrome below).
    val pageTransition = updateTransition(dest, label = "page")

    /*
     * The mini player contrasts with the page under it, as Cider's does: dark
     * over a light page, pale over a dark one. A book's page (in the library
     * or the store) has its own ground from its cover, every other page the
     * app's. [chromeMix] crossfades between the two versions when the page
     * changes. The tab bar stays dark unless Adaptive tab bar is on (Settings >
     * Appearance); then it moves with the card.
     */
    val pageArt = when (val page = (dest as? Dest.Pushed)?.page) {
        is Page.Local -> allBooks.firstOrNull { it.id == page.bookId }?.coverPath
        is Page.Store -> page.book.coverUrl
        else -> null
    }
    val (pageColors, _) = rememberArtworkPalette(pageArt)
    val pageGround = if (pageArt != null) pageColors.background else MaterialTheme.colorScheme.background
    val chromeMix = animateFloatAsState(
        targetValue = if (pageGround.luminance() < 0.4f) 1f else 0f,
        animationSpec = tween(450),
        label = "chromeMix"
    )
    // Read as a yes or no, so the crossfade above doesn't recompose the app.
    val liquidPageDark by remember { derivedStateOf { chromeMix.value > 0.5f } }
    // Handed to the system with the process, so a hang report can say where it was.
    val screenName = when {
        !opened -> "launch"
        playerOpen -> "player"
        dest is Dest.Pushed && dest.page is Page.Store -> "store"
        dest is Dest.Pushed && dest.page is Page.WantList -> "want-list"
        dest is Dest.Pushed && dest.page is Page.Collection -> "collection"
        dest is Dest.Pushed -> "book"
        else -> dest.key
    }
    LaunchedEffect(screenName) { com.glassbook.app.data.CrashLog.noteState(context, screenName) }

    fun push(page: Page) {
        val current = stacks[tab].orEmpty()
        if (current.lastOrNull()?.key == page.key) return
        stacks[tab] = current + page
    }

    fun pop(from: Tab = tab) {
        val current = stacks[from].orEmpty()
        if (current.isEmpty()) return
        val left = current.dropLast(1)
        // The popped page's remembered scroll and such go with it.
        pageState.removeState(Dest.Pushed(current.last(), from.ordinal, current.size).key)
        if (left.isEmpty()) stacks.remove(from) else stacks[from] = left
    }

    fun clearStack(which: Tab) {
        stacks[which].orEmpty().forEachIndexed { index, page ->
            pageState.removeState(Dest.Pushed(page, which.ordinal, index + 1).key)
        }
        stacks.remove(which)
    }

    /** The tapped tile's flight key, if the tile that set it was this book's. */
    fun flightFor(coverId: String): String? =
        CoverFlight.key?.takeIf { it.startsWith("cover:$coverId@") }
            .also { CoverFlight.key = null }

    fun openBook(book: Book) = push(Page.Local(book.id, flightFor(book.id)))
    fun openStore(item: CatalogBook) = push(Page.Store(item, flightFor("store:${item.key}")))

    // Launcher shortcuts (1.3): play where you left off, or a page.
    LaunchedEffect(shortcut) {
        val action = shortcut ?: return@LaunchedEffect
        when (action) {
            com.glassbook.app.Shortcuts.RESUME -> {
                // From a cold start the book appears once the library has
                // loaded; with nothing to resume, the app just opens.
                app.library.awaitLoaded()
                val book = player.currentBook.value
                    ?: app.library.books.value.filter { it.inProgress }.maxByOrNull { it.lastPlayedAt }
                if (book != null) {
                    if (!player.isPlaying.value) player.play(book)
                    openPlayer()
                }
            }
            com.glassbook.app.Shortcuts.WANT -> {
                playerOpen = false
                tab = Tab.DISCOVER
                clearStack(Tab.DISCOVER)
                push(Page.WantList)
            }
            com.glassbook.app.Shortcuts.SEARCH -> {
                playerOpen = false
                tab = Tab.SEARCH
            }
            com.glassbook.app.Shortcuts.ADD -> {
                playerOpen = false
                tab = Tab.LIBRARY
                addSourceOpen = true
            }
        }
        onShortcutHandled()
    }

    fun toggleWant(item: CatalogBook) {
        val added = app.wishlist.toggle(item)
        toast.show(
            if (added) tr("Added to Want to Listen") else tr("Removed from Want to Listen"),
            item.coverUrl,
            if (added) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder
        )
    }

    fun notInterested(item: CatalogBook) {
        app.wishlist.hide(item)
        toast.show(tr("Hidden from Discover"), item.coverUrl, Icons.Filled.VisibilityOff)
    }

    fun openBookMenu(item: CatalogBook) {
        bookMenu = item
    }

    // What Discover starts from: the book playing, then the others you've
    // started, then the newest.
    val seeds = remember(allBooks, currentBook?.id) {
        val started = allBooks.filter { it.inProgress }.sortedByDescending { it.lastPlayedAt }
        val newest = allBooks.sortedByDescending { it.addedAt }
        (listOfNotNull(currentBook?.id?.let { id -> allBooks.firstOrNull { it.id == id } }) + started + newest)
            .distinctBy { it.id }
            .take(5)
    }

    CompositionLocalProvider(LocalToast provides toast, LocalNowPlaying provides nowPlaying) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize()
        ) {
            // One layout spanning every page and the player, so a cover can
            // leave one and land in another.
            SharedTransitionLayout {
                val sharedScope = this
                CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(start = railStart, end = pageEnd)
                                .nestedScroll(collapseOnScroll)
                                .hazeSource(hazeState)
                                .liquidBackdrop(if (liquidLook != null) liquidBackdrop else null)
                        ) {
                            /*
                             * Between tabs, a quarter-width slide in the
                             * direction of travel, so the page agrees with
                             * the pill. Into a book, a sixth-width push from
                             * the right with a crossfade, so the flying cover
                             * is the motion to watch; back is the reverse
                             * with the outgoing page on top.
                             *
                             * Everything inside renders from `d`, the
                             * destination that page was created for, never
                             * the live state: on the way back from a book the
                             * live selection is already gone while the
                             * outgoing page is still being drawn.
                             */
                            pageTransition.AnimatedContent(
                                contentKey = { it.key },
                                transitionSpec = {
                                    val from = initialState
                                    val to = targetState
                                    if (from.tab != to.tab) {
                                        val dir = if (to.tab > from.tab) 1 else -1
                                        (slideInHorizontally(pageSpring()) { w -> dir * w / 4 } + fadeIn(tween(220))) togetherWith
                                            (slideOutHorizontally(pageSpring()) { w -> -dir * w / 4 } + fadeOut(tween(140)))
                                    } else {
                                        val push = to.depth > from.depth
                                        (slideInHorizontally(pageSpring()) { w -> if (push) w / 6 else -w / 6 } +
                                            fadeIn(tween(260, delayMillis = 60))) togetherWith
                                            (slideOutHorizontally(pageSpring()) { w -> if (push) -w / 6 else w / 6 } +
                                                fadeOut(tween(180)))
                                    }.apply {
                                        targetContentZIndex = if (to.depth >= from.depth) 1f else -1f
                                    }
                                }
                            ) { d ->
                                CompositionLocalProvider(
                                    LocalNavScope provides this,
                                    LocalTabKey provides d.tab,
                                    LocalPageDepth provides d.depth,
                                    LocalPageFlight provides (d as? Dest.Pushed)?.page?.flight
                                ) {
                                    pageState.SaveableStateProvider(d.key) {
                                        when (d) {
                                            Dest.ListenNow -> {
                                                // Collected here, so a playing book's
                                                // five-second samples redo Listen Now
                                                // only, and only while it's showing.
                                                val days by app.stats.days.collectAsStateWithLifecycle()
                                                val goal = remember(days, dailyGoal) { app.stats.goal(dailyGoal, days) }
                                                HomeScreen(
                                                    books = allBooks,
                                                    loaded = loaded,
                                                    bottomInset = bottomInset,
                                                    onAddBook = { addSourceOpen = true },
                                                    onOpenHistory = { historyOpen = true },
                                                    onOpenBook = ::openBook,
                                                    onPlayBook = ::playOrPause,
                                                    onBookMenu = { listenMenu = it },
                                                    goal = goal,
                                                    onOpenGoal = { goalOpen = true },
                                                    wanted = wanted,
                                                    onOpenStore = ::openStore,
                                                    onStoreMenu = ::openBookMenu,
                                                    onOpenWantList = { push(Page.WantList) },
                                                    onOpenLibrary = { tab = Tab.LIBRARY },
                                                    hazeState = hazeState
                                                )
                                            }
                                            Dest.Library -> LibraryScreen(
                                                books = books,
                                                loaded = loaded,
                                                importing = importing,
                                                importLabel = importLabel,
                                                groupMode = group,
                                                onGroupChange = settings::setGroup,
                                                bottomInset = bottomInset,
                                                onAddBook = { addSourceOpen = true },
                                                onSearch = {
                                                    tab = Tab.SEARCH
                                                },
                                                onOpenBook = ::openBook,
                                                onPlayBook = ::playOrPause,
                                                onMenu = { libraryMenu = it },
                                                onOpenCollection = { push(Page.Collection(it)) },
                                                collectionCover = { app.collectionArt.urlFor(it, collectionCovers) },
                                                gridSize = gridSize,
                                                onGridSize = settings::setGridSize,
                                                hazeState = hazeState
                                            )
                                            Dest.Discover -> DiscoverScreen(
                                                model = discover,
                                                seeds = seeds,
                                                library = libraryIndex,
                                                wanted = wanted,
                                                hidden = hidden,
                                                onToggleWant = ::toggleWant,
                                                onBookMenu = ::openBookMenu,
                                                onOpenWantList = { push(Page.WantList) },
                                                bottomInset = bottomInset,
                                                onOpenStore = ::openStore,
                                                hazeState = hazeState
                                            )
                                            Dest.Search -> SearchScreen(
                                                books = books,
                                                library = libraryIndex,
                                                bottomInset = bottomInset,
                                                onOpenBook = ::openBook,
                                                onOpenStore = ::openStore,
                                                hazeState = hazeState
                                            )
                                            Dest.Settings -> SettingsScreen(
                                                settings = settings,
                                                sort = sort,
                                                onSortChange = settings::setSort,
                                                hiddenCount = hidden.size,
                                                onUnhideAll = app.wishlist::unhideAll,
                                                folders = folders,
                                                onAddFolder = { treePicker.launch(null) },
                                                onRemoveFolder = { folder ->
                                                    settings.removeWatchedFolder(folder)
                                                    // The grant goes too, unless a book still plays from under it.
                                                    val stillUsed = allBooks.any { book -> book.playbackSources().any { it.uri.startsWith(folder) } }
                                                    if (!stillUsed) {
                                                        runCatching {
                                                            context.contentResolver.releasePersistableUriPermission(Uri.parse(folder), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                    }
                                                },
                                                appVersion = updater.currentVersion,
                                                onCheckUpdates = {
                                                    if (updater.state.value !is com.glassbook.app.update.UpdateState.Available) updater.check(manual = true)
                                                    updateSheetOpen = true
                                                },
                                                bottomInset = bottomInset,
                                                hazeState = hazeState
                                            )
                                            is Dest.Pushed -> when (val page = d.page) {
                                                is Page.Store -> StoreBookScreen(
                                                    initial = page.book,
                                                    library = libraryIndex,
                                                    exclude = stacks[Tab.entries[d.tab]].orEmpty()
                                                        .filterIsInstance<Page.Store>()
                                                        .map { it.book.key }
                                                        .toSet(),
                                                    wantedKeys = wantedKeys,
                                                    onToggleWant = ::toggleWant,
                                                    hidden = hidden,
                                                    onBookMenu = ::openBookMenu,
                                                    bottomInset = bottomInset,
                                                    onOpenStore = ::openStore,
                                                    onOpenLibraryBook = ::openBook,
                                                    onBack = { pop(Tab.entries[d.tab]) },
                                                    hazeState = hazeState
                                                )
                                                Page.WantList -> WantToListenScreen(
                                                    books = wanted,
                                                    library = libraryIndex,
                                                    bottomInset = bottomInset,
                                                    onOpenStore = ::openStore,
                                                    onBookMenu = ::openBookMenu,
                                                    onBack = { pop(Tab.entries[d.tab]) },
                                                    hazeState = hazeState
                                                )
                                                is Page.Collection -> {
                                                    val members = remember(books, page.name) { books.filter { it.collection == page.name } }
                                                    CollectionScreen(
                                                        name = page.name,
                                                        books = members,
                                                        gridSize = gridSize,
                                                        onGridSize = settings::setGridSize,
                                                        bottomInset = bottomInset,
                                                        hazeState = hazeState,
                                                        onBack = { pop(Tab.entries[d.tab]) },
                                                        onOpenBook = ::openBook,
                                                        onPlayBook = ::playOrPause,
                                                        onBookActions = { libraryMenu = LibraryMenu.BookActions(it) },
                                                        onCollectionActions = { libraryMenu = LibraryMenu.CollectionActions(page.name) }
                                                    )
                                                    // Emptied (its last book moved out or removed): back to Library.
                                                    LaunchedEffect(members.isEmpty()) {
                                                        if (members.isEmpty() && loaded) pop(Tab.entries[d.tab])
                                                    }
                                                }
                                                is Page.Local -> allBooks.firstOrNull { it.id == page.bookId }?.let { shown ->
                                                    BookScreen(
                                                        book = shown,
                                                        isCurrent = shown.id == currentBook?.id,
                                                        position = { position.value },
                                                        bottomInset = bottomInset,
                                                        onPlay = { playBook(shown) },
                                                        onPlayChapter = { chapter ->
                                                            player.playFrom(shown, chapter.startMs)
                                                            openPlayer()
                                                        },
                                                        onMatchOnline = { matchFor = shown.id },
                                                        onOpenBookmarks = { bookmarksFor = shown.id },
                                                        onBack = { pop(Tab.entries[d.tab]) },
                                                        hazeState = hazeState
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        /*
                         * The one blur behind the bottom chrome; the chrome
                         * itself is opaque. It reaches exactly as high as the
                         * chrome does: the bar, and the mini player card only
                         * while it's a card. In 0.6 it kept the card's height
                         * while the card was down to the bubble, so a band of
                         * blur sat over the page above the bar with nothing in
                         * front of it. Its height follows the collapse in
                         * layout, without recomposing.
                         */
                        if (wide) {
                            SideRail(
                                tabs = glassBookTabs(),
                                selectedIndex = tab.ordinal,
                                onTabSelected = { index ->
                                    val chosen = Tab.entries[index]
                                    if (chosen == tab) clearStack(chosen)
                                    tab = chosen
                                },
                                tint = {
                                    if (adaptiveTabBar) lerp(chromeTint.value, chromeTintPale.value, chromeMix.value)
                                    else chromeTint.value
                                },
                                content = {
                                    if (adaptiveTabBar) lerp(BarContentLight, ChromeInk, chromeMix.value)
                                    else BarContentLight
                                },
                                book = currentBook,
                                isPlaying = isPlaying,
                                position = position,
                                durationMs = durationMs,
                                onPlayPause = player::togglePlayPause,
                                onOpenPlayer = ::openPlayer,
                                nowPlaying = { rail ->
                                    AnimatedVisibility(
                                        visible = !playerOpen,
                                        enter = fadeIn(tween(180)),
                                        exit = fadeOut(tween(140))
                                    ) {
                                        CompositionLocalProvider(LocalPlayerScope provides this) { rail() }
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .then(
                                        with(sharedScope) {
                                            Modifier.renderInSharedTransitionScopeOverlay(
                                                renderInOverlay = { pageTransition.isRunning && !playerOpen },
                                                zIndexInOverlay = 1f
                                            )
                                        }
                                    )
                            )
                        } else if (liquidLook != null) {
                            // Adaptive tab bar, in Glass: the glass takes the
                            // page under it (a book's dark cover color turns it
                            // dark) rather than the app's light or dark.
                            val liquidBarDark = if (adaptiveTabBar) liquidPageDark else liquidLook.dark
                            LiquidChromeHost(
                                hazeState = hazeState,
                                backdrop = liquidBackdrop,
                                navInset = navInset,
                                hasAccessory = currentBook != null,
                                minimize = liquidMinimize,
                                minimized = collapsed,
                                dark = liquidBarDark,
                                selected = tab.ordinal,
                                onSelect = { index ->
                                    val chosen = Tab.entries[index]
                                    // Tapping the tab you're on goes back to its top page.
                                    if (chosen == tab) clearStack(chosen)
                                    tab = chosen
                                },
                                accessory = {
                                    currentBook?.let { book ->
                                        AnimatedVisibility(
                                            visible = !playerOpen,
                                            enter = fadeIn(tween(180)),
                                            exit = fadeOut(tween(140))
                                        ) {
                                            CompositionLocalProvider(LocalPlayerScope provides this) {
                                                WithPosition(position) { positionMs ->
                                                    val chapter = book.chapters.chapterAt(positionMs)?.takeIf { book.hasChapters }
                                                    val start = chapter?.startMs ?: 0L
                                                    val end = chapter?.let { book.endOf(it) } ?: durationMs
                                                    com.glassbook.app.ui.liquid.LiquidAccessory(
                                                        title = book.title,
                                                        subtitle = chapter?.title ?: book.author,
                                                        art = book.coverPath,
                                                        isPlaying = isPlaying,
                                                        positionMs = positionMs - start,
                                                        durationMs = end - start,
                                                        skipSeconds = skipSeconds,
                                                        minimize = liquidMinimize,
                                                        dark = liquidBarDark,
                                                        onPlayPause = player::togglePlayPause,
                                                        onSkipForward = { player.skip(true) },
                                                        onOpen = ::openPlayer
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        } else {
                        val miniVisible = currentBook != null
                        BottomGlassFade(
                            hazeState = hazeState,
                            pageColor = MaterialTheme.colorScheme.background,
                            height = {
                                val card = if (miniVisible) MiniPlayerHeight * (1f - collapseAnim.value.coerceIn(0f, 1f)) else 0.dp
                                navInset + TabBarStripHeight + card
                            },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )

                        /*
                         * The chrome is drawn above flying covers while a page
                         * changes, so a cover coming home to a tile half under
                         * the bar goes under it rather than across it. Only for
                         * page changes: during the player's own transition the
                         * chrome stays where it is, under the player.
                         */
                        Column(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .widthIn(max = ChromeMaxWidth)
                                .fillMaxWidth()
                                .then(
                                    with(sharedScope) {
                                        Modifier.renderInSharedTransitionScopeOverlay(
                                            renderInOverlay = { pageTransition.isRunning && !playerOpen },
                                            zIndexInOverlay = 1f
                                        )
                                    }
                                )
                        ) {
                            currentBook?.let { book ->
                                // Fades only for the player opening and closing;
                                // the collapse is its own morph.
                                AnimatedVisibility(
                                    visible = !playerOpen,
                                    enter = fadeIn(tween(180)),
                                    exit = fadeOut(tween(140))
                                ) {
                                    CompositionLocalProvider(LocalPlayerScope provides this) {
                                        WithPosition(position) { positionMs ->
                                            MiniPlayer(
                                                book = book,
                                                isPlaying = isPlaying,
                                                positionMs = positionMs,
                                                durationMs = durationMs,
                                                collapse = collapseAnim,
                                                collapsed = collapsed,
                                                pale = chromeMix,
                                                barBounds = { barBounds },
                                                onPlayPause = player::togglePlayPause,
                                                onOpen = ::openPlayer,
                                                // The card takes every touch that lands on it, gaps
                                                // included, so nothing behind it opens by accident.
                                                // Down to the bubble it takes none: the page is
                                                // there to be touched.
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(if (!collapsed) Modifier.pointerInput(Unit) {} else Modifier)
                                            )
                                        }
                                    }
                                }
                            }

                            // The bar's whole strip, gutters and the gesture area
                            // below it included, belongs to the bar. In 0.6 a tap
                            // beside or under the pill went through to whatever
                            // tile was behind it.
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .pointerInput(Unit) {}
                                    .navigationBarsPadding(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassTabBar(
                                    compact = collapsed,
                                    modifier = Modifier
                                        .weight(1f)
                                        .onGloballyPositioned { coordinates ->
                                            val bounds = coordinates.boundsInRoot()
                                            // Left too: rotating or resizing a tablet window
                                            // moves the bar sideways. (Never width: the bar
                                            // animates its width while collapsing, and must
                                            // not write state per frame.)
                                            if (bounds.top != barBounds?.top || bounds.height != barBounds?.height || bounds.left != barBounds?.left) {
                                                barBounds = bounds
                                            }
                                        },
                                    tabs = glassBookTabs(),
                                    selectedIndex = tab.ordinal,
                                    // Dark, as Cider's. With Adaptive tab bar on
                                    // (Settings > Appearance) it follows the mini
                                    // player to its pale version over a dark page.
                                    tint = {
                                        if (adaptiveTabBar) lerp(chromeTint.value, chromeTintPale.value, chromeMix.value)
                                        else chromeTint.value
                                    },
                                    content = {
                                        if (adaptiveTabBar) lerp(BarContentLight, ChromeInk, chromeMix.value)
                                        else BarContentLight
                                    },
                                    hazeState = hazeState,
                                    onTabSelected = { index ->
                                        val chosen = Tab.entries[index]
                                        // Tapping the tab you're on goes back to its top page.
                                        if (chosen == tab) clearStack(chosen)
                                        tab = chosen
                                    }
                                )

                                // The room the bar gives up for the bubble: its
                                // width follows the collapse in layout, so the bar
                                // narrows with it and nothing recomposes. The
                                // bubble itself is drawn by MiniPlayer; this is
                                // what you tap.
                                if (currentBook != null) {
                                    val density = LocalDensity.current
                                    val slotWidth = with(density) { (58.dp + GlassGutter).toPx() }
                                    val slotHeight = with(density) { 58.dp.roundToPx() }
                                    Box(
                                        Modifier
                                            .layout { measurable, _ ->
                                                val w = (slotWidth * collapseAnim.value.coerceIn(0f, 1f)).roundToInt().coerceAtLeast(0)
                                                val placeable = measurable.measure(Constraints.fixed(w, slotHeight))
                                                layout(w, slotHeight) { placeable.place(0, 0) }
                                            }
                                            .then(
                                                if (collapsed && !playerOpen) {
                                                    Modifier.clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null
                                                    ) { openPlayer() }
                                                } else Modifier
                                            )
                                    )
                                }
                            }
                        }
                        }

                        // At the top, clear of the mini player.
                        ToastHost(
                            state = toast,
                            backdrop = if (liquidLook != null) liquidBackdrop else null,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 10.dp)
                        )

                        UpdateBanner(
                            release = updateBanner,
                            visible = !playerOpen && !updateSheetOpen,
                            onOpen = { updateSheetOpen = true },
                            onDismiss = { updater.dismissBanner() },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 10.dp)
                        )
                    }

                    /*
                     * The player fades in behind a cover that flies: the mini
                     * player's cover and the full player's share a key, so it
                     * grows out of the card (or the bubble) into place and
                     * shrinks back on the way out. The fade is quick so the
                     * flight is what you watch.
                     */
                    AnimatedVisibility(
                        visible = playerOpen && currentBook != null,
                        enter = fadeIn(tween(240)),
                        exit = fadeOut(tween(200))
                    ) {
                        CompositionLocalProvider(LocalPlayerScope provides this) {
                            currentBook?.let { live ->
                                // The saved place is rewritten every five seconds
                                // while a book plays, and the player never reads
                                // it (it draws the live position), so a book that
                                // differs only there is the same book to it. 1.0
                                // rebuilt the whole open player each time.
                                val book = remember(live.copy(positionMs = 0L, lastPlayedAt = 0L, shelvedAt = 0L)) { live }
                                PlayerScreen(
                                    book = book,
                                    isPlaying = isPlaying,
                                    buffering = buffering,
                                    position = position,
                                    durationMs = durationMs.takeIf { it > 0 } ?: book.durationMs,
                                    speed = speed,
                                    skipSeconds = skipSeconds,
                                    shakeToRestart = shakeToRestart,
                                    skipSilence = skipSilence,
                                    voiceBoost = voiceBoost,
                                    onPlayPause = player::togglePlayPause,
                                    onSeekTo = player::seekTo,
                                    onSkip = player::skip,
                                    onChapterStep = player::stepChapter,
                                    onSpeedChange = player::setSpeed,
                                    onSkipSilenceChange = settings::setSkipSilence,
                                    onVoiceBoostChange = settings::setVoiceBoost,
                                    onShakeToggle = settings::setShakeToRestart,
                                    onAddBookmark = ::addBookmark,
                                    onPlayBookmark = { mark -> player.seekTo(mark.positionMs) },
                                    onDeleteBookmark = { mark -> library.removeBookmark(book.id, mark.id) },
                                    onMatchOnline = { matchFor = book.id },
                                    onCollapse = { playerOpen = false }
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---------------------------------------------------------------- sheets

        bookMenu?.let { item ->
            StoreBookMenu(
                book = item,
                saved = item.key in wantedKeys,
                onToggleWant = {
                    bookMenu = null
                    toggleWant(item)
                },
                onNotInterested = {
                    bookMenu = null
                    notInterested(item)
                },
                onDismiss = { bookMenu = null }
            )
        }

        LibraryMenuSheet(
            menu = libraryMenu,
            onMenu = { libraryMenu = it },
            store = library,
            books = books,
            onRenamed = { from, to ->
                // An open page of the old name follows to the new one.
                Tab.entries.forEach { t ->
                    val stack = stacks[t] ?: return@forEach
                    if (stack.any { it is Page.Collection && it.name == from }) {
                        stacks[t] = stack.map { if (it is Page.Collection && it.name == from) Page.Collection(to) else it }
                    }
                }
            },
            onUngrouped = { },
            onRemoveBook = { pendingRemoval = it },
            art = app.collectionArt,
            onMatch = { matchFor = it.id },
            onBookCover = { book, uri ->
                scope.launch {
                    val path = withContext(Dispatchers.IO) { app.covers.saveFromPhoto(context, book.id, uri) }
                    if (path == null) {
                        toast.show(text = tr("Couldn't use that picture"), icon = Icons.Outlined.Image)
                        return@launch
                    }
                    val latest = library.get(book.id) ?: return@launch
                    val updated = latest.copy(coverPath = path)
                    library.update(updated)
                    player.refreshMetadata(updated)
                    toast.show(tr("Cover set"), updated.coverPath)
                }
            }
        )

        if (goalOpen) {
            val days by app.stats.days.collectAsStateWithLifecycle()
            GoalSheet(
                stats = remember(days, dailyGoal) { app.stats.goal(dailyGoal, days) },
                goalMinutes = dailyGoal,
                onChoose = settings::setDailyGoal,
                onDismiss = { goalOpen = false }
            )
        }

        if (historyOpen) {
            HistorySheet(
                books = allBooks,
                onOpen = ::openBook,
                onDismiss = { historyOpen = false },
                stats = app.stats
            )
        }

        listenMenu?.let { held ->
            // Fresh from the library, so the sheet shows where the book is now.
            val book = allBooks.firstOrNull { it.id == held.id } ?: held
            ListenNowMenu(
                book = book,
                onFinished = {
                    listenMenu = null
                    // The loaded book is moved to its end in the player too,
                    // or the player's next save would put its place back.
                    if (book.id == currentBook?.id && book.durationMs > 0L) player.seekTo(book.durationMs)
                    library.markFinished(book.id)
                    toast.show(tr("Marked as finished"), book.coverPath, Icons.Filled.Check)
                },
                onRemove = {
                    listenMenu = null
                    library.shelve(book.id)
                    toast.show(tr("Removed from Continue Listening"), book.coverPath, Icons.Filled.PlaylistRemove)
                },
                onDismiss = { listenMenu = null }
            )
        }

        pendingRemoval?.let { book ->
            val account by app.account.state.collectAsStateWithLifecycle()
            fun remove() {
                pendingRemoval = null
                player.forget(book.id)
                app.covers.delete(book.coverPath)
                library.remove(book.id)
                // A book from Drive: what this phone kept of it goes too.
                if (book.fromDrive) com.glassbook.app.player.DriveMedia.removeDownload(book)
            }
            RemoveBookSheet(
                book = book,
                onRemove = ::remove,
                onDismiss = { pendingRemoval = null },
                onRemoveFromDrive = if (account.signedIn && book.inDrive) {
                    {
                        remove()
                        scope.launch {
                            if (!app.drive.delete(book)) toast.show(text = tr("Couldn't delete it from Drive"), icon = Icons.Outlined.CloudOff)
                        }
                    }
                } else {
                    null
                }
            )
        }

        if (updateSheetOpen) {
            UpdateSheet(updater = updater, onDismiss = { updateSheetOpen = false })
        }

        if (addSourceOpen) {
            AddSourceSheet(
                folders = folders,
                checking = refreshing,
                upToDate = foldersUpToDate,
                onCheckFolders = ::rescanFolders,
                onPickFiles = {
                    addSourceOpen = false
                    filePicker.launch(arrayOf("audio/*", "application/octet-stream", "video/mp4"))
                },
                onPickFolder = {
                    addSourceOpen = false
                    treePicker.launch(null)
                },
                onDismiss = {
                    addSourceOpen = false
                    foldersUpToDate = false
                }
            )
        }

        if (pendingFiles.isNotEmpty()) {
            val files = pendingFiles
            GroupChoiceSheet(
                fileCount = files.size,
                onSeparate = {
                    pendingFiles = emptyList()
                    scope.launch {
                        importing = true
                        announce(importSeparately(files))
                        importing = false
                    }
                },
                onSingleBook = {
                    pendingFiles = emptyList()
                    scope.launch {
                        importing = true
                        importLabel = "Reading ${files.size} files"
                        val added = store(
                            Importer.importAsOneBook(context, files) { done, total -> importLabel = tr("Reading {0} of {1}", done, total) }
                        )
                        importing = false
                        announce(listOfNotNull(added))
                    }
                },
                onDismiss = { pendingFiles = emptyList() }
            )
        }

        if (scanResults.isNotEmpty()) {
            val found = scanResults
            FolderScanSheet(
                candidates = found,
                onImport = { choices ->
                    scanResults = emptyList()
                    scope.launch {
                        importing = true
                        val added = mutableListOf<Book>()
                        found.forEachIndexed { index, candidate ->
                            importLabel = candidate.folderName
                            if (choices[index] == true) {
                                store(
                                    Importer.importAsOneBook(context, candidate.uris, candidate.folderName) { done, total ->
                                        importLabel = "${candidate.folderName}, $done of $total"
                                    }
                                )?.let { added += it }
                            } else {
                                added += importSeparately(candidate.uris)
                            }
                        }
                        importing = false
                        announce(added)
                    }
                },
                onDismiss = { scanResults = emptyList() }
            )
        }

        bookmarksFor?.let { id -> allBooks.firstOrNull { it.id == id } }?.let { book ->
            BookmarksSheet(
                book = book,
                onSelect = { mark ->
                    bookmarksFor = null
                    player.playFrom(book, mark.positionMs)
                    openPlayer()
                },
                onDelete = { mark -> library.removeBookmark(book.id, mark.id) },
                onDismiss = { bookmarksFor = null }
            )
        }

        /*
         * The welcome (1.3), once, over everything, as soon as the opening
         * animation is done and the library has loaded (so it can tell a new
         * install, with no books, from someone updating, who sees only the
         * Google and support steps).
         */
        val introSeen by settings.introSeen.collectAsStateWithLifecycle()
        var introUpdateOnly by remember { mutableStateOf<Boolean?>(null) }
        LaunchedEffect(introSeen, loaded) {
            if (!introSeen && loaded && introUpdateOnly == null) introUpdateOnly = allBooks.isNotEmpty()
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = opened && !introSeen && introUpdateOnly != null,
            enter = androidx.compose.animation.fadeIn(tween(400)),
            exit = androidx.compose.animation.fadeOut(tween(300))
        ) {
            Onboarding(
                updateOnly = introUpdateOnly == true,
                onDone = { settings.setIntroSeen(true) }
            )
        }

        matchFor?.let { id -> allBooks.firstOrNull { it.id == id } }?.let { book ->
            MatchSheet(
                book = book,
                onSearch = { Audnexus.search(it) },
                onApply = { match ->
                    matchFor = null
                    scope.launch {
                        val updated = app.matcher.apply(library.get(book.id) ?: book, match)
                        toast.show(tr("Matched"), updated.coverPath)
                    }
                },
                onDismiss = { matchFor = null }
            )
        }
    }

    /*
     * Android's edge swipe back: the player and the book pages are state, not
     * destinations, so the system has no back stack of its own to pop. These
     * give it one, innermost first.
     */
    BackHandler(enabled = playerOpen) { playerOpen = false }
    BackHandler(enabled = !playerOpen && !stacks[tab].isNullOrEmpty()) { pop() }
    BackHandler(enabled = !playerOpen && stacks[tab].isNullOrEmpty() && tab != Tab.LISTEN_NOW) { tab = Tab.LISTEN_NOW }
}

/**
 * A recomposition boundary around the playback position: whatever is inside
 * re-runs on each tick, the caller doesn't.
 */
@Composable
private fun WithPosition(position: State<Long>, content: @Composable (Long) -> Unit) {
    content(position.value)
}

/**
 * The same file reached two ways (picked on its own, or found under a picked
 * folder) has two different URIs. The provider's authority and document id
 * are what they share.
 */
private fun docKey(uri: String): String = runCatching {
    val parsed = Uri.parse(uri)
    "${parsed.authority}:${DocumentsContract.getDocumentId(parsed)}"
}.getOrDefault(uri)

/** The bottom strip the bar sits in, and the mini player card above it. */
private val TabBarStripHeight = 76.dp
private val MiniPlayerHeight = 76.dp

/** The five tabs, in Tab's order, with the 1.0 glyphs in every look (see LiquidIcons). */
private fun glassBookTabs() = listOf(
    GlassTab(tr("Listen Now"), com.glassbook.app.ui.liquid.LiquidIcons.ListenNow),
    GlassTab(tr("Library"), com.glassbook.app.ui.liquid.LiquidIcons.Library),
    GlassTab(tr("Discover"), com.glassbook.app.ui.liquid.LiquidIcons.Discover),
    GlassTab(tr("Search"), com.glassbook.app.ui.liquid.LiquidIcons.Search),
    GlassTab(tr("Settings"), com.glassbook.app.ui.liquid.LiquidIcons.Settings)
)

/**
 * Glass's chrome over the page (see LiquidChrome): the tab capsule with every
 * tab in it, and the mini player riding above it, all glass that refracts the
 * page ([backdrop]). Under them the same progressive blur as the other looks,
 * reaching as high as the chrome does as it minimizes, so the page softens on
 * its way under it.
 */
@Composable
private fun LiquidChromeHost(
    hazeState: HazeState,
    backdrop: com.glassbook.app.ui.liquid.LiquidBackdrop,
    navInset: androidx.compose.ui.unit.Dp,
    hasAccessory: Boolean,
    minimize: State<Float>,
    minimized: Boolean,
    dark: Boolean,
    selected: Int,
    onSelect: (Int) -> Unit,
    accessory: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth()) {
        BottomGlassFade(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            height = {
                val m = minimize.value.coerceIn(0f, 1f)
                val full = com.glassbook.app.ui.liquid.liquidChromeHeight(hasAccessory)
                val low = com.glassbook.app.ui.liquid.LiquidChromeMinimizedHeight
                navInset + 8.dp + full + (low - full) * m + 12.dp
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        CompositionLocalProvider(com.glassbook.app.ui.liquid.LocalLiquidBackdrop provides backdrop) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = ChromeMaxWidth)
                    .fillMaxWidth()
            ) {
                com.glassbook.app.ui.liquid.LiquidChrome(
                    tabs = glassBookTabs(),
                    selected = selected,
                    onSelect = onSelect,
                    minimize = minimize,
                    minimized = minimized,
                    dark = dark,
                    hasAccessory = hasAccessory,
                    accessory = accessory
                )
                // The gesture area and the margin under the chrome are its
                // too (see the Original bar).
                Box(
                    Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {}
                        .navigationBarsPadding()
                        .height(8.dp)
                )
            }
        }
    }
}
