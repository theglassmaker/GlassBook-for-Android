package com.glassbook.app.tv

import com.glassbook.app.ui.LocalStill
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.activity.compose.BackHandler
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.Book
import com.glassbook.app.data.Bookmark
import com.glassbook.app.data.chapterAt
import com.glassbook.app.data.sortedBy
import com.glassbook.app.data.stepTarget
import com.glassbook.app.player.SleepTimer
import com.glassbook.app.player.VoiceLevel
import com.glassbook.app.ui.Artwork
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.BookGlyphs
import com.glassbook.app.ui.Caption
import com.glassbook.app.ui.Icon
import com.glassbook.app.ui.OwnGlyphs
import com.glassbook.app.ui.SpeedPresets
import com.glassbook.app.ui.TranscriptGlyph
import com.glassbook.app.ui.WavySlider
import com.glassbook.app.ui.chromeButton
import com.glassbook.app.ui.clock
import com.glassbook.app.ui.formatSpeed
import com.glassbook.app.ui.liquid.drawTonePiece
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.liquid.quiet
import com.glassbook.app.ui.liquid.rememberPageBackdrop
import com.glassbook.app.ui.liquid.tonePiece
import com.glassbook.app.ui.remainingClock
import com.glassbook.app.ui.rememberSteadyPlaying
import com.glassbook.app.ui.requestWhenReady
import com.glassbook.app.ui.scenery.cover
import com.glassbook.app.ui.scenery.round
import com.glassbook.app.ui.seaglass.GlassRecipe
import com.glassbook.app.ui.seaglass.LocalSea
import com.glassbook.app.ui.seaglass.seaCoverPool
import com.glassbook.app.ui.skipBackIcon
import com.glassbook.app.ui.skipForwardIcon
import com.glassbook.app.ui.stripHtml
import com.glassbook.app.ui.timeLeft
import com.glassbook.app.ui.tr
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TvPanel(val label: String, val icon: ImageVector) {
    CHAPTERS(tr("Chapters"), BookGlyphs.Chapters),
    BOOKMARKS(tr("Bookmarks"), Icons.Filled.Bookmark),
    INFO(tr("Details"), Icons.Outlined.Info),
    SOUND(tr("Speed & sound"), OwnGlyphs.Pulse),
    TIMER(tr("Timer"), Icons.Filled.Bedtime)
}

/**
 * The TV player, in the phone's language, laid out for a 16:9 panel.
 *
 * The cover fills the left (or sits large there, in the other looks), and on
 * the right, top to bottom: who wrote it, the title (scrolling once when
 * long), the chapter, the voice's own wave as the line for that chapter (focus
 * it, then left and right move along it), the phone's connected transport
 * group, and beneath it the bar: Chapters, Bookmarks, the transcript, Speed &
 * sound, Timer. Each opens a panel at the side, but the transcript, which is
 * read along with full screen.
 *
 * Focus fills a button with the cover's pale tone. Only play changes shape,
 * oval paused and a rounded rectangle playing, as on the phone. Back closes an
 * open panel first, then the player.
 */
