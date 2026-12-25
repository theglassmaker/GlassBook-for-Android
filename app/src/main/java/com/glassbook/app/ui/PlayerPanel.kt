package com.glassbook.app.ui

import com.glassbook.app.data.Chapter
import com.glassbook.app.data.Bookmark
import com.glassbook.app.data.Book
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.geometry.Offset
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import com.glassbook.app.ui.liquid.clear
import com.glassbook.app.ui.liquid.filled
import com.glassbook.app.ui.liquid.tonePiece
import com.glassbook.app.ui.liquid.tray
import com.glassbook.app.ui.liquid.liquidGlass
import com.glassbook.app.ui.liquid.quiet
import com.glassbook.app.ui.liquid.tile
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DeleteOutline
import com.glassbook.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import com.glassbook.app.ui.seaglass.seaGlass
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.player.SleepTimer
import kotlin.math.roundToInt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.geometry.RoundRect
import com.glassbook.app.ui.liquid.meltGlass
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.ui.layout.layout

enum class PanelTab { CHAPTERS, BOOKMARKS, INFO, SPEED, TIMER }

/** Height of the panel's header — also the collapsed strip, since they're one surface. */
val PanelHeaderHeight: Dp = 80.dp

/*
 * The panel's text color: white on the dark panel of the Original look, ink
 * on Sea Glass's paper. Provided by PlayerPanel to everything inside it.
 */
private val LocalPanelInk = androidx.compose.runtime.staticCompositionLocalOf { Color.White }

/** The panel's ink, for pages drawn inside it (the transcript reader). */
internal val panelInk: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalPanelInk.current
private val Ink: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalPanelInk.current
private val InkDim: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalPanelInk.current.copy(alpha = 0.62f)

/**
 * The pull-up panel: chapters, bookmarks, the transcript, speed and the
 * sleep timer, inside the player rather than in sheets laid over it.
 *
 * One surface in two states. Collapsed, its header is the strip along the
 * player's foot; pulled up, that same header rides to the top and the body
 * comes into view below it.
 *
 * **Opaque, in the cover's hue.** The first version was a translucent dark
 * layer over the artwork, and the artwork showed straight through it — faces
 * and cover type behind the chapters, which is what made it look broken. It's a
 * solid surface now, the cover's own hue at a fixed dark lightness, so it
 * belongs to the book and still reads cleanly. And it renders under a full
 * dark color scheme rather than a patched copy of the app's, so nothing in it
 * can pick up a light-theme color — which is why light mode looked worse.
 */
@Composable
fun PlayerPanel(
    expand: Float,
    tab: PanelTab,
    art: String,
    chapterCount: Int,
    bookmarkCount: Int,
    speed: Float,
    timerArmed: Boolean,
    surface: Color,
    accent: Color,
    /** The text color: white on the Original look's dark panel, ink on Sea Glass's paper. */
    ink: Color = Color.White,
    /** Sea Glass: the cover's glass, for the capsule of buttons. */
    glass: com.glassbook.app.ui.seaglass.Pigment? = null,
    /** Liquid Glass: the player's picture, for the panel to be glass over. */
    glassBackdrop: com.glassbook.app.ui.liquid.LiquidBackdrop? = null,
    /** Material Glass: the strip's own colors at rest, the opposite of the page's, as the tab bar's are. */
    barTones: com.glassbook.app.ui.liquid.GlassTones? = null,
    onTab: (PanelTab) -> Unit,
    /** It's being pulled up from this one: that's the page to come up. */
    onPick: (PanelTab) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier = Modifier,
    body: @Composable (PanelTab) -> Unit
) {
    androidx.compose.runtime.CompositionLocalProvider(LocalPanelInk provides (glassBackdrop?.tones?.onContainer ?: ink)) {
        if (glassBackdrop != null) {
            LiquidPanelContent(expand, tab, chapterCount, bookmarkCount, speed, timerArmed, accent, glassBackdrop, barTones ?: glassBackdrop.tones, onTab, onPick, onDrag, onDragEnd, modifier, body)
        } else {
            PanelContent(expand, tab, art, chapterCount, bookmarkCount, speed, timerArmed, surface, accent, glass, onTab, onPick, onDrag, onDragEnd, modifier, body)
        }
    }
}

/**
 * What a tab is called, in the room its buttons leave: in smaller letters when
 * it takes that to show all of it, as it does in some languages, and cut short
 * only where even that isn't enough and it has no shorter name. [room] is what
 * there'll be once the panel is open, for a title whose room grows with it:
 * the letters don't.
 */
