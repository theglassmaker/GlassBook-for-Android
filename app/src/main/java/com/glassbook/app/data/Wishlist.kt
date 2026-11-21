package com.glassbook.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Want to Listen: store books you've marked to get later, newest first. And
 * the other side of the same choice, the books you said you're not interested
 * in, which Discover leaves out from then on.
 *
 * Kept on the phone in SharedPreferences. The list is JSON with everything a
 * tile and a store page need to draw straight away (cover, rating, length,
 * sample), so it shows offline and without a lookup; the hidden books are
 * just their keys.
 */
class Wishlist(context: Context) {

    private val prefs = context.getSharedPreferences("glassbook.wishlist", Context.MODE_PRIVATE)
    private val _books = MutableStateFlow(read())
    val books: StateFlow<List<CatalogBook>> = _books.asStateFlow()

    private val _hidden = MutableStateFlow(prefs.getStringSet(HIDDEN, emptySet()).orEmpty().toSet())
    /** Books marked Not interested, by [CatalogBook.key]. */
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    /** Not interested: off Discover for good, and off Want to Listen if it was there. */
    fun hide(book: CatalogBook) {
        val next = _hidden.value + book.key
        _hidden.value = next
        prefs.edit().putStringSet(HIDDEN, next).apply()
        if (contains(book)) toggle(book)
    }

    /** Settings > Hidden from Discover > Show again. */
    fun unhideAll() {
        _hidden.value = emptySet()
        prefs.edit().remove(HIDDEN).apply()
    }

    fun contains(book: CatalogBook): Boolean = _books.value.any { it.key == book.key }

    /** Adds it if it isn't there, removes it if it is. True when it was added. */
    fun toggle(book: CatalogBook): Boolean {
        val current = _books.value
        val added = current.none { it.key == book.key }
        val next = if (added) listOf(book) + current else current.filterNot { it.key == book.key }
        _books.value = next
        write(next)
        return added
    }

    /** For a backup (1.0): the list, and the books marked Not interested. */
    fun toJson(): JSONObject = JSONObject().apply {
        put("books", JSONArray().apply { _books.value.forEach { put(it.toJson()) } })
        put("hidden", JSONArray(_hidden.value.toList()))
    }

    /** From a backup: its books added after any already here, its hidden ones added to these. */
    fun merge(o: JSONObject?) {
        if (o == null) return
        val arr = o.optJSONArray("books")
        if (arr != null) {
            val have = _books.value.map { it.key }.toHashSet()
            val more = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.toBook() }.filter { have.add(it.key) }
            if (more.isNotEmpty()) {
                val next = _books.value + more
                _books.value = next
                write(next)
            }
        }
        val hid = o.optJSONArray("hidden")
        if (hid != null) {
            val next = _hidden.value + (0 until hid.length()).map { hid.optString(it) }.filter { it.isNotBlank() }
            if (next != _hidden.value) {
                _hidden.value = next
                prefs.edit().putStringSet(HIDDEN, next).apply()
            }
        }
    }

    private fun read(): List<CatalogBook> = runCatching {
        val array = JSONArray(prefs.getString(KEY, null) ?: return emptyList())
        (0 until array.length()).mapNotNull { array.optJSONObject(it)?.toBook() }
    }.getOrDefault(emptyList())

    private fun write(books: List<CatalogBook>) {
        val array = JSONArray()
        books.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private fun CatalogBook.toJson(): JSONObject = JSONObject().apply {
        asin?.let { put("asin", it) }
        put("title", title)
        subtitle?.let { put("subtitle", it) }
        put("authors", JSONArray(authors))
        put("narrators", JSONArray(narrators))
        coverUrl?.let { put("cover", it) }
        put("runtime", runtimeMin)
        put("rating", rating.toDouble())
        put("ratings", ratingCount)
        sampleUrl?.let { put("sample", it) }
        series?.let { put("series", it) }
        releaseYear?.let { put("year", it) }
        put("readers", readers)
    }

    private fun JSONObject.toBook(): CatalogBook? {
        val title = optString("title").ifBlank { return null }
        fun strings(name: String): List<String> = optJSONArray(name)?.let { a ->
            (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } }
        }.orEmpty()
        fun text(name: String): String? = optString(name).takeIf { it.isNotBlank() }
        return CatalogBook(
            asin = text("asin"),
            title = title,
            subtitle = text("subtitle"),
            authors = strings("authors"),
            narrators = strings("narrators"),
            coverUrl = text("cover"),
            runtimeMin = optInt("runtime", 0),
            rating = optDouble("rating", 0.0).toFloat(),
            ratingCount = optInt("ratings", 0),
            sampleUrl = text("sample"),
            series = text("series"),
            releaseYear = optInt("year", 0).takeIf { it > 0 },
            readers = optInt("readers", 0)
        )
    }

    private companion object {
        const val KEY = "books"
        const val HIDDEN = "hidden"
    }
}