@Composable
internal fun TvPlayerScreen(
    book: Book,
    app: GlassBookApp,
    colors: ArtworkColors,
    /** False while it's on its way out. */
    open: Boolean,
    onClose: () -> Unit
) {
    val player = app.player
    val isPlaying by player.isPlaying.collectAsStateWithLifecycle()
    val buffering by player.buffering.collectAsStateWithLifecycle()
    val position = player.positionMs.collectAsStateWithLifecycle()
    val speed by player.speed.collectAsStateWithLifecycle()
    val skipSeconds by app.settings.skipSeconds.collectAsStateWithLifecycle()
    val scrubWholeBook by app.settings.scrubWholeBook.collectAsStateWithLifecycle()
    val cover = book.coverPath.orEmpty()
    val accent = colors.chromeButton
    val glyph = inkOn(accent)
    val playFocus = remember { FocusRequester() }
    // Sea Glass draws each button as its own pebble, so they stand apart.
    val groupGap = if (LocalSea.current != null || tvLiquid()) 12.dp else 4.dp
    var panel by remember { mutableStateOf<TvPanel?>(null) }
    /*
     * Under an open panel the page stands still. The panel is glass over it,
     * so whatever moved there (the line's wave, on every frame; the times,
     * four times a second) had the whole pane blurred and bent again, and
     * going down a list of chapters dropped most of its frames.
     */
    val covered = panel != null
    val heldAt = remember(covered) { Snapshot.withoutReadObservation { position.value } }
    val positionMs = if (covered) heldAt else position.value
    var shownPanel by remember { mutableStateOf(TvPanel.CHAPTERS) }
    var transcriptOpen by remember { mutableStateOf(false) }

    // Read along with, the screen stays lit.
    val rest = LocalTvRest.current
    DisposableEffect(transcriptOpen) {
        rest.reading = transcriptOpen
        onDispose { rest.reading = false }
    }

    // The line is the chapter you're in, or the whole book where that's been
    // chosen, or it has none.
    val at = book.chapters.indexOfLast { positionMs >= it.startMs }.coerceAtLeast(0)
    val chapter = book.chapters.getOrNull(at)?.takeIf { book.hasChapters }
    val from = if (chapter == null || scrubWholeBook) 0L else chapter.startMs
    val to = if (chapter == null || scrubWholeBook) book.durationMs else book.endOf(chapter)
    val length = (to - from).coerceAtLeast(0L)
    val progress = if (length > 0) ((positionMs - from).toFloat() / length).coerceIn(0f, 1f) else 0f
    val previous = remember(book.chapters, at, positionMs / 1_000) { book.chapters.stepTarget(positionMs, -1) != null }
    val next = remember(book.chapters, at) { book.chapters.stepTarget(positionMs, +1) != null }

    val endOfChapter by SleepTimer.endOfChapter.collectAsStateWithLifecycle()
    val endsAt by SleepTimer.endsAtMs.collectAsStateWithLifecycle()
    val timerLeft = SleepTimer.remainingMs.collectAsStateWithLifecycle()
    val armed = endsAt != null || endOfChapter
    // In minutes: there's room for no more than that beside the moon.
    val timerMinutes by remember { derivedStateOf { timerLeft.value?.let { (it + 59_999L) / 60_000L } } }
    val timerLabel = if (!armed) null else timerMinutes?.toString()
    // The chapter it's in now, for the list of them: that one goes on.
    val liveAt by remember(book.chapters) { derivedStateOf { book.chapters.indexOfLast { position.value >= it.startMs }.coerceAtLeast(0) } }

    // Opens on play. Closing the side panel or the transcript goes back to the
    // button that opened it.
    val keeper = remember { TvFocusKeeper() }
    LaunchedEffect(panel, transcriptOpen) { if (panel == null && !transcriptOpen && !keeper.back()) playFocus.requestWhenReady() }
    // Whatever takes the remote out of the player while it's open (Next going
    // dim under it in the last chapter), play has it.
    var inPlayer by remember { mutableStateOf(true) }
    LaunchedEffect(inPlayer, open) {
        if (inPlayer || !open) return@LaunchedEffect
        delay(120)
        playFocus.requestWhenReady()
    }
    BackHandler { if (panel != null) panel = null else onClose() }

    fun open(p: TvPanel) {
        shownPanel = p
        panel = p
    }

    // Material Glass: the cover fills the left of the screen, top to bottom,
    // and melts into the page, as the phone's does downward.
    val tones = colors.tones
    // What the side panel lies over, kept only while it's open.
    val under = com.glassbook.app.ui.liquid.rememberPageBackdrop(colors.background)
    val quiet = tones?.onSurfaceVariant ?: Color.White.copy(alpha = 0.72f)
    Box(Modifier.fillMaxSize().onFocusChanged { inPlayer = it.hasFocus }.tvKeepsIn()) {
        CompositionLocalProvider(LocalTvFocusKeeper provides keeper, LocalStill provides (LocalStill.current || covered)) {
        Box(Modifier.fillMaxSize().liquidBackdrop(if (covered) under else null)) {
        CompositionLocalProvider(LocalTvBackdropMoving provides (LocalTvBackdropMoving.current && !covered)) {
            TvCoverBackdrop(url = cover, colors = colors)
        }
        if (tones != null) Artwork(
            url = cover, sizeDp = 540.dp, corner = 0.dp,
            modifier = Modifier.align(Alignment.CenterStart).meltsInto(right = 0.40f)
        )

        Row(
            Modifier
                .fillMaxSize()
                .padding(
                    start = if (tones != null) 0.dp else TvSpacing.overscanH * 1.4f,
                    end = if (tones != null) TvSpacing.overscanH else TvSpacing.overscanH * 1.4f,
                    top = TvSpacing.overscanV, bottom = TvSpacing.overscanV
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tones != null) {
                Spacer(Modifier.width(536.dp))
            } else {
                Artwork(url = cover, sizeDp = 400.dp, corner = 30.dp, modifier = Modifier.seaCoverPool(cover, 30.dp))
                Spacer(Modifier.width(64.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = book.author, style = MaterialTheme.typography.titleMedium, color = accent,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp + overTitle))
                key(book.id) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .basicMarquee(iterations = if (covered) 0 else 1, initialDelayMillis = 1_500)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = chapter?.title ?: book.narrator?.let { tr("Read by {0}", it) }.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium, color = quiet, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(if (tones != null) 20.dp else 26.dp))
                TvScrubber(
                    progress = progress, playing = isPlaying && !rest.on, accent = accent,
                    // A fair move whichever the line is of: ten seconds in a chapter, more in a whole book.
                    stepMs = (length / 240).coerceIn(10_000L, 60_000L)
                ) { by -> player.seekTo((positionMs + by).coerceIn(0L, book.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE)) }
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text(clock(positionMs - from), style = MaterialTheme.typography.labelLarge, color = quiet)
                    // How much of the book is left, between the chapter's own times.
                    if (book.durationMs > 0 && length > 0 && to - from < book.durationMs) Text(
                        tr("{0} left", timeLeft(book.durationMs - positionMs)),
                        style = MaterialTheme.typography.labelLarge, color = quiet, modifier = Modifier.align(Alignment.Center)
                    )
                    Text(remainingClock(positionMs - from, length), style = MaterialTheme.typography.labelLarge, color = quiet, modifier = Modifier.align(Alignment.CenterEnd))
                }
                Spacer(Modifier.height(28.dp))

                // Transport: the phone's connected group, in its proportions.
                Row(Modifier.fillMaxWidth().tvRowEnds(), horizontalArrangement = Arrangement.spacedBy(groupGap)) {
                    TvGroupButton(
                        corners = TvCorners(30.dp, 10.dp, 10.dp, 30.dp), height = 76.dp,
                        accent = accent, glyph = glyph, modifier = Modifier.weight(0.78f), seed = 3, bare = true,
                        enabled = previous, onClick = { player.stepChapter(-1) }
                    ) {
                        Icon(Icons.Filled.SkipPrevious, tr("Previous chapter"), tint = it, modifier = Modifier.size(30.dp))
                    }
                    TvGroupButton(
                        corners = TvCorners.all(10.dp), height = 76.dp,
                        accent = accent, glyph = glyph, modifier = Modifier.weight(1f), seed = 5, onClick = { player.skip(forward = false) }
                    ) {
                        Icon(skipBackIcon(skipSeconds), tr("Back {0} seconds", skipSeconds), tint = it, modifier = Modifier.size(32.dp))
                    }
                    TvPlayPauseButton(
                        isPlaying = isPlaying || buffering, accent = accent, glyph = glyph,
                        focusRequester = playFocus, modifier = Modifier.weight(1.7f), onClick = player::togglePlayPause
                    )
                    TvGroupButton(
                        corners = TvCorners.all(10.dp), height = 76.dp,
                        accent = accent, glyph = glyph, modifier = Modifier.weight(1f), seed = 6, onClick = { player.skip(forward = true) }
                    ) {
                        Icon(skipForwardIcon(skipSeconds), tr("Forward {0} seconds", skipSeconds), tint = it, modifier = Modifier.size(32.dp))
                    }
                    TvGroupButton(
                        corners = TvCorners(10.dp, 30.dp, 30.dp, 10.dp), height = 76.dp,
                        accent = accent, glyph = glyph, modifier = Modifier.weight(0.78f), seed = 4, bare = true,
                        enabled = next, onClick = { player.stepChapter(+1) }
                    ) {
                        Icon(Icons.Filled.SkipNext, tr("Next chapter"), tint = it, modifier = Modifier.size(30.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))

                // The bar: symbols, as on the phone, with a value beside one
                // that has it: which chapter, how many bookmarks, the speed
                // when it isn't 1×, the timer's time left.
                @Composable
                fun Slots(slot: @Composable (Int, () -> Unit, @Composable (Color) -> Unit) -> Unit) {
                    slot(0, { open(TvPanel.CHAPTERS) }) {
                        TvBarContent(BookGlyphs.Chapters, tr("Chapters"), chapter?.let { "${at + 1}" }?.takeIf { it.length <= 2 }, it)
                    }
                    slot(1, { open(TvPanel.BOOKMARKS) }) {
                        TvBarContent(
                            if (book.bookmarks.isEmpty()) Icons.Outlined.BookmarkBorder else Icons.Filled.Bookmark,
                            tr("Bookmarks"), book.bookmarks.size.takeIf { n -> n > 0 }?.toString(), it
                        )
                    }
                    slot(2, { transcriptOpen = true }) { TranscriptGlyph(tint = it, size = 26.dp, contentDescription = tr("Transcript")) }
                    slot(3, { open(TvPanel.SOUND) }) {
                        TvBarContent(OwnGlyphs.Pulse, tr("Speed & sound"), if (kotlin.math.abs(speed - 1f) < 0.01f) null else formatSpeed(speed), it)
                    }
                    slot(4, { open(TvPanel.TIMER) }) { TvBarContent(Icons.Filled.Bedtime, tr("Sleep timer"), timerLabel, it) }
                }
                val bar = com.glassbook.app.ui.liquid.LocalLiquid.current?.flipped
                if (bar != null) {
                    // Material Glass: the phone's bar under the player, light
                    // where the page is dark, the one the remote is on filled.
                    Row(
                        Modifier
                            .tvRowEnds()
                            .fillMaxWidth()
                            .height(66.dp)
                            .tonePiece(bar.container.copy(alpha = 0.60f))
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Slots { _, onClick, content ->
                            TvGlass(
                                accent = accent, modifier = Modifier.weight(1f).fillMaxHeight(),
                                bare = true, grow = 1f, glass = bar, onClick = onClick
                            ) { ink -> content(ink) }
                        }
                    }
                } else Row(Modifier.fillMaxWidth().tvRowEnds(), horizontalArrangement = Arrangement.spacedBy(groupGap)) {
                    Slots { i, onClick, content ->
                        TvGroupButton(
                            corners = when (i) {
                                0 -> TvCorners(30.dp, 10.dp, 10.dp, 30.dp)
                                4 -> TvCorners(10.dp, 30.dp, 30.dp, 10.dp)
                                else -> TvCorners.all(10.dp)
                            },
                            height = 60.dp, accent = accent, glyph = glyph, modifier = Modifier.weight(1f), seed = 11 + i, onClick = onClick, content = content
                        )
                    }
                }
            }
        }
        }
        }

        // Where the panel comes to rest. It slides in as a picture of itself there.
        var panelAt by remember { mutableStateOf(Offset.Zero) }
        CompositionLocalProvider(LocalTvBehind provides under) {
        AnimatedVisibility(
            visible = panel != null,
            enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 500f)) { it } + fadeIn(),
            exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220)),
            modifier = Modifier.align(Alignment.CenterEnd).onGloballyPositioned { panelAt = it.positionInRoot() }
        ) {
            TvSidePanel(
                tab = shownPanel, onTab = { open(it) }, book = book, app = app, colors = colors, accent = accent,
                at = liveAt, isPlaying = isPlaying, position = position, speed = speed,
                timerLeft = timerLeft, armed = armed, endOfChapter = endOfChapter, place = { panelAt }
            )
        }
        }

        AnimatedVisibility(visible = transcriptOpen, enter = fadeIn(tween(260)), exit = fadeOut(tween(200))) {
            TvTranscriptScreen(
                book = book, app = app, colors = colors, accent = accent,
                positionMs = position.value, isPlaying = isPlaying, speed = speed,
                onClose = { transcriptOpen = false }
            )
        }
    }
}

