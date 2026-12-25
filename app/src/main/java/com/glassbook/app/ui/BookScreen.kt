package com.glassbook.app.ui

import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import com.glassbook.app.ui.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.Chapter
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.seaglass.coverPool

/**
 * A book's page: the cover large over its own blurred backdrop, the title,
 * the author, then the chapters.
 *
 * The Play button is the cover's background color, so it looks like part of
 * the jacket, falling back to the accent (and then black or white) only when
 * that wouldn't stand out from the page. The page ground starts from the
 * cover's bottom-edge color, so the blur and the page meet without a line.
 *
 * On its side, or on a tablet, it's two panes: the cover, title and actions
 * on the left, about 42% of the width, sized to fit the screen's height so
 * Play and the ⋯ are always in reach; the description and the chapters on
 * the right. The page is drawn the full width, under the rail, and the
 * cover's blur covers the whole left side and dissolves across into the
 * ground (1.4: it used to stop in a line halfway across, the strip by the
 * rail was another color again, and the title ran off the bottom).
 */
@Composable
fun BookScreen(
    book: Book,
    isCurrent: Boolean,
    position: () -> Long,
    bottomInset: Dp,
    onPlay: () -> Unit,
    onPlayChapter: (Chapter) -> Unit,
    onOpenBookmarks: () -> Unit,
    onBack: () -> Unit,
    /** The playing chapter's bars move while it plays. */
    isPlaying: Boolean = false,
    /** Settings › Player › Full-Screen Cover goes for this page too: off, the cover is a card. */
    fullCover: Boolean = true
) {
    val cover = rememberFadingColors(book.coverPath)
    // Sea Glass swaps the page's colors for paper and the cover's glass, and
    // Material Glass for the cover's tones (see SeaPage); every part below
    // reads them.
    val page = rememberSeaPage(cover)
    val colors = page.colors
    val tones = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones
    val pageHaze = rememberPageHaze()
    // Material Glass: the back button is real glass over the page.
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(colors.wash)
    val glassDark = colors.wash.luminance() < 0.5f
    val listState = rememberLazyListState()
    val scrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    val haptics = rememberHaptics()
    val insets = LocalPageInsets.current
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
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
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // The page's ground, for the blur at its top to look at with the
            // rest: beside that blur, not round it. (Material Glass's wash is
            // the header's, and scrolls off with it.)
            Box(
                Modifier
                    .matchParentSize()
                    .hazeSource(pageHaze, zIndex = -1f)
                    .background(colors.background)
                    .then(if (tones == null) Modifier.background(artworkGround(colors)) else Modifier)
                    // Sea Glass: the cover's glass color pooled behind the header,
                    // two more of its colors coming in from the sides.
                    .seaPageWash(page) { Offset(size.width / 2f, 240.dp.toPx()) }
            )
            // Read here, at the top of the scope. Inside a Row or a list item
            // these are out of reach: Compose's layout scopes hide an outer
            // scope's members from nested ones, which is what broke 0.5's build.
            // The page is the full width, under the rail; its content is
            // what's left beside the rail and any cutout.
            val pageWidth = maxWidth - insets.start - insets.end
            val pageHeight = maxHeight
            // Cover and actions on the left, chapters on the right: on its
            // side (a phone too, from 1.2) or unfolded.
            val twoPane = (pageWidth > pageHeight && pageWidth >= 560.dp) || pageWidth >= 720.dp

            if (twoPane) {
                val paneWidth = pageWidth * 0.42f
                // The cover's blur down the whole left side, from the screen's
                // edge, dissolving across into the ground past the pane.
                if (tokens == null) {
                    ArtworkBackdrop(
                        url = book.coverPath,
                        fade = false,
                        fadeEnd = true,
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(insets.start + paneWidth + 140.dp)
                    )
                }
                // As big as the height allows once the title, the details
                // and the actions are counted in.
                val coverSize = minOf(paneWidth - 96.dp, pageHeight - 250.dp).coerceIn(120.dp, 320.dp)
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(start = insets.start, end = insets.end)
                ) {
                    Column(
                        Modifier
                            .fillMaxHeight()
                            .width(paneWidth)
                            .verticalScroll(rememberScrollState())
                    ) {
                        // Centered in the height when it fits; scrolls when
                        // it doesn't (a long title, large text).
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = pageHeight)
                                .statusRoomPadding()
                                .padding(top = 8.dp, bottom = bottomInset + 8.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            BookHeader(book, colors, page, coverSize = coverSize, compact = true)
                            BookActions(book, colors, onPlay, onOpenBookmarks, haptics)
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .followTheme()
                            .fillMaxHeight()
                            .weight(1f)
                            .hazeSource(pageHaze)
                            .liquidBackdrop(pageGlass),
                        contentPadding = PaddingValues(
                            top = statusRoom.asPaddingValues().calculateTopPadding() + 20.dp,
                            bottom = bottomInset + 24.dp,
                            end = 12.dp
                        )
                    ) {
                        // The description heads the right side here, so the
                        // left fits the screen.
                        item(key = "blurb") { BookBlurb(book, colors) }
                        chapterItems(book, colors, currentIndex, isPlaying, onPlayChapter)
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .followTheme()
                        .fillMaxSize()
                        .hazeSource(pageHaze)
                        .liquidBackdrop(pageGlass)
                        .widthIn(max = ContentMaxWidth)
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(bottom = bottomInset + 24.dp)
                ) {
                    item(key = "header") {
                        Column {
                            Column(
                                if (tones == null) Modifier else Modifier.background(
                                    // The color the cover ends in, down past the title, and
                                    // the page's own by the foot of the buttons.
                                    Brush.verticalGradient(0f to tones.wash, 0.70f to tones.wash, 0.97f to tones.surface, 1f to tones.surface)
                                )
                            ) {
                                if (tones != null && fullCover) GlassCoverHeader(
                                    cover = book.coverPath, author = book.author, title = book.title, meta = metaLine(book),
                                    tones = tones, ground = colors.wash, insets = insets,
                                    scrolled = { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f }
                                )
                                else BookHeader(book, colors, page, coverSize = minOf(268.dp, pageWidth - 96.dp), insets = insets)
                                Box(Modifier.clearOf(insets)) { BookActions(book, colors, onPlay, onOpenBookmarks, haptics) }
                            }
                            Box(Modifier.clearOf(insets)) { BookBlurb(book, colors) }
                        }
                    }
                    chapterItems(book, colors, currentIndex, isPlaying, onPlayChapter, insets)
                }
            }

            // The soft blur only once the header has scrolled away: over the
            // header itself it would only smear the artwork.
            TopGlassFade(
                hazeState = pageHaze,
                pageColor = colors.wash,
                active = scrolled && !twoPane,
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // A floating back button rather than a bar: the header already
            // names the book, and a bar's title would slide under it. (Material
            // Glass has none: the phone's own back is all it takes, and this
            // was one more thing on the cover.)
            if (tones == null || twoPane) PageButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                description = tr("Back"),
                page = page,
                pageGlass = pageGlass,
                glassDark = glassDark,
                modifier = Modifier
                    .aboveFlyingArtwork(LocalNavScope.current)
                    .statusRoomPadding()
                    .padding(start = insets.start + 14.dp, top = 6.dp),
                onClick = onBack
            )
        }
    }
}

