@file:OptIn(ExperimentalMaterial3Api::class)

package com.glassbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Audnexus
import com.glassbook.app.data.Book
import com.glassbook.app.data.Bookmark
import com.glassbook.app.data.Importer

@Composable
private fun SheetTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(bottom = 14.dp)
    )
}

@Composable
private fun SheetRow(
    label: String,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        trailing?.invoke()
    }
}

/** A filled, fully rounded button: the one primary action in a sheet. */
@Composable
private fun PrimaryButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
    }
}

// ------------------------------------------------------------------ adding books

/** Several files picked at once: one book in parts, or that many books? */
@Composable
fun GroupChoiceSheet(fileCount: Int, onSeparate: () -> Unit, onSingleBook: () -> Unit, onDismiss: () -> Unit) {
    GlassSheet(onDismiss, padded = true) {
        SheetTitle(tr("{0} files", fileCount))
        SheetRow(tr("One book in {0} parts", fileCount), onClick = onSingleBook)
        SheetRow(tr("{0} separate books", fileCount), onClick = onSeparate)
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
    GlassSheet(onDismiss, padded = true) {
        SheetTitle(if (candidates.size == 1) "1 folder" else "${candidates.size} folders")
        LazyColumn(
            modifier = Modifier.heightIn(max = 380.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(candidates.size) { index ->
                val candidate = candidates[index]
                val single = asOneBook[index] == true
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { asOneBook[index] = !single }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(candidate.folderName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (candidate.uris.size == 1) tr("1 file") else tr("{0} files", candidate.uris.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Pill(
                        label = if (single) tr("1 book") else tr("{0} books", candidate.uris.size),
                        active = single,
                        onClick = { asOneBook[index] = !single }
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        PrimaryButton(tr("Import")) { onImport(asOneBook.toMap()) }
    }
}

// ------------------------------------------------------------------ bookmarks

@Composable
fun BookmarksSheet(book: Book, onSelect: (Bookmark) -> Unit, onDelete: (Bookmark) -> Unit, onDismiss: () -> Unit) {
    GlassSheet(onDismiss, padded = true) {
        SheetTitle(tr("Bookmarks"))
        if (book.bookmarks.isEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Filled.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(tr("No bookmarks"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(book.bookmarks, key = { it.id }) { mark ->
                    SwipeActions(
                        endAction = SwipeAction(
                            icon = Icons.Outlined.DeleteOutline,
                            description = tr("Delete bookmark"),
                            color = MaterialTheme.colorScheme.error,
                            onAction = { onDelete(mark) }
                        ),
                        modifier = Modifier.padding(vertical = 2.dp)
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable { onSelect(mark) }
                                .padding(vertical = 11.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(mark.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(clock(mark.positionMs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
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
    var loading by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var trigger by remember { mutableIntStateOf(1) }

    LaunchedEffect(trigger) {
        if (query.isBlank()) return@LaunchedEffect
        loading = true
        results = runCatching { onSearch(query) }.getOrDefault(emptyList())
        loading = false
        searched = true
    }

    GlassSheet(onDismiss, padded = true) {
        SheetTitle(tr("Match online"))
        Row(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(25.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { trigger++ }),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(10.dp))

        when {
            loading -> Column { repeat(4) { ResultRowSkeleton(it) } }
            results.isEmpty() && searched -> Text(
                text = tr("No matches"),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 28.dp)
            )
            else -> LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(results, key = { it.asin }) { match ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onApply(match) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Artwork(path = match.coverUrl, sizeDp = 52.dp, corner = 8.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(match.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = listOfNotNull(
                                    match.author,
                                    match.narrator?.let { "read by $it" },
                                    match.runtimeMin?.let { "${it / 60}h ${it % 60}m" }
                                ).joinToString(", "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