/** One panel-bar slot: an icon, a value, or both. */
@Composable
private fun TvBarContent(icon: ImageVector, description: String, value: String?, tint: Color) {
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(24.dp))
        if (value != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = tint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}

/** A group button's corners, in the phone's order. */
private data class TvCorners(val topStart: Dp, val topEnd: Dp, val bottomEnd: Dp, val bottomStart: Dp) {
    companion object {
        fun all(radius: Dp) = TvCorners(radius, radius, radius, radius)
    }
}

/**
 * Play/pause — the one button whose shape means something: an oval while
 * paused, a rounded rectangle while playing (38dp ⇄ 22dp at 76dp tall), on
 * the phone's spring. Its own composable so the morph recomposes this button
 * and not the player.
 */
@Composable
private fun TvPlayPauseButton(
    isPlaying: Boolean,
    accent: Color,
    glyph: Color,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // Sea Glass: a tumbled pebble that turns over when it's pressed, and only
    // then, its glyph held steady through the beat of buffering a skip causes
    // (as on the phone).
    if (LocalSea.current != null) {
        val turns = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val shown = rememberSteadyPlaying(isPlaying)
        TvGroupButton(
            corners = TvCorners.all(38.dp), height = 76.dp,
            accent = accent, glyph = glyph, primary = true,
            focusRequester = focusRequester, modifier = modifier,
            seed = 8,
            turn = { turns.value },
            onClick = {
                shown.pressed()
                scope.launch { turns.animateTo(turns.targetValue + 1f, tween(520, easing = FastOutSlowInEasing)) }
                onClick()
            }
        ) {
            Icon(
                if (shown.value) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                if (shown.value) tr("Pause") else tr("Play"),
                tint = it,
                modifier = Modifier.size(40.dp)
            )
        }
        return
    }
    val corner by animateDpAsState(
        targetValue = if (isPlaying) 22.dp else 38.dp,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 380f),
        label = "playShape"
    )
    // The spring overshoots a touch past 38 on the way to the oval; a corner
    // can't be more than half the height, so hold it there.
    val c = corner.coerceIn(0.dp, 38.dp)
    TvGroupButton(
        corners = TvCorners.all(c), height = 76.dp,
        accent = accent, glyph = glyph, primary = true,
        focusRequester = focusRequester, modifier = modifier, onClick = onClick
    ) {
        Icon(
            if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            if (isPlaying) tr("Pause") else tr("Play"),
            tint = it,
            modifier = Modifier.size(40.dp)
        )
    }
}