@Composable
private fun PanelName(shown: PanelTab?, style: androidx.compose.ui.text.TextStyle, room: Dp = Dp.Unspecified) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val long = panelTitle(shown)
    val short = if (shown == PanelTab.TIMER) tr("Timer") else long
    fun wide(name: String) = measurer.measure(name, style, softWrap = false, maxLines = 1).size.width
    val needs = androidx.compose.runtime.remember(long, short, style, measurer) { wide(long) to wide(short) }
    androidx.compose.foundation.layout.BoxWithConstraints {
        val has = if (room == Dp.Unspecified) constraints.maxWidth.toFloat() else with(androidx.compose.ui.platform.LocalDensity.current) { room.toPx() }
        val whole = needs.first * SmallestName <= has
        val need = if (whole) needs.first else needs.second
        // A hair less than all of it: letters don't get narrower quite as evenly as numbers do.
        val k = if (need <= has) 1f else (has * 0.985f / need).coerceIn(SmallestName, 1f)
        Text(
            text = if (whole) long else short,
            style = if (k == 1f) style else style.copy(fontSize = style.fontSize * k),
            color = Ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private const val SmallestName = 0.76f

/** The panel's title for a tab, and the line under it. */
@Composable
private fun panelTitle(shown: PanelTab?): String = when (shown) {
    PanelTab.INFO -> tr("Transcript")
    PanelTab.BOOKMARKS -> tr("Bookmarks")
    PanelTab.SPEED -> tr("Speed & sound")
    PanelTab.TIMER -> tr("Sleep timer")
    else -> tr("Chapters")
}

@Composable
private fun panelSubtitle(shown: PanelTab?, chapterCount: Int, bookmarkCount: Int, speed: Float, timerArmed: Boolean): String = when {
    shown == PanelTab.INFO -> tr("Read along")
    shown == PanelTab.BOOKMARKS -> when (bookmarkCount) {
        0 -> tr("No bookmarks")
        1 -> tr("1 bookmark")
        else -> tr("{0} bookmarks", bookmarkCount)
    }
    shown == PanelTab.SPEED -> formatSpeed(speed)
    shown == PanelTab.TIMER -> if (timerArmed) tr("Running") else tr("Off")
    chapterCount == 0 -> tr("No chapters")
    chapterCount == 1 -> tr("1 chapter")
    else -> tr("{0} chapters", chapterCount)
}

/**
 * Material Glass's panel. At rest it's a capsule of glass floating over the
 * foot of the player, the five buttons spread along it. Pulled up, the
 * capsule grows out to the edges and up into a sheet of the same glass, the
 * buttons gather to the right and the tab's title comes in at the left. It
 * refracts the player's picture ([backdrop]) all the way, so the cover's
 * color carries on through it.
 */
@Composable
private fun LiquidPanelContent(
    expand: Float,
    tab: PanelTab,
    chapterCount: Int,
    bookmarkCount: Int,
    speed: Float,
    timerArmed: Boolean,
    accent: Color,
    backdrop: com.glassbook.app.ui.liquid.LiquidBackdrop,
    barTones: com.glassbook.app.ui.liquid.GlassTones,
    onTab: (PanelTab) -> Unit,
    onPick: (PanelTab) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier,
    body: @Composable (PanelTab) -> Unit
) {
    val e = expand.coerceIn(0f, 1f)
    val open = e > 0.5f
    // At rest it's a bar, and stands off the page as the tab bar does (dark
    // on a light page, pale on a dark one). Opening, it turns into a page of
    // the player's own light or dark, so reading in bed isn't a bright sheet.
    // The glass turns all the way; what's written on it turns in the middle
    // of that, quickly, so it's never long the same gray as the glass.
    val turned = com.glassbook.app.ui.liquid.smooth(0.06f, 0.62f, e)
    val glassTones = com.glassbook.app.ui.liquid.mixTones(barTones, backdrop.tones, turned)
    val panelInk = androidx.compose.ui.graphics.lerp(barTones.onContainer, backdrop.tones.onContainer, com.glassbook.app.ui.liquid.smooth(0.36f, 0.64f, turned))
    // The capsule: in from the sides and off the top edge at rest, the
    // height of the header strip less its margins.
    val capsule = PanelHeaderHeight - 14.dp
    val drop = rememberRailDrop(PanelTabs.size, if (e > 0.02f) tab.ordinal else -1)
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val inset = 12.dp * (1f - e)
        val top = 6.dp * (1f - e)
        val shapeH = capsule + (maxHeight - capsule) * e
        val shape = RoundedCornerShape(34.dp)
        // Pulled up, it's as wide as the screen exactly, so both its top
        // corners are whole, and only that top edge catches the light: down
        // the screen's sides it read as stray white lines. (It used to reach
        // past the sides to hide them, and took most of each corner with it.)
        // It does reach past the foot.
        Box(
            Modifier
                .offset(inset, top)
                // Allowed past the panel's bounds, at the foot.
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(maxWidth - inset * 2, shapeH + 24.dp * e)
                .panelShadow(34.dp) { 0.16f + 0.24f * (e * 3f).coerceIn(0f, 1f) }
                .liquidGlass(
                    backdrop,
                    // A bar of the usual glass at rest; pulled up it's a page of
                    // text, so it gathers body and blur on the way.
                    remember(e, glassTones, com.glassbook.app.ui.liquid.GlassFinish.liquid) {
                        val rest = com.glassbook.app.ui.liquid.LiquidMaterial.bar(glassTones)
                        val slab = com.glassbook.app.ui.liquid.LiquidMaterial.slab(glassTones)
                        rest.copy(
                            ink = barTones.onContainer, inkTo = backdrop.tones.onContainer, turned = turned,
                            dusk = (if (barTones.dark) 1f - turned else 0f) + (if (backdrop.tones.dark) turned else 0f),
                            tint = androidx.compose.ui.graphics.lerp(rest.tint, slab.tint, e),
                            strength = rest.strength + (slab.strength - rest.strength) * e,
                            // A page of it bends at the top edge only a little.
                            bend = com.glassbook.app.ui.liquid.GlassFinish.Bend * (1f - 0.75f * e),
                            blur = com.glassbook.app.ui.liquid.GlassFinish.barBlur.let { it + ((slab.blur ?: it) - it) * e },
                            finish = e,
                            shadow = false
                        )
                    },
                    corner = 34.dp,
                    dark = glassTones.dark,
                    sheet = e
                )
        )
        Column(
            Modifier
                .offset(inset, top)
                .size(maxWidth - inset * 2, maxHeight - top)
                .clip(shape)
                // The panel owns every touch that lands on it.
                .pointerInput(Unit) {}
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(capsule)
                    .railTouch(
                        drop, with(density) { PanelEdge.toPx() }, with(density) { PanelSlot.toPx() },
                        open = if (open) tab.ordinal else -1,
                        onPick = { onPick(PanelTabs[it]) }, onChoose = { onTab(PanelTabs[it]) },
                        onDrag = onDrag, onDragEnd = onDragEnd
                    ),
                // Just the row, in the middle of the capsule. There was a
                // handle over it, which said what the glass already does and
                // pushed the symbols 5dp below the middle.
                verticalArrangement = Arrangement.Center
            ) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPanelInk provides panelInk) {
                androidx.compose.foundation.layout.BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(horizontal = 10.dp)
                ) {
                    // Spread along the capsule at rest; gathered into a
                    // pill at the right once it's open.
                    val packed = 46.dp * 5 + 8.dp
                    val rowW = maxWidth + (packed - maxWidth) * e
                    val titleShown = ((e - 0.35f) / 0.5f).coerceIn(0f, 1f)
                    val titleRoom = maxWidth - packed - 18.dp
                    if (titleShown > 0f) {
                        Column(
                            Modifier
                                .align(Alignment.CenterStart)
                                .width((maxWidth - rowW - 10.dp).coerceAtLeast(0.dp))
                                .padding(start = 8.dp)
                                .graphicsLayer { alpha = titleShown }
                        ) {
                            val shown = if (open) tab else null
                            PanelName(shown, MaterialTheme.typography.titleMedium, room = titleRoom)
                            Text(
                                text = panelSubtitle(shown, chapterCount, bookmarkCount, speed, timerArmed),
                                style = MaterialTheme.typography.bodySmall,
                                color = InkDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    // Gathered, the buttons sit in a pill of glass set into
                    // the panel. The one that's open has the drop under it.
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .width(rowW)
                            .railRow(drop)
                    ) {
                        if (e > 0.01f) {
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .graphicsLayer { alpha = e }
                                    .tonePiece(glassTones.tray(), 24.dp)
                            )
                        }
                        RailSymbols(drop, glassTones, backdrop, bookmarkCount, timerArmed, onTab)
                    }
                }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .graphicsLayer { alpha = ((e - 0.2f) / 0.5f).coerceIn(0f, 1f) }
            ) {
                PanelColors(accent) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalPanelOpen provides (e > 0.3f)) { body(tab) }
                }
            }
        }
    }
}

/** The five buttons at the head of the panel, side by side. */
private val PanelTabsWidth = 246.dp