@Composable
private fun BookHeader(
    book: Book,
    colors: ArtworkColors,
    page: SeaPage,
    coverSize: Dp,
    /**
     * Two panes (1.4): no backdrop of its own (the page draws one down the
     * whole side), no room left for the back button above the cover, and
     * the title a size smaller, so the whole header fits the height.
     */
    compact: Boolean = false,
    /** The rail, on a tablet held upright: the cover's blur goes under it, the words don't. */
    insets: PageInsets = PageInsets()
) {
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    // Each line's ink from what's under it: the cover's blur is still strong
    // behind the title and nearly gone behind the details. In two panes the
    // blur is as strong behind all of it. (Sea Glass: on paper, the page's
    // own ink.)
    val titleInk = rememberHeaderInk(book.coverPath, colors.wash, share = if (compact) 0.85f else 0.45f)
    val authorInk = rememberHeaderInk(book.coverPath, colors.wash, share = if (compact) 0.85f else 0.30f)
    val metaInk = rememberHeaderInk(book.coverPath, colors.wash, share = if (compact) 0.85f else 0.15f)
    val titleColor = if (tokens != null) colors.content else titleInk.content
    val authorColor = if (tokens != null) colors.accent else authorInk.accent
    val metaColor = if (tokens != null) colors.contentVariant else metaInk.contentVariant
    Box(Modifier.fillMaxWidth()) {
        if (tokens == null && !compact) ArtworkBackdrop(url = book.coverPath, modifier = Modifier.matchParentSize())
        Column(
            Modifier
                .clearOf(insets)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = if (compact) 12.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!compact) Spacer(Modifier.statusRoomPadding().height(60.dp))
            Artwork(
                url = book.coverPath,
                sizeDp = coverSize,
                corner = 22.dp,
                modifier = Modifier
                    .then(
                        if (tokens != null && page.glass != null) Modifier.coverPool(page.glass, 22f, tokens.dark)
                        else Modifier
                    )
                    .flightTarget(RoundedCornerShape(22.dp))
            )
            Spacer(Modifier.height(if (compact) 14.dp else 20.dp))
            Text(
                text = book.title,
                style = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                textAlign = TextAlign.Center,
                maxLines = if (compact) 2 else 3,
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
                    textAlign = TextAlign.Center,
                    maxLines = if (compact) 2 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * A book's header in Material Glass: the cover from edge to edge, melting
 * into its own color at the foot, with the book's name set large over the
 * place where it goes. The cover lags the page a little as it scrolls away.
 */
@Composable
internal fun GlassCoverHeader(
    cover: String?,
    author: String,
    title: String,
    /** The line of facts under its name. */
    meta: String,
    tones: com.glassbook.app.ui.liquid.GlassTones,
    /** The page at its top, which the cover melts into. */
    ground: Color,
    /** The rail, on a tablet held upright: the cover goes under it, its name doesn't. */
    insets: PageInsets = PageInsets(),
    scrolled: () -> Float
) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.followTheme().fillMaxWidth()) {
        val side = maxWidth
        Artwork(
            url = cover,
            sizeDp = side,
            corner = 0.dp,
            modifier = Modifier
                .betweenPlayer(side, 0.dp)
                // Where the tapped tile's cover lands (2.6). The melt is part
                // of what flies, so nothing changes when it lands.
                .flightTarget(RoundedCornerShape(0.dp))
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.Black,
                            0.42f to Color.Black,
                            0.58f to Color.Black.copy(alpha = 0.86f),
                            0.72f to Color.Black.copy(alpha = 0.48f),
                            // Low enough by here for its author's name to read over any cover.
                            0.82f to Color.Black.copy(alpha = 0.22f),
                            0.92f to Color.Black.copy(alpha = 0.07f),
                            1.00f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
                // It lags the page inside of that. Taken along, the melt went down past the
                // names as the page went up, and they were on the cover at its strongest.
                .graphicsLayer { translationY = scrolled() * 0.42f }
        )
        // The status bar's icons, legible over any cover. This and the name are
        // drawn over the cover while it flies in from its tile; under it, they
        // only turned up once it had landed.
        Box(
            Modifier
                .aboveFlyingArtwork(LocalNavScope.current)
                .fillMaxWidth()
                .height(96.dp)
                .background(Brush.verticalGradient(listOf(ground.copy(alpha = 0.46f), ground.copy(alpha = 0f))))
        )
        Column(
            Modifier
                .aboveFlyingArtwork(LocalNavScope.current)
                .clearOf(insets)
                .fillMaxWidth()
                .padding(top = side * 0.80f)
                .padding(horizontal = 24.dp)
                .padding(bottom = 18.dp)
        ) {
            if (author.isNotBlank()) {
                Text(
                    text = author,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tones.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
            }
            val long = title.length > 24
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (long) 30.sp else 40.sp,
                    lineHeight = if (long) 34.sp else 44.sp,
                    letterSpacing = 0.sp
                ),
                color = tones.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.labelMedium,
                color = tones.onSurfaceVariant
            )
        }
    }
}

