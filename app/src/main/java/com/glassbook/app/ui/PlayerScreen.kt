package com.glassbook.app.ui

import android.app.Activity
import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.R
import com.glassbook.app.data.Book
import com.glassbook.app.data.Bookmark
import com.glassbook.app.data.chapterAt
import com.glassbook.app.data.stepTarget
import com.glassbook.app.player.SleepTimer
import com.glassbook.app.player.VoiceLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.liquid.liquidGlass
import com.glassbook.app.ui.seaglass.coverPool
import com.glassbook.app.ui.seaglass.seaGlass
import com.glassbook.app.ui.seaglass.clearGlass
import com.glassbook.app.ui.seaglass.drawSeaWash
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.geometry.Offset

private val OnPlayer = Color(0xFFF7F7F9)
private val PlayGlyph = Color(0xFF141418)

/**
 * The full player, on Cider's construction.
 *
 * **Always dark**, whatever the theme. Its ground is the cover's own colors,
 * so no theme can promise it's readable; a dimmed floor, a scrim and white type
 * can. The status bar icons go light while it's open and are handed back on
 * the way out.
 *
 * **The cover fills the top and dissolves** into a blurred copy of itself
 * (an alpha mask, never a color laid over it), so there's no line where the
 * picture ends. The blur is made once per cover as a tiny bitmap.
 *
 * **Nothing here recomposes to animate.** Pulling the panel up moves the
 * title, the wave and the transport into a compact header above it, and every
 * one of those is placed by a layout modifier and drawn by a layer that read
 * the panel's position directly. The drag offset is an Animatable read in a
 * graphicsLayer. The playback position is read only by the few small pieces
 * that draw it, so a tick redraws those and nothing else.
 */