@Composable
private fun PanelContent(
    expand: Float,
    tab: PanelTab,
    art: String,
    chapterCount: Int,
    bookmarkCount: Int,
    speed: Float,
    timerArmed: Boolean,
    surface: Color,
    accent: Color,
    glass: com.glassbook.app.ui.seaglass.Pigment?,
    onTab: (PanelTab) -> Unit,
    onPick: (PanelTab) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier,
    body: @Composable (PanelTab) -> Unit
) {
    val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    val open = expand > 0.5f
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val drop = rememberRailDrop(PanelTabs.size, if (expand > 0.02f) tab.ordinal else -1)
    val density = androidx.compose.ui.platform.LocalDensity.current

    Column(
        modifier
            // Sea Glass: a sheet of paper laid over the page, its edge
            // lifted by a soft shadow above it and a hairline.
            .then(
                if (tokens != null) {
                    Modifier.drawBehind {
                        val lift = 14.dp.toPx()
                        drawRect(
                            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = if (tokens.dark) 0.28f else 0.06f),
                                startY = -lift,
                                endY = 30.dp.toPx()
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(0f, -lift),
                            size = androidx.compose.ui.geometry.Size(size.width, lift + 30.dp.toPx())
                        )
                    }
                } else {
                    Modifier
                }
            )
            // Original (2.3): it casts a shadow up over the
            // player as it's pulled up.
            .then(if (tokens == null) Modifier.panelShadow(30.dp) { 0.5f * (expand * 3f).coerceIn(0f, 1f) } else Modifier)
            .clip(shape)
            .background(surface)
            .then(if (tokens != null) Modifier.border(0.75.dp, tokens.hairline, shape) else Modifier)
            // The panel owns every touch that lands on it.
            .pointerInput(Unit) {}
    ) {
        // ---- header: the strip when collapsed, the title bar when open ----
        Column(
            Modifier
                .fillMaxWidth()
                .height(PanelHeaderHeight)
                .railTouch(
                    drop, with(density) { PanelEdge.toPx() }, with(density) { PanelSlot.toPx() },
                    open = if (open) tab.ordinal else -1,
                    onPick = { onPick(PanelTabs[it]) }, onChoose = { onTab(PanelTabs[it]) },
                    onDrag = onDrag, onDragEnd = onDragEnd
                )
                .padding(top = 8.dp)
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Ink.copy(alpha = 0.34f))
            )
            Spacer(Modifier.height(12.dp))
            /*
             * At rest it's the five buttons, across the whole width. Pulled up,
             * they draw in to the right and what's open gets its name beside
             * them. (The name used to be there from the start, with the cover,
             * in the room the buttons left: "Playing …".)
             */
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                val named = com.glassbook.app.ui.liquid.smooth(0.30f, 0.85f, expand)
                AnimatedContent(
                    targetState = if (open) tab else null,
                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = PanelTabsWidth + 12.dp)
                        .graphicsLayer {
                            alpha = named
                            translationX = (1f - named) * -14.dp.toPx()
                        },
                    label = "panelTitle"
                ) { shown ->
                    Column {
                        PanelName(shown, if (tokens != null) com.glassbook.app.ui.seaglass.rowTitleStyle() else MaterialTheme.typography.titleMedium)
                        Text(
                            text = panelSubtitle(shown, chapterCount, bookmarkCount, speed, timerArmed),
                            style = MaterialTheme.typography.bodySmall,
                            color = InkDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // On glass, the icons take the glass's ink.
                val onCapsule = if (tokens != null && glass != null) glass.ink else Ink
                // The button pill, with speed and timer joining the book's own,
                // info. Each opens the panel on its own tab, and the one that's
                // open has the drop under it (RailDrop).
                Row(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .layout { measurable, constraints ->
                            val own = PanelTabsWidth.toPx()
                            val w = (constraints.maxWidth + (own - constraints.maxWidth) * com.glassbook.app.ui.liquid.smooth(0.05f, 0.80f, expand)).roundToInt()
                            val p = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                            layout(w, p.height) { p.place(0, 0) }
                        }
                        .railRow(drop)
                        .then(
                            if (tokens != null && glass != null) {
                                Modifier.seaGlass(
                                    pigment = glass,
                                    recipe = com.glassbook.app.ui.seaglass.GlassRecipe.Quiet,
                                    seed = 17,
                                    dark = tokens.dark
                                )
                            } else {
                                Modifier
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Ink.copy(alpha = 0.10f))
                            }
                        )
                        .then(railMark(drop, glass, onCapsule))
                        .padding(PanelEdge),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalPanelInk provides onCapsule,
                        com.glassbook.app.ui.seaglass.LocalSeaTint provides glass
                    ) {
                    PanelTabButton(drop, PanelTab.CHAPTERS, { onTab(PanelTab.CHAPTERS) }) {
                        Icon(BookGlyphs.Chapters, tr("Chapters"), Modifier.size(21.dp), tint = Ink)
                    }
                    PanelTabButton(drop, PanelTab.BOOKMARKS, { onTab(PanelTab.BOOKMARKS) }) {
                        Icon(
                            if (bookmarkCount > 0) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            tr("Bookmarks"),
                            Modifier.size(21.dp),
                            tint = Ink
                        )
                    }
                    PanelTabButton(drop, PanelTab.INFO, { onTab(PanelTab.INFO) }) {
                        TranscriptGlyph(tint = Ink, size = 21.dp, contentDescription = tr("Transcript"))
                    }
                    PanelTabButton(drop, PanelTab.SPEED, { onTab(PanelTab.SPEED) }) {
                        Icon(OwnGlyphs.Pulse, tr("Speed & sound"), Modifier.size(19.5.dp), tint = Ink)
                    }
                    // Lit while a timer runs, not only while its tab is open —
                    // with the accent moon, the timer's only status in the player.
                    PanelTabButton(drop, PanelTab.TIMER, { onTab(PanelTab.TIMER) }, lit = timerArmed) {
                        Icon(
                            Icons.Filled.Bedtime,
                            tr("Sleep timer"),
                            Modifier.size(18.5.dp),
                            tint = if (timerArmed && glass == null) accent else Ink
                        )
                    }
                    }
                }
            }
        }

        // ---- body ----
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer { alpha = ((expand - 0.2f) / 0.5f).coerceIn(0f, 1f) }
        ) {
            PanelColors(accent) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPanelOpen provides (expand > 0.3f)) { body(tab) }
            }
        }
    }
}

/** The five, in their order along the bar. */
private val PanelTabs = PanelTab.entries

/** Each of the five's own width, and what there is at the ends of the row they're in. */
private val PanelSlot = 46.dp
private val PanelEdge = 4.dp

