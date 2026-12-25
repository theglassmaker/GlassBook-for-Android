package com.glassbook.app.ui

import com.glassbook.app.ui.liquid.filled
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import com.glassbook.app.ui.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.chapterAt
import com.glassbook.app.ui.seaglass.seaGlass

/** The rail's width with its margins, for pages to start after it. */
val RailWidth = 84.dp

/**
 * The wide layout's tabs (1.2): a rail down the left side instead of the bar
 * across the bottom, so a phone on its side or an unfolded foldable keeps its
 * whole height for the page. In 1.1 the bar and the mini player took about
 * 170dp off the bottom of a 400dp-tall screen.
 *
 * The tabs are icons in a pill the bar's color (each named for TalkBack),
 * the selected one on a lighter disc. At the foot is what's playing, as the
 * bubble the mini player becomes (RailBubble): tap it to open the player,
 * and it flies there as the mini player's does. A play button sits under it.
 */
@Composable
fun SideRail(
    tabs: List<GlassTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    tint: () -> Color,
    content: () -> Color,
    book: Book?,
    isPlaying: Boolean,
    position: State<Long>,
    durationMs: Long,
    onPlayPause: () -> Unit,
    onOpenPlayer: () -> Unit,
    /** The cover's flight to the player needs the player's open/close scope. */
    nowPlaying: @Composable (@Composable () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val roomForButton = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 390
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    // Material Glass: the bar's own glass, the opposite of the page it's beside.
    val glass = com.glassbook.app.ui.liquid.LocalLiquid.current
    val over = if (glass != null) androidx.compose.runtime.remember(glass) { glass.tones(!glass.dark) } else null
    val ink: () -> Color = if (tokens != null) ({ tokens.ink }) else if (over != null) ({ over.onContainer }) else content
    val pillModifier = if (tokens != null) {
        Modifier.seaGlass(
            pigment = tokens.fog,
            recipe = com.glassbook.app.ui.seaglass.GlassRecipe.Quiet,
            seed = 5,
            dark = tokens.dark
        )
    } else if (over != null) {
        Modifier.clip(RoundedCornerShape(30.dp)).background(over.container)
    } else {
        Modifier
            .clip(RoundedCornerShape(30.dp))
            .drawBehind {
                drawRect(tint())
                val hairline = 0.5.dp.toPx()
                drawRoundRect(
                    color = content().copy(alpha = 0.08f),
                    topLeft = Offset(hairline / 2f, hairline / 2f),
                    size = Size(size.width - hairline, size.height - hairline),
                    cornerRadius = CornerRadius(30.dp.toPx()),
                    style = Stroke(hairline)
                )
            }
    }

    Column(
        modifier
            .fillMaxHeight()
            .windowInsetsPadding(
                WindowInsets.displayCutout.union(WindowInsets.navigationBars).only(WindowInsetsSides.Start)
                    .union(statusRoom.only(WindowInsetsSides.Top))
                    .union(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
            )
            // Every touch on the rail is the rail's, gaps included.
            .pointerInput(Unit) {}
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 10.dp)
            .width(RailWidth - 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        Column(
            pillModifier.padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                val disc = animateColorAsState(
                    if (selected) over?.filled() ?: ink().copy(alpha = 0.16f) else Color.Transparent,
                    tween(220),
                    label = "railDisc"
                )
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .drawBehind { drawRect(disc.value) }
                        .clickable {
                            haptics.play(Haptic.Tap)
                            onTabSelected(index)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected && over != null) over.onPrimary else ink().copy(alpha = if (selected) 1f else 0.66f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (book != null) {
            nowPlaying {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RailBubble(
                        book = book,
                        isPlaying = isPlaying,
                        position = position,
                        durationMs = durationMs,
                        onClick = {
                            haptics.play(Haptic.Expand)
                            onOpenPlayer()
                        }
                    )
                    // A short screen (under about 390dp) keeps the bubble
                    // only: the play button is a tap away in the player.
                    if (roomForButton) {
                        Spacer(Modifier.height(6.dp))
                        RailPlayButton(isPlaying, book.coverPath, if (over != null) ({ over.container }) else tint, ink, onPlayPause)
                    }
                }
            }
        }
    }
}

/**
 * What's playing, at the rail's foot: the same bubble the mini player turns
 * into on a phone held upright. 1.2 had a plain rounded cover in a round
 * ring drawn in the bar's ink, which on a light page was white on white, so
 * all that showed was a square cover.
 *
 * In the Original and Glass looks it's the cover cut to the scalloped
 * cookie, turning slowly while it plays, inside a ring of the same shape
 * that fills with the chapter. In Sea Glass it's the worn pebble with its
 * line round it and its shadow on the page. The flight to the player starts
 * and lands on exactly this outline (MiniArtShape).
 */
@Composable
private fun RailBubble(
    book: Book,
    isPlaying: Boolean,
    position: State<Long>,
    durationMs: Long,
    onClick: () -> Unit
) {
    val (colors, _) = rememberArtworkColors(book.coverPath)
    val surface by animateColorAsState(colors.chromeSurface, tween(600), label = "railSurface")
    val button by animateColorAsState(colors.chromeButton, tween(600), label = "railButton")
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val pigment = if (tokens != null) {
        com.glassbook.app.ui.seaglass.animatePigment(
            androidx.compose.runtime.remember(colors, tokens.dark) {
                com.glassbook.app.ui.seaglass.seaPigment(colors.meshAccent, tokens.dark)
            }
        )
    } else {
        null
    }
    val spin = rememberFrameClock(running = isPlaying, fps = 30)
    val ring = androidx.compose.runtime.remember { Path() }
    val arc = androidx.compose.runtime.remember { Path() }
    val clip = androidx.compose.runtime.remember { Path() }
    val measure = androidx.compose.runtime.remember { PathMeasure() }
    val density = androidx.compose.ui.platform.LocalDensity.current.density

    fun fraction(): Float {
        val positionMs = position.value
        val chapter = book.chapters.chapterAt(positionMs)?.takeIf { book.hasChapters }
        val start = chapter?.startMs ?: 0L
        val end = chapter?.let { book.endOf(it) } ?: durationMs
        return if (end > start) ((positionMs - start).toFloat() / (end - start)).coerceIn(0f, 1f) else 0f
    }

    Box(
        Modifier
            .size(BubbleSize)
            .drawBehind {
                // Read while drawing: the position ticking and the slow turn
                // redraw this and nothing else.
                val played = fraction()
                if (tokens != null && pigment != null) {
                    with(com.glassbook.app.ui.seaglass.GlassGround) {
                        drawGround(
                            width = size.width / density,
                            height = size.height / density,
                            radius = size.width / 2f / density,
                            recipe = com.glassbook.app.ui.seaglass.GlassRecipe.Pebble,
                            pigment = pigment,
                            dark = tokens.dark,
                            strength = 0.7f
                        )
                    }
                    val stroke = RingStroke.toPx() * 0.86f
                    seaBubbleOutline(
                        ring, size.width - stroke, size.height - stroke, density,
                        e = 1f, cornerDp = 0f, turn = spin.value / SeaBubbleBreath
                    )
                    translate(stroke / 2f, stroke / 2f) {
                        drawPath(ring, tokens.ink.copy(alpha = 0.16f), style = Stroke(stroke))
                        measure.setPath(ring, true)
                        val length = measure.length * played
                        if (length > 0.5f) {
                            arc.reset()
                            measure.getSegment(0f, length, arc, true)
                            drawPath(arc, if (tokens.dark) pigment.edge else pigment.ink, style = Stroke(stroke, cap = StrokeCap.Round))
                        }
                    }
                } else {
                    val stroke = RingStroke.toPx()
                    val rotation = (spin.value / 2.4f) * (2 * PI / CookieLobes).toFloat()
                    val path = cookiePath(size.width, size.height, rotation = rotation, inset = stroke / 2f, steps = 72)
                    path.close()
                    drawPath(path, surface, style = Stroke(stroke))
                    measure.setPath(path, true)
                    val length = measure.length * played
                    if (length > 0.5f) {
                        arc.reset()
                        measure.getSegment(0f, length, arc, true)
                        drawPath(arc, button, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                }
            }
            .clickable(
                interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(BubbleSize - BubbleInset * 2)
                .drawWithContent {
                    MiniArtShape.bubble = 1f
                    MiniArtShape.roundness = 0.5f
                    if (tokens != null) {
                        val turn = spin.value / SeaBubbleBreath
                        MiniArtShape.sea = true
                        MiniArtShape.seaTurn = turn
                        seaBubbleOutline(clip, size.width, size.height, density, e = 1f, cornerDp = 12f, turn = turn)
                        clipPath(clip) { this@drawWithContent.drawContent() }
                    } else {
                        val rotation = (spin.value / 2.4f) * (2 * PI / CookieLobes).toFloat()
                        MiniArtShape.sea = false
                        MiniArtShape.rotation = rotation
                        val path = cookiePath(size.width, size.height, rotation = rotation, steps = 72)
                        path.close()
                        clipPath(path) { this@drawWithContent.drawContent() }
                    }
                }
        ) {
            Artwork(
                url = book.coverPath,
                sizeDp = BubbleSize - BubbleInset * 2,
                corner = 0.dp,
                modifier = Modifier.sharedArtwork(MiniArtKey, LocalPlayerScope.current, clip = FlightClip)
            )
        }
    }
}

/** Play and pause under the bubble: a pebble of the cover's glass in Sea Glass, a disc the bar's color otherwise. */
@Composable
private fun RailPlayButton(
    isPlaying: Boolean,
    coverPath: String?,
    tint: () -> Color,
    content: () -> Color,
    onPlayPause: () -> Unit
) {
    val haptics = rememberHaptics()
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    if (tokens != null) {
        val (colors, _) = rememberArtworkColors(coverPath)
        val pigment = com.glassbook.app.ui.seaglass.animatePigment(
            androidx.compose.runtime.remember(colors, tokens.dark) {
                com.glassbook.app.ui.seaglass.seaPigment(colors.meshAccent, tokens.dark)
            }
        )
        SeaPlayPebble(
            isPlaying = isPlaying,
            pigment = pigment,
            dark = tokens.dark,
            size = 42.dp,
            iconSize = 22.dp,
            onClick = {
                haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                onPlayPause()
            }
        )
        return
    }
    Box(
        Modifier
            .size(42.dp)
            .clip(CircleShape)
            .drawBehind { drawRect(tint()) }
            .clickable {
                haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                onPlayPause()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (isPlaying) tr("Pause") else tr("Play"),
            tint = content(),
            modifier = Modifier.size(22.dp)
        )
    }
}

/** The mini player's bubble, at the same size. */
private val BubbleSize = 58.dp
private val BubbleInset = 7.dp
private val RingStroke = 3.5.dp