@Composable
fun PlayerScreen(
    book: Book,
    isPlaying: Boolean,
    buffering: Boolean,
    position: State<Long>,
    durationMs: Long,
    speed: Float,
    skipSeconds: Int,
    shakeToRestart: Boolean,
    skipSilence: Boolean,
    voiceBoost: Boolean,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkip: (forward: Boolean) -> Unit,
    onChapterStep: (Int) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onSkipSilenceChange: (Boolean) -> Unit,
    onVoiceBoostChange: (Boolean) -> Unit,
    onShakeToggle: (Boolean) -> Unit,
    onAddBookmark: () -> Unit,
    onPlayBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onMatchOnline: () -> Unit,
    onCollapse: () -> Unit
) {
    val colors = rememberArtworkColors(book.coverPath, dark = true)
    /*
     * Sea Glass turns the player from a poster into a page: the cover inset on
     * paper (or the tide at night) washed with its own color, ink type, and
     * the transport as glass: clear pebbles for the skips and a worn pebble of
     * the cover's glass for play. Everything that moves keeps its geometry
     * (the morph below is the same); only what it's made of changes.
     */
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val pigment = if (tokens != null) {
        com.glassbook.app.ui.seaglass.animatePigment(
            remember(colors.accent, tokens.dark) { com.glassbook.app.ui.seaglass.seaPigment(colors.accent, tokens.dark) }
        )
    } else {
        null
    }
    /*
     * Glass keeps the Original player's picture (the cover across the top,
     * dissolving into its own blur) and makes everything that sits on it
     * glass: play, the buttons by the title. The picture is recorded as their
     * backdrop (playerGlass) the way the page is for the tab bar.
     */
    val liquidPlayer = com.glassbook.app.ui.liquid.LocalLiquid.current != null
    val playerBackdrop = remember { com.glassbook.app.ui.liquid.LiquidBackdrop() }
    val playerGlass = if (liquidPlayer && tokens == null) playerBackdrop else null
    val onPlayer = tokens?.ink ?: OnPlayer
    val onPlayerDim = tokens?.muted ?: OnPlayer.copy(alpha = 0.66f)
    // Sea Glass: the cover's own ink for the small type, the line and the
    // volume, so the page carries its color past the wash.
    val seaInk = if (tokens != null && pigment != null) (if (tokens.dark) pigment.edge else pigment.ink) else null
    val wash = if (tokens != null && pigment != null) com.glassbook.app.ui.seaglass.seaWash(colors, pigment, tokens) else null
    // The panel is dark in every look but Sea Glass, so its accent is the pale
    // tone of the cover's accent. In Sea Glass it's paper, and the accent is
    // the cover glass's ink.
    val panelColor by animateColorAsState(
        if (tokens != null && pigment != null) androidx.compose.ui.graphics.lerp(tokens.card, pigment.body, if (tokens.dark) 0.22f else 0.30f)
        else colors.panelSurface,
        tween(500),
        label = "panelSurface"
    )
    val panelAccent by animateColorAsState(
        if (tokens != null && pigment != null) (if (tokens.dark) pigment.edge else pigment.ink) else colors.chromeButton,
        tween(500),
        label = "panelAccent"
    )
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()

    // 0 = panel collapsed to its strip, 1 = pulled all the way up.
    val expand = remember { Animatable(0f) }
    var panelTab by remember { mutableStateOf(PanelTab.CHAPTERS) }
    var panelTravel by remember { mutableFloatStateOf(1f) }
    var draggingPanel by remember { mutableStateOf(false) }
    val panelOpen by remember { derivedStateOf { expand.value > 0.5f } }
    // Things with no place in the compact header fade out by 40% open
    // (fade(), in their layers). They stay composed: 1.0 took them out of
    // the composition at 40% and built them again on the way back, so the
    // panel hitched at the same point of every pull, in both directions.

    val scrub = remember(book.id) { ScrubState() }
    var wholeBook by remember(book.id) { mutableStateOf(!book.hasChapters) }

    // Timer state, from the service through SleepTimer.
    val endsAt by SleepTimer.endsAtMs.collectAsStateWithLifecycle()
    val endOfChapter by SleepTimer.endOfChapter.collectAsStateWithLifecycle()
    val remaining by SleepTimer.remainingMs.collectAsStateWithLifecycle()
    val timerArmed = endsAt != null || endOfChapter
    val timerLabel = when {
        remaining != null && timerArmed -> clock(remaining ?: 0L)
        endOfChapter -> tr("End of chapter")
        else -> tr("Timer")
    }

    // Which chapter we're in: recomposes when it changes, not on every tick.
    val chapterIndex by remember(book) {
        derivedStateOf { book.chapters.indexOfLast { position.value >= it.startMs }.coerceAtLeast(0) }
    }
    val hasNextChapter by remember(book) {
        derivedStateOf { book.chapters.stepTarget(position.value, +1) != null }
    }

    // Light status bar icons over the artwork, handed back on the way out.
    // (Sea Glass on paper: dark icons, as on any light page.)
    val view = LocalView.current
    val lightBars = tokens != null && !tokens.dark
    DisposableEffect(lightBars) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val wasLight = controller?.isAppearanceLightStatusBars ?: false
        val wasLightNav = controller?.isAppearanceLightNavigationBars ?: false
        controller?.isAppearanceLightStatusBars = lightBars
        controller?.isAppearanceLightNavigationBars = lightBars
        onDispose {
            controller?.isAppearanceLightStatusBars = wasLight
            controller?.isAppearanceLightNavigationBars = wasLightNav
        }
    }

    /*
     * The pull up and the pull down are GlassCast's, line for line (1.3).
     * 1.1 and 1.2 had their own: the finger's measured speed carried on
     * into a slower spring. It still didn't feel like GlassCast's, so this
     * is GlassCast's own code instead of another attempt at matching it.
     *
     * Drag down to close, decided on release by distance or speed, shrinking
     * about 6% on the way. The offset is never put back after onCollapse():
     * this composable outlives that call by the length of the exit, and
     * zeroing it flashed the whole player back to full screen for a frame.
     */
    val dragOffset = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        dragOffset.snapTo(0f)
        expand.snapTo(0f)
    }
    val density = LocalDensity.current
    val dismissThreshold = with(density) { 140.dp.toPx() }

    fun settle(velocity: Float) {
        scope.launch {
            if (dragOffset.value > dismissThreshold || velocity > 1800f) {
                haptics.play(Haptic.Select)
                // Straight to collapse from wherever the finger left it: the
                // cover flies from there back into the mini player.
                onCollapse()
            } else {
                dragOffset.animateTo(0f, spring(dampingRatio = 0.82f))
            }
        }
    }

    fun dragPanel(amount: Float) {
        scope.launch { expand.snapTo((expand.value - amount / panelTravel).coerceIn(0f, 1f)) }
    }

    /*
     * Open or closed, decided on release by velocity first and position
     * second: a flick either way wins, a slow drag goes wherever it was left
     * nearest. Slightly underdamped so it lands with a little life rather
     * than stopping dead.
     */
    fun settlePanel(velocity: Float) {
        val open = when {
            velocity < -1200f -> true
            velocity > 1200f -> false
            else -> expand.value > 0.5f
        }
        if (open && expand.value < 0.5f) haptics.play(Haptic.Expand)
        scope.launch {
            expand.animateTo(
                targetValue = if (open) 1f else 0f,
                animationSpec = PanelSpring
            )
        }
    }

    fun openPanel(tab: PanelTab) {
        if (expand.value > 0.5f && panelTab == tab) {
            settlePanel(2000f)
        } else {
            panelTab = tab
            haptics.play(Haptic.Expand)
            scope.launch { expand.animateTo(1f, PanelSpring) }
        }
    }

    BackHandler(enabled = panelOpen) { settlePanel(2000f) }

    // The flight lands on the inset cover's corners in Sea Glass.
    val bigCorner = with(LocalDensity.current) { if (tokens != null) SeaCoverCorner.toPx() else 0f }
    SideEffect { MiniArtShape.bigCorner = bigCorner }

    CompositionLocalProvider(LocalContentColor provides onPlayer) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = dragOffset.value
                    val p = (dragOffset.value / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val shrink = 1f - p * 0.06f
                    scaleX = shrink
                    scaleY = shrink
                }
                .background(tokens?.ground ?: Color.Black)
                .pointerInput(Unit) {
                    /*
                     * One gesture, two meanings, decided by direction at the
                     * start and then held: pulling up anywhere raises the
                     * panel, as Cider's does; pulling down closes the player.
                     * Once the panel is partly open, vertical movement belongs
                     * to it, so the player can't be closed from under it.
                     */
                    var velocity = 0f
                    detectVerticalDragGestures(
                        onDragStart = {
                            velocity = 0f
                            draggingPanel = expand.value > 0f
                        },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            velocity = amount
                            if (!draggingPanel && dragOffset.value == 0f && amount < 0f) {
                                draggingPanel = true
                            }
                            if (draggingPanel) {
                                dragPanel(amount)
                            } else {
                                val next = (dragOffset.value + amount).coerceAtLeast(0f)
                                scope.launch { dragOffset.snapTo(next) }
                            }
                        },
                        onDragEnd = {
                            if (draggingPanel) settlePanel(velocity * 60f) else settle(velocity * 60f)
                            draggingPanel = false
                        },
                        onDragCancel = {
                            if (draggingPanel) settlePanel(0f) else settle(0f)
                            draggingPanel = false
                        }
                    )
                }
                // Taps on empty parts of the player stop here, rather than
                // landing on the library underneath and starting another book.
                .pointerInput(Unit) { detectTapGestures { } }
        ) {
            val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val w = maxWidth
            val h = maxHeight
            val landscape = w > h

            // The cover takes the left in landscape (filling the height, at
            // most 55% of the width) and the controls keep portrait's order
            // in a column beside it, clear of a camera cutout or a button bar
            // on the right.
            val coverWidth = if (landscape) minOf(h, w * 0.55f) else w
            val x0 = if (landscape) coverWidth else 0.dp
            val endInset = if (landscape) {
                WindowInsets.displayCutout.union(WindowInsets.navigationBars).asPaddingValues()
                    .calculateRightPadding(LayoutDirection.Ltr)
            } else {
                0.dp
            }
            val cw = w - x0 - endInset
            val side = 26.dp

            /*
             * A phone on its side has about 400dp of height, and the stack
             * from the title down to the volume needs 318 above the panel
             * strip: in 1.0 the title went up under the status bar and the
             * handle sat on the chapter line. There, as in GlassCast, the
             * volume row goes (the phone's own buttons are right beside your
             * hand), the transport is 64dp rather than 76, the gaps tighten,
             * and the stack centers between the handle and the strip. The open
             * panel's header moves up into the handle's place, and the handle
             * fades as the panel rises.
             */
            val shortLandscape = landscape && h < 480.dp
            val groupH = if (shortLandscape) 64.dp else 76.dp
            val collapsedTop = h - PanelHeaderHeight - navInset
            val compactTop = statusInset + if (shortLandscape) 4.dp else 40.dp
            val compactWaveTop = compactTop + if (shortLandscape) 52.dp else 60.dp
            val expandedTop = compactTop + if (shortLandscape) 80.dp else 104.dp
            // Title to transport when packed: 60 + 8 + 22 + 6 + 30 + 4 + 18 + 10 + 64.
            val lift = if (shortLandscape) {
                ((collapsedTop - 14.dp - (statusInset + 22.dp) - 222.dp) / 2).coerceAtLeast(0.dp)
            } else {
                0.dp
            }
            val volumeTop = collapsedTop - 18.dp - 32.dp
            val groupTop = if (shortLandscape) collapsedTop - 14.dp - groupH - lift else volumeTop - 22.dp - groupH
            val timesTop = groupTop - (if (shortLandscape) 10.dp else 16.dp) - 18.dp
            val sliderTop = timesTop - (if (shortLandscape) 4.dp else 6.dp) - 30.dp
            val chapterTop = sliderTop - (if (shortLandscape) 6.dp else 8.dp) - 22.dp
            val titleTop = chapterTop - (if (shortLandscape) 8.dp else 10.dp) - 60.dp
            // Zoomed a little past square, as Cider's is; on a tall tablet,
            // capped so the title starts 86% of the way down the cover.
            val artHeight = if (landscape) h else minOf(w * 1.2f, titleTop / 0.86f)
            SideEffectPanelTravel(density, collapsedTop, expandedTop) { panelTravel = it }

            if (tokens != null && pigment != null && wash != null) {
                SeaPlayerGround(wash = wash, dark = tokens.dark, landscape = landscape, modifier = Modifier.fillMaxSize())
                // The cover sits on the page, inset and rounded, in the room
                // above the title; in landscape, centered in its half. In
                // portrait it leaves as the panel rises (it would only be a
                // ghost behind the header's controls), its pool with it.
                val coverTop = statusInset + 58.dp
                val coverSize = if (landscape) {
                    minOf(coverWidth - 56.dp, h - statusInset - navInset - 40.dp).coerceAtLeast(120.dp)
                } else {
                    minOf(w - 56.dp, titleTop - 18.dp - coverTop).coerceAtLeast(120.dp)
                }
                val coverX = (coverWidth - coverSize) / 2
                val coverY = if (landscape) statusInset + (h - statusInset - navInset - coverSize) / 2 else coverTop
                SeaPlayerCover(
                    path = book.coverPath,
                    modifier = Modifier
                        .offset(coverX, coverY)
                        .size(coverSize)
                        .coverPool(pigment, SeaCoverCorner.value, tokens.dark)
                        .sharedArtwork(MiniArtKey, LocalPlayerScope.current, clip = FlightClip)
                        .graphicsLayer {
                            if (!landscape) alpha = (1f - expand.value * 1.6f).coerceIn(0f, 1f)
                        }
                )
            } else {
                // One box, so Glass can record the whole picture for its glass.
                Box(
                    Modifier
                        .fillMaxSize()
                        .liquidBackdrop(playerGlass)
                ) {
                    PlayerBackdrop(path = book.coverPath, artHeight = artHeight, landscape = landscape, modifier = Modifier.fillMaxSize())

                    PlayerArtwork(
                        path = book.coverPath,
                        horizontal = landscape,
                        modifier = Modifier
                            .sharedArtwork(MiniArtKey, LocalPlayerScope.current, clip = FlightClip)
                            .size(coverWidth, artHeight)
                    )

                    // Top scrim for the status bar and the handle: the cover
                    // up there could be anything, including white.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.34f), Color.Transparent)))
                    )
                    // Glass: the dimming as the panel rises is part of the
                    // picture, so the glass sees it too.
                    if (playerGlass != null) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    val e = expand.value
                                    if (e > 0f) drawRect(Color.Black.copy(alpha = 0.46f * e))
                                }
                        )
                    }
                }
            }

            // The handle is the close affordance: the gesture is a drag.
            Box(
                Modifier
                    .offset(x = x0 + cw / 2 - 20.dp, y = statusInset + 10.dp)
                    .size(width = 40.dp, height = 5.dp)
                    .graphicsLayer {
                        if (shortLandscape) alpha = (1f - expand.value * 2.5f).coerceIn(0f, 1f)
                    }
                    .clip(CircleShape)
                    .background(onPlayer.copy(alpha = if (tokens != null) 0.22f else 0.55f))
            )

            // The cover dims as the panel rises, so the compact controls
            // arriving over it stay legible on a bright cover. (Sea Glass: the
            // paper comes back over it instead. Glass: done in the picture.)
            if (playerGlass == null) {
                val dimTo = tokens?.ground?.copy(alpha = 0.94f) ?: Color.Black.copy(alpha = 0.46f)
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val e = expand.value
                            if (e > 0f) drawRect(dimTo.copy(alpha = dimTo.alpha * e))
                        }
                )
            }

            val e = { expand.value }

            // ---- title and author, scaling into the header ----
            val titleFull = DpRect(x0 + side, titleTop, cw - side * 2 - 96.dp, 60.dp)
            val titleCompact = DpRect(x0 + 24.dp, compactTop, cw - 48.dp - 178.dp - 12.dp, 48.dp)
            Column(
                Modifier
                    .morph(titleFull, titleCompact.copy(w = titleCompact.w / 0.8f), e)
                    .graphicsLayer {
                        val s = 1f - 0.2f * expand.value
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
            ) {
                /*
                 * A long title glides across once, a second and a half after
                 * the player opens, and rests at the start: not a ticker. It
                 * runs again only when the player opens again or the chapter
                 * changes (the key). The right edge fades over its last 10%
                 * rather than cutting a letter in half.
                 */
                key(book.id, chapterIndex) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = onPlayer,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        0f to Color.Black,
                                        0.9f to Color.Black,
                                        1f to Color.Transparent
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                            .basicMarquee(iterations = 1, initialDelayMillis = 1_500)
                    )
                }
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.titleMedium,
                    color = onPlayerDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Bookmark, and the moon while a timer runs (it's a status as
            // much as a button: it opens the Timer tab).
            Row(
                Modifier
                    .offset(x0 + cw - side - 96.dp, titleTop + 8.dp)
                    .width(96.dp)
                    .graphicsLayer { alpha = fade(expand.value) },
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (timerArmed) {
                    PlayerIconButton(rememberVectorPainter(Icons.Filled.Bedtime), tr("Timer: {0}", timerLabel), tint = panelAccent, glass = playerGlass) {
                        openPanel(PanelTab.TIMER)
                    }
                }
                PlayerIconButton(rememberVectorPainter(Icons.Filled.BookmarkAdd), tr("Add bookmark"), tint = onPlayer, glass = playerGlass) {
                    haptics.play(Haptic.ToggleOn)
                    onAddBookmark()
                }
            }

            // The chapter, which opens the chapter list.
            if (book.hasChapters) {
                val chapter = book.chapters.getOrNull(chapterIndex)
                Row(
                    Modifier
                        .offset(x0 + side - 6.dp, chapterTop)
                        .width(cw - side * 2 + 12.dp)
                        .graphicsLayer { alpha = fade(expand.value) }
                        .clip(RoundedCornerShape(11.dp))
                        .clickable { openPanel(PanelTab.CHAPTERS) }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = chapter?.title.orEmpty(),
                        style = MaterialTheme.typography.titleSmall,
                        color = onPlayer.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "  " + tr("{0} of {1}", chapterIndex + 1, book.chapters.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = seaInk ?: onPlayer.copy(alpha = 0.6f),
                        maxLines = 1
                    )
                }
            }

            // ---- the wave, thinning into the header's ----
            val showThumb by remember { derivedStateOf { expand.value < 0.5f } }
            PlayerScrubber(
                book = book,
                position = position,
                durationMs = durationMs,
                wholeBook = wholeBook,
                isPlaying = isPlaying,
                scrub = scrub,
                showThumb = showThumb,
                color = seaInk ?: onPlayer,
                onSeekTo = { target ->
                    haptics.play(Haptic.Select)
                    onSeekTo(target)
                },
                modifier = Modifier.morph(
                    DpRect(x0 + side, sliderTop, cw - side * 2, 30.dp),
                    DpRect(x0 + 24.dp, compactWaveTop, cw - 48.dp, 18.dp),
                    e
                )
            )

            PlayerTimes(
                book = book,
                position = position,
                durationMs = durationMs,
                wholeBook = wholeBook,
                scrub = scrub,
                ink = onPlayer,
                onToggleScope = {
                    haptics.play(Haptic.Tick)
                    wholeBook = !wholeBook
                },
                modifier = Modifier
                    .offset(x0 + side, timesTop)
                    .width(cw - side * 2)
                    .graphicsLayer { alpha = fade(expand.value) }
            )

            // ---- the transport: five at rest, three in the header ----
            val fullSlots = DpRect(x0 + side, groupTop, cw - side * 2, groupH)
                .split(listOf(0.78f, 1f, 1.7f, 1f, 0.78f), 4.dp)
            val compactSlots = DpRect(x0 + cw - 24.dp - 178.dp, compactTop, 178.dp, 48.dp)
                .split(listOf(1f, 1.3f, 1f), 4.dp)
            val leftEdge = compactSlots[0].copy(w = 0.dp)
            val rightEdge = compactSlots[2].copy(x = compactSlots[2].x + compactSlots[2].w, w = 0.dp)
            // Glass: Apple's player has no tiles under its controls, just the
            // symbols on the picture's own blur. Sea Glass: pebbles instead.
            val quiet = if (tokens != null || liquidPlayer) Color.Transparent else OnPlayer.copy(alpha = 0.16f)
            // Sea Glass: the skips are clear pebbles, drawn once at their full
            // size and scaled into the header, so the morph never redraws them.
            val skipGlass = tokens?.let { t ->
                SkipGlass(t.clearGlass(pigment), t.dark, minOf(fullSlots[1].w, fullSlots[1].h).coerceAtLeast(8.dp), fullSlots[1], compactSlots[0])
            }
            val playCorner by animateDpAsState(
                targetValue = if (isPlaying) 22.dp else 38.dp,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 380f),
                label = "playShape"
            )
            val playCornerSmall by animateDpAsState(
                targetValue = if (isPlaying) 14.dp else 24.dp,
                animationSpec = spring(dampingRatio = 0.55f, stiffness = 380f),
                label = "playShapeSmall"
            )
            val backIcon = if (skipSeconds == 15) painterResource(R.drawable.ic_replay_15) else rememberVectorPainter(Icons.Filled.Replay30)
            val forwardIcon = if (skipSeconds == 15) painterResource(R.drawable.ic_forward_15) else rememberVectorPainter(Icons.Filled.Forward30)

            MorphButton(
                full = fullSlots[0], compact = leftEdge, e = e,
                shape = MorphShape(Corners(30.dp, 10.dp, 10.dp, 30.dp), Corners(30.dp, 10.dp, 10.dp, 30.dp), e),
                container = quiet, content = onPlayer,
                icon = rememberVectorPainter(Icons.Filled.SkipPrevious),
                description = tr("Previous chapter"),
                iconSize = 24.dp, compactIconScale = 1f, fades = true, glassBackdrop = playerGlass
            ) {
                haptics.play(Haptic.SkipBack)
                onChapterStep(-1)
            }
            MorphButton(
                full = fullSlots[1], compact = compactSlots[0], e = e,
                shape = MorphShape(Corners(10.dp, 10.dp, 10.dp, 10.dp), Corners(20.dp, 8.dp, 8.dp, 20.dp), e),
                container = quiet, content = onPlayer,
                icon = backIcon, description = tr("Back {0} seconds", skipSeconds),
                iconSize = if (liquidPlayer) 36.dp else 28.dp, compactIconScale = if (liquidPlayer) 22f / 36f else 20f / 28f,
                glass = skipGlass?.copy(seed = 32), glassBackdrop = playerGlass
            ) {
                haptics.play(Haptic.SkipBack)
                onSkip(false)
            }
            Box(Modifier.morph(fullSlots[2], compactSlots[1], e)) {
                if (tokens != null && pigment != null) {
                    // Drawn at its full size and scaled, like the skips.
                    val fullH = fullSlots[2].h.coerceAtLeast(8.dp)
                    val fullW = minOf(fullSlots[2].w, fullH * 1.25f).coerceAtLeast(8.dp)
                    SeaPlayPebble(
                        isPlaying = isPlaying,
                        pigment = pigment,
                        dark = tokens.dark,
                        size = fullH,
                        width = fullW,
                        iconSize = 38.dp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .requiredSize(fullW, fullH)
                            .graphicsLayer {
                                val k = mix(fullSlots[2].h.value, compactSlots[1].h.value, expand.value) / fullH.value
                                scaleX = k
                                scaleY = k
                            }
                    ) {
                        haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                        onPlayPause()
                    }
                } else if (playerGlass != null) {
                    // Glass: play is a disc of clear glass on the picture,
                    // round while paused and a softer square while playing
                    // (the Original button's change of shape), and it gives a
                    // little under the finger.
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val squash by animateFloatAsState(
                        targetValue = if (pressed) 0.92f else 1f,
                        animationSpec = spring(dampingRatio = 0.55f),
                        label = "liquidPlayPress"
                    )
                    val c = playCorner + (playCornerSmall - playCorner) * expand.value
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .fillMaxHeight()
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = squash
                                scaleY = squash
                            }
                            .liquidGlass(playerGlass, com.glassbook.app.ui.liquid.LiquidMaterial.disc(), corner = c, dark = true)
                            .clip(RoundedCornerShape(c))
                            .clickable(interactionSource = interaction, indication = null) {
                                haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                                onPlayPause()
                            }
                            .semantics { contentDescription = if (isPlaying) tr("Pause") else tr("Play") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = OnPlayer,
                            modifier = Modifier
                                .size(42.dp)
                                .graphicsLayer {
                                    val k = mix(1f, 26f / 42f, expand.value)
                                    scaleX = k
                                    scaleY = k
                                }
                        )
                    }
                } else {
                MorphButton(
                    full = null, compact = null, e = e,
                    shape = MorphShape(Corners.all(playCorner), Corners.all(playCornerSmall), e),
                    container = OnPlayer, content = PlayGlyph,
                    icon = rememberVectorPainter(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow),
                    description = if (isPlaying) tr("Pause") else tr("Play"),
                    iconSize = 38.dp, compactIconScale = 24f / 38f
                ) {
                    haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                    onPlayPause()
                }
                }
                if (buffering) {
                    CircularProgressIndicator(
                        strokeWidth = 2.5.dp,
                        color = (pigment?.ink ?: if (playerGlass != null) OnPlayer else PlayGlyph).copy(alpha = 0.55f),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(52.dp)
                            .graphicsLayer {
                                val s = 1f - 0.38f * expand.value
                                scaleX = s
                                scaleY = s
                            }
                    )
                }
            }
            MorphButton(
                full = fullSlots[3], compact = compactSlots[2], e = e,
                shape = MorphShape(Corners(10.dp, 10.dp, 10.dp, 10.dp), Corners(8.dp, 20.dp, 20.dp, 8.dp), e),
                container = quiet, content = onPlayer,
                icon = forwardIcon, description = tr("Forward {0} seconds", skipSeconds),
                iconSize = if (liquidPlayer) 36.dp else 28.dp, compactIconScale = if (liquidPlayer) 22f / 36f else 20f / 28f,
                glass = skipGlass?.copy(seed = 33, full = fullSlots[3], compact = compactSlots[2]), glassBackdrop = playerGlass
            ) {
                haptics.play(Haptic.SkipForward)
                onSkip(true)
            }
            MorphButton(
                full = fullSlots[4], compact = rightEdge, e = e,
                shape = MorphShape(Corners(10.dp, 30.dp, 30.dp, 10.dp), Corners(10.dp, 30.dp, 30.dp, 10.dp), e),
                container = quiet, content = onPlayer,
                icon = rememberVectorPainter(Icons.Filled.SkipNext),
                description = tr("Next chapter"),
                iconSize = 24.dp, compactIconScale = 1f, fades = true,
                enabled = hasNextChapter, glassBackdrop = playerGlass
            ) {
                haptics.play(Haptic.SkipForward)
                onChapterStep(1)
            }

            if (!shortLandscape) {
                Box(
                    Modifier
                        .offset(x0 + side, volumeTop)
                        .width(cw - side * 2)
                        .graphicsLayer { alpha = fade(expand.value) }
                ) {
                    VolumeRow(accent = seaInk ?: onPlayer, onGround = onPlayerDim)
                }
            }

            // ---- the panel: a strip at rest, five tabs when pulled up ----
            val chapterLabel = if (book.hasChapters) {
                book.chapters.getOrNull(chapterIndex)?.title.orEmpty()
            } else book.title
            val chapterDetail = if (book.hasChapters) tr("Chapter {0} of {1}", chapterIndex + 1, book.chapters.size) else book.author
            PlayerPanel(
                expand = e,
                open = panelOpen,
                tab = panelTab,
                coverPath = book.coverPath,
                restingTitle = chapterLabel,
                restingDetail = chapterDetail,
                speed = speed,
                timerArmed = timerArmed,
                timerLabel = timerLabel,
                chapterCount = book.chapters.size,
                bookmarkCount = book.bookmarks.size,
                author = book.author,
                surface = panelColor,
                accent = panelAccent,
                ink = onPlayer,
                glass = pigment,
                glassBackdrop = playerGlass,
                onTab = { openPanel(it) },
                onDrag = { dragPanel(it) },
                onDragEnd = { settlePanel(it) },
                modifier = Modifier
                    .offset {
                        val y = collapsedTop + (expandedTop - collapsedTop) * expand.value
                        IntOffset(x0.roundToPx(), y.roundToPx())
                    }
                    .width(cw)
                    .height(h - expandedTop)
            ) { tab ->
                when (tab) {
                    PanelTab.CHAPTERS -> PanelChapters(
                        book = book,
                        currentIndex = chapterIndex,
                        accent = panelAccent,
                        onSeekTo = { onSeekTo(it) },
                        bottomInset = navInset
                    )
                    PanelTab.BOOKMARKS -> PanelBookmarks(
                        book = book,
                        accent = panelAccent,
                        surface = OnPlayer.copy(alpha = 0.07f),
                        onAddBookmark = onAddBookmark,
                        onPlayBookmark = onPlayBookmark,
                        onDeleteBookmark = onDeleteBookmark,
                        bottomInset = navInset
                    )
                    PanelTab.INFO -> PanelInfo(
                        book = book,
                        accent = panelAccent,
                        onMatchOnline = onMatchOnline,
                        bottomInset = navInset
                    )
                    PanelTab.SPEED -> SpeedPanel(
                        speed = speed,
                        accent = panelAccent,
                        onSpeedChange = onSpeedChange,
                        skipSilence = skipSilence,
                        voiceBoost = voiceBoost,
                        onSkipSilence = onSkipSilenceChange,
                        onVoiceBoost = onVoiceBoostChange,
                        bottomInset = navInset
                    )
                    PanelTab.TIMER -> TimerPanel(
                        armed = timerArmed,
                        remainingLabel = timerLabel,
                        hasChapters = book.chapters.isNotEmpty(),
                        accent = panelAccent,
                        shakeToRestart = shakeToRestart,
                        onShakeToggle = onShakeToggle,
                        bottomInset = navInset
                    )
                }
            }
        }
    }
}

