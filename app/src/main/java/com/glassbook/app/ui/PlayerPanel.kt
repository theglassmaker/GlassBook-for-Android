package com.glassbook.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.Bookmark
import com.glassbook.app.player.SleepTimer
import com.glassbook.app.ui.theme.ErrorRed
import kotlin.math.roundToInt
import com.glassbook.app.ui.liquid.liquidGlass
import com.glassbook.app.ui.seaglass.seaGlass
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.luminance

enum class PanelTab { CHAPTERS, BOOKMARKS, INFO, SPEED, TIMER }

/** Height of the panel's header, which is also the strip it collapses to. */
val PanelHeaderHeight: Dp = 80.dp

/**
 * The panel's text color: white on the dark panel of the Original and Glass
 * looks, ink on Sea Glass's paper. Provided by PlayerPanel to everything inside it.
 */
private val LocalPanelInk = androidx.compose.runtime.staticCompositionLocalOf { Color.White }
private val Ink: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalPanelInk.current
private val InkDim: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalPanelInk.current.copy(alpha = 0.66f)

/**
 * The pull-up panel: chapters, bookmarks, the book's details, speed and
 * sound, and the sleep timer, inside the player rather than in sheets laid
 * over it.
 *
 * One surface in two states. Collapsed, its header is the strip along the
 * player's foot; pulled up, the same header rides to the top and the body
 * comes into view under it. Opaque, in the cover's hue at L 0.12, and drawn
 * under a complete color scheme of its own, so nothing in it can pick up a
 * light-theme color. Sea Glass lays it as a sheet of paper; Glass makes it a
 * capsule of glass that grows into a sheet (LiquidPanelContent).
 *
 * [expand] is read in layout and draw only (Glass's capsule excepted).
 */
@Composable
fun PlayerPanel(
    expand: () -> Float,
    open: Boolean,
    tab: PanelTab,
    coverPath: String?,
    restingTitle: String,
    restingDetail: String,
    speed: Float,
    timerArmed: Boolean,
    timerLabel: String,
    chapterCount: Int,
    bookmarkCount: Int,
    author: String,
    surface: Color,
    accent: Color,
    /** The text color: white on the dark panel, ink on Sea Glass's paper. */
    ink: Color = Color.White,
    /** Sea Glass: the cover's glass, for the capsule of buttons. */
    glass: com.glassbook.app.ui.seaglass.Pigment? = null,
    /** Glass: the player's picture, for the panel to be glass over. */
    glassBackdrop: com.glassbook.app.ui.liquid.LiquidBackdrop? = null,
    onTab: (PanelTab) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier = Modifier,
    body: @Composable (PanelTab) -> Unit
) {
    val labels = PanelLabels(restingTitle, restingDetail, speed, timerArmed, timerLabel, chapterCount, bookmarkCount, author)
    androidx.compose.runtime.CompositionLocalProvider(LocalPanelInk provides ink) {
        if (glassBackdrop != null) {
            LiquidPanelContent(expand, open, tab, labels, accent, glassBackdrop, onTab, onDrag, onDragEnd, modifier, body)
        } else {
            PanelContent(expand, open, tab, coverPath, labels, surface, accent, glass, onTab, onDrag, onDragEnd, modifier, body)
        }
    }
}

/** What the header says, at rest and for each tab. */
private class PanelLabels(
    val restingTitle: String,
    val restingDetail: String,
    val speed: Float,
    val timerArmed: Boolean,
    val timerLabel: String,
    val chapterCount: Int,
    val bookmarkCount: Int,
    val author: String
) {
    fun title(shown: PanelTab?): String = when (shown) {
        PanelTab.CHAPTERS -> tr("Chapters")
        PanelTab.BOOKMARKS -> tr("Bookmarks")
        PanelTab.INFO -> tr("Details")
        PanelTab.SPEED -> tr("Speed & sound")
        PanelTab.TIMER -> tr("Timer")
        null -> restingTitle
    }

    fun subtitle(shown: PanelTab?): String = when (shown) {
        PanelTab.CHAPTERS -> if (chapterCount > 0) tr("{0} chapters", chapterCount) else author
        PanelTab.BOOKMARKS -> when (bookmarkCount) {
            0 -> author
            1 -> tr("1 bookmark")
            else -> tr("{0} bookmarks", bookmarkCount)
        }
        PanelTab.INFO -> author
        PanelTab.SPEED -> formatSpeed(speed)
        PanelTab.TIMER -> if (timerArmed) timerLabel else tr("Off")
        null -> restingDetail
    }
}

