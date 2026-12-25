package com.glassbook.app.tv

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.chapterAt
import com.glassbook.app.ui.Artwork
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.Icon
import com.glassbook.app.ui.Spinner
import com.glassbook.app.ui.chromeButton
import com.glassbook.app.ui.seaglass.LocalSea
import com.glassbook.app.ui.timeLeft
import com.glassbook.app.ui.tr

/*
 * What the TV's pages are made of between them: headings, shelves, the covers
 * and cards on them, and the buttons.
 */

/**
 * The room between a small line and the title under it, on top of what's
 * there. Sea Glass's serif starts at the very top of its line, so without it
 * the title touches what's above it.
 */
val overTitle: Dp
    @Composable get() = if (LocalSea.current != null) 9.dp else 0.dp

/** The foot of every list: overscan, and a little room to breathe. */
@Composable
internal fun bottomRoom() = TvSpacing.overscanV + 16.dp

@Composable
internal fun TvHeading(
    title: String,
    subtitle: String?,
    colors: ArtworkColors,
    /** On one line, past the edge of a narrow column if it has to: "Einstellungen" broke before its last letter. */
    oneLine: Boolean = false
) {
    Column(Modifier.padding(bottom = 20.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall,
            color = colors.content,
            softWrap = !oneLine,
            overflow = if (oneLine) TextOverflow.Visible else TextOverflow.Clip
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.contentVariant
            )
        }
    }
}

/** Five covers across a 16:9 panel: each big enough to read from the sofa, a row one sweep of the eye. */
internal const val TV_COLUMNS = 5

/** A shelf's name, over it. */
@Composable
internal fun TvShelfTitle(text: String, colors: ArtworkColors, modifier: Modifier = Modifier, detail: String = "") {
    Column(modifier) {
        Text(text = text, style = MaterialTheme.typography.headlineSmall, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail.isNotBlank()) Text(text = detail, style = MaterialTheme.typography.bodySmall, color = colors.contentVariant, maxLines = 1)
    }
}

/** How far through a book you are: a line, as much of it in [ink] as you've heard. */
@Composable
internal fun TvHowFar(fraction: Float, ink: Color, track: Color, modifier: Modifier = Modifier, thick: Dp = 4.dp) {
    Box(modifier.height(thick).clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(CircleShape).background(ink))
    }
}

/** What's under a book's name: the time left, its length, or that it's done. */
internal fun Book.standing(): String = when {
    finished -> tr("Finished")
    positionMs > 1_000 && durationMs > 0 -> tr("{0} left", timeLeft(durationMs - positionMs))
    durationMs > 0 -> timeLeft(durationMs)
    else -> ""
}

/** The chapter a book is in, or blank in one without. */
internal fun Book.chapterNow(at: Long = positionMs): String = if (!hasChapters) "" else chapters.chapterAt(at)?.title.orEmpty()

/** A book on a shelf or in the grid: its cover, its name, who wrote it and how far you are. */
@Composable
internal fun TvBookTile(
    book: Book,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Column(modifier.tvFocusable(accent = colors.chromeButton, onLongClick = onLongClick, onClick = onClick).padding(TvTilePad)) {
        // Decoded near the size it's shown: a tile on a 1080p interface is
        // about 140dp wide, and a bigger one is only memory.
        Artwork(url = book.coverPath, sizeDp = 180.dp, corner = TvCoverCorner, fill = true)
        Spacer(Modifier.height(10.dp))
        TvTileWords(book.title, book.author, colors) {
            if (book.finished || book.positionMs > 1_000) {
                Spacer(Modifier.height(7.dp))
                if (book.finished) Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = colors.chromeButton, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(tr("Finished"), style = MaterialTheme.typography.labelMedium, color = colors.contentVariant, maxLines = 1)
                } else TvHowFar(book.progress, colors.chromeButton, colors.content.copy(alpha = 0.16f), Modifier.fillMaxWidth())
            }
        }
    }
}

/** The words under a cover. */
@Composable
internal fun TvTileWords(title: String, line: String, colors: ArtworkColors, more: @Composable ColumnScope.() -> Unit = {}) {
    Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = colors.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (line.isNotBlank()) Text(text = line, style = MaterialTheme.typography.bodySmall, color = colors.contentVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        more()
    }
}

/**
 * A book you're in the middle of, as a card in its cover's color: OK plays it
 * from where you left it, and holding OK opens its menu.
 */
@Composable
internal fun TvContinueCard(
    book: Book,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    onLongClick: () -> Unit,
    onClick: () -> Unit
) {
    val ring = colors.chromeButton
    val rest = tvCard(colors, book.coverPath)
    Row(
        modifier
            .width(470.dp)
            .tvFocusable(
                shape = RoundedCornerShape(TvCardCorner), accent = ring, scale = 1.04f,
                rest = rest, lift = tvLift(ring, rest), onLongClick = onLongClick, onClick = onClick
            )
            .padding(TvTilePad),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(url = book.coverPath, sizeDp = 104.dp, corner = TvCoverCorner)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(text = book.title, style = MaterialTheme.typography.titleMedium, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = book.chapterNow().ifBlank { book.author }, style = MaterialTheme.typography.bodySmall,
                color = colors.contentVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TvHowFar(book.progress, ring, colors.content.copy(alpha = 0.16f), Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                Text(text = book.standing(), style = MaterialTheme.typography.bodySmall, color = colors.contentVariant, maxLines = 1)
            }
        }
    }
}