/**
 * Material Glass's five, with the drop under them: the play button's own
 * glass, milky or clear as the finish has it. What's over the drop is in its
 * ink and what isn't in the bar's, cut at the drop's edge as it goes by, so
 * the symbols themselves never bend. (It was a lens over them in Liquid, for
 * an afternoon. It looked like a soap bubble.)
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.RailSymbols(
    drop: RailDrop,
    tones: com.glassbook.app.ui.liquid.GlassTones,
    /** The player's picture, which the drop is glass over. */
    page: com.glassbook.app.ui.liquid.LiquidBackdrop,
    bookmarkCount: Int,
    timerArmed: Boolean,
    onTab: (PanelTab) -> Unit
) {
    val shape = remember { RailShape() }
    val path = remember { androidx.compose.ui.graphics.Path() }
    fun androidx.compose.ui.graphics.drawscope.DrawScope.traced(): Boolean {
        if (drop.there.value <= 0.01f) return false
        shape.pose(drop, wide = 44f, high = 36f, grown = 6f) { railSpot(it, drop.count, size.width / density, PanelEdge.value, PanelSlot.value) }
        shape.trace(path, size.height / 2f, density)
        return true
    }
    @Composable
    fun Symbols(asButtons: Boolean) {
        PanelTabs.forEach { tab ->
            RailButton(drop, tab, tones, if (asButtons) ({ onTab(tab) }) else null, lit = tab == PanelTab.TIMER && timerArmed) {
                // The second time round it's only paint.
                fun said(name: String) = name.takeIf { asButtons }
                when (tab) {
                    PanelTab.CHAPTERS -> Icon(BookGlyphs.Chapters, said(tr("Chapters")), Modifier.size(23.dp), tint = Ink)
                    PanelTab.INFO -> TranscriptGlyph(tint = Ink, size = 23.dp, contentDescription = said(tr("Transcript")))
                    PanelTab.BOOKMARKS -> Icon(
                        if (bookmarkCount > 0) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        said(tr("Bookmarks")), Modifier.size(23.dp), tint = Ink
                    )
                    PanelTab.SPEED -> Icon(OwnGlyphs.Pulse, said(tr("Speed & sound")), Modifier.size(21.5.dp), tint = Ink)
                    PanelTab.TIMER -> Icon(Icons.Filled.Bedtime, said(tr("Sleep timer")), Modifier.size(20.dp), tint = Ink)
                }
            }
        }
    }
    Box(
        Modifier
            .matchParentSize()
            .meltGlass(page, tones.dark, blur = com.glassbook.app.ui.liquid.GlassFinish.buttonBlur, shadow = false) {
                if (!it.traced()) return@meltGlass
                calm = 2f
                finish = 1f
                shape.glass(this, 0f, it.size.height / 2f / it.density, tones.filled(), com.glassbook.app.ui.liquid.GlassFinish.Filled, tones.onPrimary)
            }
    )
    Row(
        Modifier
            .fillMaxWidth()
            .drawWithContent {
                if (!traced()) drawContent()
                else clipPath(path, androidx.compose.ui.graphics.ClipOp.Difference) { this@drawWithContent.drawContent() }
            }
            .padding(PanelEdge),
        horizontalArrangement = Arrangement.SpaceBetween
    ) { Symbols(asButtons = true) }
    Row(
        Modifier
            .matchParentSize()
            .drawWithContent { if (traced()) clipPath(path) { this@drawWithContent.drawContent() } }
            .padding(PanelEdge)
            .clearAndSetSemantics { },
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalPanelInk provides tones.onPrimary) { Symbols(asButtons = false) }
    }
}

/** One of the five: its symbol, bigger while the drop is held over it. */
@Composable
private fun RailButton(
    drop: RailDrop,
    tab: PanelTab,
    glass: com.glassbook.app.ui.liquid.GlassTones,
    onClick: (() -> Unit)?,
    /** It has a mark of its own, whatever's open: the timer, while one's running. */
    lit: Boolean = false,
    content: @Composable () -> Unit
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    if (onClick != null) FeltTaps(interaction)
    val i = tab.ordinal
    Box(
        Modifier
            .size(width = PanelSlot, height = 40.dp)
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (lit && onClick != null) Box(
            Modifier
                .size(width = 44.dp, height = 36.dp)
                .tonePiece(glass.filled(), 18.dp)
        )
        Box(
            Modifier.graphicsLayer {
                val k = 1f + 0.24f * drop.under(i) * drop.lift.value
                scaleX = k
                scaleY = k
            },
            contentAlignment = Alignment.Center
        ) {
            if (lit) androidx.compose.runtime.CompositionLocalProvider(LocalPanelInk provides glass.onPrimary) { content() } else content()
        }
    }
}

