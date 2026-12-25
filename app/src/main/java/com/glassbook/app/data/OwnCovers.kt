package com.glassbook.app.data

import android.graphics.Bitmap
import android.net.Uri
import com.glassbook.app.GlassBookApp
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** What came of choosing a picture. */
sealed interface CoverResult {
    data class Done(val book: Book) : CoverResult
    data class NotSquare(val width: Int, val height: Int) : CoverResult
    data class TooSmall(val width: Int, val height: Int) : CoverResult
    data object Unreadable : CoverResult
}

/**
 * A book's cover changed for one of your own (Settings › Covers, and any
 * book's ⋯), and back.
 *
 * The chosen one is the book's cover like any other: it's what every page,
 * the player, the widget and Drive have. The one it came with is kept beside
 * it (`covers-own/`) for as long as yours is on, so it can be put back with
 * nothing to fetch.
 */
class OwnCovers(private val app: GlassBookApp) {

    private val dir = File(app.filesDir, "covers-own")

    private val _changed = MutableStateFlow(dir.list().orEmpty().toSet())
    /** The books with a cover of your own on, by id. */
    val changed: StateFlow<Set<String>> = _changed.asStateFlow()

    /**
     * Makes [source] (a picked picture) the cover of [bookId]. It has to be
     * square, give or take the pixel or two that some tools leave, and at
     * least [LEAST] a side. With [middle], one that isn't square is cut to its
     * middle: a printed book's cover is taller than it's wide.
     */
    suspend fun set(bookId: String, source: Uri, middle: Boolean = false): CoverResult = withContext(Dispatchers.IO) {
        val resolver = app.contentResolver
        val (width, height) = runCatching { sizeOfPicture(resolver, source) }.getOrNull() ?: return@withContext CoverResult.Unreadable
        if (!middle && abs(width - height) > maxOf(width, height) / 100) return@withContext CoverResult.NotSquare(width, height)
        if (minOf(width, height) < LEAST) return@withContext CoverResult.TooSmall(width, height)
        val bitmap = runCatching { decodeSquare(resolver, source, SIZE, grow = false) }.getOrNull() ?: return@withContext CoverResult.Unreadable
        // A picture can have holes in it (a PNG with rounded corners), and a JPEG would fill them with black.
        val whole = if (bitmap.hasAlpha()) Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also {
            android.graphics.Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(bitmap, 0f, 0f, null) }
            bitmap.recycle()
        } else bitmap
        val bytes = ByteArrayOutputStream().use { out ->
            whole.compress(Bitmap.CompressFormat.JPEG, 90, out)
            out.toByteArray()
        }
        whole.recycle()
        val book = app.library.get(bookId) ?: return@withContext CoverResult.Unreadable
        // The one it came with, the first time only: a second one of yours isn't it.
        val kept = File(dir, bookId)
        if (!kept.exists()) {
            dir.mkdirs()
            kept.writeBytes(app.covers.bytes(book.coverPath) ?: ByteArray(0))
        }
        val now = put(book, bytes) ?: return@withContext CoverResult.Unreadable
        _changed.update { it + bookId }
        CoverResult.Done(now)
    }

    /** Back to the cover [bookId] came with. */
    suspend fun remove(bookId: String): Book? = withContext(Dispatchers.IO) {
        val kept = File(dir, bookId)
        val book = app.library.get(bookId)
        if (!kept.exists() || book == null) return@withContext null
        val now = put(book, kept.readBytes())
        forget(bookId)
        now
    }

    /** What's kept for [bookId] is let go: it's out of the library, or a match has brought it a new cover. */
    fun forget(bookId: String) {
        File(dir, bookId).delete()
        _changed.update { it - bookId }
    }

    /** The cover [bookId] came with, for the AI app to draw from: not the one drawn from it. */
    fun original(book: Book): File? =
        File(dir, book.id).takeIf { it.length() > 0L } ?: book.coverPath?.let(::File)?.takeIf { it.exists() }

    private suspend fun put(book: Book, bytes: ByteArray): Book? {
        val path = if (bytes.isEmpty()) {
            app.covers.delete(book.coverPath)
            null
        } else {
            app.covers.save(book.id, bytes) ?: return null
        }
        val latest = app.library.get(book.id) ?: return null
        val updated = latest.copy(coverPath = path)
        withContext(Dispatchers.Main) {
            app.library.update(updated)
            // What's playing shows its cover outside the app too, on the lock screen.
            app.player.refreshMetadata(updated)
        }
        return updated
    }

    companion object {
        /** The smallest a cover may be, and the size it's kept at, in pixels a side. */
        const val LEAST = 600
        private const val SIZE = 1200
    }
}
