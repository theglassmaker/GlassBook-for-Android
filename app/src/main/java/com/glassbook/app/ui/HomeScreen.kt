package com.glassbook.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import dev.chrisbanes.haze.HazeState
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
    onAddBook: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBook: (Book) -> Unit,
    onPlayBook: (Book) -> Unit,
    /** Holding the big card or a Continue listening row (1.1): Mark as finished, Remove from Continue Listening. */
    onBookMenu: (Book) -> Unit,
    /** Today against the daily goal, and the streak (1.2). */
    goal: GoalStats,
    onOpenGoal: () -> Unit,
    /** Discover's Want to Listen, the newest few (1.2). */
    wanted: List<CatalogBook>,
    onOpenStore: (CatalogBook) -> Unit,
    onStoreMenu: (CatalogBook) -> Unit,
    onOpenWantList: () -> Unit,
    onOpenLibrary: () -> Unit,
    hazeState: HazeState
) {
    val gridState = rememberLazyGridState()
    val nowPlaying = LocalNowPlaying.current
    val haptics = rememberHaptics()
    // Glass: the page, recorded for the bar's buttons to be glass over it.
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(MaterialTheme.colorScheme.background)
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

    fun menu(book: Book) {
        haptics.play(Haptic.ToggleOn)
        onBookMenu(book)
    }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = ContentMaxWidth)
                .align(Alignment.TopCenter)
                .liquidBackdrop(pageGlass),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomInset + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Spacer(Modifier.statusBarsPadding().height(56.dp))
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
                        Pill(label = tr("Add books"), active = true, onClick = onAddBook)
                    }
                }
            }

            inProgress.firstOrNull()?.let { lead ->
                item(key = "lead", span = { GridItemSpan(maxLineSpan) }) {
                    LeadCard(
                        book = lead,
                        onOpen = { open(lead) },
                        onPlay = { play(lead) },
                        onMenu = { menu(lead) },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            if (inProgress.size > 1) {
                item(key = "continue-label", span = { GridItemSpan(maxLineSpan) }) {
                    SectionHeader(tr("Continue listening"), Modifier.padding(top = 14.dp))
                }
                items(inProgress.drop(1), key = { "row-${it.id}" }, span = { GridItemSpan(maxLineSpan) }) { book ->
                    ContinueRow(
                        book = book,
                        onOpen = { open(book) },
                        onPlay = { play(book) },
                        onMenu = { menu(book) },
                        modifier = Modifier.animateItem()
                    )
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
                item(key = "goal", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.animateItem().padding(top = 2.dp)) {
                        GoalCard(goal) {
                            haptics.play(Haptic.Tap)
                            onOpenGoal()
                        }
                    }
                }
            }

            /*
             * 1.3: Recently added is back, between the goal and Want to
             * Listen, as rows rather than the Library's grid of covers: each
             * book on a card in its own cover's color, with its length and a
             * play button. Two to a line on a wide screen.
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
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.animateItem()) {
                        val perLine = if (maxWidth >= 560.dp) 2 else 1
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            recent.chunked(perLine).forEach { line ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    line.forEach { book ->
                                        RecentRow(
                                            book = book,
                                            onOpen = { open(book) },
                                            onPlay = { play(book) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(perLine - line.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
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
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )

        TopBar(
            title = tr("Listen Now"),
            collapse = { collapse.value },
            actions = listOfNotNull(
                BarAction(Icons.Outlined.History, tr("History"), onOpenHistory).takeIf { books.any { it.lastPlayedAt > 0L } },
                BarAction(Icons.Filled.Add, tr("Add books"), onAddBook)
            ),
            backdrop = pageGlass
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
    onMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberArtworkColors(book.coverPath)
    // Sea Glass and Glass: a card of paper or frosted glass with the cover's
    // color washed in, ink from the theme. Original: the cover's blur all
    // over, text colors from what's actually under the text.
    val glassLook = com.glassbook.app.ui.seaglass.LocalSea.current != null || com.glassbook.app.ui.liquid.LocalLiquid.current != null
    val coverInk = rememberCardInk(book.coverPath)
    val scheme = MaterialTheme.colorScheme
    val ink = if (glassLook) coverInk.copy(
        ground = scheme.background,
        content = scheme.onSurface,
        contentVariant = scheme.onSurfaceVariant,
        accent = scheme.onSurface
    ) else coverInk
    val chapter = remember(book.positionMs, book.chapters) {
        book.chapters.chapterAt(book.positionMs)?.takeIf { book.hasChapters }
    }
    val chapterIndex = chapter?.let { book.chapters.indexOf(it) } ?: -1
    val (fill, glyph) = remember(colors, ink) { colors.playButton(page = ink.ground) }
    val flight = slotKey(book.id, "lead")

    Box(
        modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .then(
                if (glassLook) Modifier.rowCard(colors.meshAccent, 28.dp)
                else Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(ink.ground)
            )
            .combinedClickable(
                onClick = {
                    CoverFlight.key = flight
                    onOpen()
                },
                onLongClick = onMenu
            )
    ) {
        if (!glassLook) {
            ArtworkBackdrop(path = book.coverPath, modifier = Modifier.matchParentSize(), fade = false)
            Box(Modifier.matchParentSize().background(ink.veil))
        }
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(
                    path = book.coverPath,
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
                            text = tr("Chapter {0} of {1}", chapterIndex + 1, book.chapters.size).uppercase(),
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
                    LinearProgressIndicator(
                        progress = { book.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = ink.accent,
                        trackColor = ink.content.copy(alpha = 0.14f),
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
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
                        .shadow(10.dp, CircleShape)
                        .clip(CircleShape)
                        .background(fill)
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center
                ) {
                    val playing = isPlayingNow(book.id)
                    Icon(
                        playPauseIcon(book.id),
                        contentDescription = if (playing) tr("Pause") else tr("Resume {0}", book.title),
                        tint = glyph,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

/**
 * Another book you've started: a row on a card in its own cover's color, so
 * the stack reads as different books rather than one gray list.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueRow(
    book: Book,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (colors, _) = rememberArtworkPalette(book.coverPath)
    val flight = slotKey(book.id, "row")
    // Sea Glass and Glass: the row card (paper or frosted glass, the cover's
    // color washed in) with the theme's ink.
    val glassLook = com.glassbook.app.ui.seaglass.LocalSea.current != null || com.glassbook.app.ui.liquid.LocalLiquid.current != null
    val content = if (glassLook) MaterialTheme.colorScheme.onSurface else colors.content
    val contentVariant = if (glassLook) MaterialTheme.colorScheme.onSurfaceVariant else colors.contentVariant
    Row(
        modifier
            .fillMaxWidth()
            .rowCard(if (glassLook) colors.meshAccent else colors.elevated, 22.dp)
            .combinedClickable(
                onClick = {
                    CoverFlight.key = flight
                    onOpen()
                },
                onLongClick = onMenu
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(
            path = book.coverPath,
            sizeDp = 64.dp,
            corner = 12.dp,
            modifier = Modifier.flightSource(flight, RoundedCornerShape(12.dp))
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = com.glassbook.app.ui.seaglass.rowTitleStyle(),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = book.author,
                style = MaterialTheme.typography.bodySmall,
                color = contentVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { book.progress },
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = colors.accent,
                    trackColor = content.copy(alpha = 0.14f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = timeLeft(book.durationMs - book.positionMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = contentVariant
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                playPauseIcon(book.id),
                contentDescription = if (isPlayingNow(book.id)) tr("Pause") else tr("Play {0}", book.title),
                tint = colors.onAccent,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/** How many of the newest books Listen Now shows. */
private const val RecentCount = 6

/**
 * A newly added book (1.3): a compact row on a card in its cover's color,
 * with the title, the author, the length and play.
 */
@Composable
private fun RecentRow(
    book: Book,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (colors, _) = rememberArtworkPalette(book.coverPath)
    val flight = slotKey(book.id, "recent")
    val glassLook = com.glassbook.app.ui.seaglass.LocalSea.current != null || com.glassbook.app.ui.liquid.LocalLiquid.current != null
    val content = if (glassLook) MaterialTheme.colorScheme.onSurface else colors.content
    val contentVariant = if (glassLook) MaterialTheme.colorScheme.onSurfaceVariant else colors.contentVariant
    Row(
        modifier
            .rowCard(if (glassLook) colors.meshAccent else colors.elevated, 20.dp)
            .clickable {
                CoverFlight.key = flight
                onOpen()
            }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(
            path = book.coverPath,
            sizeDp = 54.dp,
            corner = 11.dp,
            modifier = Modifier.flightSource(flight, RoundedCornerShape(11.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = com.glassbook.app.ui.seaglass.rowTitleStyle(),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOf(book.author, book.durationMs.takeIf { it > 0L }?.let { timeLeft(it) })
                    .filterNot { it.isNullOrBlank() }
                    .joinToString(" \u00B7 "),
                style = MaterialTheme.typography.bodySmall,
                color = contentVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                playPauseIcon(book.id),
                contentDescription = if (isPlayingNow(book.id)) tr("Pause") else tr("Play {0}", book.title),
                tint = colors.onAccent,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(Modifier.width(4.dp))
    }
}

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