@Composable
private fun PanelTabButton(
    drop: RailDrop,
    tab: PanelTab,
    onClick: () -> Unit,
    /** It has a mark of its own, whatever's open: the timer, while one's running. */
    lit: Boolean = false,
    content: @Composable () -> Unit
) {
    val i = tab.ordinal
    val lifted = Modifier.graphicsLayer {
        val k = 1f + 0.16f * drop.under(i) * drop.lift.value
        scaleX = k
        scaleY = k
    }
    // Sea Glass: no rectangle of ripple on a pebble. The button gives a
    // little under the finger, and the open tab is a small, clearer pebble
    // set into the capsule.
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val tint = com.glassbook.app.ui.seaglass.LocalSeaTint.current
    if (tokens != null && tint != null) {
        val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val squash by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (pressed) 0.86f else 1f,
            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 700f),
            label = "panelTabPress"
        )
        val pebble = railPebble(tint, tokens.dark)
        Box(
            Modifier
                .size(width = 46.dp, height = 40.dp)
                .graphicsLayer {
                    scaleX = squash
                    scaleY = squash
                }
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            if (lit) {
                Box(
                    Modifier
                        .size(width = 42.dp, height = 34.dp)
                        .graphicsLayer { alpha = 1f - drop.under(i) }
                        .seaGlass(
                            pigment = pebble,
                            recipe = com.glassbook.app.ui.seaglass.GlassRecipe.Pebble,
                            seed = 23,
                            dark = tokens.dark,
                            ground = false
                        )
                )
            }
            Box(lifted) { content() }
        }
        return
    }
    // Original: the pill's own curve, a step in from it. Squarer corners ran
    // into the pill's round end at the first button and the last. The drop is
    // what answers a press here. (There was a ripple as well: slide away, and
    // it was a second circle, staying behind.)
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    FeltTaps(interaction)
    Box(
        Modifier
            .size(width = 46.dp, height = 40.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(if (lit) Ink.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Box(lifted) { content() } }
}

/** Sea Glass's pebble for the one that's open: clearer than the capsule it's in. */
@Composable
private fun railPebble(tint: com.glassbook.app.ui.seaglass.Pigment, dark: Boolean) = remember(tint, dark) {
    com.glassbook.app.ui.seaglass.Pigment(
        body = androidx.compose.ui.graphics.lerp(tint.edge, Color.White, if (dark) 0.1f else 0.45f),
        edge = Color.White,
        ink = tint.ink
    )
}

/** The drop in the other two looks: a pebble in Sea Glass, which moves as one, and in Original a flat one that melts along. */
@Composable
private fun railMark(drop: RailDrop, glass: com.glassbook.app.ui.seaglass.Pigment?, ink: Color): Modifier {
    val shape = remember { RailShape() }
    val path = remember { androidx.compose.ui.graphics.Path() }
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val pebble = if (tokens != null && glass != null) railPebble(glass, tokens.dark) else null
    val painter = remember { com.glassbook.app.ui.seaglass.GlassPainter(com.glassbook.app.ui.seaglass.GlassRecipe.Pebble, seed = 23) }
    return Modifier.drawBehind {
        if (drop.there.value <= 0.01f) return@drawBehind
        shape.pose(drop, wide = 42f, high = 34f, grown = 4f) { railSpot(it, drop.count, size.width / density, PanelEdge.value, PanelSlot.value) }
        val y = size.height / 2f
        if (pebble != null) {
            translate((shape.x - shape.hx) * density, y - shape.hy * density) { painter.draw(this, shape.hx * 2f * density, shape.hy * 2f * density, pebble) }
        } else {
            shape.trace(path, y, density)
            drawPath(path, ink.copy(alpha = 0.18f + 0.10f * drop.lift.value.coerceIn(0f, 1f)))
        }
    }
}

/**
 * A complete dark scheme, not a patched copy of the app's. Patching left every
 * field I didn't name at its light-theme value — which is what broke light mode.
 */
@Composable
private fun PanelColors(accent: Color, content: @Composable () -> Unit) {
    val ink = Ink
    // Ink on paper in Sea Glass: the same roles, on a light scheme.
    val dark = ink.luminance() > 0.5f
    FeltTheme(
        colorScheme = if (!dark) androidx.compose.material3.lightColorScheme(
            primary = accent,
            onPrimary = if (accent.luminance() > 0.62f) Color(0xFF101014) else Color.White,
            background = Color.Transparent,
            onBackground = ink,
            surface = Color.Transparent,
            onSurface = ink,
            onSurfaceVariant = ink.copy(alpha = 0.62f),
            surfaceVariant = ink.copy(alpha = 0.06f),
            surfaceContainer = ink.copy(alpha = 0.05f),
            surfaceContainerHigh = ink.copy(alpha = 0.08f),
            surfaceContainerHighest = ink.copy(alpha = 0.11f),
            outline = ink.copy(alpha = 0.16f),
            outlineVariant = ink.copy(alpha = 0.10f)
        ) else darkColorScheme(
            primary = accent,
            onPrimary = if (accent.luminance() > 0.62f) Color(0xFF101014) else Color.White,
            background = Color.Transparent,
            onBackground = ink,
            surface = Color.Transparent,
            onSurface = ink,
            onSurfaceVariant = ink.copy(alpha = 0.62f),
            surfaceVariant = ink.copy(alpha = 0.10f),
            surfaceContainer = ink.copy(alpha = 0.08f),
            surfaceContainerHigh = ink.copy(alpha = 0.12f),
            surfaceContainerHighest = ink.copy(alpha = 0.16f),
            outline = ink.copy(alpha = 0.20f),
            outlineVariant = ink.copy(alpha = 0.12f)
        ),
        content = content
    )
}

// ------------------------------------------------------------------ chapters

/**
 * A soft shadow around the panel's shape, [strength] dark: a blurred copy of
 * it drawn behind, so it follows the round corners instead of ending in a
 * straight band. Read at draw time.
 */
private fun Modifier.panelShadow(corner: Dp, strength: () -> Float): Modifier = drawBehind {
    val a = strength().coerceIn(0f, 1f)
    // The blur needs Android 9's drawing; before it, no shadow at all.
    if (a <= 0.004f || android.os.Build.VERSION.SDK_INT < 28) return@drawBehind
    val r = corner.toPx()
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb((a * 255).toInt(), 0, 0, 0)
            maskFilter = android.graphics.BlurMaskFilter(24.dp.toPx(), android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        canvas.nativeCanvas.drawRoundRect(0f, -6.dp.toPx(), size.width, size.height, r, r, paint)
    }
}

/** Whether the panel is pulled up, for what flows in as it opens (the chapters). */
internal val LocalPanelOpen = androidx.compose.runtime.compositionLocalOf { true }

/**
 * The chapters dealt in as the panel opens: a row every 60ms, each sliding
 * up from under its place and easing into it over 420ms, so three or four are
 * on their way at once. (At 22ms apart they came up with the panel as one,
 * and there was nothing to see of it.)
 */
private const val FlowStaggerMs = 60f
private const val FlowRowMs = 420f
private const val FlowRows = 10

/** Off quickly, and a long glide to a stop. */
private val FlowEasing = androidx.compose.animation.core.CubicBezierEasing(0.12f, 0.72f, 0.16f, 1f)

/**
 * The chapter list: each chapter on a tile of its own, the tiles stacked as
 * groups, round at a group's ends and close between. It opens on the chapter
 * playing, which is lifted and marked with three bars; above it, scrolled up
 * to, are the chapters behind you, quieter; under it the rest of the book. As
 * the panel opens the rows flow in, one after another, rising into place.
 *
 * What's behind you has a door. The list rests with the chapter playing at its
 * top; scrolled up a little and let go, it eases back there with a beat, since
 * most of the time that's a scroll that went the wrong way, and only a real
 * scroll up stays among the finished chapters. Coming back down out of them,
 * the moment they're all out of view is a beat too, and a fling stops there
 * rather than running on down the book.
 */
@Composable
fun PanelChapters(
    book: Book,
    currentIndex: Int,
    accent: Color,
    surface: Color,
    onSeekTo: (Long) -> Unit,
    bottomInset: Dp,
    /** The three bars on the chapter playing move only while it plays. */
    isPlaying: Boolean = false
) {
    val haptics = rememberHaptics()
    if (book.chapters.isEmpty()) {
        EmptyPanel(BookGlyphs.Chapters, tr("No chapters"), bottomInset)
        return
    }
    val at = currentIndex.coerceIn(0, book.chapters.lastIndex)
    val past = book.chapters.subList(0, at)
    val rest = book.chapters.subList((at + 1).coerceAtMost(book.chapters.size), book.chapters.size)
    // Where the list rests: the chapter playing, which comes right after the finished ones.
    val headIndex = past.size
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = headIndex)

    // The rows flow in each time the panel opens (or the chapters are turned to).
    val open = LocalPanelOpen.current
    val flow = remember { Animatable(0f) }
    val rise = with(LocalDensity.current) { 40.dp.toPx() }
    fun Modifier.flowIn(i: Int): Modifier = graphicsLayer {
        val total = FlowStaggerMs * FlowRows + FlowRowMs
        val t = ((flow.value * total - minOf(i, FlowRows) * FlowStaggerMs) / FlowRowMs).coerceIn(0f, 1f)
        val k = FlowEasing.transform(t)
        // There to be seen well before it stops, or the slide is over by the time it shows.
        alpha = (t / 0.34f).coerceAtMost(1f)
        translationY = (1f - k) * rise
        val s = 0.965f + 0.035f * k
        scaleX = s
        scaleY = s
    }
    LaunchedEffect(open) {
        flow.snapTo(0f)
        if (open) {
            runCatching { listState.scrollToItem(headIndex) }
            flow.animateTo(1f, tween((FlowStaggerMs * FlowRows + FlowRowMs).toInt(), easing = LinearEasing))
        }
    }
    // The book went on to another chapter: the list goes with it.
    LaunchedEffect(at) { runCatching { listState.scrollToItem(headIndex) } }

    // The tiles: the panel's ink, faint, made solid against the panel (on
    // glass, faint glass). In Material Glass, a step lighter than the panel
    // by day and by night, in the cover's accent.
    val solid = surface.alpha >= 0.99f
    val glass = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones
    val ink = Ink
    val tile = glass?.tile() ?: if (solid) ink.copy(alpha = 0.075f).compositeOver(surface) else ink.copy(alpha = 0.085f)
    val quietTile = glass?.tile()?.let { it.copy(alpha = it.alpha * 0.58f) }
        ?: if (solid) ink.copy(alpha = 0.045f).compositeOver(surface) else ink.copy(alpha = 0.05f)
    val playingTile = glass?.lit?.copy(alpha = 0.80f)
        ?: if (solid) ink.copy(alpha = 0.14f).compositeOver(surface) else ink.copy(alpha = 0.16f)

    // The door over the chapters behind you.
    val dragging by listState.interactionSource.collectIsDraggedAsState()
    val snapBack = with(LocalDensity.current) { 150.dp.toPx() }
    LaunchedEffect(listState, headIndex, past.size, open) {
        if (past.isEmpty() || !open) return@LaunchedEffect
        // Only what a finger did counts: the list's own move onto the head never does.
        var touched = false
        var fromPast = false
        androidx.compose.runtime.snapshotFlow {
            Triple(listState.firstVisibleItemIndex, listState.isScrollInProgress, dragging)
        }.collect { (first, moving, finger) ->
            if (finger) touched = true
            val inPast = first < headIndex
            if (inPast) {
                if (touched) fromPast = true
            } else if (fromPast) {
                fromPast = false
                haptics.play(Haptic.Select)
                // Taking the list over ends the fling.
                if (moving && !finger) runCatching { listState.animateScrollToItem(headIndex) }
                return@collect
            }
            if (inPast && touched && !moving && !finger) {
                touched = false
                val info = listState.layoutInfo
                val head = info.visibleItemsInfo.firstOrNull { it.index == headIndex }
                val showing = head?.let { (it.offset - info.viewportStartOffset).toFloat() }
                if (showing != null && showing < minOf(snapBack, info.viewportSize.height * 0.35f)) {
                    fromPast = false
                    haptics.play(Haptic.Select)
                    runCatching { listState.animateScrollToItem(headIndex) }
                }
            }
        }
    }

    fun go(chapter: Chapter) {
        haptics.play(Haptic.Select)
        onSeekTo(chapter.startMs)
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = bottomInset + 16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.followTheme().fillMaxSize()
    ) {
        itemsIndexed(past, key = { i, _ -> "past-$i" }) { index, chapter ->
            ChapterTile(book, chapter, quietTile, tileCorners(index, past.size + 1, false), ink.copy(alpha = 0.62f), onClick = { go(chapter) })
        }
        item(key = "playing") {
            val chapter = book.chapters[at]
            ChapterTile(
                book, chapter, playingTile, tileCorners(past.size, past.size + 1, false),
                ink = if (glass != null) glass.onContainer else accent,
                modifier = Modifier.flowIn(0),
                bold = true,
                onClick = { go(chapter) }
            ) { Equalizer(color = if (glass != null) glass.onContainer else accent, playing = isPlaying, size = 18.dp) }
        }
        if (rest.isNotEmpty()) {
            item(key = "gap") { Spacer(Modifier.height(7.dp)) }
            itemsIndexed(rest, key = { i, _ -> "rest-$i" }) { index, chapter ->
                ChapterTile(book, chapter, tile, tileCorners(index, rest.size, false), ink, modifier = Modifier.flowIn(index + 1), onClick = { go(chapter) })
            }
        }
    }
}

