package com.glassbook.app.tv

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Usb
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.requestFocus
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.AccountState
import com.glassbook.app.data.Book
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.data.CrashLog
import com.glassbook.app.data.DeviceBooks
import com.glassbook.app.data.SavedBook
import com.glassbook.app.data.sortedBy
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.LibraryIndex
import com.glassbook.app.ui.artworkGround
import com.glassbook.app.ui.chromeButton
import com.glassbook.app.ui.libraryItems
import com.glassbook.app.ui.liquid.LiquidIcons
import com.glassbook.app.ui.liquid.LocalLiquid
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.liquid.rememberPageBackdrop
import com.glassbook.app.ui.requestWhenReady
import com.glassbook.app.ui.scenery.KeepStill
import com.glassbook.app.ui.scenery.LocalScenery
import com.glassbook.app.ui.scenery.SceneryState
import com.glassbook.app.ui.scenery.cover
import com.glassbook.app.ui.scenery.rememberCalm
import com.glassbook.app.ui.tr
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class TvTab(
    val label: String,
    val icon: ImageVector,
    /** What [TvKept] keeps its page under. */
    val keptAs: String? = null
) {
    /**
     * Not a tab in the routing sense: selecting it opens the player. It lives
     * in the rail because a strip along the bottom is for a thumb, and reaching
     * one with arrows means going past everything else on the page. One stop,
     * always in the same place, is the whole of it.
     */
    PLAYING(tr("Playing"), Icons.Filled.PlayArrow),
    LISTEN(tr("Listen Now"), LiquidIcons.ListenNow, TvKept.LISTEN),
    LIBRARY(tr("Library"), LiquidIcons.Library, TvKept.LIBRARY),
    DISCOVER(tr("Discover"), LiquidIcons.Discover, TvKept.DISCOVER),
    SEARCH(tr("Search"), LiquidIcons.Search, TvKept.SEARCH),
    SETTINGS(tr("Settings"), LiquidIcons.Settings, TvKept.SETTINGS)
}

/** What's open over a tab: one of your books, one from the store, or a collection. */
private sealed interface TvPage {
    data class Mine(val id: String) : TvPage
    data class Store(val book: CatalogBook) : TvPage
    data class Collection(val name: String) : TvPage

    /** Edge to edge, under the rail, over its own cover. */
    val covers: Boolean get() = this !is Collection
}