/** The five tab buttons, in a row: the same in every look. */
@Composable
private fun PanelTabs(open: Boolean, tab: PanelTab, labels: PanelLabels, accent: Color, onTab: (PanelTab) -> Unit, glass: com.glassbook.app.ui.liquid.LiquidBackdrop? = null) {
    PanelTabButton(open && tab == PanelTab.CHAPTERS, { onTab(PanelTab.CHAPTERS) }, glass) {
        Icon(Icons.AutoMirrored.Filled.List, tr("Chapters"), Modifier.size(21.dp), tint = Ink)
    }
    PanelTabButton(open && tab == PanelTab.BOOKMARKS, { onTab(PanelTab.BOOKMARKS) }, glass) {
        Icon(Icons.Filled.Bookmark, tr("Bookmarks"), Modifier.size(20.dp), tint = Ink)
    }
    PanelTabButton(open && tab == PanelTab.INFO, { onTab(PanelTab.INFO) }, glass) {
        Icon(Icons.Outlined.Info, tr("Details"), Modifier.size(21.dp), tint = Ink)
    }
    PanelTabButton(open && tab == PanelTab.SPEED, { onTab(PanelTab.SPEED) }, glass) {
        Text(formatSpeed(labels.speed), style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 1)
    }
    PanelTabButton((open && tab == PanelTab.TIMER) || (glass != null && labels.timerArmed), { onTab(PanelTab.TIMER) }, glass) {
        Icon(
            Icons.Filled.Bedtime,
            tr("Timer"),
            Modifier.size(20.dp),
            tint = if (labels.timerArmed) accent else Ink
        )
    }
}

/** The header's two lines: what the panel is showing, and a word about it. */
@Composable
private fun PanelLabels(title: String, subtitle: String, modifier: Modifier = Modifier) {
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    Column(modifier) {
        Text(
            text = title,
            // Sea Glass's serif runs wider: a size down, and an ellipsis
            // rather than losing the second word.
            style = if (tokens != null) com.glassbook.app.ui.seaglass.rowTitleStyle() else MaterialTheme.typography.titleMedium,
            color = Ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = InkDim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PanelContent(
    expand: () -> Float,
    open: Boolean,
    tab: PanelTab,
    coverPath: String?,
    labels: PanelLabels,
    surface: Color,
    accent: Color,
    glass: com.glassbook.app.ui.seaglass.Pigment?,
    onTab: (PanelTab) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier,
    body: @Composable (PanelTab) -> Unit
) {
    val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current

    Column(
        modifier
            // Sea Glass: a sheet of paper laid over the page, its edge lifted
            // by a soft shadow above it and a hairline.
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
                .pointerInput(Unit) {
                    var velocity = 0f
                    detectVerticalDragGestures(
                        onDragStart = { velocity = 0f },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            velocity = amount
                            onDrag(amount)
                        },
                        onDragEnd = { onDragEnd(velocity * 60f) },
                        onDragCancel = { onDragEnd(0f) }
                    )
                }
                .padding(top = 8.dp)
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Ink.copy(alpha = if (tokens != null) 0.22f else 0.34f))
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The cover gives its room up as the panel opens, so the title
                // slides left into its place instead of sitting beside a gap.
                Box(
                    Modifier
                        .layout { measurable, _ ->
                            val k = (1f - expand() * 1.4f).coerceIn(0f, 1f)
                            val width = (52.dp.toPx() * k).roundToInt()
                            val placeable = measurable.measure(Constraints.fixed(40.dp.roundToPx(), 40.dp.roundToPx()))
                            layout(width, placeable.height) { placeable.place(0, 0) }
                        }
                        .graphicsLayer {
                            val k = (1f - expand() * 1.4f).coerceIn(0f, 1f)
                            alpha = k
                            scaleX = 0.6f + 0.4f * k
                            scaleY = 0.6f + 0.4f * k
                        }
                ) {
                    Artwork(path = coverPath, sizeDp = 40.dp, corner = 10.dp)
                }

                /*
                 * At rest the strip says where you are (the chapter, its
                 * number); open, it names the tab. The two trade places with
                 * the drag itself: the resting line is gone by 35% open and
                 * the tab's name comes in from 45%. In 1.0 they swapped in a
                 * timed fade once the panel passed halfway, which ran on after
                 * the panel had landed, or caught it mid-flight.
                 */
                Box(Modifier.weight(1f)) {
                    PanelLabels(
                        title = labels.title(null),
                        subtitle = labels.subtitle(null),
                        modifier = Modifier.graphicsLayer { alpha = (1f - expand() / 0.35f).coerceIn(0f, 1f) }
                    )
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                        modifier = Modifier.graphicsLayer { alpha = ((expand() - 0.45f) / 0.35f).coerceIn(0f, 1f) },
                        label = "panelTitle"
                    ) { shown ->
                        PanelLabels(title = labels.title(shown), subtitle = labels.subtitle(shown))
                    }
                }

                Spacer(Modifier.width(8.dp))
                // Cider's button pill. Each opens the panel on its own tab;
                // the lit one is the tab showing, only while the panel is open.
                // Sea Glass: a capsule of the cover's glass.
                Row(
                    Modifier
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
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Ink.copy(alpha = 0.10f))
                            }
                        )
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    // On glass, the icons take the glass's ink.
                    val onCapsule = if (tokens != null && glass != null) glass.ink else Ink
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalPanelInk provides onCapsule,
                        com.glassbook.app.ui.seaglass.LocalSeaTint provides glass
                    ) {
                        PanelTabs(open, tab, labels, accent, onTab)
                    }
                }
            }
        }

        // ---- body ----
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer { alpha = ((expand() - 0.2f) / 0.5f).coerceIn(0f, 1f) }
        ) {
            PanelColors(accent) { body(tab) }
        }
    }
}

