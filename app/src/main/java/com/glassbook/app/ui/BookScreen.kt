package com.glassbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.Chapter
import dev.chrisbanes.haze.HazeState
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.seaglass.coverPool
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset

/**
 * A book's page: the cover large over its own blurred backdrop, the title,
 * the author, then the chapters.
 *
 * The Play button is the cover's background color, so it looks like part of
 * the jacket, falling back to the accent (and then black or white) only when
 * that wouldn't stand out from the page. The page ground starts from the
 * cover's bottom-edge color, so the blur and the page meet without a line.
 *
 * On a landscape tablet it's two panes: the cover and actions on the left,
 * about 42% of the width, and the chapters on the right.
 */
@Composable
fun BookScreen(
    book: Book,
    isCurrent: Boolean,
    position: () -> Long,
    bottomInset: Dp,
    onPlay: () -> Unit,
    onPlayChapter: (Chapter) -> Unit,
    onMatchOnline: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onBack: () -> Unit,
    hazeState: HazeState
) {
    val cover = rememberArtworkColors(book.coverPath)
    // Sea Glass swaps the page's colors for paper and the cover's glass (see
    // SeaPage); every part below reads them.
    val page = rememberSeaPage(cover)
    val colors = page.colors
    // Glass: the back button is real glass over the page.
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(colors.wash)
    val glassDark = colors.wash.luminance() < 0.5f
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    val haptics = rememberHaptics()
    val currentIndex by remember(book, isCurrent) {
        derivedStateOf {
            if (!isCurrent) -1
            else book.chapters.indexOfLast { position() >= it.startMs }.coerceAtLeast(0)
        }
    }

    CompositionLocalProvider(
        LocalContentColor provides colors.content,
        com.glassbook.app.ui.seaglass.LocalSeaTint provides page.glass
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .background(artworkGround(colors))
                // Sea Glass: the cover's glass color pooled behind the header,
                // two more of its colors coming in from the sides.
                .seaPageWash(page) { Offset(size.width / 2f, 240.dp.toPx()) }
        ) {
            // Read here, at the top of the scope. Inside a Row or a list item
            // these are out of reach: Compose's layout scopes hide an outer
            // scope's members from nested ones, which is what broke 0.5's build.
            val pageWidth = maxWidth
            val pageHeight = maxHeight
            // Cover and actions on the left, chapters on the right: on its
            // side (a phone too, from 1.2) or unfolded.
            val twoPane = (pageWidth > pageHeight && pageWidth >= 560.dp) || pageWidth >= 720.dp

            if (twoPane) {
                Row(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .fillMaxHeight()
                            .width(pageWidth * 0.42f)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = bottomInset)
                    ) {
                        BookHeader(book, colors, page, coverSize = minOf(pageWidth * 0.42f - 64.dp, pageHeight * 0.5f))
                        BookActions(book, colors, onPlay, onMatchOnline, onOpenBookmarks, haptics)
                        BookBlurb(book, colors)
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(1f)
                            .liquidBackdrop(pageGlass),
                        contentPadding = PaddingValues(top = 72.dp, bottom = bottomInset + 24.dp)
                    ) {
                        chapterItems(book, colors, currentIndex, onPlayChapter)
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .liquidBackdrop(pageGlass)
                        .widthIn(max = ContentMaxWidth)
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(bottom = bottomInset + 24.dp)
                ) {
                    item(key = "header") {
                        Column {
                            BookHeader(book, colors, page, coverSize = minOf(268.dp, pageWidth - 96.dp))
                            BookActions(book, colors, onPlay, onMatchOnline, onOpenBookmarks, haptics)
                            BookBlurb(book, colors)
                        }
                    }
                    chapterItems(book, colors, currentIndex, onPlayChapter)
                }
            }

            // The soft blur only once the header has scrolled away: over the
            // header itself it would only smear the artwork.
            TopGlassFade(
                hazeState = hazeState,
                pageColor = colors.wash,
                active = scrolled && !twoPane,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // A floating back button rather than a bar: the header already
            // names the book, and a bar's title would slide under it.
            PageButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                description = tr("Back"),
                page = page,
                pageGlass = pageGlass,
                glassDark = glassDark,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(start = 14.dp, top = 6.dp),
                onClick = onBack
            )
        }
    }
}