/**
 * The TV shell: a rail on the left, the page to the right of it, and the
 * player over everything.
 *
 * A rail rather than the phone's bottom bar. A remote moves in four
 * directions, and across is the cheap one: Left from anywhere on a page lands
 * on the rail. A bottom bar would take a long run of Down through whatever
 * list happens to be open.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun TvRoot(
    app: GlassBookApp,
    /** Goes up each time the player is asked for from outside the app (the TV's card for what's playing). */
    openPlayer: Int = 0
) {
    val library = app.library
    val settings = app.settings
    val player = app.player
    val everything by library.books.collectAsStateWithLifecycle()
    val loaded by library.loaded.collectAsStateWithLifecycle()
    val waiting by library.waiting.collectAsStateWithLifecycle()
    val sort by settings.sort.collectAsStateWithLifecycle()
    val group by settings.group.collectAsStateWithLifecycle()
    val books = remember(everything, sort) { everything.sortedBy(sort) }
    val collectionCovers by app.collectionArt.covers.collectAsStateWithLifecycle()
    val wanted by app.wishlist.books.collectAsStateWithLifecycle()
    val hidden by app.wishlist.hidden.collectAsStateWithLifecycle()
    // What you have, for Discover and Search to leave out. Not remade on every
    // step of the place in a book, which changes nothing in it.
    val owned = everything.map { Triple(it.asin, it.title, it.author) }
    val index = remember(owned) { LibraryIndex(everything) }

    val nowPlaying by player.currentBook.collectAsStateWithLifecycle()
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    // Kept as a State, and read only while drawing: it moves four times a
    // second, and read here it would go through the whole shell each time.
    val positionState = player.positionMs.collectAsStateWithLifecycle()
    val durationMs by player.durationMs.collectAsStateWithLifecycle()

    val showGoal by settings.showGoal.collectAsStateWithLifecycle()
    val goalMinutes by settings.dailyGoal.collectAsStateWithLifecycle()
    val showStreak by settings.showStreak.collectAsStateWithLifecycle()
    val days by app.stats.days.collectAsStateWithLifecycle()
    val account by app.account.state.collectAsStateWithLifecycle()

    val toast = remember { TvToastState() }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var storeMenu by remember { mutableStateOf<TvStoreMenuRequest?>(null) }
    var removing by remember { mutableStateOf<Book?>(null) }
    var lost by remember { mutableStateOf<Book?>(null) }
    var record by remember { mutableStateOf<SavedBook?>(null) }
    var onPhone by remember { mutableStateOf<CatalogBook?>(null) }
    var goalOpen by remember { mutableStateOf(false) }
    var signingIn by remember { mutableStateOf(false) }

    var tab by remember { mutableStateOf(TvTab.LISTEN) }
    /** Opened over the tab, the last one on top. */
    var pages by remember { mutableStateOf<List<TvPage>>(emptyList()) }
    val page = pages.lastOrNull()
    var playerOpen by remember { mutableStateOf(false) }
    val rail = remember { TvRailState() }
    fun open(next: TvPage) { if (pages.lastOrNull() != next) pages = pages + next }

    val scope = rememberCoroutineScope()
    val contentFocus = remember { FocusRequester() }
    // The rail's stop for the page that's up.
    val railFocus = remember { FocusRequester() }
    // Holds the remote for a moment while one page goes and the next is laid
    // out, or a menu closes. When what had focus is gone, Android gives it to
    // the first thing on the screen, which was the rail: it flashed open on
    // every book, and a second press of OK opened the player.
    val between = remember { FocusRequester() }
    var betweenPages by remember { mutableStateOf(false) }
    // Where the remote was on the page, and how each page was left (TvKeep.kt).
    val keeper = remember { TvFocusKeeper() }
    val kept = remember { TvKept() }
    var pageFocused by remember { mutableStateOf(false) }
    // Counts picks in the rail: each opens its page afresh, the one that's up too.
    var picked by remember { mutableIntStateOf(0) }
    /** What an arrow up or down finds in the rail from the page, or the other way: nothing. Focus nobody had goes to [between]. */
    fun strayFocus(): FocusRequester =
        if (rail.focused || pageFocused) FocusRequester.Cancel else {
            betweenPages = true
            between
        }

    // Asked for from outside: once what was playing is back, if the app has only just started.
    LaunchedEffect(openPlayer) {
        if (openPlayer == 0) return@LaunchedEffect
        kotlinx.coroutines.withTimeoutOrNull(10_000) { player.currentBookId.first { it != null } } ?: return@LaunchedEffect
        menuFor = null; storeMenu = null; removing = null; lost = null; record = null; onPhone = null; goalOpen = false; signingIn = false
        playerOpen = true
    }

    // A book or a collection that has gone (removed on the phone, say) closes its page.
    LaunchedEffect(page, everything, loaded) {
        if (!loaded) return@LaunchedEffect
        val gone = when (page) {
            is TvPage.Mine -> everything.none { it.id == page.id }
            is TvPage.Collection -> everything.none { it.collection == page.name }
            else -> false
        }
        if (gone) pages = pages.dropLast(1)
    }

    // ------------------------------------------------------- what books do

    /** Plays [book], [from] a place in it if there is one, or says what it needs. */
    fun play(book: Book, from: Long? = null) {
        scope.launch {
            // On a drive that isn't plugged in, it would open the player on a
            // book that never starts.
            if (!app.deviceBooks.reachable(book)) {
                lost = book
                return@launch
            }
            if (from == null) player.play(book) else player.playFrom(book, from)
            playerOpen = true
        }
    }
    fun toggleFinished(book: Book) {
        val done = book.finished
        val current = book.id == nowPlaying?.id
        if (done) {
            library.markUnfinished(book.id)
            if (current) player.seekTo(0L)
        } else {
            if (current && isPlaying) player.togglePlayPause()
            library.markFinished(book.id)
            if (current && book.durationMs > 0) player.seekTo(book.durationMs)
        }
        toast.show(if (done) tr("Marked as unfinished") else tr("Marked as finished"), book.coverPath.orEmpty())
    }
    fun remove(book: Book) {
        player.forget(book.id)
        app.covers.delete(book.coverPath)
        app.ownCovers.forget(book.id)
        library.remove(book.id)
        toast.show(tr("Removed from library"))
    }
    fun toggleWant(book: CatalogBook) {
        val added = app.wishlist.toggle(book)
        toast.show(if (added) tr("Added to Want to Listen") else tr("Removed from Want to Listen"), book.coverUrl.orEmpty())
    }
    val booksOnTv = rememberBooksOnTv(app, toast)
    // Looked for again each time the app comes up, for a drive put in since.
    val deviceBooks by settings.deviceBooks.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, deviceBooks) {
        if (deviceBooks) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val added = app.deviceBooks.look()
            if (added > 0) toast.show(if (added == 1) tr("1 book added") else tr("{0} books added", added))
        }
    }

    // ------------------------------------------------------- its colors

    // The whole shell takes its color from what's playing, as the phone's
    // pages do. On a large panel this matters more, not less.
    val art = nowPlaying?.coverPath.orEmpty()
    val cover = rememberTvColors(art)
    // A picture behind the pages, if one's been picked (TvBackground.kt).
    val wish = rememberTvWish(app)
    val sceneryMoves by settings.backgroundMotion.collectAsStateWithLifecycle()
    val calm = rememberCalm()
    val weatherColoring by settings.weatherColoring.collectAsStateWithLifecycle()
    val colors = tvColorsOver(cover, wish, weatherColoring)
    val scenery = remember { SceneryState() }
    var screen by remember { mutableStateOf(IntSize.Zero) }
    KeepStill(scenery, wish, screen, moving = sceneryMoves && !calm)
    // What a picture that's drawn on the page's own ground has behind it, for the glass over it.
    SideEffect { scenery.bare = colors.background }

    // Updates: a quiet check at launch (at most twice a day), and a dot on
    // Settings when one is waiting.
    val updateWaiting by app.updates.banner.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.updates.checkIfDue() }

    // ------------------------------------------------------- where the remote is

    // Focus has to start somewhere. Without this the first press goes nowhere
    // and the screen looks frozen.
    LaunchedEffect(Unit) {
        betweenPages = true
        between.requestWhenReady()
    }
    val empty = loaded && everything.isEmpty()
    // Focus goes to the page whenever what's on it changes, a frame after it
    // has, rather than by the rail during its own click (requestWhenReady).
    // Closing the player drops focus the same way, so it's caught here too.
    LaunchedEffect(picked, tab, page, playerOpen, loaded, empty && (tab == TvTab.LISTEN || tab == TvTab.LIBRARY)) {
        // The player closing leaves the same page there, and the remote goes
        // back to the book it was opened from. A book's page is a lot to lay
        // out on a slow TV: it's given time.
        if (!playerOpen && !keeper.back() && !contentFocus.requestWhenReady(attempts = 24)) railFocus.requestWhenReady()
    }
    // A menu closing puts it back on what the menu was held open from.
    // (Discover's looks after its own: its card may have left.)
    val menuOver = menuFor != null || removing != null || lost != null || record != null || onPhone != null || goalOpen || signingIn
    val menuUp = menuOver || storeMenu != null
    LaunchedEffect(menuOver) {
        if (!menuOver && !playerOpen && !keeper.back()) contentFocus.requestWhenReady(attempts = 24)
    }
    // And whatever else leaves it between pages (the row it was on went), it
    // isn't left there.
    LaunchedEffect(betweenPages, menuUp, playerOpen) {
        if (!betweenPages || menuUp || playerOpen) return@LaunchedEffect
        delay(1_100)
        if (!keeper.back() && !contentFocus.requestWhenReady()) railFocus.requestWhenReady()
    }

    val ground = remember(colors) { artworkGround(colors) }
    val covered = page?.covers == true

    // Which screen is up, for a crash report (CrashLog.noteState).
    val context = LocalContext.current
    LaunchedEffect(tab, page?.let { it::class }, playerOpen, isPlaying) {
        CrashLog.noteState(
            context,
            buildString {
                append("tv ").append(tab.name.lowercase())
                when (page) {
                    is TvPage.Mine -> append(" book")
                    is TvPage.Store -> append(" store book")
                    is TvPage.Collection -> append(" collection")
                    null -> Unit
                }
                if (playerOpen) append(" player")
                if (isPlaying) append(" playing")
            }
        )
    }

    // The living blur holds still while the remote is in use, and moves again
    // a moment after the last press: redrawing a full-screen blur every frame
    // while pages scroll leaves a small TV box too little to scroll with.
    var navigating by remember { mutableStateOf(false) }
    // The screen goes dark some minutes into a book (TvRest.kt).
    val rest = remember { TvRest() }
    val dims by settings.dimWhileListening.collectAsStateWithLifecycle()
    val navReset = remember { arrayOfNulls<Job>(1) }

    TvCoverTones(colors) {
    CompositionLocalProvider(LocalBringIntoViewSpec provides rememberTvBringIntoView(), LocalTvRest provides rest) {
    // Material Glass: what the open rail lies over, and what a menu does.
    // Each is only kept while there's something on it.
    val under = rememberPageBackdrop(colors.background)
    val shell = rememberPageBackdrop(colors.background)
    val scrim = if (LocalLiquid.current != null) 0.30f else 0.38f
    val behind = scenery.takeIf { wish != null && !covered }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { screen = it }
            .background(ground)
            .onPreviewKeyEvent { e ->
                if (rest.sees(e)) return@onPreviewKeyEvent true
                if (e.type == KeyEventType.KeyDown) {
                    // Set only when it changes, so holding a key recomposes
                    // nothing; the reset moves with each press.
                    if (!navigating) navigating = true
                    navReset[0]?.cancel()
                    navReset[0] = scope.launch {
                        delay(TV_NAVIGATING_MS)
                        navigating = false
                    }
                    // The remote's own play button, wherever you are.
                    if (e.nativeKeyEvent.repeatCount == 0 && nowPlaying != null) when (e.key) {
                        Key.MediaPlayPause -> { player.togglePlayPause(); return@onPreviewKeyEvent true }
                        Key.MediaPlay -> { if (!isPlaying) player.togglePlayPause(); return@onPreviewKeyEvent true }
                        Key.MediaPause, Key.MediaStop -> { if (isPlaying) player.togglePlayPause(); return@onPreviewKeyEvent true }
                        Key.MediaNext -> { player.stepChapter(+1); return@onPreviewKeyEvent true }
                        Key.MediaPrevious -> { player.stepChapter(-1); return@onPreviewKeyEvent true }
                        Key.MediaFastForward, Key.MediaSkipForward -> { player.skip(forward = true); return@onPreviewKeyEvent true }
                        Key.MediaRewind, Key.MediaSkipBackward -> { player.skip(forward = false); return@onPreviewKeyEvent true }
                        else -> Unit
                    }
                }
                false
            }
    ) {
        Box(Modifier.fillMaxSize().liquidBackdrop(if (menuUp) shell else null)) {
        Box(Modifier.fillMaxSize().liquidBackdrop(under, wanted = rail.live)) {
        // The pages move too: the cover's living blur, darkened evenly (see
        // TvCoverBackdrop). A book's page draws its own, so this one steps
        // aside for it. Under the open player, the open rail or a menu every
        // backdrop holds still, and so does the glass over it.
        TvMoves(rail, otherwise = { !playerOpen && !navigating && !menuUp && !rest.on }) {
        CompositionLocalProvider(
            LocalTvFocusKeeper provides keeper,
            LocalTvKept provides kept,
            LocalTvRail provides railFocus,
            LocalScenery provides behind
        ) {
        if (behind != null) TvMovingScenery(scenery)
        else if (!covered && art.isNotBlank()) TvCoverBackdrop(url = art, colors = cover, even = true)
        // A book's page paints its own backdrop, so it's laid out edge to edge
        // and runs under the rail; only what's on it is inset. Every other
        // page starts after the rail, at rest: the open one slides over it.
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = if (covered) 0.dp else TvSpacing.railCollapsed)
                .onFocusChanged { pageFocused = it.hasFocus }
                .focusProperties {
                    enter = { way -> if (way == FocusDirection.Up || way == FocusDirection.Down) strayFocus() else FocusRequester.Default }
                }
                .focusGroup()
        ) {
            Box(
                Modifier
                    .padding(start = if (covered) TvSpacing.railCollapsed else 0.dp)
                    .size(1.dp)
                    .focusRequester(between)
                    .onFocusChanged { if (!it.isFocused) betweenPages = false }
                    // Only while it's wanted: the remote never comes across it.
                    .focusProperties { canFocus = betweenPages }
                    .focusTarget()
            )
            key(picked, pages.size) { when (page) {
                is TvPage.Mine -> everything.firstOrNull { it.id == page.id }?.let { book ->
                    val current = book.id == nowPlaying?.id
                    TvBookScreen(
                        book = book,
                        isCurrent = current,
                        isPlaying = isPlaying,
                        position = { positionState.value },
                        focusRequester = contentFocus,
                        onPlay = { play(book) },
                        onPlayChapter = { play(book, it.startMs) },
                        onStartOver = { play(book, 0L) },
                        onToggleFinished = { toggleFinished(book) },
                        onMenu = { menuFor = book.id },
                        leadingInset = TvSpacing.railCollapsed
                    )
                }
                is TvPage.Store -> TvStoreScreen(
                    initial = page.book,
                    library = index,
                    wantedKeys = remember(wanted) { wanted.map { it.key }.toSet() },
                    hidden = hidden,
                    exclude = remember(pages) { pages.filterIsInstance<TvPage.Store>().map { it.book.key }.toSet() },
                    focusRequester = contentFocus,
                    onToggleWant = ::toggleWant,
                    onOpen = { open(TvPage.Store(it)) },
                    onOpenOwned = { open(TvPage.Mine(it.id)) },
                    onMenu = { storeMenu = it },
                    onPhone = { onPhone = it },
                    leadingInset = TvSpacing.railCollapsed
                )
                is TvPage.Collection -> TvCollectionScreen(
                    name = page.name,
                    books = remember(books, page) { books.filter { it.collection == page.name } },
                    colors = colors,
                    focusRequester = contentFocus,
                    onOpen = { open(TvPage.Mine(it.id)) },
                    onBookMenu = { menuFor = it.id }
                )
                null -> when (tab) {
                    TvTab.LISTEN, TvTab.LIBRARY -> when {
                        !loaded -> Box(Modifier.fillMaxSize().focusRequester(contentFocus).tvHoldsRemote().focusable())
                        empty && waiting.isEmpty() -> TvNothingYet(account, app.account.tv.configured, app, colors, contentFocus, onSignIn = { signingIn = true }, onBooksOnTv = booksOnTv)
                        tab == TvTab.LISTEN && !empty -> TvListenScreen(
                            books = everything,
                            colors = colors,
                            focusRequester = contentFocus,
                            goal = remember(days, goalMinutes, showGoal) { if (showGoal) app.stats.goal(goalMinutes, days) else null },
                            showStreak = showStreak,
                            onPlay = { play(it) },
                            onOpen = { open(TvPage.Mine(it.id)) },
                            onBookMenu = { menuFor = it.id },
                            onGoal = { goalOpen = true }
                        )
                        else -> TvLibraryScreen(
                            books = books,
                            group = group,
                            onGroup = settings::setGroup,
                            waiting = waiting,
                            colors = colors,
                            focusRequester = contentFocus,
                            collectionCover = { app.collectionArt.urlFor(it, collectionCovers) },
                            onOpen = { open(TvPage.Mine(it.id)) },
                            onBookMenu = { menuFor = it.id },
                            onOpenCollection = { open(TvPage.Collection(it)) },
                            onOpenWaiting = { record = it }
                        )
                    }
                    TvTab.DISCOVER -> TvDiscoverScreen(
                        seeds = remember(everything) {
                            val begun = everything.filter { it.lastPlayedAt > 0 }.sortedByDescending { it.lastPlayedAt }
                            (begun.ifEmpty { everything.sortedByDescending { it.addedAt } }).take(6)
                        },
                        library = index,
                        wanted = wanted,
                        hidden = hidden,
                        colors = colors,
                        focusRequester = contentFocus,
                        onOpen = { open(TvPage.Store(it)) },
                        onMenu = { storeMenu = it }
                    )
                    TvTab.SEARCH -> TvSearchScreen(
                        books = books,
                        library = index,
                        wanted = remember(wanted) { wanted.map { it.key }.toSet() },
                        colors = colors,
                        focusRequester = contentFocus,
                        onOpenBook = { open(TvPage.Mine(it.id)) },
                        onBookMenu = { menuFor = it.id },
                        onOpenStore = { open(TvPage.Store(it)) },
                        onStoreMenu = { storeMenu = it }
                    )
                    TvTab.SETTINGS -> TvSettingsScreen(
                        settings = settings,
                        library = remember(books, nowPlaying?.id, collectionCovers) {
                            TvLittleLibrary(
                                items = libraryItems(books).take(TV_COLUMNS * 2),
                                count = books.size,
                                collectionCover = { app.collectionArt.urlFor(it, collectionCovers) },
                                book = nowPlaying,
                                progress = if (durationMs > 0) (positionState.value.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                            )
                        },
                        colors = colors,
                        focusRequester = contentFocus,
                        updateWaiting = updateWaiting != null,
                        signingIn = signingIn,
                        onSignIn = { signingIn = true },
                        onBooksOnTv = booksOnTv
                    )
                    // Opens the player rather than a page, so it never gets here.
                    TvTab.PLAYING -> Unit
                }
            } }
        }
        }
        }

        // The page dims while the rail is open, so the panel reads as on top.
        // Alpha is applied in the layer, so the animation only redraws.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = rail.open().coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = scrim))
        )
        }

        CompositionLocalProvider(LocalScenery provides behind) {
            val chapter by remember(nowPlaying?.id, nowPlaying?.chapters) {
                derivedStateOf { nowPlaying?.chapterNow(positionState.value).orEmpty() }
            }
            TvRail(
                rail = rail,
                tab = tab,
                colors = colors,
                book = nowPlaying,
                chapter = chapter.ifBlank { nowPlaying?.author.orEmpty() },
                isPlaying = isPlaying,
                progress = { if (durationMs > 0) positionState.value.toFloat() / durationMs else 0f },
                updateWaiting = updateWaiting != null,
                under = under,
                stop = railFocus,
                onStray = { strayFocus() },
                // Back to what it was on, or the page's first.
                onLeave = { if (!keeper.back()) runCatching { contentFocus.requestFocus() } },
                onPlaying = { playerOpen = true },
                onPick = { entry ->
                    // Picked here, a page starts from its top; Back opens it as it was left.
                    entry.keptAs?.let(kept::startOver)
                    picked++
                    pages = emptyList()
                    tab = entry
                }
            )
        }

        AnimatedVisibility(
            visible = playerOpen && nowPlaying != null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(160))
        ) {
            // In its cover's colors, whatever the pages are in.
            nowPlaying?.let { live ->
                // Its place is written down every few seconds while it plays, and the player shows the live one.
                val book = remember(live.copy(positionMs = 0L, lastPlayedAt = 0L, shelvedAt = 0L)) { live }
                TvMoves(rail, otherwise = { !navigating && !rest.on }) { TvCoverTones(cover) { TvPlayerScreen(book, app, cover, open = playerOpen, onClose = { playerOpen = false }) } }
            }
        }
        }

        // ------------------------------------------------------- over the pages
        CompositionLocalProvider(LocalTvBehind provides shell) {
        menuFor?.let { id -> everything.firstOrNull { it.id == id } }?.let { book ->
            TvBookMenu(
                book = book,
                onDismiss = { menuFor = null },
                onPlay = { play(book) },
                onOpen = if (page == TvPage.Mine(book.id)) null else ({ open(TvPage.Mine(book.id)) }),
                onToggleFinished = { toggleFinished(book) },
                onShelve = if (tab == TvTab.LISTEN && page == null && book.inProgress) ({ library.shelve(book.id) }) else null,
                onRemove = { removing = book }
            )
        }
        removing?.let { book ->
            TvConfirmDialog(
                title = tr("Remove {0}?", book.title),
                message = if (account.signedIn) tr("It goes from your library on every device signed in to this account. Its files stay where they are.")
                else tr("It goes from your library. Its files stay where they are."),
                confirmLabel = tr("Remove"),
                colors = colors,
                onConfirm = { remove(book) },
                onDismiss = { removing = null }
            )
        }
        lost?.let { TvDrivePanel(it) { lost = null } }
        record?.let { TvWaitingPanel(it) { record = null } }
        onPhone?.let { TvPhonePanel(it) { onPhone = null } }
        if (goalOpen) TvGoalPanel(
            goalMinutes, colors,
            onChoose = {
                settings.setDailyGoal(it)
                goalOpen = false
            },
            onDismiss = { goalOpen = false }
        )
        storeMenu?.let { ask ->
            TvStoreMenu(
                book = ask.book,
                wanted = wanted.any { it.key == ask.book.key },
                onDismiss = {
                    storeMenu = null
                    ask.onClosed(false)
                    if (tab != TvTab.DISCOVER || page != null) scope.launch { if (!keeper.back()) contentFocus.requestWhenReady(attempts = 24) }
                },
                onToggleWant = {
                    storeMenu = null
                    toggleWant(ask.book)
                    ask.onClosed(true)
                    if (tab != TvTab.DISCOVER || page != null) scope.launch { if (!keeper.back()) contentFocus.requestWhenReady(attempts = 24) }
                },
                onNotInterested = if (!ask.canHide) null else ({
                    storeMenu = null
                    app.wishlist.hide(ask.book)
                    toast.show(tr("Removed from Discover"), ask.book.coverUrl.orEmpty())
                    ask.onClosed(true)
                    if (tab != TvTab.DISCOVER || page != null) scope.launch { if (!keeper.back()) contentFocus.requestWhenReady(attempts = 24) }
                })
            )
        }
        if (signingIn) TvSignInOverlay(
            colors = colors,
            onDone = {
                signingIn = false
                toast.show(tr("Signed in"))
            },
            onDismiss = { signingIn = false }
        )
        }
        TvToastHost(toast, accent = colors.chromeButton)
        TvResting(rest, dims, nowPlaying, isPlaying) { positionState.value }
    }
    }
    }

    BackHandler(enabled = playerOpen) { playerOpen = false }
    BackHandler(enabled = !playerOpen && pages.isNotEmpty()) { pages = pages.dropLast(1) }
    BackHandler(enabled = !playerOpen && pages.isEmpty() && tab != TvTab.LISTEN) { tab = TvTab.LISTEN }
}