/** How much of the full layout's extras are left as the panel opens: gone by 40%. */
private fun fade(e: Float) = (1f - e * 2.5f).coerceIn(0f, 1f)

/** The panel's travel in pixels, kept for the drag, written only when the layout changes. */
@Composable
private fun SideEffectPanelTravel(density: Density, collapsedTop: Dp, expandedTop: Dp, onTravel: (Float) -> Unit) {
    val travel = with(density) { (collapsedTop - expandedTop).toPx() }.coerceAtLeast(1f)
    LaunchedEffect(travel) { onTravel(travel) }
}

// ------------------------------------------------------------------ scrubbing

/** The scrub in progress, shared by the wave and the times under it. */
@Stable
private class ScrubState {
    var active by mutableStateOf(false)
    var fraction by mutableFloatStateOf(0f)
}

/** The span the scrubber covers: this chapter by default, or the whole book. */
private fun spanOf(book: Book, positionMs: Long, durationMs: Long, wholeBook: Boolean): Pair<Long, Long> {
    if (wholeBook || !book.hasChapters) return 0L to durationMs
    val chapter = book.chapters.chapterAt(positionMs) ?: return 0L to durationMs
    val end = book.endOf(chapter).takeIf { it > chapter.startMs } ?: durationMs
    return chapter.startMs to end
}

