package com.glassbook.app.player

import android.content.Context
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import com.glassbook.app.data.Book
import com.glassbook.app.data.CoverProvider

/**
 * How a book becomes media items, in one place for the app, the service and
 * the car.
 *
 * A single-file book is one item whose id is the book's id. A multi-file book
 * is one item per part, with ids `bookId::index`, which ExoPlayer plays
 * gaplessly as one long book. [bookIdOf] undoes either.
 */
object BookItems {

    private const val PART = "::"

    fun bookIdOf(mediaId: String?): String? = mediaId?.substringBefore(PART)?.takeIf { it.isNotBlank() }

    /** The parts to hand the player, artwork attached (see [metadataFor]). */
    fun playable(context: Context, book: Book): List<MediaItem> {
        val parts = book.playbackSources()
        return parts.mapIndexed { index, part ->
            MediaItem.Builder()
                .setMediaId(if (parts.size > 1) "${book.id}$PART$index" else book.id)
                .setUri(part.uri)
                .setMediaMetadata(metadataFor(context, book, playable = true))
                .build()
        }
    }

    /** Where to start: the saved place, or the beginning of a finished book. */
    fun startOf(book: Book): Pair<Int, Long> {
        val at = if (book.progress >= 0.99f) 0L else book.positionMs
        return book.locate(at)
    }

    /** A book as a row in the car's browse tree. Playable by id; [playable] resolves it. */
    fun browsable(context: Context, book: Book): MediaItem =
        MediaItem.Builder()
            .setMediaId(book.id)
            .setMediaMetadata(metadataFor(context, book, playable = true, forBrowse = true))
            .build()

    fun folder(id: String, title: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS)
                    .setExtras(Bundle().apply {
                        // Covers read better as a grid than as a list of rows.
                        putInt(
                            MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                            MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
                        )
                    })
                    .build()
            )
            .build()

    /**
     * Artwork is attached explicitly, as a content:// address rather than the
     * image bytes. Without it Media3 falls back to the picture embedded in the
     * file, which is why the lock screen used to keep an old cover after a
     * match. As an address it also costs nothing on the binder (a whole JPEG
     * in every item's metadata could run past its size limit), and it's the
     * only form Android Auto will load at all.
     */
    private fun metadataFor(context: Context, book: Book, playable: Boolean, forBrowse: Boolean = false): MediaMetadata =
        MediaMetadata.Builder()
            .setTitle(book.title)
            .setArtist(book.author)
            .setAlbumTitle(book.title)
            .setAlbumArtist(book.author)
            .setGenre(book.genre)
            .setArtworkUri(CoverProvider.uriFor(context, book.coverPath))
            .setIsBrowsable(false)
            .setIsPlayable(playable)
            .setMediaType(MediaMetadata.MEDIA_TYPE_AUDIO_BOOK)
            .apply {
                if (forBrowse) {
                    setExtras(Bundle().apply {
                        when {
                            book.progress >= 0.99f -> putInt(
                                MediaConstants.EXTRAS_KEY_COMPLETION_STATUS,
                                MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_FULLY_PLAYED
                            )
                            book.positionMs > 1_000 -> {
                                putInt(
                                    MediaConstants.EXTRAS_KEY_COMPLETION_STATUS,
                                    MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED
                                )
                                putDouble(MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE, book.progress.toDouble())
                            }
                            else -> putInt(
                                MediaConstants.EXTRAS_KEY_COMPLETION_STATUS,
                                MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_NOT_PLAYED
                            )
                        }
                    })
                }
            }
            .build()
}
