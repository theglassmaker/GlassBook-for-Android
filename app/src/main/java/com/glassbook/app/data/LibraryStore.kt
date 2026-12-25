package com.glassbook.app.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The library index: one JSON array in SharedPreferences.
 *
 * Read off the main thread. It used to be read in the constructor, which runs
 * in Application.onCreate, so every launch parsed the whole index before the
 * first frame. Now [books] starts empty, [loaded] flips once the read is in,
 * and anything that needs the real list (restoring the last book, the car's
 * browse tree) waits on [awaitLoaded] instead of seeing an empty library.
 *
 * Writes before the read has finished are ignored rather than allowed to
 * replace the index with a list of one. Nothing can write that early in
 * practice: the library shows placeholders until it's loaded.
 */
class LibraryStore(context: Context) {

    private val prefs = context.getSharedPreferences("glassbook.library", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _books = MutableStateFlow<List<Book>>(emptyList())
    val books: StateFlow<List<Book>> = _books.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch {
            val read = withContext(Dispatchers.IO) { _waiting.value = pending(); read() }
            _books.value = read
            _loaded.value = true
        }
    }

    suspend fun awaitLoaded() {
        loaded.first { it }
    }

    fun add(book: Book) {
        if (!_loaded.value) return
        if (_books.value.any { it.uri == book.uri }) return
        // A book from a restored backup that wasn't on this phone yet picks
        // up its place, bookmarks and collection as it arrives.
        val saved = pending().firstOrNull { it.matches(book) }
        val added = if (saved != null) {
            savePending(pending() - saved)
            saved.applyTo(book)
        } else book
        _books.value = _books.value + added
        write()
    }

    /**
     * A backup's books (1.0, Settings > Backup): each one in the library takes
     * the backup's place if it was listened to more recently there, gains its
     * bookmarks and its collection. The rest wait in [pending] for their
     * files to be added. Returns how many are waiting.
     */
    fun restore(saved: List<SavedBook>): Int {
        if (!_loaded.value) return 0
        val waiting = ArrayList<SavedBook>()
        var books = _books.value
        saved.forEach { record ->
            val i = books.indexOfFirst { record.matches(it) }
            if (i < 0) waiting += record
            else books = books.toMutableList().also { it[i] = record.applyTo(it[i]) }
        }
        _books.value = books
        write()
        val before = pending()
        savePending(before.filterNot { old -> waiting.any { it.key == old.key } } + waiting)
        return waiting.size
    }

    private val _waiting = MutableStateFlow<List<SavedBook>>(emptyList())
    /** [pending], as it changes: a TV shows what's only on the phone (1.5). */
    val waiting: StateFlow<List<SavedBook>> = _waiting.asStateFlow()

    /** Backed-up books not on this phone yet. */
    fun pending(): List<SavedBook> = runCatching {
        val array = JSONArray(prefs.getString(PENDING, null) ?: return emptyList())
        (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(SavedBook::fromJson) }
    }.getOrDefault(emptyList())

    private fun savePending(list: List<SavedBook>) {
        _waiting.value = list
        if (list.isEmpty()) prefs.edit().remove(PENDING).apply()
        else prefs.edit().putString(PENDING, JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()).apply()
    }

    fun update(book: Book, persist: Boolean = true) {
        if (!_loaded.value) return
        _books.value = _books.value.map { if (it.id == book.id) book else it }
        if (persist) write()
    }

    /** Told about removals and deleted bookmarks, so a sync carries them to other phones (1.3). */
    var onRemoved: ((Book) -> Unit)? = null
    var onBookmarkRemoved: ((String) -> Unit)? = null

    fun remove(id: String) {
        if (!_loaded.value) return
        val gone = get(id)
        _books.value = _books.value.filterNot { it.id == id }
        write()
        gone?.let { onRemoved?.invoke(it) }
    }

    /** Several changes at once, from a sync (1.3): one list, one write. */
    fun replaceAll(books: List<Book>) {
        if (!_loaded.value) return
        _books.value = books
        write()
    }

    /** Backed-up or synced books not on this phone yet, replaced whole (1.3). */
    fun setPending(list: List<SavedBook>) = savePending(list)

    fun get(id: String): Book? = _books.value.firstOrNull { it.id == id }

