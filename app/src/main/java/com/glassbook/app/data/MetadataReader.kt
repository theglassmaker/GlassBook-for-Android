package com.glassbook.app.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.util.UUID

/**
 * Import pipeline: read the file's own atoms first, fall back to the platform
 * retriever for anything still missing, then let the user match online if the
 * file is poorly tagged (which most ripped M4Bs are).
 */
object MetadataReader {

    data class Imported(val book: Book, val cover: ByteArray?)

    fun read(context: Context, uri: Uri): Imported {
        val id = UUID.randomUUID().toString()
        val fallback = platformTags(context, uri)
        val tags = Mp4Parser.parse(context, uri, fallback.durationMs)

        val chapters = if (tags.chapters.isNotEmpty()) {
            Mp4Parser.fillTextTrackTitles(context, uri, tags.chapters)
        } else emptyList()

        val fileName = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.trim()

        val book = Book(
            id = id,
            uri = uri.toString(),
            title = tags.title ?: fallback.title ?: tags.album ?: fileName ?: "Untitled",
            author = tags.author ?: fallback.author ?: "Unknown author",
            narrator = tags.narrator ?: fallback.narrator,
            description = tags.description,
            genre = tags.genre,
            durationMs = tags.durationMs.takeIf { it > 0 } ?: fallback.durationMs,
            chapters = chapters
        )

        return Imported(book, tags.cover ?: fallback.cover)
    }

    private data class Platform(
        val title: String?,
        val author: String?,
        val narrator: String?,
        val durationMs: Long,
        val cover: ByteArray?
    )

    private fun platformTags(context: Context, uri: Uri): Platform {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            Platform(
                title = r.tag(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?: r.tag(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                author = r.tag(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    ?: r.tag(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                narrator = r.tag(MediaMetadataRetriever.METADATA_KEY_COMPOSER),
                durationMs = r.tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                cover = runCatching { r.embeddedPicture }.getOrNull()
            )
        } catch (_: Exception) {
            Platform(null, null, null, 0L, null)
        } finally {
            runCatching { r.release() }
        }
    }

    private fun MediaMetadataRetriever.tag(key: Int): String? =
        extractMetadata(key)?.trim()?.takeIf { it.isNotEmpty() }
}
