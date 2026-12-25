package com.glassbook.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.ui.seaglass.rowCard

/**
 * A book on a card of its own in a list: one of a group a hair apart, each in
 * its cover's color, as every list in the app is (Sea Glass has separate cards
 * of paper). [first] and [last] in its group round its ends.
 *
 * Tapped, it opens; held, its menu grows out of it; the round button plays it.
 */
@Composable
internal fun BookRow(
    book: Book,
    first: Boolean,
    last: Boolean,
    /** Which list it's in, so the same book twice on a page has two flight keys. */
    slot: String,
    onOpen: () -> Unit,
    onPlay: (() -> Unit)?,
    modifier: Modifier = Modifier,
    place: BookMenuPlace = BookMenuPlace.LIBRARY,
    /** Under its title, in place of the author. */
    detail: String = book.author,
    /** How far in it is, on a line of its own with the time that's left. */
    progress: Boolean = false,
    cover: Dp = if (progress) 64.dp else 56.dp
) {
    val (colors, _) = rememberArtworkColors(book.coverPath)
    val flight = slotKey(book.id, slot)
    var menuOpen by remember { mutableStateOf(false) }
    val anchor = rememberMenuAnchor()
    val sea = com.glassbook.app.ui.seaglass.LocalSea.current != null
    val playing = isPlayingNow(book.id)
    val group = groupedRow(rowColor(colors), playing = playing, first = first, last = last, anchor = anchor)
    val ink = rowInk(colors)
    val quiet = rowQuiet(colors)
    val corner = if (sea) 12.dp else 10.dp
    Row(
        modifier
            .fillMaxWidth()
            // Cut to the corners it has where it is in the group ([groupedRow] has set them).
            .then(if (group != null) Modifier.menuAnchor(anchor, anchor.corner, anchor.foot) else Modifier.menuAnchor(anchor, 20.dp))
            .then(group ?: Modifier.rowCard(colors.meshAccent, 20.dp))
            .holdForMenu(
                anchor = anchor,
                onClick = {
                    CoverFlight.key = flight
                    onOpen()
                },
                onHold = if (bookMenuAvailable()) ({ menuOpen = true }) else null
            )
            .padding(start = 11.dp, end = 11.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BookMenuFor(book = book, expanded = menuOpen, onDismiss = { menuOpen = false }, anchor = PressedAnchor, place = place)
        Artwork(
            url = book.coverPath,
            sizeDp = cover,
            corner = corner,
            modifier = Modifier.flightSource(flight, RoundedCornerShape(corner))
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = com.glassbook.app.ui.seaglass.rowTitleStyle(),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (detail.isNotBlank()) Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = quiet,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (progress) {
                Spacer(Modifier.height(7.dp))
                val accent = rowAccent(colors)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HowFar(book.progress, accent, ink.copy(alpha = 0.13f), Modifier.weight(1f))
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = tr("{0} left", timeLeft(book.durationMs - book.positionMs)),
                        style = MaterialTheme.typography.labelMedium,
                        color = quiet,
                        maxLines = 1
                    )
                }
            }
        }
        if (onPlay != null) {
            Spacer(Modifier.width(11.dp))
            RowPlay(book, colors, onPlay)
        }
    }
}

/** Play at the end of a row, or pause while it's the one that's on. */
@Composable
internal fun RowPlay(book: Book, colors: ArtworkColors, onPlay: () -> Unit, size: Dp = 42.dp) {
    val glass = com.glassbook.app.ui.liquid.LocalLiquid.current?.tones
    val fill = if (glass != null) glass.onContainer.copy(alpha = 0.12f) else colors.accent
    val kind = if (glass != null) ButtonGlass.Quiet else ButtonGlass.Filled
    Box(
        Modifier
            .size(size)
            .buttonGlass(fill, CircleShape, kind)
            .clickable(onClick = onPlay),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            playPauseIcon(book.id),
            contentDescription = if (isPlayingNow(book.id)) tr("Pause") else tr("Play {0}", book.title),
            tint = if (glass != null) glass.onContainer else buttonInk(colors.onAccent, kind),
            modifier = Modifier.size(size * 0.55f)
        )
    }
}

/** What's written on a row in a cover's color: the row's own ink in Original, the page's in the two glass looks. */
@Composable
internal fun rowInk(colors: ArtworkColors): Color =
    if (com.glassbook.app.ui.liquid.LocalLiquid.current == null && inGroups()) colors.content else MaterialTheme.colorScheme.onSurface

@Composable
internal fun rowQuiet(colors: ArtworkColors): Color =
    if (com.glassbook.app.ui.liquid.LocalLiquid.current == null && inGroups()) colors.contentVariant else MaterialTheme.colorScheme.onSurfaceVariant

/** The cover's accent on its row: Material Glass and Sea Glass have the page's own. */
@Composable
internal fun rowAccent(colors: ArtworkColors): Color =
    if (com.glassbook.app.ui.liquid.LocalLiquid.current == null && inGroups()) colors.accent else MaterialTheme.colorScheme.primary

/** How far into a book you are, as a short line. */
@Composable
internal fun HowFar(fraction: Float, color: Color, track: Color, modifier: Modifier = Modifier, thick: Dp = 4.dp) {
    Box(
        modifier
            .height(thick)
            .drawBehind {
                val r = CornerRadius(size.height / 2f)
                drawRoundRect(track, cornerRadius = r)
                if (fraction > 0f) drawRoundRect(color, size = Size((size.width * fraction.coerceIn(0f, 1f)).coerceAtLeast(size.height), size.height), cornerRadius = r)
            }
    )
}

/** A gap between two rows of a list, a hair in a group and a little more between Sea Glass's cards. */
@Composable
internal fun RowGap() = Spacer(Modifier.height(rowGap() * 2))