/**
 * One connected group of the book's actions: Play takes the wide middle,
 * bookmarks and matching the narrow ends, so the thing you came to do is
 * also the biggest target.
 */
@Composable
private fun BookActions(
    book: Book,
    colors: ArtworkColors,
    onPlay: () -> Unit,
    onOpenBookmarks: () -> Unit,
    haptics: Haptics
) {
    val (playFill, playGlyph) = remember(colors) { colors.playButton(page = colors.wash) }
    val quiet = colors.content.copy(alpha = 0.12f)
    val glass = com.glassbook.app.ui.liquid.LocalLiquid.current != null
    ButtonGroup(
        height = if (glass) 72.dp else 62.dp,
        modifier = Modifier
            .padding(horizontal = if (glass) 20.dp else 40.dp)
            .padding(top = 4.dp, bottom = 20.dp)
    ) {
        GroupButton(
            position = GroupPosition.Start,
            container = quiet,
            content = colors.content,
            icon = Icons.Filled.Bookmark,
            description = tr("Bookmarks"),
            iconSize = 24.dp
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
        // Everything else about the book, in its ⋯ (1.4): the tray grows out
        // of this button. Match online is the first thing in it.
        var menuOpen by remember { mutableStateOf(false) }
        GroupButton(
            position = GroupPosition.End,
            container = quiet,
            content = colors.content,
            icon = Icons.Filled.MoreHoriz,
            description = tr("More"),
            iconSize = 24.dp,
            overlay = {
                BookMenuFor(
                    book = book,
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    anchor = LocalMenuAnchor.current ?: return@GroupButton,
                    place = BookMenuPlace.BOOK_PAGE
                )
            }
        ) {
            haptics.play(Haptic.Tap)
            menuOpen = !menuOpen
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
        BookNotes(
            text = blurb,
            accent = colors.accent,
            color = colors.content.copy(alpha = 0.86f),
            maxLines = if (expanded) Int.MAX_VALUE else 4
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
    isPlaying: Boolean,
    onPlayChapter: (Chapter) -> Unit,
    insets: PageInsets = PageInsets()
) {
    if (book.chapters.isEmpty()) return
    item(key = "chapters-label") {
        Text(
            text = tr("{0} chapters", book.chapters.size),
            style = if (com.glassbook.app.ui.seaglass.LocalSea.current != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
            fontWeight = if (com.glassbook.app.ui.seaglass.LocalSea.current != null) null else FontWeight.Bold,
            color = colors.content,
            modifier = Modifier.clearOf(insets).padding(horizontal = 24.dp).padding(top = 6.dp, bottom = 10.dp)
        )
    }
    itemsIndexed(book.chapters, key = { index, _ -> "chapter-$index" }) { index, chapter ->
        Box(Modifier.clearOf(insets)) {
            ChapterRow(
                book, chapter, colors,
                active = index == currentIndex, isPlaying = isPlaying,
                first = index == 0, last = index == book.chapters.lastIndex
            ) { onPlayChapter(chapter) }
        }
    }
}

/**
 * A chapter on its card, one of a group a hair apart in the cover's color. The
 * one that's on stands out of it, round on every corner and in the deeper
 * tone, with its bars moving. Sea Glass's are cards of paper.
 */
@Composable
private fun ChapterRow(
    book: Book,
    chapter: Chapter,
    colors: ArtworkColors,
    active: Boolean,
    isPlaying: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit
) {
    val end = book.endOf(chapter)
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val liquid = com.glassbook.app.ui.liquid.LocalLiquid.current
    val (top, foot) = if (tokens != null) 20.dp to 20.dp else groupedCorners(active, first, last)
    val own = colors.card.takeOrElse { colors.elevated }
    val fill = if (liquid != null && active) liquid.tones.lit
    else if (active && tokens == null) livelier(own, colors.accent, com.glassbook.app.ui.theme.LocalIsDark.current)
    else own
    // The accent, where it reads on its own card; a blue cover's at night doesn't.
    val lit = if (tokens != null || contrast(colors.accent, fill) >= 4f) colors.accent else colors.content
    Row(
        Modifier
            .padding(horizontal = 12.dp, vertical = rowGap())
            .fillMaxWidth()
            .rowLook(
                RowLook(
                    fill = fill,
                    top = top, foot = foot,
                    hairline = tokens?.hairline ?: Color.Unspecified
                )
            )
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = chapter.title,
                style = com.glassbook.app.ui.seaglass.rowTitleStyle(),
                fontWeight = if (active && tokens == null) FontWeight.Bold else null,
                color = if (active) lit else colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${compactDuration(end - chapter.startMs)} · ${clock(chapter.startMs)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.contentVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            if (active) Equalizer(color = lit, playing = isPlaying, size = 18.dp)
            else Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = colors.content.copy(alpha = 0.42f), modifier = Modifier.size(22.dp))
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