@Composable
private fun PlayerScrubber(
    book: Book,
    position: State<Long>,
    durationMs: Long,
    wholeBook: Boolean,
    isPlaying: Boolean,
    scrub: ScrubState,
    showThumb: Boolean,
    color: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier
) {
    val positionMs = position.value
    val (start, end) = spanOf(book, positionMs, durationMs, wholeBook)
    val span = (end - start).coerceAtLeast(1L)
    val progress = ((positionMs - start).toFloat() / span).coerceIn(0f, 1f)
    WavySlider(
        progress = if (scrub.active) scrub.fraction else progress,
        playing = isPlaying,
        color = color,
        enabled = durationMs > 0,
        height = 30.dp,
        showThumb = showThumb,
        voice = { VoiceLevel.current() },
        onScrubStart = {
            scrub.active = true
            scrub.fraction = progress
        },
        onScrub = { scrub.fraction = it },
        onScrubEnd = {
            if (durationMs > 0) onSeekTo(start + (it * span).toLong())
            scrub.active = false
        },
        modifier = modifier
    )
}

@Composable
private fun PlayerTimes(
    book: Book,
    position: State<Long>,
    durationMs: Long,
    wholeBook: Boolean,
    scrub: ScrubState,
    ink: Color,
    onToggleScope: () -> Unit,
    modifier: Modifier
) {
    val positionMs = position.value
    val (start, end) = spanOf(book, positionMs, durationMs, wholeBook)
    val shown = if (scrub.active) start + (scrub.fraction * (end - start)).toLong() else positionMs
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = clock(shown - start),
            style = MaterialTheme.typography.bodySmall,
            color = ink.copy(alpha = 0.66f)
        )
        Spacer(Modifier.weight(1f))
        if (book.hasChapters) {
            Text(
                text = if (wholeBook) tr("Whole book") else tr("This chapter"),
                style = MaterialTheme.typography.labelMedium,
                color = ink.copy(alpha = 0.80f),
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .clickable(onClick = onToggleScope)
                    .padding(horizontal = 8.dp, vertical = 1.dp)
            )
            Spacer(Modifier.weight(1f))
        }
        Text(
            text = remainingClock(shown, end),
            style = MaterialTheme.typography.bodySmall,
            color = ink.copy(alpha = 0.66f)
        )
    }
}