    /**
     * The place in a book. [persist] false keeps it in memory only, so what's
     * on screen follows it without rewriting the library file: the service
     * writes once a minute while a book plays on, and always on a pause, a
     * seek, the end, or the app going (1.4).
     */
    fun savePosition(id: String, positionMs: Long, persist: Boolean = true) {
        val current = get(id) ?: return
        if (current.positionMs == positionMs) return
        update(current.copy(positionMs = positionMs), persist = persist)
    }

    /** Stamped whenever a book starts playing, from the app or the car. */
    fun markPlayed(id: String) {
        val current = get(id) ?: return
        update(current.copy(lastPlayedAt = System.currentTimeMillis()))
    }

    /** Off Continue listening (and the car's list) until it plays again. */
    fun shelve(id: String) {
        val current = get(id) ?: return
        update(current.copy(shelvedAt = System.currentTimeMillis()))
    }

    /** Listened to the end: its place goes to the end, so it leaves Continue listening and History counts it finished. */
    fun markFinished(id: String) {
        val current = get(id) ?: return
        if (current.durationMs <= 0L) return shelve(id)
        update(current.copy(positionMs = current.durationMs))
    }

    /** Back to the beginning, and back on Continue listening (1.4). */
    fun markUnfinished(id: String) {
        val current = get(id) ?: return
        update(current.copy(positionMs = 0L, shelvedAt = 0L, lastPlayedAt = System.currentTimeMillis()))
    }

    fun saveSpeed(id: String, speed: Float) {
        val current = get(id) ?: return
        update(current.copy(speed = speed))
    }

    /**
     * The player knows the real duration once it has prepared the file. Books
     * imported before the mvhd fix have 0 here, which breaks the scrubber, so
     * reconcile whenever the two disagree by more than a second.
     */
    fun reconcileDuration(id: String, playerDurationMs: Long) {
        if (playerDurationMs <= 0) return
        val current = get(id) ?: return
        if (kotlin.math.abs(current.durationMs - playerDurationMs) < 1000) return
        val chapters = if (current.chapters.isNotEmpty()) {
            current.chapters.mapIndexed { i, c ->
                if (i == current.chapters.lastIndex && c.endMs <= c.startMs) {
                    c.copy(endMs = playerDurationMs)
                } else c
            }
        } else current.chapters
        update(current.copy(durationMs = playerDurationMs, chapters = chapters))
    }

    fun addBookmark(id: String, bookmark: Bookmark) {
        val current = get(id) ?: return
        update(current.copy(bookmarks = (current.bookmarks + bookmark).sortedBy { it.positionMs }))
    }

    /** Puts a book in a collection, or takes it out of one (blank). */
    fun moveToCollection(id: String, name: String) {
        val current = get(id) ?: return
        if (current.collection == name) return
        update(current.copy(collection = name.trim()))
    }

    /** A collection renamed, or ungrouped (blank): every book in it goes along. */
    fun renameCollection(from: String, to: String) {
        if (!_loaded.value || from.isBlank()) return
        if (_books.value.none { it.collection == from }) return
        _books.value = _books.value.map { if (it.collection == from) it.copy(collection = to.trim()) else it }
        write()
    }

    /** A bookmark's own name (1.5). Blank keeps the one it had. */
    fun renameBookmark(id: String, bookmarkId: String, name: String) {
        val current = get(id) ?: return
        val label = name.trim()
        if (label.isEmpty()) return
        update(current.copy(bookmarks = current.bookmarks.map {
            if (it.id == bookmarkId && it.label != label) it.copy(label = label, editedAt = System.currentTimeMillis()) else it
        }))
    }

    fun removeBookmark(id: String, bookmarkId: String) {
        onBookmarkRemoved?.invoke(bookmarkId)
        val current = get(id) ?: return
        update(current.copy(bookmarks = current.bookmarks.filterNot { it.id == bookmarkId }))
    }