@Composable
private fun BookHeader(book: Book, colors: ArtworkColors, page: SeaPage, coverSize: Dp) {
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    // Each line's ink from what's under it: the cover's blur is still strong
    // behind the title and nearly gone behind the details.
    // (Sea Glass: on paper, the page's own ink.)
    val titleInk = rememberHeaderInk(book.coverPath, colors.wash, share = 0.45f)
    val authorInk = rememberHeaderInk(book.coverPath, colors.wash, share = 0.30f)
    val metaInk = rememberHeaderInk(book.coverPath, colors.wash, share = 0.15f)
    val titleColor = if (tokens != null) colors.content else titleInk.content
    val authorColor = if (tokens != null) colors.accent else authorInk.accent
    val metaColor = if (tokens != null) colors.contentVariant else metaInk.contentVariant
    Box(Modifier.fillMaxWidth()) {
        if (tokens == null) ArtworkBackdrop(path = book.coverPath, modifier = Modifier.matchParentSize())
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.statusBarsPadding().height(60.dp))
            Artwork(
                path = book.coverPath,
                sizeDp = coverSize,
                corner = 22.dp,
                modifier = Modifier
                    .then(
                        if (tokens != null && page.glass != null) Modifier.coverPool(page.glass, 22f, tokens.dark)
                        else Modifier
                    )
                    .flightTarget(RoundedCornerShape(22.dp))
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = book.title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = book.author,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = authorColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val meta = metaLine(book)
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = metaColor,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * One connected group, Cider's album actions: Play takes the wide middle,
 * bookmarks and matching the narrow ends, so the thing you came to do is
 * also the biggest target.
 */
@Composable
private fun BookActions(
    book: Book,
    colors: ArtworkColors,
    onPlay: () -> Unit,
    onMatchOnline: () -> Unit,
    onOpenBookmarks: () -> Unit,
    haptics: Haptics
) {
    val (playFill, playGlyph) = remember(colors) { colors.playButton(page = colors.wash) }
    val quiet = colors.content.copy(alpha = 0.12f)
    ButtonGroup(
        height = 58.dp,
        modifier = Modifier
            .padding(horizontal = 40.dp)
            .padding(top = 4.dp, bottom = 20.dp)
    ) {
        GroupButton(
            position = GroupPosition.Start,
            container = quiet,
            content = colors.content,
            icon = Icons.Filled.Bookmark,
            description = tr("Bookmarks"),
            iconSize = 22.dp
        ) {
            haptics.play(Haptic.Tap)
            onOpenBookmarks()
        }
        GroupButton(
            position = GroupPosition.Middle,
            container = playFill,
            content = playGlyph,
            icon = Icons.Filled.PlayArrow,
            label = if (book.positionMs > 1_000 && book.progress < 0.99f) tr("Resume") else tr("Play"),
            weight = 2.1f,
            iconSize = 24.dp
        ) {
            haptics.play(Haptic.Resume)
            onPlay()
        }
        GroupButton(
            position = GroupPosition.End,
            container = quiet,
            content = colors.content,
            icon = Icons.Filled.Sync,
            description = tr("Match online"),
            iconSize = 22.dp
        ) {
            haptics.play(Haptic.Tap)
            onMatchOnline()
        }
    }
}

@Composable
private fun BookBlurb(book: Book, colors: ArtworkColors) {
    val blurb = book.description?.takeIf { it.isNotBlank() } ?: return
    var expanded by remember(book.id) { mutableStateOf(false) }
    // The pressed highlight is a rounded box around the text with room to
    // spare. In 1.0 it was clipped to the text's own edges, and the rounded
    // corners shaved the first and last lines.
    Column(
        Modifier
            .padding(horizontal = 14.dp)
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { expanded = !expanded }
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(
            text = blurb,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.content.copy(alpha = 0.86f),
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (expanded) tr("Less") else tr("More"),
            style = MaterialTheme.typography.labelMedium,
            color = colors.accent,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

private fun LazyListScope.chapterItems(
    book: Book,
    colors: ArtworkColors,
    currentIndex: Int,
    onPlayChapter: (Chapter) -> Unit
) {
    if (book.chapters.isEmpty()) return
    item(key = "chapters-label") {
        SectionLabel(
            text = tr("{0} chapters", book.chapters.size).uppercase(),
            color = colors.contentVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
        )
    }
    itemsIndexed(book.chapters, key = { index, _ -> "chapter-$index" }) { index, chapter ->
        val active = index == currentIndex
        val end = book.endOf(chapter)
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onPlayChapter(chapter) }
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) colors.accent else colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${compactDuration(end - chapter.startMs)} (${clock(chapter.startMs)}-${clock(end)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.contentVariant
                )
            }
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = if (active) colors.accent else colors.content.copy(alpha = 0.45f),
                modifier = Modifier
                    .size(22.dp)
                    .alpha(if (active) 1f else 0.9f)
            )
        }
    }
}

// A length or a count never breaks across lines ("7H" on one, "20M" on the
// next): the spaces inside each are no-break spaces, so lines break only
// between the facts.
private fun metaLine(book: Book): String = listOfNotNull(
    book.narrator?.let { tr("Read by {0}", it).uppercase() },
    book.genre?.uppercase(),
    book.durationMs.takeIf { it > 0 }?.let { timeLeft(it).uppercase().replace(' ', '\u00A0') },
    book.sources.size.takeIf { it > 1 }?.let { tr("{0} files", it).uppercase().replace(' ', '\u00A0') }
).joinToString("  ·  ")
