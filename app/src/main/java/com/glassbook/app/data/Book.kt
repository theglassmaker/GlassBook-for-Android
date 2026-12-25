package com.glassbook.app.data

data class Book(
    val id: String,
    val uri: String,
    val title: String,
    val author: String,
    val narrator: String? = null,
    val series: String? = null,
    val genre: String? = null,
    val description: String? = null,
    val asin: String? = null,
    val coverPath: String? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val speed: Float = 1.0f,
    val chapters: List<Chapter> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    /**
     * Empty for a single-file book, which plays [uri] directly. A multi-file book
     * lists its parts in order; [uri] then points at the first of them.
     */
    val sources: List<BookSource> = emptyList(),
    val addedAt: Long = System.currentTimeMillis(),
    /** When it last played. Orders Continue listening, in the app and in the car. */
    val lastPlayedAt: Long = 0L,
    /**
     * When it was taken off Continue listening by hand (1.1). It stays off
     * until it plays again, which stamps a later [lastPlayedAt].
     */
    val shelvedAt: Long = 0L,
    /** The collection it's in (1.0, Library's folders), by name; blank for none. */
    val collection: String = "",
    /**
     * The book's folder in Drive (1.3), inside the GlassBook folder of the
     * signed-in account; blank when it isn't there. Set once its files are
     * uploaded, or when it came from Drive in the first place.
     */
    val driveFolder: String = "",
    /** Its files in that folder, in the order of [playbackSources]. */
    val driveFiles: List<String> = emptyList(),
    /** Its cover in that folder, if one was uploaded. */
    val driveCover: String = ""
) {
    /** In the account's Drive. */
    val inDrive: Boolean get() = driveFolder.isNotBlank()

    /**
     * Known to this phone only through Drive (1.3): its files play from there
     * and are kept here as they're heard (see DriveMedia), not read from a
     * folder on the phone.
     */
    val fromDrive: Boolean get() = playbackSources().let { parts -> parts.isNotEmpty() && parts.all { it.uri.startsWith(DRIVE_SCHEME) } }

    val progress: Float
        get() = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    val hasChapters: Boolean get() = chapters.size > 1

    /** Started and not finished: what Continue listening shows. */
    val inProgress: Boolean get() = positionMs > 1_000 && progress < 0.99f && shelvedAt <= lastPlayedAt

    /** Heard to the end, however it got there: by listening or by Mark as finished. */
    val finished: Boolean get() = durationMs > 0 && progress >= 0.99f

    /** Where a chapter really ends. The last one's end is only known once the player has measured the file. */
    fun endOf(chapter: Chapter): Long =
        chapter.endMs.takeIf { it > chapter.startMs } ?: durationMs

    val isMultiFile: Boolean get() = sources.size > 1

    /** What the player is actually handed. Always at least one entry. */
    fun playbackSources(): List<BookSource> =
        sources.ifEmpty { listOf(BookSource(uri, durationMs, title)) }

    /** Start offset of each source within the book. */
    fun sourceOffsets(): List<Long> {
        var running = 0L
        return playbackSources().map { running.also { _ -> running += it.durationMs } }
    }

    /** Player index + offset within that file, from a position in the whole book. */
    fun locate(globalMs: Long): Pair<Int, Long> {
        val offsets = sourceOffsets()
        val index = offsets.indexOfLast { it <= globalMs }.coerceAtLeast(0)
        return index to (globalMs - offsets[index]).coerceAtLeast(0L)
    }

    /** Position in the whole book, from a player index + offset. */
    fun globalPosition(index: Int, positionMs: Long): Long =
        (sourceOffsets().getOrNull(index) ?: 0L) + positionMs
}

/** A Drive file as a book's source: `gdrive://<file id>` (1.3). */
const val DRIVE_SCHEME = "gdrive://"

fun driveUri(fileId: String): String = DRIVE_SCHEME + fileId

fun driveFileId(uri: String): String? = uri.takeIf { it.startsWith(DRIVE_SCHEME) }?.removePrefix(DRIVE_SCHEME)
