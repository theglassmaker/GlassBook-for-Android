package com.glassbook.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Import for three shapes of library:
 *   - one M4B per book
 *   - several M4Bs selected at once
 *   - a folder of numbered MP3s that together are one book
 */
object Importer {

    /** A folder of audio files found while scanning a tree. */
    data class Candidate(
        val folderName: String,
        val uris: List<Uri>,
        val names: List<String>
    ) {
        /**
         * The usual convention: several audio files in a folder are one book;
         * a folder of M4Bs is one book each. Right most of the time and wrong
         * occasionally, so it seeds a confirmation rather than deciding silently.
         */
        val looksLikeOneBook: Boolean
            get() = uris.size > 1 && names.count { it.endsWith(".m4b", true) } <= 1
    }

    private val PART_PATTERN = Regex(
        """^(part|track|chapter|ch|disc|cd)?[\s._-]*\d{1,3}[\s._-]*$""",
        RegexOption.IGNORE_CASE
    )

    private fun looksLikePart(text: String): Boolean =
        PART_PATTERN.matches(text.trim()) || text.isBlank() || text.equals("Untitled", true)

    private val AUDIO = setOf("mp3", "m4b", "m4a", "aac", "ogg", "opus", "flac", "wav", "mp4")

    suspend fun importOne(context: Context, uri: Uri): MetadataReader.Imported =
        withContext(Dispatchers.IO) { MetadataReader.read(context, uri) }

    /**
     * Several files as a single book. Each file is probed once for duration, and
     * those durations become the chapter boundaries — for a multi-file book the
     * files already *are* the chapters, so the chapter sheet, prev/next and the
     * chapter-scoped scrubber all work with no extra machinery.
     */
    suspend fun importAsOneBook(
        context: Context,
        uris: List<Uri>,
        fallbackTitle: String? = null,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): MetadataReader.Imported? = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext null

        val ordered = uris.sortedWith(compareBy(NaturalOrder) { displayName(context, it) })
        val parts = mutableListOf<BookSource>()
        var cover: ByteArray? = null
        var title: String? = null
        var author: String? = null
        var narrator: String? = null
        var genre: String? = null

        ordered.forEachIndexed { index, uri ->
            onProgress(index + 1, ordered.size)
            val read = MetadataReader.read(context, uri)
            if (cover == null) cover = read.cover
            if (title == null) {
                // The per-file title is usually "Part 03"; the folder name is a
                // better guess at the book. Prefer a shared album-ish title only
                // when it isn't obviously a part number.
                title = read.book.title.takeIf { !looksLikePart(it) }
            }
            if (author == null) author = read.book.author.takeIf { it != "Unknown author" }
            if (narrator == null) narrator = read.book.narrator
            if (genre == null) genre = read.book.genre

            parts += BookSource(
                uri = uri.toString(),
                durationMs = read.book.durationMs,
                label = read.book.title.takeIf { it.isNotBlank() && !it.equals("Untitled", true) }
                    ?: displayName(context, uri).substringBeforeLast('.')
            )
        }

        var running = 0L
        val chapters = parts.mapIndexed { i, part ->
            val start = running
            running += part.durationMs
            Chapter(index = i, title = part.label, startMs = start, endMs = running)
        }

        val book = Book(
            id = UUID.randomUUID().toString(),
            uri = parts.first().uri,
            title = title ?: fallbackTitle ?: "Untitled",
            author = author ?: "Unknown author",
            narrator = narrator,
            genre = genre,
            durationMs = parts.sumOf { it.durationMs },
            chapters = chapters,
            sources = parts
        )
        MetadataReader.Imported(book, cover)
    }

    /**
     * Enumerate a tree, grouped by folder.
     *
     * Queried through the ContentResolver rather than DocumentFile.listFiles(),
     * which does an IPC round trip per file and is glacial on a real library.
     */
    suspend fun scanTree(context: Context, treeUri: Uri): List<Candidate> =
        withContext(Dispatchers.IO) {
            val out = mutableListOf<Candidate>()
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            walk(context, treeUri, rootId, folderName(context, treeUri, rootId), out, depth = 0)
            out.filter { it.uris.isNotEmpty() }
                .sortedWith(compareBy(NaturalOrder) { it.folderName })
        }

    private fun walk(
        context: Context,
        treeUri: Uri,
        documentId: String,
        name: String,
        out: MutableList<Candidate>,
        depth: Int
    ) {
        if (depth > 4) return

        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val files = mutableListOf<Pair<Uri, String>>()
        val folders = mutableListOf<Pair<String, String>>()

        context.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            ),
            null, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val display = cursor.getString(1) ?: continue
                val mime = cursor.getString(2) ?: ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    folders += id to display
                } else if (display.substringAfterLast('.', "").lowercase() in AUDIO) {
                    files += DocumentsContract.buildDocumentUriUsingTree(treeUri, id) to display
                }
            }
        }

        if (files.isNotEmpty()) {
            val sorted = files.sortedWith(compareBy(NaturalOrder) { it.second })
            out += Candidate(name, sorted.map { it.first }, sorted.map { it.second })
        }
        folders.forEach { (id, display) -> walk(context, treeUri, id, display, out, depth + 1) }
    }

    private fun folderName(context: Context, treeUri: Uri, documentId: String): String =
        runCatching {
            context.contentResolver.query(
                DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId),
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: "Audiobooks"

    private fun displayName(context: Context, uri: Uri): String =
        runCatching {
            context.contentResolver.query(
                uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: ""
}
