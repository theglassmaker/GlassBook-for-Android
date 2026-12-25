package com.glassbook.app.ui

import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.History
import com.glassbook.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.GoalStats
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.data.chapterAt
import com.glassbook.app.ui.seaglass.rowCard
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.seaglass.seaCoverPool

/**
 * Listen Now, one page you scroll up and down: the book you're in the middle
 * of as a large card, the other books you've started as rows under it, the
 * daily goal, the newest books as rows in their covers' colors, then Want to
 * Listen.
 */
@Composable
fun HomeScreen(
    books: List<Book>,
    loaded: Boolean,
    bottomInset: Dp,
    /** Add books, as a tray growing out of the + (1.4); null from the empty page's button. */
    onAddBook: (MenuAnchor?) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBook: (Book) -> Unit,
    onPlayBook: (Book) -> Unit,
    /** Today against the daily goal, and the streak (1.2). */
    goal: GoalStats,
    /** Whether the goal shows the streak (1.4). */
    showStreak: Boolean = true,
    /** Settings › Library › Daily Goal (1.4): off, no goal card. */
    showGoal: Boolean = true,
    onOpenGoal: () -> Unit,
    /** Discover's Want to Listen, the newest few (1.2). */
    wanted: List<CatalogBook>,
    onOpenStore: (CatalogBook) -> Unit,
    onStoreMenu: (CatalogBook) -> Unit,
    onOpenWantList: () -> Unit,
    onOpenLibrary: () -> Unit
) {
    val gridState = rememberLazyGridState()
    val nowPlaying = LocalNowPlaying.current
    val haptics = rememberHaptics()
    // Glass: the page, recorded for the bar's buttons to be glass over it.
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(MaterialTheme.colorScheme.background)
    val pageHaze = rememberPageHaze()
    OnTabAgain(gridState)
    val collapse = rememberTitleCollapse({ gridState.firstVisibleItemIndex }, { gridState.firstVisibleItemScrollOffset })
    val scrolled by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
    }

    val inProgress = remember(books) { books.filter { it.inProgress }.sortedByDescending { it.lastPlayedAt } }
    val recent = remember(books) { books.sortedByDescending { it.addedAt }.take(RecentCount) }

    fun open(book: Book) {
        haptics.play(Haptic.Tap)
        onOpenBook(book)
    }

    // Play, or pause the book that's playing (its button shows pause).
    fun play(book: Book) {
        haptics.play(if (nowPlaying?.isPlaying(book.id) == true) Haptic.Pause else Haptic.Resume)
        onPlayBook(book)
    }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            state = gridState,
            modifier = Modifier
                .followTheme()
                .fillMaxSize()
                .hazeSource(pageHaze)
                .widthIn(max = ContentMaxWidth)
                .align(Alignment.TopCenter)
                .liquidBackdrop(pageGlass),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomInset + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Spacer(Modifier.statusRoomPadding().height(PageTitleTop))
                    Text(
                        text = tr("Listen Now"),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.bigTitleFade { collapse.value }
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }

            if (!loaded) {
                item(key = "skeleton-hero", span = { GridItemSpan(maxLineSpan) }) {
                    ShimmerBox(Modifier.fillMaxWidth().height(172.dp), RoundedCornerShape(28.dp))
                }
                items(4, key = { "skeleton-$it" }) { BookTileSkeleton(it) }
            } else if (books.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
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
                        Pill(label = tr("Add books"), active = true, onClick = { onAddBook(null) })
                    }
                }
            }

            inProgress.firstOrNull()?.let { lead ->
                item(key = "lead", span = { GridItemSpan(maxLineSpan) }) {
                    LeadCard(
                        book = lead,
                        onOpen = { open(lead) },
                        onPlay = { play(lead) },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            if (inProgress.size > 1) {
                item(key = "continue-label", span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader(tr("Continue listening"), Modifier.padding(top = 14.dp))
                }
                // Two groups side by side on a wide screen, as Recently added is:
                // one row the width of a phone on its side was mostly bar.
                item(key = "continue", span = { GridItemSpan(maxLineSpan) }) {
                    BookGroup(inProgress.drop(1), Modifier.animateItem()) { book, first, last, m ->
                        BookRow(
                            book, first, last, slot = "row", place = BookMenuPlace.LISTEN_NOW, progress = true,
                            onOpen = { open(book) }, onPlay = { play(book) }, modifier = m
                        )
                    }
                }
            }

            /*
             * 1.2: Listen Now is about your listening, and Library about what
             * you have: today's goal with the streak, and Want to Listen.
             */
            if (loaded && books.isNotEmpty()) {
                if (inProgress.isEmpty()) {
                    item(key = "start", span = { GridItemSpan(maxLineSpan) }) {
                        NothingInProgress(onOpenLibrary, Modifier.animateItem())
                    }
                }
                if (showGoal) item(key = "goal", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.animateItem().padding(top = 2.dp)) {
                        GoalCard(
                            stats = goal,
                            onClick = {
                                haptics.play(Haptic.Tap)
                                onOpenGoal()
                            },
                            showStreak = showStreak
                        )
                    }
                }
            }

            /*
             * 1.3: Recently added is back, between the goal and Want to
             * Listen, as rows rather than the Library's grid of covers: each
             * book on a card in its own cover's color, with its length and a
             * play button. Two groups side by side on a wide screen.
             */
            if (loaded && recent.isNotEmpty()) {
                item(key = "recent-label", span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader(
                        tr("Recently added"),
                        Modifier.padding(top = 14.dp),
                        trailing = if (books.size > RecentCount) {
                            {
                                Text(
                                    text = tr("See all"),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptics.play(Haptic.Tap)
                                            onOpenLibrary()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        } else {
                            null
                        }
                    )
                }
                item(key = "recent", span = { GridItemSpan(maxLineSpan) }) {
                    BookGroup(recent, Modifier.animateItem()) { book, first, last, m ->
                        BookRow(
                            book, first, last, slot = "recent",
                            detail = listOf(book.author, book.durationMs.takeIf { it > 0L }?.let { timeLeft(it) }).filterNot { it.isNullOrBlank() }.joinToString(" · "),
                            onOpen = { open(book) }, onPlay = { play(book) }, modifier = m
                        )
                    }
                }
            }

            if (loaded && wanted.isNotEmpty()) {
                item(key = "want-label", span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader(
                        tr("Want to Listen"),
                        Modifier.padding(top = 14.dp),
                        trailing = {
                            Text(
                                text = tr("See all"),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptics.play(Haptic.Tap)
                                        onOpenWantList()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    )
                }
                items(wanted.take(4), key = { "want-${it.key}" }) { item ->
                    StoreTile(
                        book = item,
                        onOpen = {
                            haptics.play(Haptic.Tap)
                            onOpenStore(item)
                        },
                        slot = "listen",
                        saved = true,
                        onLongClick = {
                            haptics.play(Haptic.ToggleOn)
                            onStoreMenu(item)
                        },
                        modifier = Modifier.animateItem().padding(bottom = 8.dp)
                    )
                }
            }
        }

        TopGlassFade(
            hazeState = pageHaze,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )

        val addAnchor = rememberMenuAnchor()

        TopBar(
            title = tr("Listen Now"),
            collapse = collapse,
            actions = listOfNotNull(
                BarAction(Icons.Outlined.History, tr("History"), onClick = onOpenHistory).takeIf { books.any { it.lastPlayedAt > 0L } },
                BarAction(Icons.Filled.Add, tr("Add books"), anchor = addAnchor) { onAddBook(addAnchor) }
            ),
            page = pageGlass
        )
    }
}

/**
 * The book you were listening to last, large: its cover over a blur of
 * itself, the chapter you're in, the title and author, how far you are, and a
 * big play button in the cover's own color.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LeadCard(
    book: Book,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberFadingColors(book.coverPath)
    // Sea Glass and Material Glass: a card with the cover's color in it, ink
    // from the theme. Original: the cover's blur all over, text colors from
    // what's actually under the text.
    val glass = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones
    val glassLook = com.glassbook.app.ui.seaglass.LocalSea.current != null || glass != null
    val coverInk = rememberCardInk(book.coverPath)
    val scheme = MaterialTheme.colorScheme
    val ink = if (glassLook) coverInk.copy(
        ground = scheme.background,
        content = scheme.onSurface,
        contentVariant = scheme.onSurfaceVariant,
        accent = if (glass != null) scheme.primary else scheme.onSurface
    ) else coverInk
    val chapter = remember(book.positionMs, book.chapters) {
        book.chapters.chapterAt(book.positionMs)?.takeIf { book.hasChapters }
    }
    val chapterIndex = chapter?.let { book.chapters.indexOf(it) } ?: -1
    val (fill, glyph) = remember(colors, ink) { colors.playButton(page = ink.ground) }
    val flight = slotKey(book.id, "lead")
    // Held, the card lifts off the page and its menu grows out of it (1.4).
    var menuOpen by remember { mutableStateOf(false) }
    val anchor = rememberMenuAnchor()

    Box(
        modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .menuAnchor(anchor, 28.dp)
            .then(
                if (glass != null) groupedRow(rowColor(colors), playing = false, first = true, last = true) ?: Modifier
                else if (glassLook) Modifier.rowCard(colors.meshAccent, 28.dp)
                else Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(ink.ground)
            )
            .holdForMenu(
                anchor = anchor,
                onClick = {
                    CoverFlight.key = flight
                    onOpen()
                },
                onHold = if (bookMenuAvailable()) ({ menuOpen = true }) else null
            )
    ) {
        BookMenuFor(
            book = book,
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            anchor = PressedAnchor,
            place = BookMenuPlace.LISTEN_NOW
        )
        if (!glassLook) {
            ArtworkBackdrop(url = book.coverPath, modifier = Modifier.matchParentSize(), fade = false)
            Box(Modifier.matchParentSize().background(ink.veil))
        }
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(
                    url = book.coverPath,
                    sizeDp = 124.dp,
                    corner = 18.dp,
                    modifier = Modifier
                        .seaCoverPool(book.coverPath.orEmpty(), 18.dp, strength = 0.8f)
                        .flightSource(flight, RoundedCornerShape(18.dp))
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    if (chapter != null) {
                        Text(
                            text = tr("Chapter {0} of {1}", chapterIndex + 1, book.chapters.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = ink.contentVariant,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(
                        text = book.title,
                        style = if (com.glassbook.app.ui.seaglass.LocalSea.current != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                        fontWeight = if (com.glassbook.app.ui.seaglass.LocalSea.current != null) null else FontWeight.Bold,
                        color = ink.content,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = book.author,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ink.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (chapter != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = chapter.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = ink.contentVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    HowFar(book.progress, ink.accent, ink.content.copy(alpha = 0.14f), Modifier.fillMaxWidth(), thick = 5.dp)
                    Spacer(Modifier.height(7.dp))
                    Row {
                        Text(
                            text = "${(book.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = ink.contentVariant
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = tr("{0} left", timeLeft(book.durationMs - book.positionMs)),
                            style = MaterialTheme.typography.labelMedium,
                            color = ink.contentVariant
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Box(
                    Modifier
                        .size(58.dp)
                        .then(
                            // Flat in the cover's color: the card is what stands out here.
                            if (glassLook) Modifier.buttonGlass(if (glass != null) glass.primary else fill, CircleShape, ButtonGlass.Filled)
                            else Modifier.clip(CircleShape).background(fill)
                        )
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center
                ) {
                    val playing = isPlayingNow(book.id)
                    Icon(
                        playPauseIcon(book.id),
                        contentDescription = if (playing) tr("Pause") else tr("Resume {0}", book.title),
                        tint = if (glass != null) glass.onPrimary else if (glassLook) buttonInk(glyph, ButtonGlass.Filled) else glyph,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

/**
 * Books as one group of rows, a hair apart; on a wide screen, two groups side
 * by side.
 */
@Composable
internal fun BookGroup(
    books: List<Book>,
    modifier: Modifier = Modifier,
    row: @Composable (book: Book, first: Boolean, last: Boolean, modifier: Modifier) -> Unit
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val columns = if (maxWidth >= 560.dp && books.size > 1) 2 else 1
        val each = (books.size + columns - 1) / columns
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            books.chunked(each.coerceAtLeast(1)).forEach { column ->
                Column(Modifier.weight(1f)) {
                    column.forEachIndexed { i, book ->
                        key(book.id) {
                            if (i > 0) RowGap()
                            row(book, i == 0, i == column.lastIndex, Modifier)
                        }
                    }
                }
            }
        }
    }
}

/** How many of the newest books Listen Now shows. */
private const val RecentCount = 6

/** Listen Now with books but none started: one way in. */
@Composable
private fun NothingInProgress(onOpenLibrary: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        SettingsGroup(null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("Nothing in progress"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Pill(label = tr("Library"), active = true, onClick = onOpenLibrary)
            }
        }
    }
}