/**
 * Glass's panel. At rest it's a capsule of glass floating over the foot of
 * the player, the five buttons spread along it. Pulled up, the capsule grows
 * out to the edges and up into a sheet of the same glass, the buttons gather
 * to the right and the tab's title comes in at the left. It refracts the
 * player's picture ([backdrop]) all the way, so the cover's color carries on
 * through it.
 */
@Composable
private fun LiquidPanelContent(
    expand: () -> Float,
    open: Boolean,
    tab: PanelTab,
    labels: PanelLabels,
    accent: Color,
    backdrop: com.glassbook.app.ui.liquid.LiquidBackdrop,
    onTab: (PanelTab) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier,
    body: @Composable (PanelTab) -> Unit
) {
    val e = expand().coerceIn(0f, 1f)
    // The capsule: in from the sides and off the top edge at rest, the
    // height of the header strip less its margins.
    val capsule = PanelHeaderHeight - 14.dp
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val inset = 12.dp * (1f - e)
        val top = 6.dp * (1f - e)
        val shapeH = capsule + (maxHeight - capsule) * e
        val shape = RoundedCornerShape(34.dp)
        // Pulled up, the glass reaches a little past the screen's sides and
        // foot, so the lines of light along its rim are out of sight there.
        val overhang = maxWidth * 0.01f * e
        Box(
            Modifier
                .offset(inset - overhang, top)
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(maxWidth - inset * 2 + overhang * 2, shapeH + 24.dp * e)
                .liquidGlass(backdrop, com.glassbook.app.ui.liquid.LiquidMaterial.panel(), corner = 34.dp, dark = true)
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
                    .pointerInput(Unit) {
                        var velocity = 0f
                        detectVerticalDragGestures(
                            onDragStart = { velocity = 0f },
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                velocity = amount
                                onDrag(amount)
                            },
                            onDragEnd = { onDragEnd(velocity * 60f) },
                            onDragCancel = { onDragEnd(0f) }
                        )
                    }
                    .padding(top = 7.dp)
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 32.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Ink.copy(alpha = 0.36f))
                )
                Spacer(Modifier.height(5.dp))
                androidx.compose.foundation.layout.BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(horizontal = 10.dp)
                ) {
                    // Spread along the capsule at rest; gathered into a pill
                    // at the right once it's open.
                    val packed = 46.dp * 5 + 8.dp
                    val rowW = maxWidth + (packed - maxWidth) * e
                    val titleShown = ((e - 0.35f) / 0.5f).coerceIn(0f, 1f)
                    if (titleShown > 0f) {
                        Column(
                            Modifier
                                .align(Alignment.CenterStart)
                                .width((maxWidth - rowW - 10.dp).coerceAtLeast(0.dp))
                                .padding(start = 8.dp)
                                .graphicsLayer { alpha = titleShown }
                        ) {
                            val shown = if (open) tab else null
                            Text(
                                text = labels.title(shown),
                                style = MaterialTheme.typography.titleMedium,
                                color = Ink,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = labels.subtitle(shown),
                                style = MaterialTheme.typography.bodySmall,
                                color = InkDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    // Gathered, the buttons sit in a pill of glass set into the
                    // panel; each open tab (or a press) is a lighter drop of
                    // glass under its button.
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .width(rowW)
                    ) {
                        if (e > 0.01f) {
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .graphicsLayer { alpha = e }
                                    .liquidGlass(backdrop, com.glassbook.app.ui.liquid.LiquidMaterial.inset(), corner = 20.dp, dark = true)
                            )
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            PanelTabs(open, tab, labels, accent, onTab, glass = backdrop)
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
                PanelColors(accent) { body(tab) }
            }
        }
    }
}