// ------------------------------------------------------------------ morph geometry

private data class DpRect(val x: Dp, val y: Dp, val w: Dp, val h: Dp) {
    /** Split horizontally by [weights], with [gap] between parts: a button group's slots. */
    fun split(weights: List<Float>, gap: Dp): List<DpRect> {
        val unit = (w - gap * (weights.size - 1)) / weights.sum()
        var cursor = x
        return weights.map { weight ->
            val part = DpRect(cursor, y, unit * weight, h)
            cursor += unit * weight + gap
            part
        }
    }
}

private data class Corners(val topStart: Dp, val topEnd: Dp, val bottomEnd: Dp, val bottomStart: Dp) {
    companion object {
        fun all(radius: Dp) = Corners(radius, radius, radius, radius)
    }
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * Placed between two rectangles by [e], in the layout phase: the panel's
 * position is read while measuring and placing, so a drag moves and resizes
 * these without a single recomposition.
 */
private fun Modifier.morph(full: DpRect, compact: DpRect, e: () -> Float): Modifier = this
    .offset {
        val t = e()
        IntOffset(
            mix(full.x.toPx(), compact.x.toPx(), t).roundToInt(),
            mix(full.y.toPx(), compact.y.toPx(), t).roundToInt()
        )
    }
    .layout { measurable, _ ->
        val t = e()
        val width = mix(full.w.toPx(), compact.w.toPx(), t).roundToInt().coerceAtLeast(0)
        val height = mix(full.h.toPx(), compact.h.toPx(), t).roundToInt().coerceAtLeast(0)
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { placeable.place(0, 0) }
    }

/**
 * Rounded corners between two sets by [e]. The outline is rebuilt whenever
 * the size changes, which during the morph is every frame, so the corners
 * follow the same drag the rectangle does.
 */
private class MorphShape(
    private val full: Corners,
    private val compact: Corners,
    private val e: () -> Float
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = e()
        with(density) {
            fun r(a: Dp, b: Dp) = CornerRadius(mix(a.toPx(), b.toPx(), t).coerceAtMost(minOf(size.width, size.height) / 2f))
            return Outline.Rounded(
                RoundRect(
                    left = 0f, top = 0f, right = size.width, bottom = size.height,
                    topLeftCornerRadius = r(full.topStart, compact.topStart),
                    topRightCornerRadius = r(full.topEnd, compact.topEnd),
                    bottomRightCornerRadius = r(full.bottomEnd, compact.bottomEnd),
                    bottomLeftCornerRadius = r(full.bottomStart, compact.bottomStart)
                )
            )
        }
    }
}