/** A row of [content] out to the screen's edges, under its name. */
@Composable
internal fun TvShelf(
    title: String,
    colors: ArtworkColors,
    state: LazyListState,
    modifier: Modifier = Modifier,
    detail: String = "",
    gap: Dp = TvTileGap,
    /** For a shelf under or over something as wide as the page. */
    doors: TvDoors? = null,
    content: LazyListScope.() -> Unit
) {
    Column(modifier) {
        TvShelfTitle(title, colors, Modifier.padding(horizontal = TvSpacing.overscanH), detail)
        TvUsualScroll {
            LazyRow(
                state = state,
                modifier = doors?.way ?: Modifier,
                // Room above and below, so what grows under the remote isn't cut off.
                contentPadding = PaddingValues(horizontal = TvTileMargin, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(gap),
                content = content
            )
        }
    }
}

/**
 * Widens a child by [by] on each side of the room it's given, for a row
 * inside a padded list that should still run to the screen's edges.
 */
internal fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val wide = constraints.copy(
        minWidth = (constraints.minWidth + extra * 2).coerceAtMost(constraints.maxWidth + extra * 2),
        maxWidth = constraints.maxWidth + extra * 2
    )
    val placeable = measurable.measure(wide)
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

/**
 * A book page's own: scroll only when the focused item leaves a comfortable
 * band (10%–85% of the list), and not at all while [holding] (the header has
 * focus). Same scroll motion as everywhere else (TvScrollSpring); before, this
 * one set only the distance and scrolled with the default animation.
 */
@OptIn(ExperimentalFoundationApi::class)
internal class TvHoldStillSpec(private val holding: () -> Boolean) : BringIntoViewSpec {
    override val scrollAnimationSpec: androidx.compose.animation.core.AnimationSpec<Float> = TvScrollSpring

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        if (holding()) return 0f
        val top = containerSize * 0.10f
        val bottom = containerSize * 0.85f
        return when {
            offset >= top && offset + size <= bottom -> 0f
            offset < top -> offset - top
            else -> offset + size - bottom
        }
    }
}

@Composable
fun TvPillButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    busy: Boolean = false,
    onClick: () -> Unit
) {
    @Composable
    fun Inside(labelColor: Color, inner: Modifier) {
        Row(inner.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (busy) {
                com.glassbook.app.ui.Spinner(18.dp, labelColor)
                Spacer(Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = labelColor, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    TvGlass(
        accent = colors.chromeButton,
        modifier = modifier,
        filled = filled,
        // Pills come in rows of options: lit means chosen.
        focusLights = false,
        seed = glassSeed(label),
        onClick = onClick
    ) { ink -> Inside(ink, Modifier) }
}

/**
 * A round button the height of a [TvPillButton], for an action its icon names
 * well enough — the pills' focus vocabulary (grow and ring) on a circle.
 */
@Composable
fun TvIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    tint: Color = colors.content,
    busy: Boolean = false,
    onClick: () -> Unit
) {
    var on by remember { mutableStateOf(false) }
    TvGlass(
        accent = colors.chromeButton,
        modifier = modifier.size(53.dp).onFocusChanged { on = it.hasFocus },
        seed = glassSeed(description),
        grow = 1.08f,
        onClick = onClick
    ) { ink ->
        // Lit, it's in the glass's ink: a tint is the color it's lit with, as often as not.
        val shown = if (on || tint == colors.content) ink else tint
        if (busy) {
            com.glassbook.app.ui.Spinner(20.dp, shown)
        } else {
            Icon(icon, contentDescription = description, tint = shown, modifier = Modifier.size(22.dp))
        }
    }
}

/**
 * A page with nothing on it, and what to do about that: up to two buttons,
 * the first of them where the remote comes in. With none, the page itself
 * holds the remote, or it would be pointing at nothing.
 */
@Composable
internal fun TvEmpty(
    title: String,
    body: String,
    colors: ArtworkColors,
    focusRequester: FocusRequester? = null,
    buttons: (@Composable (first: Modifier) -> Unit)? = null
) {
    Box(
        Modifier
            .fillMaxSize()
            .then(if (buttons != null || focusRequester == null) Modifier else Modifier.focusRequester(focusRequester).tvHoldsRemote().focusable()),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(620.dp)) {
            Text(title, style = MaterialTheme.typography.displaySmall, color = colors.content, textAlign = TextAlign.Center)
            if (body.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(body, style = MaterialTheme.typography.bodyLarge, color = colors.contentVariant, textAlign = TextAlign.Center)
            }
            if (buttons != null) {
                Spacer(Modifier.height(28.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) { buttons((if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier).tvLeftIsRail()) }
            }
        }
    }
}
