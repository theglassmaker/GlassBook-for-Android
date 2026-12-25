package com.glassbook.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Audnexus
import com.glassbook.app.data.Book
import com.glassbook.app.data.Bookmark
import com.glassbook.app.data.Importer

/*
 * What asks something about books: how files that came together belong, which
 * bookmark, which book in the catalog. Panels, like everything else that asks
 * (Panels.kt).
 */

/**
 * A line in a panel to pick, on a tile of the panel's own: one of a stack with
 * a hair between them, its ends round.
 */
@Composable
internal fun PanelRow(
    title: String,
    c: TrayColors,
    first: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    detail: String = "",
    icon: ImageVector? = null,
    lead: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val sea = com.glassbook.app.ui.seaglass.LocalSea.current != null
    val top = if (sea || first) 20.dp else 6.dp
    val foot = if (sea || last) 20.dp else 6.dp
    Row(
        modifier
            .fillMaxWidth()
            .rowLook(RowLook(c.tile, top, foot))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (lead != null) {
            lead()
            Spacer(Modifier.width(12.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

// ------------------------------------------------------------------ adding books

/** Several files picked at once: one book in parts, or that many books? */
@Composable
fun GroupChoiceSheet(fileCount: Int, onSeparate: () -> Unit, onSingleBook: () -> Unit, onDismiss: () -> Unit) {
    SheetPanel(onDismiss = onDismiss, title = tr("{0} files", fileCount), subtitle = tr("How do they belong?"), anchor = null) { c, _ ->
        PanelButton(tr("One book in {0} parts", fileCount), c, fill = c.accent, onClick = onSingleBook)
        Spacer(Modifier.height(8.dp))
        PanelButton(tr("{0} separate books", fileCount), c, onClick = onSeparate)
        Spacer(Modifier.height(4.dp))
    }
}

/** What a folder scan found, each folder switchable between one book and many. */
@Composable
fun FolderScanSheet(candidates: List<Importer.Candidate>, onImport: (Map<Int, Boolean>) -> Unit, onDismiss: () -> Unit) {
    val asOneBook = remember(candidates) {
        mutableStateMapOf<Int, Boolean>().apply {
            candidates.forEachIndexed { i, c -> put(i, c.looksLikeOneBook) }
        }
    }
    val haptics = rememberHaptics()
    SheetPanel(
        onDismiss = onDismiss,
        title = if (candidates.size == 1) tr("1 folder") else tr("{0} folders", candidates.size),
        subtitle = tr("One book each, or one a file?"),
        tall = true,
        anchor = null
    ) { c, _ ->
        candidates.forEachIndexed { index, candidate ->
            val single = asOneBook[index] == true
            fun turn() {
                haptics.play(Haptic.Select)
                asOneBook[index] = !single
            }
            if (index > 0) Spacer(Modifier.height(3.dp))
            PanelRow(
                title = candidate.folderName,
                c = c,
                first = index == 0,
                last = index == candidates.lastIndex,
                detail = if (candidate.uris.size == 1) tr("1 file") else tr("{0} files", candidate.uris.size),
                trailing = {
                    Pill(
                        label = if (single) tr("1 book") else tr("{0} books", candidate.uris.size),
                        active = single,
                        accent = c.accent,
                        onClick = ::turn
                    )
                },
                onClick = ::turn
            )
        }
        Spacer(Modifier.height(14.dp))
        PanelButton(tr("Import"), c, fill = c.accent) { onImport(asOneBook.toMap()) }
        Spacer(Modifier.height(4.dp))
    }
}

// ------------------------------------------------------------------ bookmarks

/** A book's bookmarks, from its page: tap one to play from there, swipe one away. */
@Composable
fun BookmarksSheet(book: Book, onSelect: (Bookmark) -> Unit, onDelete: (Bookmark) -> Unit, onDismiss: () -> Unit) {
    val marks = remember(book.bookmarks) { book.bookmarks.sortedBy { it.positionMs } }
    val haptics = rememberHaptics()
    SheetPanel(
        onDismiss = onDismiss,
        title = tr("Bookmarks"),
        subtitle = book.title,
        artUrl = book.coverPath.orEmpty(),
        tall = marks.size > 6
    ) { c, _ ->
        if (marks.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Bookmark, contentDescription = null, tint = c.muted, modifier = Modifier.size(30.dp))
                Spacer(Modifier.height(10.dp))
                Text(tr("No bookmarks"), style = MaterialTheme.typography.titleMedium, color = c.muted)
            }
        }
        marks.forEachIndexed { index, mark ->
            key(mark.id) {
                if (index > 0) Spacer(Modifier.height(3.dp))
                SwipeToDelete(onDelete = { onDelete(mark) }, description = tr("Delete bookmark")) {
                    PanelRow(
                        title = mark.label,
                        c = c,
                        first = index == 0,
                        last = index == marks.lastIndex,
                        detail = book.chapters.lastOrNull { it.startMs <= mark.positionMs }?.takeIf { book.hasChapters && it.title != mark.label }?.title.orEmpty(),
                        lead = {
                            Box(
                                Modifier
                                    .buttonGlass(c.accent.copy(alpha = 0.18f), RoundedCornerShape(10.dp), ButtonGlass.Clear)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(clock(mark.positionMs), style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), color = c.accent)
                            }
                        }
                    ) {
                        haptics.play(Haptic.Resume)
                        onSelect(mark)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

// ------------------------------------------------------------------ matching

/**
 * Find the book on Audible's catalog (through Audnexus) and take its cover,
 * author, narrator, series, description and chapters.
 */
@Composable
fun MatchSheet(
    book: Book,
    onSearch: suspend (String) -> List<Audnexus.Match>,
    onApply: (Audnexus.Match) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember {
        mutableStateOf("${book.title} ${book.author.takeIf { it != "Unknown author" } ?: ""}".trim())
    }
    var results by remember { mutableStateOf<List<Audnexus.Match>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var trigger by remember { mutableIntStateOf(1) }
    val haptics = rememberHaptics()

    LaunchedEffect(trigger) {
        if (query.isBlank()) return@LaunchedEffect
        loading = true
        results = runCatching { onSearch(query) }.getOrDefault(emptyList())
        loading = false
    }

    SheetPanel(
        onDismiss = onDismiss,
        title = tr("Match online"),
        subtitle = tr("For its cover, chapters and details"),
        artUrl = book.coverPath.orEmpty(),
        typing = true,
        tall = true
    ) { c, close ->
        PanelField(
            value = query,
            onChange = { query = it },
            hint = tr("Books, authors, narrators"),
            c = c,
            keyboard = KeyboardOptions(imeAction = ImeAction.Search),
            actions = KeyboardActions(onSearch = {
                haptics.play(Haptic.Tap)
                trigger++
            })
        )
        Spacer(Modifier.height(10.dp))
        when {
            loading -> repeat(5) { i ->
                if (i > 0) Spacer(Modifier.height(3.dp))
                ShimmerBox(Modifier.fillMaxWidth().height(76.dp), RoundedCornerShape(topStart = if (i == 0) 20.dp else 6.dp, topEnd = if (i == 0) 20.dp else 6.dp, bottomStart = if (i == 4) 20.dp else 6.dp, bottomEnd = if (i == 4) 20.dp else 6.dp))
            }
            results.isEmpty() -> Text(
                text = tr("No matches"),
                style = MaterialTheme.typography.titleMedium,
                color = c.muted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 24.dp)
            )
            else -> results.forEachIndexed { index, match ->
                key(match.asin) {
                    if (index > 0) Spacer(Modifier.height(3.dp))
                    PanelRow(
                        title = match.title,
                        c = c,
                        first = index == 0,
                        last = index == results.lastIndex,
                        detail = listOfNotNull(
                            match.author,
                            match.narrator?.let { tr("read by {0}", it) },
                            match.runtimeMin?.let { runtimeLabel(it) }
                        ).filter { it.isNotBlank() }.joinToString(", "),
                        lead = { Artwork(url = match.coverUrl, sizeDp = 52.dp, corner = 9.dp) },
                        trailing = if (match.asin == book.asin) ({ Icon(Icons.Filled.Check, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp)) }) else null
                    ) {
                        haptics.play(Haptic.Select)
                        onApply(match)
                        close()
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
