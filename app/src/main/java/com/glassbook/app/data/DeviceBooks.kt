package com.glassbook.app.data

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.glassbook.app.GlassBookApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * The audiobooks on a TV itself, or on a USB drive in it (1.5).
 *
 * A TV has no way to pick a folder: most don't have Android's file picker at
 * all. So they're found the way a music app finds its songs, in the list
 * Android keeps of the audio on every drive it has, once you've allowed it
 * (Settings > Library > Books on This TV). Songs are in that list too, so only
 * what's plainly a book is taken: an .m4b, anything in a folder of audiobooks,
 * and anything half an hour long or more. Android 10 and older don't know an
 * .m4b for audio, and it isn't in that list; they do have it in the one of
 * every file ([unlisted]).
 *
 * Read again each time the app comes up, so a drive that has just been
 * plugged in is there. A book whose file has moved (the same drive in another
 * port) is found again by its name and length, and keeps your place.
 */
class DeviceBooks(private val app: GlassBookApp) {

    sealed interface State {
        data object Idle : State
        /** [done] of [of] books being added; 0 of 0 while it's still looking. */
        data class Looking(val done: Int = 0, val of: Int = 0) : State
        /** How many it added the last time it looked. */
        data class Looked(val added: Int) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()
    private val looking = Mutex()

    /** What has to be allowed first, by the version of Android. */
    val permission: String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun allowed(): Boolean = ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED

    /** Whether [book]'s file is on this device, rather than in Drive. */
    fun has(book: Book): Boolean = book.uri.startsWith(MEDIA)

    /** Whether its first file can be opened: false with its drive unplugged. */
    suspend fun reachable(book: Book): Boolean = withContext(Dispatchers.IO) {
        if (!has(book)) return@withContext true
        runCatching { app.contentResolver.openAssetFileDescriptor(Uri.parse(book.playbackSources().first().uri), "r")?.use { true } }.getOrNull() == true
    }

    /** One audio file, as Android has it. */
    private data class Found(val uri: Uri, val name: String, val folder: String, val album: String, val durationMs: Long, val book: Boolean)

    /** Looks for books that aren't in the library, and adds them. Returns how many. */
    suspend fun look(): Int {
        if (!allowed() || !looking.tryLock()) return 0
        var added = 0
        try {
            _state.value = State.Looking()
            app.library.awaitLoaded()
            val groups = withContext(Dispatchers.IO) { group(files()) }
            // By number, which a file keeps whichever of Android's lists it's taken from (see [unlisted]).
            val known = app.library.books.value.flatMap { b -> b.playbackSources().map { it.uri } }
                .filter { it.startsWith(MEDIA) }.mapTo(HashSet()) { it.substringAfterLast('/') }
            val fresh = groups.filter { g -> g.none { it.uri.lastPathSegment in known } }
            fresh.forEachIndexed { i, files ->
                _state.value = State.Looking(i, fresh.size)
                val read = withContext(Dispatchers.IO) { runCatching { read(files) }.getOrNull() } ?: return@forEachIndexed
                if (add(read)) added++
            }
        } finally {
            _state.value = State.Looked(added)
            looking.unlock()
        }
        return added
    }

    /** Every audio file that's a book or part of one. */
    private fun files(): List<Found> {
        val all = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val ten = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        @Suppress("DEPRECATION")
        val columns = listOfNotNull(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.ALBUM, "duration", if (ten) "is_audiobook" else null
        ).toTypedArray()
        val out = ArrayList<Found>()
        runCatching {
            app.contentResolver.query(all, columns, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    val folder = c.getString(2).orEmpty().substringBeforeLast('/', "")
                    val length = c.getLong(4)
                    val shelf = onShelf(folder)
                    val isBook = name.endsWith(".m4b", true) || (ten && c.getInt(5) != 0) || shelf || length >= HALF_AN_HOUR
                    if (isBook) out += Found(ContentUris.withAppendedId(all, c.getLong(0)), name, folder, c.getString(3).orEmpty(), length, shelf)
                }
            }
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
            val listed = out.mapTo(HashSet()) { it.folder + "/" + it.name }
            out += unlisted().filter { it.folder + "/" + it.name !in listed }
        }
        return out
    }

    /**
     * What an older Android has only in its list of every file: an .m4b, and
     * an .opus in a folder of audiobooks. (On Android 10 the manifest's
     * requestLegacyExternalStorage is what lets it be seen and read.)
     */
    @Suppress("DEPRECATION")
    private fun unlisted(): List<Found> {
        val all = MediaStore.Files.getContentUri("external")
        val out = ArrayList<Found>()
        runCatching {
            app.contentResolver.query(
                all, arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DATA),
                "_data LIKE ? OR _data LIKE ?", arrayOf("%.m4b", "%.opus"), null
            )?.use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(1) ?: continue
                    val folder = path.substringBeforeLast('/', "")
                    val shelf = onShelf(folder)
                    if (path.endsWith(".m4b", true) || shelf) {
                        out += Found(ContentUris.withAppendedId(all, c.getLong(0)), path.substringAfterLast('/'), folder, "", 0L, shelf)
                    }
                }
            }
        }
        return out
    }

    /** Whether [folder] is, or is in, one people keep their audiobooks in. */
    private fun onShelf(folder: String): Boolean =
        folder.contains("audiobook", ignoreCase = true) || folder.contains("audio book", ignoreCase = true)

    /** Files that are one book together: a folder of numbered parts. An .m4b is a book by itself. */
    private fun group(files: List<Found>): List<List<Found>> = files.groupBy { it.folder }.values.flatMap { inFolder ->
        val (whole, parts) = inFolder.partition { it.name.endsWith(".m4b", true) }
        val together = parts.size > 1 && (parts.all { it.book } || parts.map { it.album }.distinct().size == 1)
        // The folder everyone's audiobooks are loose in isn't one book.
        val shelfItself = inFolder.first().folder.substringAfterLast('/').let { it.contains("audiobook", true) || it.equals("download", true) || it.equals("music", true) }
        val apart = !together || (shelfItself && parts.map { it.album }.distinct().size > 1)
        whole.map { listOf(it) } + if (apart) parts.map { listOf(it) } else listOf(parts.sortedWith(compareBy(NaturalOrder) { it.name }))
    }

    private suspend fun read(files: List<Found>): MetadataReader.Imported? {
        val folder = files.first().folder.substringAfterLast('/')
        val read = if (files.size == 1) Importer.importOne(app, files[0].uri) else Importer.importAsOneBook(app, files.map { it.uri }, folder) ?: return null
        // With no title inside it a file goes by its name, which here is only a number.
        val number = files.first().uri.lastPathSegment
        val named = if (read.book.title == number) read.book.copy(title = files.first().name.substringBeforeLast('.').replace('_', ' ')) else read.book
        return MetadataReader.Imported(named, read.cover)
    }

    /** Into the library, or onto the book it already was: the same one from a file that has moved. */
    private suspend fun add(read: MetadataReader.Imported): Boolean {
        val same = app.library.books.value.firstOrNull { has(it) && SavedBook.sharedName(it) == SavedBook.sharedName(read.book) && !reachable(it) }
        if (same != null) {
            app.library.update(same.copy(uri = read.book.uri, sources = read.book.sources))
            return false
        }
        val cover = read.cover?.let { app.covers.save(read.book.id, it) }
        val book = read.book.copy(coverPath = cover)
        app.library.add(book)
        app.matcher.enqueue(book.id)
        return true
    }

    companion object {
        /** Every address in Android's list starts this way. */
        const val MEDIA = "content://media/"
        private const val HALF_AN_HOUR = 30 * 60_000L
    }
}