/** One chapter on its tile: its title, how long it runs and where it sits. */
@Composable
private fun ChapterTile(
    book: Book,
    chapter: Chapter,
    tile: Color,
    corners: Pair<Dp, Dp>,
    ink: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    trailing: @Composable (() -> Unit)? = null
) {
    val end = book.endOf(chapter)
    Row(
        modifier
            .fillMaxWidth()
            .rowLook(RowLook(tile, corners.first, corners.second))
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = chapter.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (bold) androidx.compose.ui.text.font.FontWeight.Bold else null,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${compactDuration(end - chapter.startMs)} · ${clock(chapter.startMs)}",
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = ink.copy(alpha = ink.alpha * 0.66f),
                maxLines = 1
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { trailing() }
        }
    }
}

/**
 * A tile's shape in its group (Material's expressive lists): round at the
 * group's top and foot, close between; held, round all the way, lifted off
 * the rest.
 */
private fun tileCorners(index: Int, count: Int, held: Boolean): Pair<Dp, Dp> {
    val outer = 22.dp
    val inner = 6.dp
    if (held || count <= 1) return outer to outer
    return (if (index == 0) outer else inner) to (if (index == count - 1) outer else inner)
}

// ------------------------------------------------------------------ bookmarks

/**
 * The book's bookmarks, in the book's order: a place to come back to, with a
 * name of your own if you want one. Add keeps where you are and opens its
 * name to type; tap a row to go there; the pencil renames it; swipe it left
 * to take it out. Under each is how far into the book it is.
 */