/**
 * One button of a connected group, as on the phone: its shape is fixed —
 * outer ends round, inner corners tight — and never changes with focus.
 *
 * Focus is a fill: quiet glass at rest, the cover's pale tone when focused,
 * the glyph flipping to stay legible. Only one button in the player is ever
 * filled, so there is never a question of which one the remote is on. (Play
 * used to be filled all the time, so a focused Back 30 made two pink buttons
 * side by side.) No ring and no grow — in a group with 4dp gaps, growing
 * collides with the neighbors. Select squashes it slightly, as a press does
 * on the phone.
 *
 * The fill and the squash are read in draw and in the layer, so a focus move
 * or a press never recomposes the button's content. [primary] (play) rests a
 * little brighter than the rest.
 */
@Composable
private fun TvGroupButton(
    corners: TvCorners,
    height: Dp,
    accent: Color,
    glyph: Color,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
    /** Sea Glass: which pebble, and its turn (play turns over when pressed). */
    seed: Int = 1,
    turn: () -> Float = { 0f },
    /** Sea Glass: only the icon until focused (restart and next, as on the phone). */
    bare: Boolean = false,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit
) {
    // Sea Glass: each button its own piece of glass, the group's shapes left
    // behind, laid out as the phone's player lays them out: the skips are
    // round pebbles, play a wider tumbled one resting a little lit, and
    // restart and next ([bare]) are just their icons until focused. Focus
    // lights a piece in the cover's color. The panel bar's slots stay
    // capsules.
    // Glass: each button its own piece of the TV's glass, laid out as Sea
    // Glass lays them out (round skips, restart and next bare until focused),
    // except play, which keeps the Original's shape (round while paused, a
    // rounded square while playing) as a slab of the cover's glass, part lit
    // at rest.
    val tones = tvTones()
    if (tones != null) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier.height(height),
            contentAlignment = Alignment.Center
        ) {
            val round = !primary && height >= 70.dp
            val glassShape = if (primary) {
                RoundedCornerShape(
                    topStart = corners.topStart, topEnd = corners.topEnd,
                    bottomEnd = corners.bottomEnd, bottomStart = corners.bottomStart
                )
            } else {
                RoundedCornerShape(percent = 50)
            }
            val interaction = remember { MutableInteractionSource() }
            val focused by interaction.collectIsFocusedAsState()
            val pressed by interaction.collectIsPressedAsState()
            val focus = animateFloatAsState(if (focused) 1f else 0f, tween(170), label = "glassGroupFocus")
            val squash = animateFloatAsState(
                if (pressed) 0.93f else 1f,
                spring(dampingRatio = 0.6f),
                label = "glassGroupPress"
            )
            val rest = if (primary) 0.45f else 0f
            Box(
                (if (round) Modifier.size(minOf(maxWidth, height)) else Modifier.fillMaxSize())
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .graphicsLayer {
                        val s = (1f + (if (round) 0.08f else 0.05f) * focus.value) * squash.value
                        scaleX = s
                        scaleY = s
                        alpha = if (enabled) 1f else 0.4f
                    }
                    .tvGlassControl(
                        shape = glassShape,
                        tones = tones,
                        amount = { rest + (1f - rest) * focus.value },
                        glow = { if (pressed) 1f else 0f },
                        lift = { focus.value }
                    )
                    .tvKeepsFocus()
                    .tvPress(interaction, enabled, onClick),
                contentAlignment = Alignment.Center
            ) {
                content(if (focused) tones.onPrimary else tones.onContainer)
            }
        }
        return
    }
    if (LocalSea.current != null) {
        androidx.compose.foundation.layout.BoxWithConstraints(
            modifier.height(height),
            contentAlignment = Alignment.Center
        ) {
            val round = !primary && height >= 70.dp
            TvGlass(
                accent = accent,
                modifier = if (round) Modifier.size(minOf(maxWidth, height)) else Modifier.fillMaxSize(),
                rest = if (primary) 0.4f else 0f,
                bare = bare,
                recipe = when {
                    primary -> GlassRecipe.Tumbled
                    !round -> GlassRecipe.Quiet
                    else -> GlassRecipe.Pebble
                },
                seed = seed,
                grow = if (round) 1.08f else 1.05f,
                enabled = enabled,
                focusRequester = focusRequester,
                turn = turn,
                onClick = onClick
            ) { ink -> content(ink) }
        }
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val squash = animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.55f),
        label = "groupPress"
    )
    val rest = Color.White.copy(alpha = if (primary) 0.22f else 0.13f)
    val fill = animateColorAsState(
        targetValue = if (focused) accent else rest,
        animationSpec = tween(160),
        label = "groupFill"
    )
    val shape = RoundedCornerShape(
        topStart = corners.topStart, topEnd = corners.topEnd,
        bottomEnd = corners.bottomEnd, bottomStart = corners.bottomStart
    )
    Box(
        modifier
            .height(height)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                val s = squash.value
                scaleX = s
                scaleY = s
                alpha = if (enabled) 1f else 0.4f
                this.shape = shape
                clip = true
            }
            .drawBehind { drawRect(fill.value) }
            .tvKeepsFocus()
            .tvPress(interaction, enabled, onClick),
        contentAlignment = Alignment.Center
    ) {
        content(if (focused) glyph else Color.White)
    }
}

