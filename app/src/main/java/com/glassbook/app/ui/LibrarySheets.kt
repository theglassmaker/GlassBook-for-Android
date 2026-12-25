package com.glassbook.app.ui

import androidx.compose.foundation.layout.padding
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MenuBook
import com.glassbook.app.ui.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glassbook.app.data.Book
import com.glassbook.app.data.CatalogBook
import com.glassbook.app.ui.theme.ErrorRed

/** "primary:Audiobooks/Fantasy" → "Fantasy". */
internal fun folderName(treeUri: String): String = runCatching {
    DocumentsContract.getTreeDocumentId(Uri.parse(treeUri))
        .substringAfter(':')
        .trimEnd('/')
        .substringAfterLast('/')
        .ifBlank { "Folder" }
}.getOrDefault("Folder")

// ------------------------------------------------------------------ adding books

/**
 * Add books (1.4): a tray like every ⋯, growing out of the + that was
 * tapped, or out of the middle of the screen from the empty Library's button
 * or the launcher's shortcut. Files or a folder; then, once there are
 * folders, the button that looks through them for books that arrived since,
 * which stays open and says how it went. Until 1.4 this was a sheet of its
 * own shape, the one menu in the app that wasn't a tray.
 */
@Composable
fun AddBooksTray(
    expanded: Boolean,
    anchor: MenuAnchor?,
    folders: Set<String>,
    checking: Boolean,
    upToDate: Boolean,
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onCheckFolders: () -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    val names = folders.map(::folderName).sorted()
    GlassMenu(
        expanded = expanded,
        onDismiss = onDismiss,
        anchor = anchor,
        content = MenuContent(
            header = MenuHeader(
                title = tr("Add books"),
                subtitle = if (names.isEmpty()) "" else names.joinToString(", ")
            ),
            quick = listOf(
                listOf(
                    MenuItem(tr("Choose files"), Icons.Filled.LibraryMusic) {
                        haptics.play(Haptic.Tap)
                        onPickFiles()
                    },
                    MenuItem(tr("Choose a folder"), Icons.Filled.CreateNewFolder) {
                        haptics.play(Haptic.Tap)
                        onPickFolder()
                    }
                )
            ),
            groups = if (folders.isEmpty()) emptyList() else listOf(
                listOf(
                    MenuItem(
                        label = when {
                            checking -> tr("Checking folders")
                            upToDate -> tr("Up to date")
                            else -> tr("Check for new books")
                        },
                        icon = if (upToDate && !checking) Icons.Filled.Check else Icons.Filled.Sync,
                        detail = if (folders.size == 1) tr("1 folder") else tr("{0} folders", folders.size),
                        keepOpen = true
                    ) {
                        if (checking) return@MenuItem
                        haptics.play(Haptic.Select)
                        onCheckFolders()
                    }
                )
            )
        )
    )
}

// ------------------------------------------------------------------ removing a book

/**
 * Remove from library: the book itself (cover, title, author, length) so it's
 * clear which one, then the way out in red and Cancel.
 */
@Composable
fun RemoveBookSheet(
    book: Book,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    /** The book is in your Drive (1.3): remove it and move its folder there to the bin. */
    onRemoveFromDrive: (() -> Unit)? = null
) {
    val haptics = rememberHaptics()
    SheetPanel(onDismiss = onDismiss, title = book.title, subtitle = book.author, artUrl = book.coverPath.orEmpty()) { c, close ->
        val meta = listOfNotNull(
            book.durationMs.takeIf { it > 0 }?.let { timeLeft(it) },
            book.chapters.size.takeIf { it > 1 }?.let { tr("{0} chapters", it) },
            book.bookmarks.size.takeIf { it > 0 }?.let { if (it == 1) tr("1 bookmark") else tr("{0} bookmarks", it) }
        ).joinToString("  ·  ")
        if (meta.isNotBlank()) {
            Text(meta, style = MaterialTheme.typography.labelMedium, color = c.muted, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(14.dp))
        }
        PanelButton(tr("Remove from library"), c, icon = Icons.Outlined.DeleteOutline, destructive = true) {
            haptics.play(Haptic.ToggleOff)
            onRemove()
            close()
        }
        if (onRemoveFromDrive != null) {
            Spacer(Modifier.height(8.dp))
            PanelButton(tr("Remove and delete from Drive"), c, icon = Icons.Outlined.CloudOff, destructive = true) {
                haptics.play(Haptic.ToggleOff)
                onRemoveFromDrive()
                close()
            }
        }
        Spacer(Modifier.height(8.dp))
        PanelButton(tr("Cancel"), c, onClick = close)
        Spacer(Modifier.height(4.dp))
    }
}

// ------------------------------------------------------------------ a store book's menu

/**
 * What holding a store book's cover opens (1.4): the same tray as every book
 * in the library, growing out of the cover that was held. The book's page,
 * then Want to Listen (or off it) and Not interested. In 0.7 holding a cover
 * added it to the list straight away, with no way to say the other thing;
 * until 1.4 this was a sheet.
 *
 * Kept composed for a moment after it closes, so the tray can fold back into
 * the cover rather than vanish: [book] is null while closed.
 */
@Composable
fun StoreBookMenu(
    book: CatalogBook?,
    /** Whether a book is on Want to Listen: asked of the book shown, so the label holds while the tray folds away. */
    isSaved: (CatalogBook) -> Boolean,
    onOpen: (CatalogBook) -> Unit,
    onToggleWant: (CatalogBook) -> Unit,
    onNotInterested: (CatalogBook) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberHaptics()
    var last by remember { mutableStateOf<CatalogBook?>(null) }
    androidx.compose.runtime.SideEffect { if (book != null) last = book }
    val shown = book ?: last ?: return
    val saved = isSaved(shown)
    val runtime = runtimeLabel(shown.runtimeMin)
    GlassMenu(
        expanded = book != null,
        onDismiss = onDismiss,
        anchor = PressedAnchor,
        content = MenuContent(
            header = MenuHeader(
                title = shown.title,
                subtitle = listOfNotNull(shown.author.ifBlank { null }, runtime.ifBlank { null }).joinToString(" · "),
                artUrl = shown.coverUrl.orEmpty()
            ),
            wide = MenuItem(tr("Go to book"), Icons.Outlined.MenuBook) { onOpen(shown) },
            groups = listOf(
                listOf(
                    MenuItem(
                        if (saved) tr("Remove from Want to Listen") else tr("Add to Want to Listen"),
                        if (saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkAdd
                    ) {
                        haptics.play(if (saved) Haptic.ToggleOff else Haptic.ToggleOn)
                        onToggleWant(shown)
                    },
                    MenuItem(tr("Not interested"), Icons.Filled.VisibilityOff, destructive = true) {
                        haptics.play(Haptic.ToggleOff)
                        onNotInterested(shown)
                    }
                )
            )
        )
    )
}