    private fun read(): List<Book> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                Book(
                    id = o.getString("id"),
                    uri = o.getString("uri"),
                    title = o.getString("title"),
                    author = o.getString("author"),
                    narrator = o.optString("narrator").blankToNull(),
                    series = o.optString("series").blankToNull(),
                    genre = o.optString("genre").blankToNull(),
                    description = o.optString("description").blankToNull(),
                    asin = o.optString("asin").blankToNull(),
                    coverPath = o.optString("coverPath").blankToNull(),
                    durationMs = o.optLong("durationMs"),
                    positionMs = o.optLong("positionMs"),
                    speed = o.optDouble("speed", 1.0).toFloat(),
                    chapters = o.optJSONArray("chapters").toChapters(),
                    bookmarks = o.optJSONArray("bookmarks").toBookmarks(),
                    sources = o.optJSONArray("sources").toSources(),
                    addedAt = o.optLong("addedAt"),
                    lastPlayedAt = o.optLong("lastPlayedAt"),
                    shelvedAt = o.optLong("shelvedAt"),
                    collection = o.optString("collection"),
                    driveFolder = o.optString("driveFolder"),
                    driveFiles = o.optJSONArray("driveFiles")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                    driveCover = o.optString("driveCover")
                )
            }
        }.getOrDefault(emptyList())
    }

    /*
     * The index is written on a background thread, newest list wins. While a
     * book plays, its place is saved every five seconds, and building the
     * whole library's JSON (every chapter of every book) on the main thread
     * each time cost a frame or two: a stutter every five seconds in whatever
     * was moving. The list is immutable, so the snapshot is safe to read
     * there; a write that's overtaken by a newer one before it starts is
     * skipped.
     */
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "glassbook-library").apply { priority = Thread.NORM_PRIORITY - 1 }
    }
    private val latest = java.util.concurrent.atomic.AtomicReference<List<Book>?>(null)

    private fun write() {
        latest.set(_books.value)
        writer.execute {
            val snapshot = latest.getAndSet(null) ?: return@execute
            runCatching { persist(snapshot) }
        }
    }

    private fun persist(books: List<Book>) {
        val array = JSONArray()
        books.forEach { b ->
            array.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("uri", b.uri)
                    put("title", b.title)
                    put("author", b.author)
                    put("narrator", b.narrator ?: "")
                    put("series", b.series ?: "")
                    put("genre", b.genre ?: "")
                    put("description", b.description ?: "")
                    put("asin", b.asin ?: "")
                    put("coverPath", b.coverPath ?: "")
                    put("durationMs", b.durationMs)
                    put("positionMs", b.positionMs)
                    put("speed", b.speed.toDouble())
                    put("addedAt", b.addedAt)
                    put("lastPlayedAt", b.lastPlayedAt)
                    if (b.shelvedAt > 0L) put("shelvedAt", b.shelvedAt)
                    if (b.collection.isNotBlank()) put("collection", b.collection)
                    if (b.driveFolder.isNotBlank()) {
                        put("driveFolder", b.driveFolder)
                        put("driveFiles", JSONArray(b.driveFiles))
                    }
                    if (b.driveCover.isNotBlank()) put("driveCover", b.driveCover)
                    put("sources", JSONArray().also { arr ->
                        b.sources.forEach { src ->
                            arr.put(JSONObject().apply {
                                put("uri", src.uri)
                                put("durationMs", src.durationMs)
                                put("label", src.label)
                            })
                        }
                    })
                    put("bookmarks", JSONArray().also { arr ->
                        b.bookmarks.forEach { m ->
                            arr.put(JSONObject().apply {
                                put("id", m.id)
                                put("positionMs", m.positionMs)
                                put("label", m.label)
                                put("createdAt", m.createdAt)
                                if (m.editedAt > 0L) put("editedAt", m.editedAt)
                            })
                        }
                    })
                    put("chapters", JSONArray().also { arr ->
                        b.chapters.forEach { c ->
                            arr.put(JSONObject().apply {
                                put("index", c.index)
                                put("title", c.title)
                                put("startMs", c.startMs)
                                put("endMs", c.endMs)
                            })
                        }
                    })
                }
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private fun JSONArray?.toChapters(): List<Chapter> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            val o = optJSONObject(i) ?: return@mapNotNull null
            Chapter(o.optInt("index", i), o.optString("title"), o.optLong("startMs"), o.optLong("endMs"))
        }
    }

    private fun JSONArray?.toSources(): List<BookSource> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            val o = optJSONObject(i) ?: return@mapNotNull null
            BookSource(o.optString("uri"), o.optLong("durationMs"), o.optString("label"))
        }
    }

    private fun JSONArray?.toBookmarks(): List<Bookmark> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            val o = optJSONObject(i) ?: return@mapNotNull null
            Bookmark(
                id = o.optString("id"),
                positionMs = o.optLong("positionMs"),
                label = o.optString("label"),
                createdAt = o.optLong("createdAt"),
                editedAt = o.optLong("editedAt")
            )
        }
    }

    private fun String?.blankToNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

    private companion object {
        const val KEY = "books"
        const val PENDING = "pending_restore"
    }
}