/** How long after the last press the remote still counts as in use (see `navigating` in TvRoot). */
private const val TV_NAVIGATING_MS = 900L

/**
 * No books: how they get here. Signing in brings the phone's; the other way is
 * audiobooks on the TV itself or on a drive in it.
 */
@Composable
private fun TvNothingYet(
    account: AccountState,
    canSignIn: Boolean,
    app: GlassBookApp,
    colors: ArtworkColors,
    focusRequester: FocusRequester,
    onSignIn: () -> Unit,
    onBooksOnTv: () -> Unit
) {
    val looking by app.deviceBooks.state.collectAsStateWithLifecycle()
    val busy = looking is DeviceBooks.State.Looking
    val signIn = canSignIn && (!account.signedIn || account.needsSignIn)
    TvEmpty(
        title = if (account.syncing) tr("Getting your library…") else tr("Your books go here"),
        body = when {
            account.syncing -> ""
            signIn -> tr("Sign in with Google for the library on your phone, or play audiobooks that are on this TV or a USB drive.")
            account.signedIn -> tr("There's no library in this account yet. Sign in with Google in GlassBook on your phone, and it comes here.")
            else -> tr("Play audiobooks that are on this TV or a USB drive.")
        },
        colors = colors,
        focusRequester = focusRequester
    ) { first ->
        if (signIn) TvPillButton(tr("Sign in with Google"), Icons.Filled.Person, colors, first, filled = true, onClick = onSignIn)
        else if (account.signedIn) TvPillButton(tr("Sync now"), Icons.Filled.Sync, colors, first, filled = true, busy = account.syncing) { app.account.syncNow() }
        TvPillButton(tr("Books on This TV"), Icons.Filled.Usb, colors, if (signIn || account.signedIn) Modifier else first, filled = !signIn && !account.signedIn, busy = busy) {
            if (!busy) onBooksOnTv()
        }
    }
}

