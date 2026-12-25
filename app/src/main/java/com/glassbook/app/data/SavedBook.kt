package com.glassbook.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * A book as a backup keeps it (1.0): not the audio, which stays where it is,
 * but everything you did with it. Where you are and how fast, when you last
 * listened, your bookmarks, its collection, and what Match online found.
 *
 * On another phone the same book has a different address, so it's found
 * again by its file's name, or by its title and author.
 */
data class SavedBook(
    val title: String,
    val author: String,
    /** The file's name, or for a book in parts, its folder's name and a slash. */
    val file: String,
    val durationMs: Long,
    val positionMs: Long,
    val lastPlayedAt: Long,
    val speed: Float,
    val collection: String,
    val bookmarks: List<Bookmark>,
    val asin: String?,
    val narrator: String?,
    val series: String?,
    val genre: String?,
    val description: String?,
    /*
     * Sync (1.3) carries more than a backup needs: where the book is in
     * Drive, and what a phone that only has it from there needs to show and
     * play it (its parts, chapters and dates). All optional, so backups
     * written before or without them read the same.
     */
    val driveFolder: String = "",
    val driveFiles: List<SavedFile> = emptyList(),
    val driveCover: String = "",
    val chapters: List<Chapter> = emptyList(),
    val addedAt: Long = 0L,
    val shelvedAt: Long = 0L
) {
    /** One of a Drive book's files: its id there, its name, and its length. */
    data class SavedFile(val id: String, val name: String, val durationMs: Long)

    /** One record per book, for replacing an older one in the waiting list. */
    val key: String get() = file.ifBlank { "${norm(title)}|${norm(author)}" }

    fun matches(book: Book): Boolean {
        // The same folder in Drive is the same book, whatever else changed.
        if (driveFolder.isNotBlank() && driveFolder == book.driveFolder) return true
        // Lengths that clearly differ are different books (or a different edition).
        if (durationMs > 0 && book.durationMs > 0) {
            val longer = maxOf(durationMs, book.durationMs).toFloat()
            if (kotlin.math.abs(durationMs - book.durationMs) / longer > 0.03f) return false
        }
        if (file.isNotBlank() && file == book.backupFile()) return true
        return norm(title).isNotEmpty() && norm(title) == norm(book.title) && norm(author) == norm(book.author)
    }

    /**
     * Onto the book here. The place and speed come across when the backup's
     * listening is the more recent (or nothing has been played here); marks
     * are added beside any already there; a collection fills an empty one.
     */
    fun applyTo(book: Book): Book {
        val newer = lastPlayedAt > book.lastPlayedAt || book.positionMs <= 0L
        val place = if (book.durationMs > 0) positionMs.coerceAtMost(book.durationMs) else positionMs
        // One renamed on another phone takes its newer name.
        val here = book.bookmarks.map { mark -> bookmarks.firstOrNull { it.id == mark.id && it.editedAt > mark.editedAt }?.let { mark.copy(label = it.label, editedAt = it.editedAt) } ?: mark }
        val marks = (here + bookmarks.filter { mark ->
            book.bookmarks.none { it.id == mark.id || kotlin.math.abs(it.positionMs - mark.positionMs) < 1_000 }
        }).sortedBy { it.positionMs }
        val matched = asin != null && book.asin == null
        return book.copy(
            positionMs = if (newer) place else book.positionMs,
            speed = if (newer) speed else book.speed,
            lastPlayedAt = maxOf(lastPlayedAt, book.lastPlayedAt),
            bookmarks = marks,
            collection = book.collection.ifBlank { collection },
            // What Match online found, when this phone hasn't matched it yet.
            title = if (matched) title else book.title,
            author = if (matched) author else book.author,
            narrator = if (matched) narrator ?: book.narrator else book.narrator,
            series = if (matched) series ?: book.series else book.series,
            genre = if (matched) genre ?: book.genre else book.genre,
            description = if (matched) description ?: book.description else book.description,
            asin = if (matched) asin else book.asin,
            shelvedAt = maxOf(shelvedAt, book.shelvedAt),
            // Uploaded from another phone: this copy is the same book in Drive.
            driveFolder = book.driveFolder.ifBlank { driveFolder },
            driveFiles = if (book.driveFolder.isBlank()) driveFiles.map { it.id } else book.driveFiles,
            driveCover = if (book.driveFolder.isBlank() && driveFolder.isNotBlank()) driveCover.ifBlank { book.driveCover } else book.driveCover.ifBlank { driveCover }
        )
    }

    /**
     * A book this phone knows only from Drive (1.3): its parts play from
     * there. Null when it isn't in Drive.
     */
    fun toDriveBook(coverPath: String?): Book? {
        if (driveFolder.isBlank() || driveFiles.isEmpty()) return null
        val sources = driveFiles.map { BookSource(driveUri(it.id), it.durationMs, it.name) }
        return Book(
            id = "drive-$driveFolder",
            uri = sources.first().uri,
            title = title,
            author = author,
            narrator = narrator,
            series = series,
            genre = genre,
            description = description,
            asin = asin,
            coverPath = coverPath,
            durationMs = durationMs.takeIf { it > 0 } ?: sources.sumOf { it.durationMs },
            positionMs = positionMs,
            speed = speed,
            chapters = chapters,
            bookmarks = bookmarks,
            sources = sources,
            addedAt = addedAt.takeIf { it > 0 } ?: System.currentTimeMillis(),
            lastPlayedAt = lastPlayedAt,
            shelvedAt = shelvedAt,
            collection = collection,
            driveFolder = driveFolder,
            driveFiles = driveFiles.map { it.id },
            driveCover = driveCover
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        put("author", author)
        put("file", file)
        put("durationMs", durationMs)
        put("positionMs", positionMs)
        put("lastPlayedAt", lastPlayedAt)
        put("speed", speed.toDouble())
        if (collection.isNotBlank()) put("collection", collection)
        put("bookmarks", JSONArray().apply {
            bookmarks.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id)
                    put("positionMs", m.positionMs)
                    put("label", m.label)
                    put("createdAt", m.createdAt)
                    if (m.editedAt > 0L) put("editedAt", m.editedAt)
                })
            }
        })
        asin?.let { put("asin", it) }
        narrator?.let { put("narrator", it) }
        series?.let { put("series", it) }
        genre?.let { put("genre", it) }
        description?.let { put("description", it) }
        // A book that isn't in Drive has a small cover there (1.5), for a TV to show.
        if (driveCover.isNotBlank()) put("driveCover", driveCover)
        if (driveFolder.isNotBlank()) {
            put("driveFolder", driveFolder)
            put("driveFiles", JSONArray().apply {
                driveFiles.forEach { f -> put(JSONObject().put("id", f.id).put("name", f.name).put("durationMs", f.durationMs)) }
            })
            // Only a Drive book needs its chapters carried: anywhere else the
            // file has them.
            if (chapters.isNotEmpty()) put("chapters", JSONArray().apply {
                chapters.forEach { c ->
                    put(JSONObject().put("index", c.index).put("title", c.title).put("startMs", c.startMs).put("endMs", c.endMs))
                }
            })
        }
        if (addedAt > 0L) put("addedAt", addedAt)
        if (shelvedAt > 0L) put("shelvedAt", shelvedAt)
    }

    companion object {
        fun of(book: Book) = SavedBook(
            driveFolder = book.driveFolder,
            driveFiles = if (book.inDrive) {
                book.playbackSources().mapIndexedNotNull { i, src ->
                    book.driveFiles.getOrNull(i)?.let { SavedFile(it, src.label, src.durationMs) }
                }
            } else emptyList(),
            driveCover = book.driveCover,
            chapters = if (book.inDrive) book.chapters else emptyList(),
            addedAt = book.addedAt,
            shelvedAt = book.shelvedAt,
            title = book.title,
            author = book.author,
            file = book.backupFile(),
            durationMs = book.durationMs,
            positionMs = book.positionMs,
            lastPlayedAt = book.lastPlayedAt,
            speed = book.speed,
            collection = book.collection,
            bookmarks = book.bookmarks,
            asin = book.asin,
            narrator = book.narrator,
            series = book.series,
            genre = book.genre,
            description = book.description
        )

        fun fromJson(o: JSONObject): SavedBook? {
            val title = o.optString("title")
            val file = o.optString("file")
            if (title.isBlank() && file.isBlank()) return null
            fun text(name: String) = o.optString(name).trim().takeIf { it.isNotEmpty() }
            val marks = o.optJSONArray("bookmarks")
            return SavedBook(
                title = title,
                author = o.optString("author"),
                file = file,
                durationMs = o.optLong("durationMs"),
                positionMs = o.optLong("positionMs").coerceAtLeast(0L),
                lastPlayedAt = o.optLong("lastPlayedAt"),
                speed = o.optDouble("speed", 1.0).toFloat().takeIf { it in 0.5f..3.5f } ?: 1f,
                collection = o.optString("collection").trim().take(40),
                bookmarks = if (marks == null) emptyList() else (0 until marks.length()).mapNotNull { i ->
                    val m = marks.optJSONObject(i) ?: return@mapNotNull null
                    Bookmark(
                        id = m.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                        positionMs = m.optLong("positionMs").coerceAtLeast(0L),
                        label = m.optString("label"),
                        createdAt = m.optLong("createdAt"),
                        editedAt = m.optLong("editedAt")
                    )
                },
                asin = text("asin"),
                narrator = text("narrator"),
                series = text("series"),
                genre = text("genre"),
                description = text("description"),
                driveFolder = o.optString("driveFolder"),
                driveFiles = o.optJSONArray("driveFiles")?.let { a ->
                    (0 until a.length()).mapNotNull { i ->
                        val f = a.optJSONObject(i) ?: return@mapNotNull null
                        val id = f.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        SavedFile(id, f.optString("name"), f.optLong("durationMs"))
                    }
                }.orEmpty(),
                driveCover = o.optString("driveCover"),
                chapters = o.optJSONArray("chapters")?.let { a ->
                    (0 until a.length()).mapNotNull { i ->
                        val c = a.optJSONObject(i) ?: return@mapNotNull null
                        Chapter(
                            index = c.optInt("index", i),
                            title = c.optString("title"),
                            startMs = c.optLong("startMs"),
                            endMs = c.optLong("endMs")
                        )
                    }
                }.orEmpty(),
                addedAt = o.optLong("addedAt"),
                shelvedAt = o.optLong("shelvedAt")
            )
        }

        /** What the account calls a book, on every phone and TV: for its listening time (1.5). */
        fun sharedName(book: Book): String =
            if (book.driveFolder.isNotBlank()) "drive-" + book.driveFolder
            else book.backupFile().ifBlank { "${norm(book.title)}|${norm(book.author)}" }

        private fun norm(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }
    }
}

/**
 * The name a backup finds a book by on another phone: its file's name, or for
 * a book in parts (whose first file is often just "01.mp3"), its folder's.
 */
fun Book.backupFile(): String {
    // A book from Drive has no file of its own here; it's found by its folder there.
    // One Android found has only a number for a name (DeviceBooks). Both are
    // known by their title and author instead.
    if (uri.startsWith(DRIVE_SCHEME) || uri.startsWith(DeviceBooks.MEDIA)) return ""
    val path = runCatching { java.net.URLDecoder.decode(uri.replace("+", "%2B"), "UTF-8") }.getOrDefault(uri)
    // A document address ends ".../document/primary:Audiobooks/Dune/01.mp3".
    val tail = path.substringAfterLast("/document/").substringAfter(':')
    val parts = tail.split('/').filter { it.isNotBlank() }
    return if (isMultiFile) parts.dropLast(1).lastOrNull()?.let { "$it/" }.orEmpty()
    else parts.lastOrNull().orEmpty()
}