/**
 * A transport button placed by rectangle rather than by a Row, so it can be
 * anywhere between its full and compact slots. Squashes on press instead of
 * showing a ripple, the Expressive press response, which also survives on an
 * artwork ground where a ripple would be invisible.
 */
@Composable
private fun MorphButton(
    full: DpRect?,
    compact: DpRect?,
    e: () -> Float,
    shape: Shape,
    container: Color,
    content: Color,
    icon: Painter,
    description: String,
    iconSize: Dp,
    compactIconScale: Float,
    fades: Boolean = false,
    enabled: Boolean = true,
    /** Sea Glass: a pebble instead of the filled shape. */
    glass: SkipGlass? = null,
    /** Glass: a disc of glass rises under the symbol while it's held. */
    glassBackdrop: com.glassbook.app.ui.liquid.LiquidBackdrop? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val squash by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.55f),
        label = "morphPress"
    )
    val place = if (full != null && compact != null) Modifier.morph(full, compact, e) else Modifier.fillMaxSize()
    if (glass != null) {
        val glow by animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 90 else 260), label = "morphGlow")
        Box(
            place
                .graphicsLayer {
                    scaleX = squash
                    scaleY = squash
                    if (fades) alpha = fade(e())
                }
                .clickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .requiredSize(glass.reference)
                    .graphicsLayer {
                        val t = e()
                        val now = minOf(mix(glass.full.w.value, glass.compact.w.value, t), mix(glass.full.h.value, glass.compact.h.value, t))
                        val k = now / glass.reference.value
                        scaleX = k
                        scaleY = k
                    }
                    .seaGlass(
                        pigment = glass.pigment,
                        recipe = com.glassbook.app.ui.seaglass.GlassRecipe.Pebble,
                        seed = glass.seed,
                        dark = glass.dark,
                        glow = { glow }
                    )
            )
            Icon(
                painter = icon,
                contentDescription = description,
                tint = if (enabled) glass.pigment.ink else glass.pigment.ink.copy(alpha = 0.35f),
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        val s = mix(1f, compactIconScale, e())
                        scaleX = s
                        scaleY = s
                    }
            )
        }
        return
    }
    Box(
        place
            .graphicsLayer {
                scaleX = squash
                scaleY = squash
                if (fades) alpha = fade(e())
            }
            .clip(shape)
            .background(if (enabled) container else container.copy(alpha = container.alpha * 0.5f))
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (glassBackdrop != null) {
            val lift by animateFloatAsState(
                targetValue = if (pressed) 1f else 0f,
                animationSpec = tween(if (pressed) 110 else 320),
                label = "morphLiquid"
            )
            if (lift > 0.01f) {
                Box(
                    Modifier
                        .fillMaxHeight(0.92f)
                        .aspectRatio(1f)
                        .graphicsLayer {
                            this.alpha = lift
                            val k = 0.82f + 0.18f * lift
                            scaleX = k
                            scaleY = k
                        }
                        .liquidGlass(glassBackdrop, com.glassbook.app.ui.liquid.LiquidMaterial.disc(), dark = true)
                )
            }
        }
        Icon(
            painter = icon,
            contentDescription = description,
            tint = if (enabled) content else content.copy(alpha = 0.35f),
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    val s = mix(1f, compactIconScale, e())
                    scaleX = s
                    scaleY = s
                }
        )
    }
}

