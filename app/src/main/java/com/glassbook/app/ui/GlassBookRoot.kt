package com.glassbook.app.ui

import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.Animatable
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LibraryAddCheck
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.Audnexus
import com.glassbook.app.data.Book
import com.glassbook.app.data.Bookmark
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.data.Importer
import com.glassbook.app.data.MetadataReader
import com.glassbook.app.data.chapterAt
import com.glassbook.app.data.sortedBy
import com.glassbook.app.player.SamplePlayer
import com.glassbook.app.ui.liquid.liquidBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    /** What you've listened to, opened out of Listen Now's clock (1.5, a sheet before). */
    data object History : Page {
        override val key = "history"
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
    onShortcutHandled: () -> Unit = {},
    /** The picture behind the pages (ui/scenery). Null with none. */
    background: com.glassbook.app.ui.scenery.Wish? = null
) {
    val haptics = rememberHaptics()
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
    var goalOpen by remember { mutableStateOf(false) }
    val dailyGoal by settings.dailyGoal.collectAsStateWithLifecycle()
    val showStreak by settings.showStreak.collectAsStateWithLifecycle()
    val showGoal by settings.showGoal.collectAsStateWithLifecycle()
    val wantedKeys = remember(wanted) { wanted.map { it.key }.toSet() }
    val libraryIndex = remember(allBooks) { LibraryIndex(allBooks) }
    val pageState = rememberSaveableStateHolder()
    // Where a collection or History opens out of: the point that was touched.
    var openedFrom by remember { mutableStateOf(TransformOrigin.Center) }
    var playerOpen by remember { mutableStateOf(false) }
    // The mini player or the bubble being pulled up into it.
    val lift = remember { PlayerLift() }
    // What was under the player when its book's page was opened from it (see
    // openPlayingBook), which back from that page returns to.
    var underPlayer by remember { mutableStateOf<UnderPlayer?>(null) }
    // The player is fading over that page, and the pages under it change
    // places without moving: it's in front of them.
    var overBook by remember { mutableStateOf(false) }
    var swapping by remember { mutableStateOf(false) }
    // A tab tapped again: its page goes back up to its top (OnTabAgain).
    var tabAgain by remember { mutableIntStateOf(0) }
    // Where an update's tray grows from: the banner, or Settings' row (1.4).
    val updateBannerAnchor = rememberMenuAnchor()
    val updateRowAnchor = rememberMenuAnchor()
    var updateFrom by remember { mutableStateOf<MenuAnchor?>(null) }
    // Settings › About › Welcome tour plays it again (1.4).
    var tourAgain by remember { mutableStateOf(false) }
    var tourOn by remember { mutableStateOf(false) }
    // The player is closing by shrinking into the mini player: it stays until
    // it has landed, and the mini player is there under it at once rather than
    // fading in beside it.
    var minimizing by remember { mutableStateOf(false) }
    LaunchedEffect(playerOpen) {
        if (!playerOpen) return@LaunchedEffect
        minimizing = false
        if (!overBook) underPlayer = null
    }

    var addSourceOpen by remember { mutableStateOf(false) }
    // Where the Add books tray grows from: the + that was tapped (1.4).
    var addFrom by remember { mutableStateOf<MenuAnchor?>(null) }
    var bookmarksFor by remember { mutableStateOf<String?>(null) }
    var matchFor by remember { mutableStateOf<String?>(null) }


    val toast = remember { ToastState() }
    val hazeState = remember { HazeState() }

    // The chrome takes the playing cover's hue, animated so a new book
    // re-tints the bar rather than snapping it.
    val (nowColors, _) = rememberArtworkColors(currentBook?.coverPath)
    val chromeTint = animateColorAsState(nowColors.chromeBar, tween(600), label = "chromeBar")
    val chromeTintPale = animateColorAsState(nowColors.chromeBarPale, tween(600), label = "chromeBarPale")
    val adaptiveTabBar by settings.adaptiveTabBar.collectAsStateWithLifecycle()
    val waveLine by settings.waveLine.collectAsStateWithLifecycle()
    val fullCover by settings.fullCover.collectAsStateWithLifecycle()
    val simplePlayer by settings.simplePlayer.collectAsStateWithLifecycle()
    val scrubWholeBook by settings.scrubWholeBook.collectAsStateWithLifecycle()
    val hideStatusBar by settings.hideStatusBar.collectAsStateWithLifecycle()
    val scenery = remember { com.glassbook.app.ui.scenery.SceneryState() }
    val seaGround = remember { com.glassbook.app.ui.seaglass.SeaGround() }
    // Material Glass: the page, recorded for the chrome's glass to refract.
    val liquidLook = com.glassbook.app.ui.liquid.LocalLiquid.current
    val liquidBackdrop = remember { com.glassbook.app.ui.liquid.LiquidBackdrop() }
    liquidBackdrop.ground = MaterialTheme.colorScheme.background
    if (liquidLook != null) androidx.compose.runtime.SideEffect { liquidBackdrop.tones = liquidLook.tones }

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
            importLabel = if (uris.size > 1) tr("Importing {0} of {1}", index + 1, uris.size) else tr("Reading tags")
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
            importLabel = tr("Scanning folder")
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

    fun addBookmark(): String? {
        val book = currentBook ?: return null
        val at = position.value
        val chapter = book.chapters.chapterAt(at)?.takeIf { book.hasChapters }
        val mark = Bookmark(id = UUID.randomUUID().toString(), positionMs = at, label = chapter?.title ?: clock(at))
        library.addBookmark(book.id, mark)
        return mark.id
    }

    // ---------------------------------------------------------------- chrome

    /*
     * The mini player gets out of the way while you scroll:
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
        visibilityThreshold = Motion.FINE,
        label = "chromeCollapse"
    )
    var barBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // Material Glass's goes the same way in the same time, and has a bounce of
    // its own on top: the bubble lands, gives, and comes back (chromeGeometry
    // squashes it for what's past the end).
    val landing = remember { Animatable(0f) }
    LaunchedEffect(collapsed) {
        if (!collapsed) landing.animateTo(0f, spring(dampingRatio = 1f, stiffness = 900f))
        else {
            androidx.compose.runtime.snapshotFlow { collapseAnim.value }.first { it > 0.90f }
            landing.bounce()
        }
    }
    // The player coming down into the bubble lands in it the same way.
    LaunchedEffect(playerOpen) {
        if (playerOpen || collapseAnim.value < 1f) return@LaunchedEffect
        kotlinx.coroutines.delay(BUBBLE_CATCH_MS)
        landing.bounce()
    }
    val liquidMinimize = remember { derivedStateOf { collapseAnim.value + landing.value } }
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
     * The mini player contrasts with the page under it: dark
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
    val (pageColors, _) = rememberArtworkColors(pageArt)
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
        dest is Dest.Pushed && dest.page is Page.History -> "history"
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

    /** The point last touched, as a share of the screen: what a page opens out of and closes back into. */
    fun touched(): TransformOrigin {
        val at = TouchedAnchor.spot ?: return TransformOrigin.Center
        val screen = context.resources.displayMetrics
        return TransformOrigin((at.x / screen.widthPixels).coerceIn(0f, 1f), (at.y / screen.heightPixels).coerceIn(0f, 1f))
    }

    /*
     * The playing book's page, opened from the player. The page is put in
     * place while the player is still in front of everything, and then the
     * player fades from over it: they have the same cover in the same place,
     * so what's seen is the player's words and buttons turning into the
     * page's.
     *
     * Back from it is the same thing backwards, into the player, and then the
     * pages under that are put back as they were.
     */
    fun openPlayingBook(book: Book) {
        if (overBook) return
        val before = stacks[tab].orEmpty()
        val page = Page.Local(book.id, null)
        // It's that book's page the player was opened over: only the player goes.
        if (before.lastOrNull()?.key == page.key) {
            minimizing = false
            playerOpen = false
            return
        }
        underPlayer = UnderPlayer(book.id, tab)
        overBook = true
        swapping = true
        CoverBetween.begin(from = 0f)
        push(page)
        scope.launch {
            // Laid out and drawn once before there's anything to see of it.
            repeat(4) { androidx.compose.runtime.withFrameNanos {} }
            swapping = false
            playerOpen = false
            CoverBetween.go(1f)
            kotlinx.coroutines.delay(80)
            CoverBetween.on = false
            overBook = false
        }
    }

    /** Back from a page: into the player, when that's where it was opened from. */
    fun leave(from: Tab = tab) {
        val under = underPlayer
        underPlayer = null
        val top = stacks[from].orEmpty().lastOrNull() as? Page.Local
        if (under == null || under.tab != from || top?.bookId != under.book || currentBook?.id != under.book || overBook) {
            pop(from)
            return
        }
        overBook = true
        CoverBetween.begin(from = 1f)
        playerOpen = true
        scope.launch {
            // (Laid out once first: until then nothing's known of where the player has the cover.)
            androidx.compose.runtime.withFrameNanos {}
            CoverBetween.go(0f)
            kotlinx.coroutines.delay(80)
            CoverBetween.on = false
            swapping = true
            pop(from)
            repeat(3) { androidx.compose.runtime.withFrameNanos {} }
            swapping = false
            overBook = false
        }
    }

    /** A tab tapped, from either look's bar or the rail. Tapped again, it's back to its first page, or up to the top of it. */
    fun selectTab(target: Tab) {
        underPlayer = null
        if (tab == target) {
            if (stacks[target].isNullOrEmpty()) tabAgain++ else clearStack(target)
            chromeCollapsed = false
        }
        tab = target
    }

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
                addFrom = null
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

    // Covers of your own, from a book's ⋯ (BookCovers.kt): the picker outlives the menu.
    val chooseCover = rememberCoverChooser(app, toast)

    /*
     * Every book's ⋯ menu (1.4), built here where playing, marking,
     * collecting and downloading live, and read by each cover and row
     * (BookMenu.kt). Built once: what changes (what's playing, what's
     * downloaded) is read through these when a menu opens, and an open menu
     * recomposes with them.
     */
    val booksNow = androidx.compose.runtime.rememberUpdatedState(allBooks)
    val driveProgress = com.glassbook.app.player.DriveMedia.progress.collectAsStateWithLifecycle()
    val playingNow = androidx.compose.runtime.rememberUpdatedState(currentBook?.id)
    val bookMenuSource = remember {
        BookMenuSource { book, place ->
            // Fresh from the library, so the tray shows where the book is now.
            val live = booksNow.value.firstOrNull { it.id == book.id } ?: book
            val current = live.id == playingNow.value
            val finished = live.finished
            val chapter = live.chapters.chapterAt(live.positionMs)?.takeIf { live.hasChapters }
            val meta = listOfNotNull(
                live.author.takeIf { it.isNotBlank() },
                chapter?.let { tr("Chapter {0} of {1}", live.chapters.indexOf(it) + 1, live.chapters.size) }
                    ?: live.durationMs.takeIf { it > 0 }?.let { timeLeft(it) }
            ).joinToString("  ·  ")
            val play = MenuItem(
                if (current && isPlaying) tr("Pause") else if (live.inProgress) tr("Resume") else tr("Play"),
                if (current && isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow
            ) { playOrPause(live) }
            val done = MenuItem(
                if (finished) tr("Mark as unfinished") else tr("Mark as finished"),
                if (finished) Icons.Filled.RemoveDone else Icons.Filled.Check
            ) {
                if (finished) {
                    library.markUnfinished(live.id)
                    toast.show(tr("Marked as unfinished"), live.coverPath.orEmpty(), Icons.Filled.RemoveDone)
                } else {
                    // The loaded book is moved to its end in the player too,
                    // or its next save would put its place back.
                    if (current && live.durationMs > 0L) player.seekTo(live.durationMs)
                    library.markFinished(live.id)
                    toast.show(tr("Marked as finished"), live.coverPath.orEmpty(), Icons.Filled.Check)
                }
            }
            val go = if (place == BookMenuPlace.BOOK_PAGE) null else MenuItem(tr("Go to book"), Icons.Outlined.MenuBook) {
                if (place == BookMenuPlace.PLAYER && playerOpen) openPlayingBook(live)
                else {
                    playerOpen = false
                    openBook(live)
                }
            }
            val cover = MenuItem(tr("Cover"), Icons.Filled.Image, page = { coverPage(live, app, toast, scope, chooseCover) })
            val details = MenuItem(tr("Find details online"), Icons.Filled.Search) { matchFor = live.id }
            val collect = MenuItem(
                tr("Move to collection"),
                Icons.Filled.Folder,
                detail = live.collection.takeIf { it.isNotBlank() },
                page = { collectionPage(live, booksNow.value, library, toast, scope) { libraryMenu = LibraryMenu.NewCollection(live) } }
            )
            // A book from Drive (1.3): all of it kept here, or only its place.
            val download = if (live.fromDrive) driveItem(live, toast, driveProgress.value) else null
            val shelve = if (place != BookMenuPlace.LISTEN_NOW) null else MenuItem(tr("Remove from Continue Listening"), Icons.Filled.PlaylistRemove) {
                library.shelve(live.id)
                toast.show(tr("Removed from Continue Listening"), live.coverPath.orEmpty(), Icons.Filled.PlaylistRemove)
            }
            val remove = MenuItem(tr("Remove from library"), Icons.Filled.Delete, destructive = true) { pendingRemoval = live }
            val playing = place == BookMenuPlace.PLAYER
            MenuContent(
                header = MenuHeader(title = live.title, subtitle = meta, artUrl = live.coverPath.orEmpty()),
                // In the player, play is the big button under the cover already.
                quick = listOf(
                    if (playing) listOf(done) else listOf(play, done),
                    listOfNotNull(download, cover, details)
                ),
                wide = go,
                groups = listOf(listOf(collect), listOfNotNull(shelve, remove)),
                // Material Glass: the same choices, two to a line.
                glass = if (playing) listOf(listOfNotNull(go, done), listOf(cover, details), listOfNotNull(collect, download))
                else listOf(
                    listOfNotNull(play, go ?: done),
                    if (go == null) listOf(collect, cover) else listOf(done, collect),
                    if (go == null) listOfNotNull(details, download) else listOfNotNull(cover, download ?: details),
                    if (go == null) emptyList() else if (download != null) listOf(details, remove) else emptyList(),
                    listOfNotNull(shelve),
                    if (go != null && download != null) emptyList() else listOf(remove)
                ).filter { it.isNotEmpty() },
                // Simple Menu: the same again as symbols, the likeliest first.
                fan = if (playing) listOfNotNull(go, done, cover, collect, details, download)
                else listOfNotNull(play, done, go, collect, download ?: cover, shelve ?: remove)
            )
        }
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

    CompositionLocalProvider(
        LocalToast provides toast,
        LocalNowPlaying provides nowPlaying,
        // Every book's ⋯, and whether a menu takes the cover's colors (1.4).
        LocalBookMenu provides bookMenuSource,
        LocalDynamicColor provides dynamicColor,
        LocalPageItself provides hazeState,
        com.glassbook.app.ui.scenery.LocalClearCards provides true,
        LocalTabAgain provides tabAgain
    ) {
        Box(Modifier.fillMaxSize().noteTouches()) {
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
                    Box(
                        Modifier
                            .fillMaxSize()
                            .liftsPlayer(lift, enabled = !wide && currentBook != null && !playerOpen, onPickUp = { playerOpen = true })
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .behindPlayer(MaterialTheme.colorScheme.background)
                                .nestedScroll(collapseOnScroll)
                                .hazeSource(hazeState)
                                .liquidBackdrop(if (liquidLook != null) liquidBackdrop else null)
                        ) {
                            // Behind all of them, and the same one: only its layers move.
                            if (background != null) {
                                val motion by settings.backgroundMotion.collectAsStateWithLifecycle()
                                val covered by remember { derivedStateOf { PlayerDepth.floatValue > 0.995f } }
                                com.glassbook.app.ui.scenery.Scenery(
                                    state = scenery,
                                    wish = background,
                                    tab = dest.tab,
                                    bare = MaterialTheme.colorScheme.background,
                                    moving = motion && !com.glassbook.app.ui.scenery.rememberCalm(),
                                    still = covered
                                )
                            } else com.glassbook.app.ui.seaglass.SeaLight(dest.tab, under = seaGround)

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
                                    // Behind the player, where nobody sees them go (openPlayingBook).
                                    if (swapping) return@AnimatedContent EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                                    val from = initialState
                                    val to = targetState
                                    // A tab's own page to a collection or to History, or back.
                                    val hop = listOf(from, to).firstOrNull { d -> d is Dest.Pushed && (d.page is Page.Collection || d.page is Page.History) }
                                        ?.takeIf { from.tab == to.tab && minOf(from.depth, to.depth) == 0 }
                                    if (hop != null) {
                                        /*
                                         * It opens out of what was tapped and
                                         * closes back into it, as a folder does
                                         * on a home screen: the page grows from
                                         * that point while the one under it
                                         * swells past you and fades.
                                         */
                                        val o = openedFrom
                                        if (to == hop) {
                                            (scaleIn(pageSpring(), initialScale = 0.84f, transformOrigin = o) + fadeIn(tween(200, delayMillis = 30))) togetherWith
                                                (scaleOut(pageSpring(), targetScale = 1.06f, transformOrigin = o) + fadeOut(tween(170)))
                                        } else {
                                            (scaleIn(pageSpring(), initialScale = 1.06f, transformOrigin = o) + fadeIn(tween(220, delayMillis = 40))) togetherWith
                                                (scaleOut(pageSpring(), targetScale = 0.84f, transformOrigin = o) + fadeOut(tween(160)))
                                        }
                                    } else if (from.tab != to.tab) {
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
                                // A book's page and a store book's draw their
                                // ground under the rail and pad their own
                                // content (1.4): laid out after the rail, the
                                // cover's color stopped in a line beside it.
                                val bleeds = d is Dest.Pushed && (d.page is Page.Local || d.page is Page.Store)
                                CompositionLocalProvider(
                                    LocalNavScope provides this,
                                    // A book's page has its cover's colors for a ground, and nothing shows through it.
                                    com.glassbook.app.ui.scenery.LocalScenery provides scenery.takeIf { background != null && !bleeds },
                                    com.glassbook.app.ui.seaglass.LocalSeaGround provides
                                        seaGround.takeIf { background == null && com.glassbook.app.ui.seaglass.LocalSea.current != null && !bleeds },
                                    LocalTabKey provides d.tab,
                                    LocalPageDepth provides d.depth,
                                    LocalPageFlight provides (d as? Dest.Pushed)?.page?.flight,
                                    LocalPageInsets provides if (bleeds) PageInsets(railStart, pageEnd) else PageInsets()
                                ) {
                                  com.glassbook.app.ui.scenery.PictureInk {
                                  Box(
                                      Modifier
                                          .fillMaxSize()
                                          .then(if (bleeds) Modifier else Modifier.padding(start = railStart, end = pageEnd))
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
                                                    onAddBook = { from -> addFrom = from; addSourceOpen = true },
                                                    onOpenHistory = {
                                                        openedFrom = touched()
                                                        pageState.removeState(Dest.Pushed(Page.History, Tab.LISTEN_NOW.ordinal, 1).key)
                                                        push(Page.History)
                                                    },
                                                    onOpenBook = ::openBook,
                                                    onPlayBook = ::playOrPause,
                                                    goal = goal,
                                                    showStreak = showStreak,
                                                    showGoal = showGoal,
                                                    onOpenGoal = { goalOpen = true },
                                                    wanted = wanted,
                                                    onOpenStore = ::openStore,
                                                    onStoreMenu = ::openBookMenu,
                                                    onOpenWantList = { push(Page.WantList) },
                                                    onOpenLibrary = { selectTab(Tab.LIBRARY) }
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
                                                onAddBook = { from -> addFrom = from; addSourceOpen = true },
                                                onSearch = { selectTab(Tab.SEARCH) },
                                                onOpenBook = ::openBook,
                                                onPlayBook = ::playOrPause,
                                                onMenu = { libraryMenu = it },
                                                onOpenCollection = {
                                                    openedFrom = touched()
                                                    push(Page.Collection(it))
                                                },
                                                collectionCover = { app.collectionArt.urlFor(it, collectionCovers) },
                                                gridSize = gridSize,
                                                onGridSize = settings::setGridSize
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
                                                onOpenStore = ::openStore
                                            )
                                            Dest.Search -> SearchScreen(
                                                books = books,
                                                library = libraryIndex,
                                                bottomInset = bottomInset,
                                                onOpenBook = ::openBook,
                                                onOpenStore = ::openStore,
                                                onPlayBook = ::playOrPause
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
                                                onShowTour = { tourAgain = true },
                                                onCheckUpdates = {
                                                    if (updater.state.value !is com.glassbook.app.update.UpdateState.Available) updater.check(manual = true)
                                                    updateFrom = updateRowAnchor
                                                    updateSheetOpen = true
                                                },
                                                updateAnchor = updateRowAnchor,
                                                bottomInset = bottomInset,
                                                library = remember(books, gridSize, currentBook?.id, currentBook?.coverPath, isPlaying, waveLine, adaptiveTabBar, collectionCovers, durationMs) {
                                                    val on = currentBook
                                                    LittleLibrary(
                                                        items = libraryItems(books),
                                                        gridSize = gridSize,
                                                        collectionCover = { app.collectionArt.urlFor(it, collectionCovers) },
                                                        book = on,
                                                        isPlaying = isPlaying,
                                                        // Where it is as the page opens. It isn't followed: the phones hold still.
                                                        progress = if (on == null || durationMs <= 0) 0.38f else (position.value.toFloat() / durationMs).coerceIn(0f, 1f),
                                                        waveLine = waveLine,
                                                        adaptive = adaptiveTabBar
                                                    )
                                                }
                                            )
                                            is Dest.Pushed -> when (val page = d.page) {
                                                is Page.Store -> BookGlass(page.book.coverUrl) { StoreBookScreen(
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
                                                    onBack = { leave(Tab.entries[d.tab]) },
                                                    fullCover = fullCover
                                                ) }
                                                Page.WantList -> WantToListenScreen(
                                                    books = wanted,
                                                    library = libraryIndex,
                                                    bottomInset = bottomInset,
                                                    onOpenStore = ::openStore,
                                                    onBookMenu = ::openBookMenu,
                                                    onBack = { leave(Tab.entries[d.tab]) }
                                                )
                                                Page.History -> HistoryPage(
                                                    books = allBooks,
                                                    stats = app.stats,
                                                    isPlaying = isPlaying,
                                                    front = !playerOpen,
                                                    bottomInset = bottomInset,
                                                    onBack = { leave(Tab.entries[d.tab]) },
                                                    onOpen = ::openBook,
                                                    onPlay = ::playOrPause
                                                )
                                                is Page.Collection -> {
                                                    val members = remember(books, page.name) { books.filter { it.collection == page.name } }
                                                    CollectionScreen(
                                                        name = page.name,
                                                        books = members,
                                                        gridSize = gridSize,
                                                        onGridSize = settings::setGridSize,
                                                        bottomInset = bottomInset,
                                                        onBack = { leave(Tab.entries[d.tab]) },
                                                        onOpenBook = ::openBook,
                                                        onPlayBook = ::playOrPause,
                                                        onCollectionActions = { from -> libraryMenu = LibraryMenu.CollectionActions(page.name, from) }
                                                    )
                                                    // Emptied (its last book moved out or removed): back to Library.
                                                    LaunchedEffect(members.isEmpty()) {
                                                        if (members.isEmpty() && loaded) pop(Tab.entries[d.tab])
                                                    }
                                                }
                                                is Page.Local -> allBooks.firstOrNull { it.id == page.bookId }?.let { shown ->
                                                    BookGlass(shown.coverPath) { BookScreen(
                                                        book = shown,
                                                        isCurrent = shown.id == currentBook?.id,
                                                        position = { position.value },
                                                        bottomInset = bottomInset,
                                                        onPlay = { playBook(shown) },
                                                        onPlayChapter = { chapter ->
                                                            player.playFrom(shown, chapter.startMs)
                                                            openPlayer()
                                                        },
                                                        onOpenBookmarks = { bookmarksFor = shown.id },
                                                        onBack = { leave(Tab.entries[d.tab]) },
                                                        isPlaying = isPlaying && shown.id == currentBook?.id,
                                                        fullCover = fullCover
                                                    ) }
                                                }
                                            }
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
                                onTabSelected = { index -> selectTab(Tab.entries[index]) },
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
                                                renderInOverlay = { pageTransition.isRunning && !playerOpen && !overBook },
                                                zIndexInOverlay = 1f
                                            )
                                        }
                                    )
                            )
                        } else if (liquidLook != null) {
                            // The bar and the mini player are the opposite of what
                            // they're over: dark glass on a light page, pale on a
                            // dark one. Adaptive tab bar goes by the page under
                            // them (a book's dark cover turns them pale) rather
                            // than by the app's light or dark.
                            val liquidBarDark = !(if (adaptiveTabBar) liquidPageDark else liquidLook.dark)
                            LiquidChromeHost(
                                hazeState = hazeState,
                                backdrop = liquidBackdrop,
                                navInset = navInset,
                                hasAccessory = currentBook != null,
                                minimize = liquidMinimize,
                                minimized = collapsed,
                                dark = liquidBarDark,
                                selected = tab.ordinal,
                                onSelect = { index -> selectTab(Tab.entries[index]) },
                                accessory = {
                                    currentBook?.let { book ->
                                        AnimatedVisibility(
                                            visible = !playerOpen,
                                            enter = if (minimizing) fadeIn(tween(180), initialAlpha = 1f) else fadeIn(tween(180)),
                                            // (Pulled up, it stays until the card that comes up over it is all there.)
                                            exit = fadeOut(tween(140, delayMillis = if (lift.opening) 90 else 0))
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
                                                        minimize = liquidMinimize,
                                                        dark = liquidBarDark,
                                                        onPlayPause = player::togglePlayPause,
                                                        waveLine = waveLine,
                                                        loading = buffering,
                                                        onOpen = ::openPlayer
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.align(Alignment.BottomCenter).then(
                                    with(sharedScope) {
                                        Modifier.renderInSharedTransitionScopeOverlay(
                                            renderInOverlay = { pageTransition.isRunning && !playerOpen && !overBook },
                                            zIndexInOverlay = 1f
                                        )
                                    }
                                )
                            )
                        } else {
                        val miniVisible = currentBook != null && !playerOpen
                        BottomGlassFade(
                            hazeState = hazeState,
                            pageColor = MaterialTheme.colorScheme.background,
                            height = {
                                val card = if (miniVisible) MiniPlayerHeight * (1f - collapseAnim.value.coerceIn(0f, 1f)) else 0.dp
                                navInset + TabBarStripHeight + card
                            },
                            modifier = Modifier.align(Alignment.BottomCenter).chromeBehindPlayer(LocalConfiguration.current.screenHeightDp.dp)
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
                                            renderInOverlay = { pageTransition.isRunning && !playerOpen && !overBook },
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
                                    // Under the shrinking player, already in place (see minimizing).
                                    enter = if (minimizing) fadeIn(tween(180), initialAlpha = 1f) else fadeIn(tween(180)),
                                    // (Pulled up, it stays until the card that comes up over it is all there.)
                                    exit = fadeOut(tween(140, delayMillis = if (lift.opening) 90 else 0))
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
                                                waveLine = waveLine,
                                                loading = buffering,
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
                                    // Dark. With Adaptive Tab Bar on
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
                                    onTabSelected = { index -> selectTab(Tab.entries[index]) }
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
                                                    ) {
                                                        haptics.play(Haptic.Expand)
                                                        openPlayer()
                                                    }
                                                } else Modifier
                                            )
                                    )
                                }
                            }
                        }
                        }

                        UpdateBanner(
                            release = updateBanner,
                            visible = !playerOpen && !updateSheetOpen,
                            onOpen = {
                                updateFrom = updateBannerAnchor
                                updateSheetOpen = true
                            },
                            anchor = updateBannerAnchor,
                            onDismiss = { updater.dismissBanner() },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusRoomPadding()
                                .padding(top = 10.dp)
                        )
                    }

                    /*
                     * Upright, the player grows out of the mini player and
                     * closes back on it as a card, its cover inside it (see
                     * PlayerScreen's Minimize), so it's there at once and the
                     * card does the rest. Beside the controls it fades in
                     * behind a cover that flies: the mini player's cover and
                     * the full player's share a key there.
                     */
                    val playerMorphs = LocalConfiguration.current.let {
                        !playerSideBySide(it.screenWidthDp.toFloat(), it.screenHeightDp.toFloat())
                    }
                    AnimatedVisibility(
                        visible = playerOpen && currentBook != null,
                        enter = if (overBook) fadeIn(tween(BOOK_FADE_MS)) else if (playerMorphs && !wide) EnterTransition.None else fadeIn(tween(240)),
                        // Shrinking into the mini player, it holds until it
                        // has all but landed, then fades away over it.
                        exit = if (minimizing) fadeOut(tween(440, easing = MinimizeFade)) else fadeOut(tween(if (overBook) BOOK_FADE_MS else 200))
                    ) {
                        CompositionLocalProvider(LocalPlayerScope provides this) {
                            currentBook?.let { live ->
                                // The saved place is rewritten every five seconds
                                // while a book plays, and the player never reads
                                // it (it draws the live position), so a book that
                                // differs only there is the same book to it. 1.0
                                // rebuilt the whole open player each time.
                                val book = remember(live.copy(positionMs = 0L, lastPlayedAt = 0L, shelvedAt = 0L)) { live }
                                PlayerGlass(book.coverPath) {
                                PlayerScreen(
                                    artKey = MiniArtKey,
                                    book = book,
                                    isPlaying = isPlaying,
                                    buffering = buffering,
                                    position = position,
                                    durationMs = durationMs.takeIf { it > 0 } ?: book.durationMs,
                                    speed = speed,
                                    onPlayPause = player::togglePlayPause,
                                    onSeekTo = player::seekTo,
                                    onSkip = player::skip,
                                    onChapterStep = player::stepChapter,
                                    skipSeconds = skipSeconds,
                                    onSpeedChange = player::setSpeed,
                                    onHoldFast = player::holdFast,
                                    shakeToRestart = shakeToRestart,
                                    skipSilence = skipSilence,
                                    voiceBoost = voiceBoost,
                                    onSkipSilenceChange = settings::setSkipSilence,
                                    onVoiceBoostChange = settings::setVoiceBoost,
                                    onShakeToggle = settings::setShakeToRestart,
                                    onCollapse = { playerOpen = false },
                                    onMinimize = {
                                        minimizing = true
                                        playerOpen = false
                                    },
                                    lift = lift,
                                    fading = overBook,
                                    onOpenBook = { openPlayingBook(live) },
                                    onAddBookmark = ::addBookmark,
                                    onRenameBookmark = { mark, name -> library.renameBookmark(book.id, mark, name) },
                                    onRemoveBookmark = { mark -> library.removeBookmark(book.id, mark) },
                                    onMatchOnline = { matchFor = book.id },
                                    waveLine = waveLine,
                                    simplePlayer = simplePlayer,
                                    fullCover = fullCover,
                                    scrubWholeBook = scrubWholeBook,
                                    hideStatusBar = hideStatusBar
                                )
                                }
                            }
                        }
                    }
                }
            }
        }

            // At the top, clear of the mini player, and over the player too.
            ToastHost(
                state = toast,
                // The page's glass only where the page is what's behind it.
                backdrop = if (liquidLook != null && !playerOpen) liquidBackdrop else null,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        // ---------------------------------------------------------------- sheets

        StoreBookMenu(
            book = bookMenu,
            isSaved = { it.key in wantedKeys },
            onOpen = {
                bookMenu = null
                openStore(it)
            },
            onToggleWant = {
                bookMenu = null
                toggleWant(it)
            },
            onNotInterested = {
                bookMenu = null
                notInterested(it)
            },
            onDismiss = { bookMenu = null }
        )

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
            art = app.collectionArt
        )

        if (goalOpen) {
            val days by app.stats.days.collectAsStateWithLifecycle()
            GoalSheet(
                stats = remember(days, dailyGoal) { app.stats.goal(dailyGoal, days) },
                goalMinutes = dailyGoal,
                onChoose = settings::setDailyGoal,
                onDismiss = { goalOpen = false },
                showStreak = showStreak,
                onShowStreak = settings::setShowStreak
            )
        }

        pendingRemoval?.let { book ->
            val account by app.account.state.collectAsStateWithLifecycle()
            fun remove() {
                player.forget(book.id)
                app.covers.delete(book.coverPath)
                app.ownCovers.forget(book.id)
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

        UpdateTray(
            updater = updater,
            expanded = updateSheetOpen,
            anchor = updateFrom,
            onDismiss = { updateSheetOpen = false }
        )

        AddBooksTray(
            expanded = addSourceOpen,
            anchor = addFrom,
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
                        importLabel = tr("Reading {0} files", files.size)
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
                                        importLabel = tr("{0}, {1} of {2}", candidate.folderName, done, total)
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
        // The tour, once, to someone whose library is still empty; or again
        // from Settings. Someone updating has books, and goes straight in.
        val introSeen by settings.introSeen.collectAsStateWithLifecycle()
        LaunchedEffect(introSeen, loaded) {
            if (!introSeen && loaded && allBooks.isNotEmpty() && !tourOn) settings.setIntroSeen(true)
            else if (!introSeen && loaded) tourOn = true
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = opened && (tourAgain || (tourOn && !introSeen)),
            enter = androidx.compose.animation.fadeIn(tween(240)),
            exit = androidx.compose.animation.fadeOut(tween(260))
        ) {
            Onboarding(
                onDone = {
                    tourAgain = false
                    tourOn = false
                    settings.setIntroSeen(true)
                },
                // The phone's own picker opens over the tour, which waits under it.
                onPickFolder = { treePicker.launch(null) },
                onPickFiles = { filePicker.launch(arrayOf("audio/*", "application/octet-stream", "video/mp4")) }
            )
        }

        matchFor?.let { id -> allBooks.firstOrNull { it.id == id } }?.let { book ->
            MatchSheet(
                book = book,
                onSearch = { Audnexus.search(it) },
                onApply = { match ->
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
    BackHandler(enabled = !playerOpen && !stacks[tab].isNullOrEmpty()) { leave() }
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

/** The tab the player's book's page was opened over, and whose page it is. */
private class UnderPlayer(val book: String, val tab: Tab)

/** How long the player takes to turn into its book's page, and back. */
private const val BOOK_FADE_MS = 360

/** The cover goes to [to] while the player fades. */
private suspend fun CoverBetween.go(to: Float) =
    androidx.compose.animation.core.animate(at.floatValue, to, animationSpec = tween(BOOK_FADE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { v, _ -> at.floatValue = v }

/** The bubble taking what's landed in it: it gives with a push, and comes back. */
private suspend fun Animatable<Float, androidx.compose.animation.core.AnimationVector1D>.bounce() {
    animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 420f, visibilityThreshold = Motion.FINE), initialVelocity = 2.4f)
}

/** How long the player takes to be small enough for the bubble to feel it. */
private const val BUBBLE_CATCH_MS = 230L

/** The bottom strip the bar sits in, and the mini player card above it. */
private val TabBarStripHeight = 76.dp
/** The closing player's fade: none for the first half, while it lands, then away. */
private val MinimizeFade = androidx.compose.animation.core.Easing { f ->
    val t = ((f - 0.5f) / 0.5f).coerceIn(0f, 1f)
    t * t * (3f - 2f * t)
}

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
    Box(modifier.fillMaxWidth().chromeBehindPlayer(LocalConfiguration.current.screenHeightDp.dp)) {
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
