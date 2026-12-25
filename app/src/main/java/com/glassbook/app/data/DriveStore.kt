package com.glassbook.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.glassbook.app.GlassBookApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Where uploading stands, for Settings. */
data class DriveUploadState(
    /** The book being uploaded now, or null. */
    val title: String? = null,
    /** How far through that book, 0 to 1. */
    val progress: Float = 0f,
    /** Books still to go after it. */
    val queued: Int = 0,
    /** The last upload's failure, cleared by the next success. */
    val error: String? = null
)

/**
 * Your books in your own Drive (1.3).
 *
 * With Keep books in Drive on, every book in the library is uploaded to a
 * GlassBook folder in My Drive, a folder per book ("Title - Author") with its
 * audio files and its cover. You can see it in Drive like anything else, and
 * it counts against the account's storage. On another phone signed in to the
 * same account, a sync brings those books into the library as books from
 * Drive, which play straight away and keep a copy as they go (DriveMedia).
 *
 * Uploads are Drive's resumable kind, in 8MB pieces: a dropped connection or
 * the app being closed picks up where it stopped, not from the start (the
 * session is kept for a week). They run in DriveUploadWorker, on Wi-Fi only
 * unless that's switched off, one book at a time.
 *
 * Only what GlassBook made is visible to it (the `drive.file` permission):
 * files put in the GlassBook folder some other way don't appear.
 */
class DriveStore(private val app: GlassBookApp) {

    private val prefs = app.getSharedPreferences("glassbook.drive", Context.MODE_PRIVATE)

    private val _uploads = MutableStateFlow(DriveUploadState())
    val uploads: StateFlow<DriveUploadState> = _uploads.asStateFlow()

    internal fun setUploads(state: DriveUploadState) {
        _uploads.value = state
    }

    /** Books that belong in Drive and aren't there yet: on this phone, with files of their own. */
    fun waiting(): List<Book> =
        if (!app.settings.keepInDrive.value || !app.account.signedIn) emptyList()
        else app.library.books.value.filter { !it.inDrive && !it.fromDrive }