@Composable
private fun PlayerIconButton(
    icon: Painter,
    description: String,
    tint: Color = OnPlayer,
    glass: com.glassbook.app.ui.liquid.LiquidBackdrop? = null,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(44.dp)
            .playerDisc(glass)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(if (glass != null) 21.dp else 24.dp))
    }
}

/** Glass: a small disc of glass under a player button, refracting the picture. */
private fun Modifier.playerDisc(glass: com.glassbook.app.ui.liquid.LiquidBackdrop?): Modifier =
    if (glass == null) this
    else this
        .padding(2.dp)
        .liquidGlass(glass, com.glassbook.app.ui.liquid.LiquidMaterial.disc(), dark = true)

/** The Sea Glass cover's corner, here and where the flight lands. */
private val SeaCoverCorner = 24.dp

/** A skip button's glass: its pigment, the size it's drawn at, and where it travels between. */
private data class SkipGlass(
    val pigment: com.glassbook.app.ui.seaglass.Pigment,
    val dark: Boolean,
    val reference: Dp,
    val full: DpRect,
    val compact: DpRect,
    val seed: Int = 32
)

/**
 * Sea Glass's ground behind the player: the page (paper, or the tide at
 * night) with the cover's glass color washed across its upper part, as light
 * through colored glass would pool on a table.
 */