@Composable
fun PanelBookmarks(
    book: Book,
    positionMs: Long,
    surface: Color,
    accent: Color,
    onAdd: () -> String?,
    onSeekTo: (Long) -> Unit,
    onRename: (String, String) -> Unit,
    onRemove: (String) -> Unit,
    bottomInset: Dp
) {
    val haptics = rememberHaptics()
    var editing by remember { mutableStateOf<String?>(null) }
    val marks = remember(book.bookmarks) { book.bookmarks.sortedBy { it.positionMs } }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.weight(1f))
            val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
            Row(
                Modifier
                    .then(
                        if (tokens != null) {
                            Modifier.seaGlass(
                                pigment = com.glassbook.app.ui.seaglass.rememberPigment(accent, tokens.dark),
                                recipe = com.glassbook.app.ui.seaglass.GlassRecipe.Quiet,
                                seed = 44,
                                dark = tokens.dark
                            )
                        } else {
                            Modifier.buttonGlass(accent.copy(alpha = 0.22f))
                        }
                    )
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = if (tokens != null) null else androidx.compose.foundation.LocalIndication.current
                    ) {
                        haptics.play(Haptic.Select)
                        editing = onAdd()
                    }
                    .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tr("Bookmark {0}", clock(positionMs)),
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = Ink
                )
            }
        }

        if (marks.isEmpty()) {
            EmptyPanel(Icons.Outlined.BookmarkBorder, tr("No bookmarks"), bottomInset)
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bottomInset + 16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.followTheme()
                .fillMaxSize()
                .imePadding()
        ) {
            itemsIndexed(marks, key = { _, it -> it.id }) { index, mark ->
                SwipeToDelete(
                    onDelete = { onRemove(mark.id) },
                    description = tr("Delete bookmark"),
                    enabled = editing != mark.id,
                    modifier = Modifier.animateItem()
                ) {
                    BookmarkRow(
                        book = book,
                        mark = mark,
                        surface = surface,
                        corners = tileCorners(index, marks.size, false),
                        accent = accent,
                        editing = editing == mark.id,
                        onClick = {
                            haptics.play(Haptic.Tap)
                            onSeekTo(mark.positionMs)
                        },
                        onEdit = { editing = mark.id },
                        onDone = { name ->
                            onRename(mark.id, name)
                            editing = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarkRow(
    book: Book,
    mark: Bookmark,
    surface: Color,
    corners: Pair<Dp, Dp>,
    accent: Color,
    editing: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDone: (String) -> Unit
) {
    val glass = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones
    val tile = glass?.tile() ?: if (surface.alpha >= 0.99f) Ink.copy(alpha = 0.075f).compositeOver(surface) else Ink.copy(alpha = 0.085f)
    val chapter = remember(book.chapters, mark.positionMs) { book.chapters.lastOrNull { it.startMs <= mark.positionMs }?.takeIf { book.hasChapters } }
    val fraction = if (book.durationMs > 0) (mark.positionMs.toFloat() / book.durationMs).coerceIn(0f, 1f) else 0f
    Row(
        Modifier
            .fillMaxWidth()
            .rowLook(RowLook(tile, corners.first, corners.second))
            .clickable(enabled = !editing, onClick = onClick)
            .padding(start = 12.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .buttonGlass(accent.copy(alpha = 0.18f), RoundedCornerShape(10.dp), ButtonGlass.Clear)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = clock(mark.positionMs),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = accent
            )
        }
        Spacer(Modifier.width(14.dp))
        if (editing) {
            var text by remember(mark.id) {
                mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(mark.label, androidx.compose.ui.text.TextRange(0, mark.label.length)))
            }
            val focus = remember { androidx.compose.ui.focus.FocusRequester() }
            androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
            Box(Modifier.weight(1f)) {
                if (text.text.isEmpty()) {
                    Text(tr("Name"), style = MaterialTheme.typography.titleSmall, color = InkDim)
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = MaterialTheme.typography.titleSmall.copy(color = Ink),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone(text.text) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(36.dp)
                    .buttonGlass(accent, CircleShape, ButtonGlass.Filled)
                    .clickable { onDone(text.text) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = tr("Done"),
                    tint = buttonInk(glyphOn(accent), ButtonGlass.Filled),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
        } else {
            Column(Modifier.weight(1f)) {
                Text(
                    text = mark.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (chapter != null && chapter.title != mark.label) Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = InkDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(7.dp))
                val ink = Ink
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .drawBehind {
                            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                            drawRoundRect(ink.copy(alpha = 0.14f), cornerRadius = r)
                            drawRoundRect(accent, size = size.copy(width = (size.width * fraction).coerceAtLeast(size.height)), cornerRadius = r)
                        }
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onEdit),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = tr("Rename"), tint = InkDim, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun EmptyPanel(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, bottomInset: Dp) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
            .padding(bottom = bottomInset + 60.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = InkDim, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
    }
}

// ------------------------------------------------------------------ details

/** What's known about the book, under the transcript's Details. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PanelInfo(
    book: Book,
    accent: Color,
    onMatchOnline: () -> Unit,
    bottomInset: Dp,
    /** A time in the description plays from there (1.4). */
    onSeekTo: ((Long) -> Unit)? = null
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = bottomInset + 20.dp)
    ) {
        Text(book.title, style = MaterialTheme.typography.headlineMedium, color = Ink)
        Spacer(Modifier.height(4.dp))
        Text(book.author, style = MaterialTheme.typography.titleMedium, color = accent)
        Spacer(Modifier.height(16.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            book.narrator?.let { PanelFact(tr("Read by {0}", it)) }
            book.series?.let { PanelFact(it) }
            book.genre?.let { PanelFact(it) }
            if (book.durationMs > 0) PanelFact(timeLeft(book.durationMs))
            if (book.isMultiFile) PanelFact(tr("{0} files", book.sources.size))
        }
        book.description?.takeIf { it.isNotBlank() }?.let { blurb ->
            Spacer(Modifier.height(18.dp))
            BookNotes(text = blurb, accent = accent, color = Ink.copy(alpha = 0.86f), onSeekTo = onSeekTo)
        }
        Spacer(Modifier.height(22.dp))
        PanelChip(tr("Match online"), active = false, accent = accent, onClick = onMatchOnline)
    }
}

@Composable
private fun PanelFact(text: String) {
    Box(
        Modifier
            .panelQuiet(0.10f)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One of a few to choose from, in the panel: the one that's on in the accent. */
@Composable
internal fun PanelChip(label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    val glass = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones
    Box(
        Modifier
            .then(
                if (glass != null) Modifier.buttonGlass(if (active) accent else Ink.copy(alpha = 0.10f), kind = if (active) ButtonGlass.Filled else ButtonGlass.Clear)
                else if (active) Modifier.clip(RoundedCornerShape(percent = 50)).background(accent.copy(alpha = 0.20f))
                else Modifier.panelQuiet(0.10f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = when {
                active && glass != null -> buttonInk(glyphOn(accent), ButtonGlass.Filled)
                active -> accent
                else -> Ink
            },
            maxLines = 1
        )
    }
}

// ------------------------------------------------------------------ speed

/** The speeds GlassBook has: the common ones, a tap each, with the rail for the rest. */
internal val SpeedPresets = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
/** 0.5× to 3× in steps of 0.05. */
private const val SPEED_STEPS = 51

/**
 * Speed as a panel rather than a sheet: the number large, a rail for fine
 * control (2.5), and the common speeds as one-tap chips. The chips are what
 * people actually use; the rail is for the 1.35× crowd.
 */
@Composable
fun SpeedPanel(
    speed: Float,
    accent: Color,
    onSpeedChange: (Float) -> Unit,
    bottomInset: Dp,
    skipSilence: Boolean = false,
    voiceBoost: Boolean = false,
    onSkipSilence: (Boolean) -> Unit = {},
    onVoiceBoost: (Boolean) -> Unit = {}
) {
    val haptics = rememberHaptics()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp)
            .padding(top = 12.dp, bottom = bottomInset + 16.dp)
    ) {
        Text(
            text = formatSpeed(speed),
            style = MaterialTheme.typography.displaySmall,
            color = Ink,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(6.dp))
        // The rail (2.5): 0.5× to 3× in twentieths, slid under the marker,
        // the speed changing as it goes. Whole and half speeds are labeled.
        Rail(
            count = SPEED_STEPS,
            index = ((speed - 0.5f) * 20f).roundToInt().coerceIn(0, SPEED_STEPS - 1),
            onIndexChange = { onSpeedChange(((50 + it * 5) / 100f).coerceIn(0.5f, 3f)) },
            label = { i -> if (i % 10 == 0) formatSpeed((50 + i * 5) / 100f) else null },
            medium = { i -> i % 2 == 0 },
            ink = Ink,
            accent = accent,
            description = tr("Speed")
        )
        Spacer(Modifier.height(10.dp))
        // Material Glass: the speeds as one joined row (SpeedRow).
        val glass = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones
        if (glass != null) SpeedRow(speed = speed, tones = glass, onSpeed = onSpeedChange, modifier = Modifier.fillMaxWidth())
        // One row, equal widths, so seven speeds fill it exactly.
        if (glass == null) Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
            SpeedPresets.forEach { preset ->
                val active = kotlin.math.abs(preset - speed) < 0.001f
                if (tokens != null) {
                    // Sea Glass: the chosen speed is a pebble of the cover's
                    // glass; the others quiet grooves.
                    val glass = com.glassbook.app.ui.seaglass.rememberPigment(accent, tokens.dark)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .then(
                                if (active) {
                                    Modifier.seaGlass(glass, com.glassbook.app.ui.seaglass.GlassRecipe.Pebble, seed = 40 + (preset * 10).roundToInt(), dark = tokens.dark)
                                } else {
                                    Modifier
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(com.glassbook.app.ui.seaglass.quietFill(tokens))
                                        .border(0.75.dp, tokens.hairline, RoundedCornerShape(percent = 50))
                                }
                            )
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                haptics.play(Haptic.Select)
                                onSpeedChange(preset)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = shortSpeed(preset),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (active) glass.ink else Ink,
                            maxLines = 1
                        )
                    }
                    return@forEach
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(if (active) accent else Ink.copy(alpha = 0.10f))
                        .clickable {
                            haptics.play(Haptic.Select)
                            onSpeedChange(preset)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = shortSpeed(preset),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (active && accent.luminance() > 0.62f) Color(0xFF101014) else Ink,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Caption(tr("Sound"), color = InkDim)
        Spacer(Modifier.height(4.dp))
        PanelSwitchRow(
            title = tr("Skip Silence"),
            checked = skipSilence,
            accent = accent,
            onChange = onSkipSilence
        )
        PanelSwitchRow(
            title = tr("Boost Voices"),
            checked = voiceBoost,
            accent = accent,
            onChange = onVoiceBoost
        )
    }
}

@Composable
private fun PanelSwitchRow(
    title: String,
    detail: String? = null,
    checked: Boolean,
    accent: Color,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Ink)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = InkDim)
        }
        Spacer(Modifier.width(12.dp))
        AppSwitch(
            checked = checked,
            onCheckedChange = onChange,
            accent = accent,
            colors = SwitchDefaults.colors(
                checkedTrackColor = accent,
                checkedThumbColor = Color(0xFF16141A),
                uncheckedTrackColor = Ink.copy(alpha = 0.14f),
                uncheckedThumbColor = InkDim,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

// ------------------------------------------------------------------ timer

/** 5 minutes to 3 hours, in fives. */
private const val TIMER_STEPS = 36

/**
 * The sleep timer (2.5): a rail of minutes to slide to how long, Start, or
 * End of Chapter. While one runs, what's left counts down at the top, a
 * button to cancel it joins the others, and the rail can set a new one.
 */
@Composable
fun TimerPanel(
    armed: Boolean,
    remainingLabel: String,
    hasChapters: Boolean,
    accent: Color,
    shakeToRestart: Boolean,
    onShakeToggle: (Boolean) -> Unit,
    bottomInset: Dp
) {
    val haptics = rememberHaptics()
    var minutes by rememberSaveable {
        mutableIntStateOf((SleepTimer.lastMinutes.takeIf { it in 5..180 } ?: 30).let { (it / 5) * 5 })
    }
    // Scrolls, for a short open panel (a phone on its side): the chips and
    // the switch were cut off below the panel's edge with no way to reach them.
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp)
            .padding(top = 12.dp, bottom = bottomInset + 16.dp)
    ) {
        // Over the middle of the rail, as the speed is on its page, whether it's
        // how long it'll be or how long is left. (Digits of one width, so it
        // doesn't shift about as it counts down.)
        Text(
            text = if (armed) remainingLabel else formatMinutes(minutes),
            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
            color = if (armed) accent else Ink,
            maxLines = 1,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(6.dp))
        Rail(
            count = TIMER_STEPS,
            index = (minutes / 5 - 1).coerceIn(0, TIMER_STEPS - 1),
            onIndexChange = { minutes = (it + 1) * 5 },
            label = { i -> ((i + 1) * 5).takeIf { it % 30 == 0 }?.let { m -> if (m % 60 == 0) tr("{0} hr", m / 60) else formatMinutes(m, short = true) } },
            medium = { i -> ((i + 1) * 5) % 15 == 0 },
            ink = Ink,
            accent = accent,
            description = tr("Sleep timer")
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .buttonGlass(accent, kind = ButtonGlass.Filled)
                    .clickable {
                        haptics.play(Haptic.ToggleOn)
                        SleepTimer.armMinutes(minutes)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (armed) tr("Restart") else tr("Start"),
                    style = MaterialTheme.typography.titleSmall,
                    color = buttonInk(if (accent.luminance() > 0.62f) Color(0xFF101014) else Color.White, ButtonGlass.Filled)
                )
            }
            if (hasChapters) Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .panelQuiet(0.10f)
                    .clickable {
                        haptics.play(Haptic.ToggleOn)
                        SleepTimer.armEndOfChapter()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(tr("End of Chapter"), style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 1)
            }
            // And while one's running, a way to stop it.
            androidx.compose.animation.AnimatedVisibility(
                visible = armed,
                enter = fadeIn(tween(200)) + androidx.compose.animation.expandHorizontally(spring(dampingRatio = 0.8f, stiffness = 500f), clip = false),
                exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkHorizontally(spring(dampingRatio = 1f, stiffness = 500f), clip = false)
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .panelQuiet(0.10f)
                        .clickable {
                            haptics.play(Haptic.ToggleOff)
                            SleepTimer.cancel()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Close, contentDescription = tr("Cancel"), tint = Ink, modifier = Modifier.size(22.dp))
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onShakeToggle(!shakeToRestart) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr("Shake to Restart"), style = MaterialTheme.typography.titleSmall, color = Ink)
            }
            Spacer(Modifier.width(12.dp))
            AppSwitch(
                checked = shakeToRestart,
                onCheckedChange = onShakeToggle,
                accent = accent,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = accent,
                    checkedThumbColor = Color.White,
                    uncheckedTrackColor = Ink.copy(alpha = 0.14f),
                    uncheckedThumbColor = InkDim,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
    }
}

/** "45 min", "1 hr 30 min"; [short] drops the unit for the rail's labels under an hour ("30"). */
private fun formatMinutes(minutes: Int, short: Boolean = false): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 && short -> "$m"
        h == 0 -> tr("{0} min", m)
        m == 0 -> tr("{0} hr", h)
        else -> tr("{0} hr {1} min", h, m)
    }
}

/** For a row of seven: only 1× says what it is. */
private fun shortSpeed(speed: Float): String = if (speed == 1f) "1×" else formatSpeed(speed).removeSuffix("×")

/**
 * A quiet capsule in the panel: a faint fill of the panel's ink, or in Sea
 * Glass a groove in the paper with a hairline, as on every other page.
 */
@Composable
private fun Modifier.panelQuiet(alpha: Float): Modifier {
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val shape = RoundedCornerShape(percent = 50)
    return if (tokens != null) {
        this
            .clip(shape)
            .background(com.glassbook.app.ui.seaglass.quietFill(tokens))
            .border(0.75.dp, tokens.hairline, shape)
    } else {
        this.buttonGlass(Ink.copy(alpha = alpha), shape)
    }
}