@Composable
private fun PanelTabButton(
    active: Boolean,
    onClick: () -> Unit,
    glass: com.glassbook.app.ui.liquid.LiquidBackdrop? = null,
    content: @Composable () -> Unit
) {
    // Glass: a drop of clear glass under the open tab, which also comes up
    // under a finger and swells a little while it's held.
    if (glass != null) {
        val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val lit by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (active || pressed) 1f else 0f,
            animationSpec = tween(if (pressed) 110 else 260),
            label = "panelDrop"
        )
        val swell by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (pressed) 1.1f else 1f,
            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.62f, stiffness = 700f),
            label = "panelDropSwell"
        )
        Box(
            Modifier
                .size(width = 46.dp, height = 40.dp)
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            if (lit > 0.01f) {
                Box(
                    Modifier
                        .size(width = 44.dp, height = 36.dp)
                        .graphicsLayer {
                            alpha = lit
                            val k = (0.84f + 0.16f * lit) * swell
                            scaleX = k
                            scaleY = k
                        }
                        .liquidGlass(glass, com.glassbook.app.ui.liquid.LiquidMaterial.disc(), corner = 18.dp, dark = true)
                )
            }
            content()
        }
        return
    }
    // Sea Glass: no rectangle of ripple on a pebble. The button gives a little
    // under the finger, and the open tab is a small, clearer pebble set into
    // the capsule.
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
        val lit = remember(tint, tokens.dark) {
            com.glassbook.app.ui.seaglass.Pigment(
                body = androidx.compose.ui.graphics.lerp(tint.edge, Color.White, if (tokens.dark) 0.1f else 0.45f),
                edge = Color.White,
                ink = tint.ink
            )
        }
        Box(
            Modifier
                .size(width = 42.dp, height = 40.dp)
                .graphicsLayer {
                    scaleX = squash
                    scaleY = squash
                }
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            if (active) {
                Box(
                    Modifier
                        .size(width = 40.dp, height = 34.dp)
                        .seaGlass(
                            pigment = lit,
                            recipe = com.glassbook.app.ui.seaglass.GlassRecipe.Pebble,
                            seed = 23,
                            dark = tokens.dark,
                            ground = false
                        )
                )
            }
            content()
        }
        return
    }
    Box(
        Modifier
            .size(width = 42.dp, height = 40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) Ink.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

/**
 * A complete scheme, not a patched copy of the app's. Patching left every role
 * not named at its light-theme value. Ink on paper in Sea Glass: the same
 * roles, on a light scheme.
 */
@Composable
private fun PanelColors(accent: Color, content: @Composable () -> Unit) {
    val ink = Ink
    val dark = ink.luminance() > 0.5f
    MaterialTheme(
        colorScheme = if (!dark) androidx.compose.material3.lightColorScheme(
            primary = accent,
            onPrimary = glyphOn(accent),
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
            outlineVariant = ink.copy(alpha = 0.10f),
            error = ErrorRed
        ) else darkColorScheme(
            primary = accent,
            onPrimary = glyphOn(accent),
            background = Color.Transparent,
            onBackground = ink,
            surface = Color.Transparent,
            onSurface = ink,
            onSurfaceVariant = ink.copy(alpha = 0.66f),
            surfaceVariant = ink.copy(alpha = 0.10f),
            surfaceContainer = ink.copy(alpha = 0.08f),
            surfaceContainerHigh = ink.copy(alpha = 0.12f),
            surfaceContainerHighest = ink.copy(alpha = 0.16f),
            outline = ink.copy(alpha = 0.20f),
            outlineVariant = ink.copy(alpha = 0.12f),
            error = ErrorRed
        ),
        typography = MaterialTheme.typography,
        content = content
    )
}

// ------------------------------------------------------------------ chapters

/** The chapter list, opened scrolled to the one playing. */
@Composable
fun PanelChapters(
    book: Book,
    currentIndex: Int,
    accent: Color,
    onSeekTo: (Long) -> Unit,
    bottomInset: Dp
) {
    val haptics = rememberHaptics()
    if (book.chapters.isEmpty()) {
        EmptyPanel(Icons.AutoMirrored.Filled.List, tr("No chapters"), bottomInset)
        return
    }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        listState.scrollToItem((currentIndex - 2).coerceAtLeast(0))
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomInset + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(book.chapters, key = { index, _ -> index }) { index, chapter ->
            val active = index == currentIndex
            val end = book.endOf(chapter)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.play(Haptic.Select)
                        onSeekTo(chapter.startMs)
                    }
                    .padding(horizontal = 22.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) accent else Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${compactDuration(end - chapter.startMs)} (${clock(chapter.startMs)}-${clock(end)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkDim
                    )
                }
                if (active) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

// ------------------------------------------------------------------ bookmarks

/**
 * The book's bookmarks, newest place first in the book's order, with the add
 * button on top. Each row is a card: the chapter it's in, where, and how far
 * into the book, with a thin bar for that. Swipe one away to delete it.
 */
@Composable
fun PanelBookmarks(
    book: Book,
    accent: Color,
    surface: Color,
    onAddBookmark: () -> Unit,
    onPlayBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    bottomInset: Dp
) {
    val haptics = rememberHaptics()
    val marks = remember(book.bookmarks) { book.bookmarks.sortedBy { it.positionMs } }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 10.dp)
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(accent)
                .clickable {
                    haptics.play(Haptic.ToggleOn)
                    onAddBookmark()
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.BookmarkAdd, contentDescription = null, tint = glyphOn(accent), modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(tr("Add bookmark"), style = MaterialTheme.typography.titleSmall, color = glyphOn(accent))
        }

        if (marks.isEmpty()) {
            EmptyPanel(Icons.Filled.Bookmark, tr("No bookmarks"), bottomInset)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomInset + 16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(marks, key = { it.id }) { mark ->
                    val chapterIndex = book.chapters.indexOfLast { it.startMs <= mark.positionMs }
                    val fraction = if (book.durationMs > 0) (mark.positionMs.toFloat() / book.durationMs).coerceIn(0f, 1f) else 0f
                    SwipeActions(
                        endAction = SwipeAction(
                            icon = Icons.Outlined.DeleteOutline,
                            description = tr("Delete bookmark"),
                            color = ErrorRed,
                            onAction = { onDeleteBookmark(mark) }
                        ),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp)
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(surface)
                                .clickable {
                                    haptics.play(Haptic.Select)
                                    onPlayBookmark(mark)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accent.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Bookmark, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = mark.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (book.hasChapters && chapterIndex >= 0) {
                                        "${clock(mark.positionMs)}  ·  Chapter ${chapterIndex + 1}"
                                    } else clock(mark.positionMs),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkDim,
                                    maxLines = 1
                                )
                                Spacer(Modifier.height(7.dp))
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(Ink.copy(alpha = 0.14f))
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(fraction)
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(accent)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Icon(Icons.Filled.PlayArrow, contentDescription = tr("Play from here"), tint = Ink, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPanel(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, bottomInset: Dp) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(bottom = bottomInset + 60.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = InkDim, modifier = Modifier.size(36.dp))
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
    }
}

// ------------------------------------------------------------------ details

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanelInfo(
    book: Book,
    accent: Color,
    onMatchOnline: () -> Unit,
    bottomInset: Dp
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            book.narrator?.let { PanelFact(tr("Read by {0}", it)) }
            book.series?.let { PanelFact(it) }
            book.genre?.let { PanelFact(it) }
            if (book.durationMs > 0) PanelFact(timeLeft(book.durationMs))
            if (book.isMultiFile) PanelFact("${book.sources.size} files")
        }
        book.description?.takeIf { it.isNotBlank() }?.let { blurb ->
            Spacer(Modifier.height(18.dp))
            Text(blurb, style = MaterialTheme.typography.bodyMedium, color = Ink.copy(alpha = 0.86f))
        }
        Spacer(Modifier.height(22.dp))
        PanelChip(tr("Match online"), active = false, accent = accent, onClick = onMatchOnline)
    }
}

@Composable
private fun PanelFact(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Ink.copy(alpha = 0.10f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 1)
    }
}