@Composable
private fun SeaPlayerGround(
    wash: com.glassbook.app.ui.seaglass.SeaWash,
    dark: Boolean,
    landscape: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier.drawBehind {
            val center = if (landscape) Offset(size.width * 0.28f, size.height * 0.5f) else Offset(size.width / 2f, size.height * 0.30f)
            drawSeaWash(wash, dark, center, maxOf(size.width, size.height) * 0.62f)
        }
    )
}

/** The cover as Sea Glass sets it: inset on the page, rounded, whole. */
@Composable
private fun SeaPlayerCover(path: String?, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(SeaCoverCorner))) {
        Artwork(path = path, sizeDp = 360.dp, corner = 0.dp, fill = true)
    }
}

// ------------------------------------------------------------------ the ground

/**
 * The field behind everything, built the way Cider builds it.
 *
 * The cover is mirrored vertically underneath itself, and the pair is blurred
 * as one image. The first thing below the cover's bottom edge is then that
 * same edge reflected, so every color carries straight on down and the blur
 * runs across the seam instead of stopping at it. Under that, a tiny
 * full-screen blur fills whatever is below the reflection on a tall screen,
 * and a scrim deepens toward the controls so white type always reads.
 *
 * Both layers are made once per cover, off the main thread, as small softened
 * bitmaps. Two full-screen live blurs would be recomputed on every frame, and
 * this screen redraws every frame while the wave moves.
 */
@Composable
private fun PlayerBackdrop(path: String?, artHeight: Dp, landscape: Boolean, modifier: Modifier = Modifier) {
    val store = LocalCoverStore.current
    var field by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    var mirror by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        if (path.isNullOrBlank()) return@LaunchedEffect
        val made = withContext(Dispatchers.Default) {
            val source = store.peek(path, 160) ?: store.load(path, 160) ?: return@withContext null
            softened(source).asImageBitmap() to softenedMirror(source, aspect = 1.2f).asImageBitmap()
        } ?: return@LaunchedEffect
        field = made.first
        mirror = made.second
    }

    Box(modifier) {
        field?.let { image ->
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.3f
                        scaleY = 1.3f
                    }
            )
        }
        if (!landscape) {
            mirror?.let { image ->
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    filterQuality = FilterQuality.Low,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(artHeight * 2)
                )
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.06f),
                        0.42f to Color.Black.copy(alpha = 0.16f),
                        0.62f to Color.Black.copy(alpha = 0.34f),
                        1.00f to Color.Black.copy(alpha = 0.62f)
                    )
                )
        )
    }
}

/** The sharp cover, erased toward its foot (or its right edge, in landscape): a mask, never a color overlay. */
@Composable
private fun PlayerArtwork(path: String?, horizontal: Boolean, modifier: Modifier = Modifier) {
    val store = LocalCoverStore.current
    var bitmap by remember(path) { mutableStateOf(store.peek(path, 1080)) }
    LaunchedEffect(path) {
        if (bitmap == null && !path.isNullOrBlank()) {
            bitmap = withContext(Dispatchers.IO) { store.load(path, 1080) }
        }
    }
    val stops = arrayOf(
        0.00f to Color.Black,
        0.56f to Color.Black,
        0.74f to Color.Black.copy(alpha = 0.70f),
        0.88f to Color.Black.copy(alpha = 0.28f),
        1.00f to Color.Transparent
    )
    Box(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = if (horizontal) Brush.horizontalGradient(*stops) else Brush.verticalGradient(*stops),
                    blendMode = BlendMode.DstIn
                )
            }
    ) {
        bitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * System volume, observed rather than polled: a ContentObserver on the system
 * settings fires the moment the volume keys change it and costs nothing in
 * between, and it's unregistered when the player closes.
 */
@Composable
private fun VolumeRow(accent: Color, onGround: Color) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC)) }

    DisposableEffect(Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            }
        }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    fun apply(fraction: Float) {
        val target = (fraction * maxVolume).roundToInt().coerceIn(0, maxVolume)
        if (target != volume) {
            volume = target
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = null, tint = onGround, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        ThinSlider(
            progress = volume.toFloat() / maxVolume,
            accent = accent.copy(alpha = 0.85f),
            trackColor = onGround.copy(alpha = 0.18f),
            restHeight = 6.dp,
            activeHeight = 12.dp,
            enabled = true,
            onScrubStart = {},
            onScrub = { apply(it) },
            onScrubEnd = { apply(it) },
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(16.dp))
        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = onGround, modifier = Modifier.size(22.dp))
    }
}

/*
 * The panel's settle. 1.1 used GlassCast's (stiffness 380), which with the
 * flick carried into it read as too quick: about 180ms from rest to landed.
 * This one is less than half as stiff, about 280ms, with the same small bounce.
 */
/** GlassCast's panel spring. */
private val PanelSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 380f)