/** The voice's wave as a line you can move along. Focused, left and right go [stepMs] each way (held, they repeat). */
@Composable
private fun TvScrubber(
    progress: Float,
    playing: Boolean,
    accent: Color,
    stepMs: Long,
    onSeekBy: (Long) -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val lit by animateFloatAsState(if (focused) 1f else 0f, tween(180), label = "scrubLit")
    val glass = tvTones()
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .then(
                if (glass != null) Modifier.drawBehind {
                    if (lit > 0f) drawTonePiece(RoundRect(0f, 0f, size.width, size.height, CornerRadius(size.height / 2f)), glass.quiet(), soft = true, strength = lit)
                } else Modifier.clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.12f * lit))
            )
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionLeft -> { onSeekBy(-stepMs); true }
                    Key.DirectionRight -> { onSeekBy(stepMs); true }
                    else -> false
                }
            }
            .tvKeepsFocus()
            .focusable(interactionSource = interaction)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        WavySlider(
            progress = progress, playing = playing, color = accent, enabled = false,
            height = 22.dp, amplitude = 4.5.dp, wavelength = 36.dp, strokeWidth = 5.dp,
            showThumb = focused, voice = { VoiceLevel.current() }
        )
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun TvSidePanel(
    tab: TvPanel,
    onTab: (TvPanel) -> Unit,
    book: Book,
    app: GlassBookApp,
    colors: ArtworkColors,
    accent: Color,
    /** The chapter it's in. */
    at: Int,
    isPlaying: Boolean,
    /** Read by what shows it, and by nothing else here: it ticks. */
    position: State<Long>,
    speed: Float,
    timerLeft: State<Long?>,
    armed: Boolean,
    endOfChapter: Boolean,
    /** Where its corner of the screen is, once it's in. */
    place: () -> Offset
) {
    val tabFocus = remember { FocusRequester() }
    val rowFocus = remember { FocusRequester() }
    // Chapters opens on the one you're in, with the remote on it: that's what
    // it was opened for. The others open on their name.
    val opened = remember { tab }
    LaunchedEffect(Unit) {
        if (opened == TvPanel.CHAPTERS && book.hasChapters) rowFocus.requestWhenReady(attempts = 24) else tabFocus.requestWhenReady()
    }
    Column(
        Modifier
            .fillMaxHeight()
            .width(600.dp)
            .padding(vertical = TvSpacing.overscanV, horizontal = 28.dp)
            .tvPanel(34.dp, container = tvSheet(colors), place = with(LocalDensity.current) { val inset = Offset(28.dp.toPx(), TvSpacing.overscanV.toPx()); { place() + inset } })
            .tvKeepsIn()
            .padding(horizontal = 28.dp, vertical = 20.dp)
    ) {
        // Symbols, the one that's open with its name beside it, as the phone's
        // bars have them.
        Row(
            Modifier
                // Up from what's under them is the one that's open, not the one that happens to be above.
                .focusProperties { enter = { way -> if (way.isArrow()) tabFocus else FocusRequester.Default } }
                .focusGroup()
                .horizontalScroll(rememberScrollState()).padding(7.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TvPanel.entries.forEach { t ->
                TvGlass(
                    accent = accent,
                    modifier = Modifier.height(52.dp).then(if (t == tab) Modifier.focusRequester(tabFocus) else Modifier),
                    filled = t == tab,
                    focusLights = false,
                    recipe = GlassRecipe.Quiet,
                    seed = glassSeed(t.name),
                    grow = 1.03f,
                    onClick = { onTab(t) }
                ) { ink ->
                    Row(Modifier.padding(horizontal = if (t == tab) 20.dp else 17.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(t.icon, contentDescription = t.label, tint = ink, modifier = Modifier.size(24.dp))
                        if (t == tab) {
                            Spacer(Modifier.width(10.dp))
                            Text(t.label, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        when (tab) {
            TvPanel.CHAPTERS -> if (!book.hasChapters) TvPanelNothing(tr("No chapters")) else {
                val list = rememberLazyListState(initialFirstVisibleItemIndex = (at - 2).coerceAtLeast(0))
                LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(tvRowGap()), contentPadding = PaddingValues(bottom = 12.dp)) {
                    itemsIndexed(book.chapters, key = { i, _ -> i }) { i, chapter ->
                        TvChapterRow(
                            book, chapter, colors, on = i == at, moving = isPlaying, heard = i < at,
                            first = i == 0, last = i == book.chapters.lastIndex, inPanel = true,
                            modifier = if (i == at) Modifier.focusRequester(rowFocus) else Modifier
                        ) { app.player.playFrom(book, chapter.startMs) }
                    }
                }
            }

            TvPanel.BOOKMARKS -> TvBookmarkList(
                position = position,
                bookmarks = remember(book.bookmarks) { book.bookmarks.sortedBy { it.positionMs } },
                accent = accent,
                onAdd = {
                    val now = app.player.positionMs.value
                    val chapter = book.chapters.chapterAt(now)?.takeIf { book.hasChapters }
                    app.library.addBookmark(book.id, Bookmark(id = UUID.randomUUID().toString(), positionMs = now, label = chapter?.title ?: clock(now)))
                },
                onRemove = { app.library.removeBookmark(book.id, it) },
                onSeekTo = app.player::seekTo
            )

            TvPanel.INFO -> {
                val notes = remember(book.description) {
                    stripHtml(book.description.orEmpty()).split("\n").map { it.trim() }.filter { it.isNotBlank() }
                }
                val facts = listOfNotNull(
                    book.narrator?.takeIf { it.isNotBlank() }?.let { tr("Read by {0}", it) }, book.series, book.genre,
                    book.durationMs.takeIf { it > 0 }?.let { timeLeft(it) }
                ).joinToString(" · ")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                    item {
                        Column(Modifier.padding(horizontal = 8.dp)) {
                            Text(book.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                            Text(facts, style = MaterialTheme.typography.labelLarge, color = accent)
                        }
                    }
                    // Each paragraph takes focus, so the remote can scroll them.
                    items(notes.size) { i ->
                        val interaction = remember { MutableInteractionSource() }
                        val focused by interaction.collectIsFocusedAsState()
                        Text(
                            text = notes[i],
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = if (focused) 1f else 0.82f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = if (focused) 0.08f else 0f))
                                .focusable(interactionSource = interaction)
                                .padding(8.dp)
                        )
                    }
                }
            }

            TvPanel.SOUND -> TvSoundPanel(app, speed, colors, accent)

            TvPanel.TIMER -> Column(Modifier.verticalScroll(rememberScrollState())) {
                if (armed) {
                    TvTimeLeft(timerLeft)
                    Spacer(Modifier.height(16.dp))
                }
                val minutes = if (armed && !endOfChapter) SleepTimer.lastMinutes else 0
                TvOptionRow(tr("Off"), selected = !armed, accent = accent) { SleepTimer.cancel() }
                listOf(15, 30, 45, 60).forEach { m ->
                    TvOptionRow(
                        label = if (m == 60) tr("1 hour") else tr("{0} minutes", m),
                        selected = minutes == m, accent = accent
                    ) { SleepTimer.armMinutes(m) }
                }
                if (book.hasChapters) TvOptionRow(tr("End of Chapter"), selected = endOfChapter, accent = accent) { SleepTimer.armEndOfChapter() }
            }
        }
    }
}

/** What's left on the timer, by itself: it's the one thing on its page that changes every second. */
@Composable
private fun TvTimeLeft(left: State<Long?>) = Text(
    text = left.value?.let { clock(it) } ?: tr("End of Chapter"),
    style = MaterialTheme.typography.displaySmall, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp)
)

/** The book's speed, a step at a time or straight to a common one, and what's done to its sound. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvSoundPanel(app: GlassBookApp, speed: Float, colors: ArtworkColors, accent: Color) {
    val skipSilence by app.settings.skipSilence.collectAsStateWithLifecycle()
    val voiceBoost by app.settings.voiceBoost.collectAsStateWithLifecycle()
    fun step(by: Int) = app.player.setSpeed(((speed * 20f).roundToInt() + by) / 20f)
    val white = colors.copy(content = Color.White)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        TvPanelLabel(tr("Speed"))
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TvIconButton(Icons.Filled.Remove, tr("Slower"), white) { step(-1) }
            Text(
                formatSpeed(speed), style = MaterialTheme.typography.displaySmall, color = Color.White, textAlign = TextAlign.Center,
                modifier = Modifier.width(170.dp)
            )
            TvIconButton(Icons.Filled.Add, tr("Faster"), white) { step(1) }
        }
        Spacer(Modifier.height(16.dp))
        FlowRow(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // A row of them; slower than these is a few steps away.
            SpeedPresets.filter { it >= 0.75f }.forEach { s ->
                TvChip(formatSpeed(s), kotlin.math.abs(speed - s) < 0.01f, accent) { app.player.setSpeed(s) }
            }
        }
        Spacer(Modifier.height(22.dp))
        TvPanelLabel(tr("Sound"))
        TvToggleRow(tr("Skip Silence"), skipSilence, accent) { app.settings.setSkipSilence(!skipSilence) }
        TvToggleRow(tr("Boost Voices"), voiceBoost, accent) { app.settings.setVoiceBoost(!voiceBoost) }
    }
}

@Composable
private fun TvPanelNothing(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(horizontal = 14.dp, vertical = 18.dp))

/**
 * Bookmarks, as on the phone: one at the current time, then this book's in
 * order. OK goes to one; the button beside it removes it.
 */
@Composable
private fun TvBookmarkList(
    position: State<Long>,
    bookmarks: List<Bookmark>,
    accent: Color,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onSeekTo: (Long) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
        item(key = "add") {
            val now by remember(position) { derivedStateOf { clock(position.value) } }
            Row(
                Modifier
                    .fillMaxWidth()
                    .tvFocusableRow(accent = accent, onClick = onAdd, shape = tvRowShape(first = true, last = true), rest = tvPanelTile())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                Text(tr("Bookmark {0}", now), style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
        }
        if (bookmarks.isEmpty()) item(key = "none") { TvPanelNothing(tr("No bookmarks")) }
        items(bookmarks, key = { it.id }) { b ->
            Row(Modifier.animateItem(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .tvFocusableRow(
                            accent = accent, onClick = { onSeekTo(b.positionMs) },
                            shape = tvRowShape(first = true, last = true), rest = tvPanelTile()
                        )
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.2f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(clock(b.positionMs), style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        b.label, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.88f),
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(48.dp).tvFocusable(shape = CircleShape, accent = accent) { onRemove(b.id) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, tr("Remove"), tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun TvPanelLabel(text: String) {
    val ink = Color.White.copy(alpha = 0.6f)
    com.glassbook.app.ui.Caption(text, color = ink)
    Spacer(Modifier.height(10.dp))
}

/** A small pill: the one that's chosen is filled, and the one the remote is on has a ring. */
@Composable
internal fun TvChip(
    label: String,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    TvGlass(
        accent = accent,
        modifier = modifier.height(48.dp),
        filled = selected,
        focusLights = false,
        recipe = GlassRecipe.Quiet,
        seed = glassSeed(label),
        grow = 1.05f,
        onClick = onClick
    ) { ink ->
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(9.dp))
            }
            Text(label, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1)
        }
    }
}

@Composable
private fun TvToggleRow(label: String, checked: Boolean, accent: Color, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocusableRow(accent = accent, onClick = onToggle, shape = tvRowShape(first = true, last = true))
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
        TvSwitch(checked, accent)
    }
}

@Composable
private fun TvOptionRow(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocusableRow(accent = accent, onClick = onClick, shape = tvRowShape(first = true, last = true))
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
    }
}