// ------------------------------------------------------------------ speed and sound

/** The speeds you chose for GlassBook: the common ones, a tap each, with the slider for the rest. */
private val SpeedPresets = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

@Composable
fun SpeedPanel(
    speed: Float,
    accent: Color,
    onSpeedChange: (Float) -> Unit,
    skipSilence: Boolean,
    voiceBoost: Boolean,
    onSkipSilence: (Boolean) -> Unit,
    onVoiceBoost: (Boolean) -> Unit,
    bottomInset: Dp
) {
    val haptics = rememberHaptics()
    // Local while dragging so the slider is smooth, committed as it moves.
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = dragging ?: speed

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = bottomInset + 16.dp)
    ) {
        Text(formatSpeed(shown), style = MaterialTheme.typography.displaySmall, color = Ink)
        Spacer(Modifier.height(8.dp))
        Slider(
            value = shown,
            onValueChange = { dragging = ((it * 20).roundToInt() / 20f).coerceIn(0.5f, 3f) },
            onValueChangeFinished = {
                dragging?.let(onSpeedChange)
                dragging = null
            },
            valueRange = 0.5f..3f,
            colors = SliderDefaults.colors(
                thumbColor = Ink,
                activeTrackColor = accent,
                inactiveTrackColor = Ink.copy(alpha = 0.18f),
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent
            )
        )
        Spacer(Modifier.height(12.dp))
        // One row, equal widths, so seven presets fill it exactly.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            SpeedPresets.forEach { preset ->
                val active = kotlin.math.abs(preset - shown) < 0.001f
                Box(
                    Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(if (active) accent else Ink.copy(alpha = 0.10f))
                        .clickable {
                            haptics.play(Haptic.Select)
                            dragging = null
                            onSpeedChange(preset)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (preset == 1f) "1×" else formatSpeed(preset).removeSuffix("×"),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (active) glyphOn(accent) else Ink,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        SectionLabel(tr("SOUND"), color = InkDim)
        Spacer(Modifier.height(4.dp))
        PanelSwitchRow(tr("Skip silence"), skipSilence, accent, onSkipSilence)
        PanelSwitchRow(tr("Boost voices"), voiceBoost, accent, onVoiceBoost)
    }
}

@Composable
private fun PanelSwitchRow(title: String, checked: Boolean, accent: Color, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = Ink, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = accent,
                checkedThumbColor = glyphOn(accent),
                uncheckedTrackColor = Ink.copy(alpha = 0.14f),
                uncheckedThumbColor = InkDim,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

// ------------------------------------------------------------------ timer

private val TimerPresets = listOf(5, 10, 15, 30, 45, 60, 90)

@OptIn(ExperimentalLayoutApi::class)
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
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = bottomInset + 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (armed) remainingLabel else tr("Off"),
                style = MaterialTheme.typography.displaySmall,
                color = if (armed) accent else Ink
            )
            Spacer(Modifier.weight(1f))
            if (armed) {
                PanelChip(tr("Cancel"), active = false, accent = accent) {
                    haptics.play(Haptic.ToggleOff)
                    SleepTimer.cancel()
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TimerPresets.forEach { minutes ->
                PanelChip("$minutes min", active = false, accent = accent) {
                    haptics.play(Haptic.ToggleOn)
                    SleepTimer.armMinutes(minutes)
                }
            }
            if (hasChapters) {
                PanelChip(tr("End of chapter"), active = false, accent = accent) {
                    haptics.play(Haptic.ToggleOn)
                    SleepTimer.armEndOfChapter()
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        PanelSwitchRow(tr("Shake to restart"), shakeToRestart, accent, onShakeToggle)
    }
}

@Composable
private fun PanelChip(label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) accent.copy(alpha = 0.20f) else Ink.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) accent else Ink,
            maxLines = 1
        )
    }
}