    /** Starts uploading what's waiting, under the Wi-Fi setting. */
    fun uploadSoon() {
        if (waiting().isEmpty()) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (app.settings.driveWifiOnly.value) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<com.glassbook.app.sync.DriveUploadWorker>()
            .setConstraints(constraints)
            .build()
        // REPLACE, so a change to the Wi-Fi setting takes effect; a running
        // upload stops and resumes from its saved session.
        WorkManager.getInstance(app).enqueueUniqueWork(UPLOAD_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun stopUploads() {
        WorkManager.getInstance(app).cancelUniqueWork(UPLOAD_WORK)
        _uploads.value = DriveUploadState()
    }

    /** Signed out: the folder and sessions belong to that account. */
    fun forget() {
        stopUploads()
        prefs.edit().clear().apply()
    }

    // ------------------------------------------------------------- folders

    /** The GlassBook folder in My Drive, made the first time. */
    internal suspend fun rootFolder(token: String): String {
        prefs.getString(KEY_ROOT, null)?.let { id ->
            // Still there, and not in the bin?
            val alive = runCatching {
                JSONObject(app.account.call("GET", "${GoogleAccount.API}/files/$id?fields=id,trashed", token).second)
                    .optBoolean("trashed", false).not()
            }.getOrDefault(false)
            if (alive) return id
        }
        val q = URLEncoder.encode("name = 'GlassBook' and mimeType = '$FOLDER' and trashed = false and 'root' in parents", "UTF-8")
        val found = JSONObject(app.account.call("GET", "${GoogleAccount.API}/files?q=$q&fields=files(id)&pageSize=1", token).second)
            .optJSONArray("files")?.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
        val id = found ?: createFolder(token, "GlassBook", "root")
        prefs.edit().putString(KEY_ROOT, id).apply()
        return id
    }

    /**
     * A folder in the GlassBook folder that isn't a book's ("Covers",
     * "Transcripts"), made the first time it's needed.
     */
    internal suspend fun folder(token: String, name: String): String {
        val root = rootFolder(token)
        prefs.getString(KEY_FOLDER + name, null)?.takeIf { it.substringBefore('/') == root }?.let { return it.substringAfter('/') }
        val found = app.account.list(token, "drive", "name = '$name' and mimeType = '$FOLDER' and trashed = false and '$root' in parents", 1).firstOrNull()?.id
        val id = found ?: createFolder(token, name, root)
        prefs.edit().putString(KEY_FOLDER + name, "$root/$id").apply()
        return id
    }

    private suspend fun createFolder(token: String, name: String, parent: String): String {
        val body = JSONObject().put("name", name).put("mimeType", FOLDER).put("parents", JSONArray().put(parent))
        val (_, created) = app.account.call(
            "POST", "${GoogleAccount.API}/files?fields=id", token,
            body = body.toString().toByteArray(), contentType = "application/json; charset=UTF-8"
        )
        return JSONObject(created).getString("id")
    }

    // ------------------------------------------------------------- uploads

    /**
     * Uploads [book]'s files and cover into a folder of its own, reporting
     * 0 to 1 through [onProgress]. Returns the book as it now is (with its
     * Drive folder), already saved. Throws on failure; what was sent so far
     * is kept for the next try.
     */
    suspend fun upload(book: Book, onProgress: (Float) -> Unit): Book = app.account.withToken { token ->
        val root = rootFolder(token)
        val folder = prefs.getString(folderKey(book.id), null)
            ?: createFolder(token, folderName(book), root).also { prefs.edit().putString(folderKey(book.id), it).apply() }
        val parts = book.playbackSources()
        val sizes = parts.map { size(Uri.parse(it.uri)) }
        val total = sizes.sum().coerceAtLeast(1L)
        var before = 0L
        val ids = parts.mapIndexed { index, part ->
            val id = prefs.getString(fileKey(book.id, index), null) ?: uploadFile(
                token = token,
                key = "${book.id}#$index",
                uri = Uri.parse(part.uri),
                size = sizes[index],
                name = part.label.ifBlank { displayName(Uri.parse(part.uri)) ?: "${book.title} $index" },
                parent = folder
            ) { sent -> onProgress((before + sent).toFloat() / total) }.also {
                prefs.edit().putString(fileKey(book.id, index), it).apply()
            }
            before += sizes[index]
            id
        }
        val cover = uploadCover(token, book, folder)
        val latest = app.library.get(book.id) ?: book
        val updated = latest.copy(driveFolder = folder, driveFiles = ids, driveCover = cover)
        app.library.update(updated)
        // Done with this book's bookkeeping.
        prefs.edit().apply {
            remove(folderKey(book.id))
            parts.indices.forEach { remove(fileKey(book.id, it)) }
        }.apply()
        updated
    }

    /**
     * One file, resumably. The session and how far it got are kept, so the
     * next attempt asks Drive what arrived and carries on from there.
     */
    private suspend fun uploadFile(
        token: String,
        key: String,
        uri: Uri,
        size: Long,
        name: String,
        parent: String,
        onSent: (Long) -> Unit
    ): String = withContext(Dispatchers.IO) {
        var session = prefs.getString(sessionKey(key), null)
        var offset = 0L
        if (session != null) {
            offset = when (val asked = askSession(session, token, size)) {
                is Resume.Done -> return@withContext asked.id
                is Resume.At -> asked.offset
                Resume.Expired -> { session = null; 0L }
            }
        }
        if (session == null) {
            session = startSession(token, name, parent, size, mimeOf(uri))
            prefs.edit().putString(sessionKey(key), session).apply()
        }
        val pfd = app.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("Can't read $name")
        pfd.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { input ->
                val channel = input.channel
                val buffer = ByteArray(CHUNK)
                while (true) {
                    channel.position(offset)
                    var read = 0
                    while (read < CHUNK) {
                        val n = input.read(buffer, read, CHUNK - read)
                        if (n < 0) break
                        read += n
                    }
                    val conn = (URL(session).openConnection() as HttpURLConnection).apply {
                        requestMethod = "PUT"
                        doOutput = true
                        connectTimeout = 20_000
                        readTimeout = 60_000
                        setRequestProperty("Authorization", "Bearer ${app.account.tokenBlocking() ?: token}")
                        setRequestProperty("Content-Range", if (read == 0) "bytes */$size" else "bytes $offset-${offset + read - 1}/$size")
                        setFixedLengthStreamingMode(read)
                    }
                    try {
                        conn.outputStream.use { it.write(buffer, 0, read) }
                        when (val code = conn.responseCode) {
                            200, 201 -> {
                                prefs.edit().remove(sessionKey(key)).apply()
                                onSent(size)
                                return@withContext JSONObject(conn.inputStream.use { String(it.readBytes()) }).getString("id")
                            }
                            308 -> {
                                offset = conn.getHeaderField("Range")?.substringAfter('-')?.toLongOrNull()?.plus(1) ?: (offset + read)
                                onSent(offset)
                            }
                            401 -> throw GoogleAccount.Unauthorized()
                            404, 410 -> {
                                prefs.edit().remove(sessionKey(key)).apply()
                                throw IOException("Upload session expired")
                            }
                            else -> throw IOException("Drive $code")
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
            }
        }
        error("unreachable")
    }

    private sealed interface Resume {
        data class Done(val id: String) : Resume
        data class At(val offset: Long) : Resume
        data object Expired : Resume
    }

    private fun askSession(session: String, token: String, size: Long): Resume {
        val conn = (URL(session).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Range", "bytes */$size")
            setFixedLengthStreamingMode(0)
        }
        return try {
            conn.outputStream.close()
            when (conn.responseCode) {
                200, 201 -> Resume.Done(JSONObject(conn.inputStream.use { String(it.readBytes()) }).getString("id"))
                308 -> Resume.At(conn.getHeaderField("Range")?.substringAfter('-')?.toLongOrNull()?.plus(1) ?: 0L)
                else -> Resume.Expired
            }
        } catch (e: IOException) {
            Resume.Expired
        } finally {
            conn.disconnect()
        }
    }

    private fun startSession(token: String, name: String, parent: String, size: Long, mime: String): String {
        val metadata = JSONObject().put("name", name).put("parents", JSONArray().put(parent)).toString().toByteArray()
        val conn = (URL("${GoogleAccount.UPLOAD}/files?uploadType=resumable&fields=id").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("X-Upload-Content-Type", mime)
            setRequestProperty("X-Upload-Content-Length", size.toString())
            setFixedLengthStreamingMode(metadata.size)
        }
        try {
            conn.outputStream.use { it.write(metadata) }
            val code = conn.responseCode
            if (code == 401) throw GoogleAccount.Unauthorized()
            if (code !in 200..299) throw IOException("Drive $code")
            return conn.getHeaderField("Location") ?: throw IOException("No upload session")
        } finally {
            conn.disconnect()
        }
    }

    /**
     * The cover as "cover.jpg" beside the audio, or [small] with the other
     * covers under the book's own name; the old one goes. Returns its id, or
     * blank.
     */
    private suspend fun uploadCover(token: String, book: Book, folder: String, small: Boolean = false): String {
        val bytes = (if (small) withContext(Dispatchers.IO) { app.covers.smaller(book.coverPath, SMALL_COVER) } else app.covers.bytes(book.coverPath)) ?: return ""
        val id = runCatching {
            app.account.multipart(
                token,
                JSONObject().put("name", if (small) folderName(book) + ".jpg" else "cover.jpg").put("parents", JSONArray().put(folder)),
                bytes,
                "image/jpeg"
            )
        }.getOrNull() ?: return book.driveCover
        if (book.driveCover.isNotBlank() && book.driveCover != id) {
            runCatching { app.account.call("DELETE", "${GoogleAccount.API}/files/${book.driveCover}", token) }
        }
        prefs.edit().putString(coverKey(book.id), book.coverPath.orEmpty()).apply()
        return id
    }

    // --------------------------------------------------------------- covers

    /**
     * During a sync: a cover changed here (a match, a photo) goes up to
     * Drive, and a book from Drive whose cover changed elsewhere gets the
     * new one. A book that isn't in Drive sends a small cover too (1.5), so
     * a TV can show what's waiting on the phone; [COVERS_AT_ONCE] of them a
     * sync, so a big library's first one isn't held up by them.
     */
    suspend fun refreshCovers(token: String) {
        app.library.books.value.filter { !it.inDrive && !it.fromDrive && it.coverPath != null && prefs.getString(coverKey(it.id), null) != it.coverPath }
            .take(COVERS_AT_ONCE)
            .forEach { book ->
                val id = runCatching { uploadCover(token, book, folder(token, "Covers"), small = true) }.getOrNull().orEmpty()
                if (id.isNotBlank() && id != book.driveCover) app.library.get(book.id)?.let { app.library.update(it.copy(driveCover = id)) }
            }
        app.library.books.value.filter { it.inDrive }.forEach { book ->
            if (!book.fromDrive) {
                val sent = prefs.getString(coverKey(book.id), null)
                if (book.coverPath != null && sent != book.coverPath) {
                    val id = uploadCover(token, book, book.driveFolder)
                    if (id.isNotBlank() && id != book.driveCover) {
                        app.library.get(book.id)?.let { app.library.update(it.copy(driveCover = id)) }
                    }
                }
            } else if (book.driveCover.isNotBlank() && prefs.getString(coverKey(book.id), null) != book.driveCover) {
                fetchCover(token, book)
            }
        }
    }

    /** A book from Drive's cover, into the cover store. */
    suspend fun fetchCover(token: String, book: Book) {
        if (book.driveCover.isBlank()) return
        val bytes = runCatching { app.account.fetch("${GoogleAccount.API}/files/${book.driveCover}?alt=media", token) }.getOrNull() ?: return
        val path = withContext(Dispatchers.IO) { app.covers.save(book.id, bytes) } ?: return
        prefs.edit().putString(coverKey(book.id), book.driveCover).apply()
        app.library.get(book.id)?.let { app.library.update(it.copy(coverPath = path)) }
    }

    /**
     * The small cover of a book that's only on the phone ([SavedBook.driveCover]),
     * for a TV to show it by. Fetched once and kept; null offline, or if it
     * has none.
     */
    suspend fun waitingCover(id: String): String? = withContext(Dispatchers.IO) {
        if (id.isBlank()) return@withContext null
        val file = java.io.File(java.io.File(app.filesDir, "waiting-covers").apply { mkdirs() }, "$id.jpg")
        if (file.length() > 0) return@withContext file.path
        val bytes = runCatching { app.account.withToken { token -> app.account.fetch("${GoogleAccount.API}/files/$id?alt=media", token) } }.getOrNull()
            ?: return@withContext null
        val part = java.io.File(file.path + ".part")
        runCatching { part.writeBytes(bytes); part.renameTo(file) }
        file.path.takeIf { file.length() > 0 }
    }

    /** Lets go of the covers of books that aren't waiting any more. */
    fun tidyWaitingCovers(waiting: List<SavedBook>) {
        val wanted = waiting.mapTo(HashSet()) { it.driveCover + ".jpg" }
        java.io.File(app.filesDir, "waiting-covers").listFiles()?.forEach { if (it.name !in wanted) it.delete() }
    }

    // --------------------------------------------------------------- delete

    /** Removes the book's folder from Drive (to the bin, where Drive keeps it 30 days). */
    suspend fun delete(book: Book): Boolean {
        if (!book.inDrive) {
            // Only its small cover is there.
            if (book.driveCover.isNotBlank()) runCatching {
                app.account.withToken { token -> app.account.call("DELETE", "${GoogleAccount.API}/files/${book.driveCover}", token) }
            }
            return true
        }
        return runCatching {
            app.account.withToken { token ->
                app.account.call(
                    "PATCH", "${GoogleAccount.API}/files/${book.driveFolder}", token,
                    body = JSONObject().put("trashed", true).toString().toByteArray(),
                    contentType = "application/json; charset=UTF-8"
                )
            }
        }.isSuccess
    }

    // ------------------------------------------------------------- helpers

    private fun size(uri: Uri): Long =
        runCatching { app.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull()?.takeIf { it > 0 }
            ?: runCatching {
                app.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getLong(0) else null
                }
            }.getOrNull()
            ?: throw IOException("Can't read the file's size")

    private fun displayName(uri: Uri): String? = runCatching {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun mimeOf(uri: Uri): String = app.contentResolver.getType(uri) ?: "audio/mp4"

    private fun folderName(book: Book): String =
        listOf(book.title, book.author.takeIf { it.isNotBlank() && it != "Unknown author" })
            .filterNotNull()
            .joinToString(" - ")
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .take(120)

    private fun folderKey(id: String) = "folder:$id"
    private fun fileKey(id: String, index: Int) = "file:$id#$index"
    private fun sessionKey(key: String) = "session:$key"
    private fun coverKey(id: String) = "cover:$id"

    private companion object {
        const val UPLOAD_WORK = "drive-upload"
        const val FOLDER = "application/vnd.google-apps.folder"
        const val KEY_ROOT = "root"
        const val KEY_FOLDER = "in:"
        /** A cover sent for a book that isn't in Drive, in pixels a side: enough for a TV's shelf. */
        const val SMALL_COVER = 640
        const val COVERS_AT_ONCE = 40
        /** A multiple of 256KB, as Drive asks. */
        const val CHUNK = 8 * 1024 * 1024
    }
}
