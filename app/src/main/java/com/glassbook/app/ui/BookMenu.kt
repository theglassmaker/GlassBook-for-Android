package com.glassbook.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import com.glassbook.app.data.Book
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Where a book's ⋯ was opened from (1.4). A menu leaves out what wouldn't
 * make sense where it stands: no Go to book on the book's own page, no
 * Remove from Continue Listening anywhere but Listen Now.
 */
enum class BookMenuPlace {
    /** A list or a grid of books: Library, a collection, search. */
    LIBRARY,

    /** Listen Now's Continue listening, which a book can be taken out of. */
    LISTEN_NOW,

    /** The book's own page. */
    BOOK_PAGE,

    /** The player, which is already on the book. */
    PLAYER
}

/**
 * What a book's ⋯ menu offers (1.4). Built once by the root, which is what
 * can play, mark, collect and download, and read by every row and cover
 * through [LocalBookMenu], so a row only has to say which book it is.
 */
class BookMenuSource(
    val content: (book: Book, place: BookMenuPlace) -> MenuContent
)

/** Null where books can't be acted on (a book in the store, not yours yet). */
val LocalBookMenu = compositionLocalOf<BookMenuSource?> { null }

/**
 * A book's tray with no ⋯ of its own: a cover or a row that was held for it.
 * The tray grows out of [anchor], which is what was held.
 */
@Composable
fun BookMenuFor(
    book: Book?,
    expanded: Boolean,
    onDismiss: () -> Unit,
    anchor: MenuAnchor,
    place: BookMenuPlace = BookMenuPlace.LIBRARY,
    dark: Boolean? = null
) {
    val source = LocalBookMenu.current ?: return
    val last = remember { arrayOfNulls<MenuContent>(1) }
    val content = if (expanded && book != null) {
        source.content(book, place).also { last[0] = it }
    } else {
        last[0] ?: Closed
    }
    GlassMenu(
        expanded = expanded && book != null,
        onDismiss = onDismiss,
        content = content,
        anchor = anchor,
        dark = dark
    )
}

private val Closed = MenuContent()

/** Whether books here can open a menu at all. */
@Composable
fun bookMenuAvailable(): Boolean = LocalBookMenu.current != null

/**
 * A book from Drive, in its ⋯ (1.4): keep all of it on the phone, or give
 * the space back. [progress] is read as the menu opens, so a menu left open
 * counts up as it downloads.
 */
internal fun driveItem(book: Book, toast: ToastState, progress: Map<String, Float>): MenuItem {
    val have = com.glassbook.app.player.DriveMedia.downloaded(book, progress) ?: 0f
    return if (have >= 0.999f) {
        MenuItem(tr("Remove download"), Icons.Outlined.CloudOff) {
            com.glassbook.app.player.DriveMedia.removeDownload(book)
            toast.show(text = tr("Download removed"), artUrl = book.coverPath.orEmpty(), icon = Icons.Filled.CloudOff)
        }
    } else {
        MenuItem(
            tr("Download"),
            Icons.Outlined.CloudDownload,
            detail = if (have > 0.001f) tr("{0}% downloaded", (have * 100).toInt()) else null
        ) {
            com.glassbook.app.player.DriveMedia.download(book)
            toast.show(text = tr("Downloading"), artUrl = book.coverPath.orEmpty(), icon = Icons.Filled.CloudDownload)
        }
    }
}

/**
 * Move to collection, as a page of the book's tray: no collection, then each
 * collection with a tick on the book's, then New collection, which names
 * one in a sheet ([onNew]). The move lands just after the tray has gone, so
 * the grid's reflow is seen rather than finished behind the tray.
 */
internal fun collectionPage(
    book: Book,
    books: List<Book>,
    store: com.glassbook.app.data.LibraryStore,
    toast: ToastState,
    scope: kotlinx.coroutines.CoroutineScope,
    onNew: () -> Unit
): MenuPage {
    val names = collectionNames(books)
    fun moveTo(name: String) {
        val from = book.collection
        if (name == from) return
        scope.launch {
            delay(120)
            store.moveToCollection(book.id, name)
        }
        toast.show(
            text = if (name.isBlank()) tr("Removed from {0}", from) else tr("Moved to {0}", name),
            artUrl = book.coverPath,
            icon = if (name.isBlank()) Icons.Filled.GridView else Icons.Filled.Folder
        )
    }
    return MenuPage(
        title = tr("Move to collection"),
        groups = listOf(
            listOf(
                MenuItem(tr("No collection"), Icons.Filled.GridView, checked = book.collection.isBlank()) { moveTo("") }
            ) + names.map { name ->
                MenuItem(
                    name,
                    Icons.Filled.Folder,
                    detail = bookCount(books.count { it.collection == name }),
                    checked = name == book.collection
                ) { moveTo(name) }
            },
            listOf(MenuItem(tr("New collection"), Icons.Filled.CreateNewFolder) { onNew() })
        )
    )
}
