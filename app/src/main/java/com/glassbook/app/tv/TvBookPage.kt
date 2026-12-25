package com.glassbook.app.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.Chapter
import com.glassbook.app.data.chapterAt
import com.glassbook.app.ui.Artwork
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.Icon
import com.glassbook.app.ui.OwnGlyphs
import com.glassbook.app.ui.chromeButton
import com.glassbook.app.ui.clock
import com.glassbook.app.ui.compactDuration
import com.glassbook.app.ui.scenery.cover
import com.glassbook.app.ui.seaglass.LocalSea
import com.glassbook.app.ui.seaglass.seaCoverPool
import com.glassbook.app.ui.stripHtml
import com.glassbook.app.ui.timeLeft
import com.glassbook.app.ui.tr
import kotlinx.coroutines.launch

/**
 * A book's page on the TV, yours or the store's, in its own colors: the cover
 * melting into the top right (or beside the words, in the other looks), what's
 * known of it, the buttons, and [rest] under them.
 *
 * The list only scrolls when what has the remote leaves a comfortable band,
 * and not at all while the header has it: Compose's own way scrolled the
 * title off for every move between the buttons.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvBookFrame(
    key: String,
    cover: String?,
    title: String,
    author: String,
    /** Under those, small: who reads it, its length. */
    line: String,
    about: String,
    own: ArtworkColors,
    /** The page runs under the rail; what's on it stands clear of it. */
    leadingInset: Dp,
    /** Under the line: how far along you are, its rating. */
    standing: (@Composable () -> Unit)? = null,
    buttons: @Composable RowScope.() -> Unit,
    /** Under the buttons. */
    foot: (@Composable () -> Unit)? = null,
    rest: LazyListScope.() -> Unit
) {
    val seaOn = LocalSea.current != null
    val hero = own.tones != null
    val pc = LocalTvColors.current ?: own
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var headerHasFocus by remember { mutableStateOf(false) }
    val spec = remember { TvHoldStillSpec { headerHasFocus } }

    Box(Modifier.fillMaxSize()) {
        TvCoverBackdrop(url = cover.orEmpty(), colors = own)
        if (!seaOn && !hero) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
        if (hero) Artwork(
            url = cover, sizeDp = 430.dp, corner = 0.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .graphicsLayer {
                    val gone = if (list.firstVisibleItemIndex > 0) size.height else list.firstVisibleItemScrollOffset.toFloat()
                    translationY = -gone
                    alpha = 1f - 0.6f * (gone / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                }
                .meltsInto(left = 0.62f, foot = 0.46f)
        )
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(start = leadingInset, top = TvSpacing.overscanV, bottom = bottomRoom()),
                verticalArrangement = Arrangement.spacedBy(tvRowGap()),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "header") {
                    Row(
                        Modifier
                            .padding(horizontal = TvSpacing.overscanH)
                            .then(if (hero) Modifier.padding(top = 18.dp, end = 250.dp).heightIn(min = 270.dp) else Modifier)
                            .padding(bottom = 22.dp)
                            .onFocusChanged {
                                val has = it.hasFocus
                                if (has && !headerHasFocus) scope.launch { list.animateScrollToItem(0) }
                                headerHasFocus = has
                            }
                    ) {
                        if (!hero) {
                            Artwork(url = cover, sizeDp = 260.dp, corner = 24.dp, modifier = Modifier.seaCoverPool(cover.orEmpty(), 24.dp))
                            Spacer(Modifier.width(34.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            if (hero && author.isNotBlank()) {
                                Text(author, style = MaterialTheme.typography.titleSmall, color = pc.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(2.dp + overTitle))
                            }
                            Text(title, style = MaterialTheme.typography.displaySmall, color = pc.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (!hero && author.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(author, style = MaterialTheme.typography.titleSmall, color = pc.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (line.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(line, style = MaterialTheme.typography.bodySmall, color = pc.contentVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            standing?.invoke()
                            if (about.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                // Three lines of it; OK reads the rest, and folds it again.
                                var open by remember(key) { mutableStateOf(false) }
                                Text(
                                    text = about, style = MaterialTheme.typography.bodySmall, color = pc.contentVariant,
                                    maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .offset(x = (-8).dp)
                                        .tvLeftIsRail()
                                        .tvFocusable(shape = RoundedCornerShape(12.dp), accent = pc.accent, scale = 1.02f) { open = !open }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(Modifier.height(18.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(15.dp), verticalAlignment = Alignment.CenterVertically, content = buttons)
                            foot?.invoke()
                        }
                    }
                }
                rest()
            }
        }
    }
}

/** What a book's page is written in: the cover's own colors, light on dark whatever it lies on. */
@Composable
internal fun rememberPageInk(own: ArtworkColors): ArtworkColors {
    val seaOn = LocalSea.current != null
    return remember(own, seaOn) {
        if (seaOn || own.tones != null) own.copy(accent = own.chromeButton)
        else own.copy(content = Color.White, contentVariant = Color.White.copy(alpha = 0.7f), accent = own.chromeButton)
    }
}

/**
 * One of your books: who wrote it and who reads it, what it's about, and its
 * chapters. The one you're in stands out. OK on a chapter plays from it.
 */
@Composable
internal fun TvBookScreen(
    book: Book,
    /** It's the one in the player. */
    isCurrent: Boolean,
    isPlaying: Boolean,
    position: () -> Long,
    focusRequester: FocusRequester,
    onPlay: () -> Unit,
    onPlayChapter: (Chapter) -> Unit,
    onStartOver: () -> Unit,
    onToggleFinished: () -> Unit,
    onMenu: () -> Unit,
    leadingInset: Dp
) {
    val own = rememberTvColors(book.coverPath.orEmpty())
    val pc = rememberPageInk(own)
    val now by remember(book.chapters, book.positionMs, isCurrent) {
        derivedStateOf {
            val at = if (isCurrent) position() else book.positionMs
            // One you haven't begun, or have finished, isn't in any of them.
            if (!book.hasChapters || at <= 1_000 || (book.finished && !isCurrent)) -1 else book.chapters.chapterAt(at)?.index ?: -1
        }
    }
    val begun = book.positionMs > 1_000 && !book.finished
    val line = listOfNotNull(
        book.narrator?.takeIf { it.isNotBlank() }?.let { tr("Read by {0}", it) },
        book.series?.takeIf { it.isNotBlank() },
        book.durationMs.takeIf { it > 0 }?.let { timeLeft(it) }
    ).joinToString(" · ")
    val moving = isCurrent && isPlaying

    TvCoverTones(pc) {
        TvBookFrame(
            key = book.id, cover = book.coverPath, title = book.title, author = book.author, line = line,
            about = remember(book.description) { stripHtml(book.description.orEmpty()) },
            own = own, leadingInset = leadingInset,
            standing = if (!begun && !book.finished) null else ({
                Row(Modifier.padding(top = 12.dp).widthIn(max = 380.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvHowFar(book.progress, pc.accent, pc.content.copy(alpha = 0.18f), Modifier.weight(1f))
                    Spacer(Modifier.width(14.dp))
                    Text(book.standing(), style = MaterialTheme.typography.labelLarge, color = pc.contentVariant, maxLines = 1)
                }
            }),
            buttons = {
                TvPillButton(
                    label = if (moving) tr("Now playing") else if (begun) tr("Resume") else tr("Play"),
                    icon = if (moving) OwnGlyphs.Pulse else Icons.Filled.PlayArrow,
                    colors = pc, filled = true,
                    modifier = Modifier.weight(1f, fill = false).tvLeftIsRail().focusRequester(focusRequester),
                    onClick = onPlay
                )
                if (begun) TvIconButton(Icons.Filled.Replay, tr("Start over"), pc, onClick = onStartOver)
                TvIconButton(
                    if (book.finished) Icons.Filled.RemoveDone else Icons.Filled.Check,
                    if (book.finished) tr("Mark as unfinished") else tr("Mark as finished"), pc, onClick = onToggleFinished
                )
                TvIconButton(Icons.Filled.MoreHoriz, tr("More"), pc, onClick = onMenu)
            }
        ) {
            if (book.hasChapters) {
                item(key = "chapters") {
                    TvShelfTitle(tr("{0} chapters", book.chapters.size), pc, Modifier.padding(horizontal = TvSpacing.overscanH).padding(bottom = 10.dp))
                }
                itemsIndexed(book.chapters, key = { i, _ -> "chapter$i" }, contentType = { _, _ -> "chapter" }) { i, chapter ->
                    TvChapterRow(
                        book, chapter, pc, on = i == now, moving = moving,
                        heard = book.finished || (now >= 0 && i < now), first = i == 0, last = i == book.chapters.lastIndex,
                        modifier = Modifier.padding(horizontal = TvSpacing.overscanH)
                    ) { onPlayChapter(chapter) }
                }
            }
        }
    }
}

/** A chapter as a card: its name, where it starts and how long it is; the one you're in stands out, and the ones behind you are quiet. */
@Composable
internal fun TvChapterRow(
    book: Book,
    chapter: Chapter,
    colors: ArtworkColors,
    on: Boolean,
    moving: Boolean,
    heard: Boolean,
    first: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    /** In the player's panel, on the panel's own tiles. */
    inPanel: Boolean = false,
    onClick: () -> Unit
) {
    val ring = colors.chromeButton
    val rest = if (inPanel) tvPanelTile() else tvCard(colors, playing = on)
    val ink = if (inPanel) Color.White else colors.content
    val quiet = if (inPanel) Color.White.copy(alpha = 0.65f) else colors.contentVariant
    Row(
        modifier
            .fillMaxWidth()
            .then(if (inPanel) Modifier else Modifier.tvLeftIsRail())
            .tvFocusableRow(accent = ring, shape = tvRowShape(first, last, on), rest = rest, lift = tvLift(ring), onClick = onClick)
            .padding(horizontal = 22.dp, vertical = if (inPanel) 12.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (on) {
            Icon(OwnGlyphs.Pulse, contentDescription = if (moving) tr("Now playing") else null, tint = ring, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = chapter.title, style = if (inPanel) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                color = if (heard && !on) quiet else ink, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(text = clock(chapter.startMs), style = MaterialTheme.typography.labelMedium, color = quiet, maxLines = 1)
        }
        Spacer(Modifier.width(20.dp))
        Text(compactDuration(book.endOf(chapter) - chapter.startMs), style = MaterialTheme.typography.bodySmall, color = quiet)
    }
}