/** A book whose file isn't there: its drive has been taken out. */
@Composable
private fun TvDrivePanel(book: Book, onDismiss: () -> Unit) {
    val own = rememberTvColors(book.coverPath.orEmpty())
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady() }
    TvCoverTones(own) {
        TvMenuPanel(
            book.coverPath.orEmpty(), book.title, book.author, own, onDismiss,
            text = tr("Its file can't be found on this TV. If it's on a USB drive, plug the drive in and try again."), lines = 5
        ) { TvMenuPiece(Icons.Filled.Check, tr("OK"), Modifier.fillMaxWidth().focusRequester(first)) { onDismiss() } }
    }
}

/** Turns Books on This TV on and looks for them, asking Android first if it has to. */
@Composable
private fun rememberBooksOnTv(app: GlassBookApp, toast: TvToastState): () -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    fun look() {
        val was = app.settings.deviceBooks.value
        app.settings.setDeviceBooks(true)
        // Turned on, the shell looks by itself (above); on already, it's asked to again.
        if (was) scope.launch {
            val added = app.deviceBooks.look()
            toast.show(if (added == 0) tr("No new books found") else if (added == 1) tr("1 book added") else tr("{0} books added", added))
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) look()
        else {
            // Turned down for good, Android no longer asks: its own page for the app has the switch.
            val again = context.findActivity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, app.deviceBooks.permission) } == true
            toast.show(tr("Allow Music and audio for GlassBook in your TV's settings"))
            if (!again) runCatching {
                context.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }
        }
    }
    return { if (app.deviceBooks.allowed()) look() else ask.launch(app.deviceBooks.permission) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
