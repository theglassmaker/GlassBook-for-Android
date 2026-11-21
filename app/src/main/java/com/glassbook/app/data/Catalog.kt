package com.glassbook.app.data

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A book in a store's catalog: something you don't have, to look at and sample. */
@Immutable
data class CatalogBook(
    /** Audible's id. Open Library picks that haven't been looked up yet have none. */
    val asin: String?,
    val title: String,
    val subtitle: String? = null,
    val authors: List<String> = emptyList(),
    val narrators: List<String> = emptyList(),
    val coverUrl: String? = null,
    val runtimeMin: Int = 0,
    val rating: Float = 0f,
    val ratingCount: Int = 0,
    val sampleUrl: String? = null,
    val summary: String? = null,
    /** "Name, Book 2". */
    val series: String? = null,
    val seriesAsin: String? = null,
    val releaseYear: Int? = null,
    val categoryId: String? = null,
    val categoryName: String? = null,
    /** Readers who have it on Open Library's shelves, for picks from there. */
    val readers: Int = 0
) {
    val author: String get() = authors.firstOrNull().orEmpty()

    /** A key that's the same for the same book from any source. */
    val key: String get() = asin ?: "ol:${normalizedTitle(title)}:${normalizedTitle(author)}"

    val storeUrl: String? get() = asin?.let { "https://www.audible.com/pd/$it" }

    val goodreadsUrl: String
        get() = "https://www.goodreads.com/search?q=" + URLEncoder.encode("$title $author".trim(), "UTF-8")
}

@Immutable
data class CatalogGenre(val id: String, val name: String)

/** Lowercase letters and digits only, for matching a title across sources and against the library. */
fun normalizedTitle(text: String): String =
    text.lowercase().substringBefore(':').substringBefore('(').filter { it.isLetterOrDigit() }

/**
 * The store side of Discover and Search.
 *
 * Audible's public catalog, the same unauthenticated endpoints Match online
 * already uses: search, a book's details, "listeners also enjoyed"
 * (`/sims`), an author's books, best sellers, and genres. Each product comes
 * with a sample, a short MP3 the app can play.
 *
 * Open Library's trending list stands in for "what other readers are
 * reading": Goodreads closed its public API in 2020, and Open Library is the
 * open reading-log site that still publishes what its readers are shelving.
 *
 * Everything is cached in memory for half an hour, so going back and forth
 * between tabs doesn't refetch or flash placeholders.
 */
object Catalog {

    private const val AUDIBLE = "https://api.audible.com/1.0/catalog"
    private const val UA = "GlassBook/1.3 (Android)"
    private const val TTL_MS = 30 * 60 * 1000L

    // Response groups differ by endpoint, and an unknown one is an error, so each call names its own.
    private const val LIST_GROUPS = "contributors,media,product_attrs,product_desc,rating,sample,series"
    private const val SIMS_GROUPS = "contributors,media,product_attrs,product_desc,rating,sample"
    private const val DETAIL_GROUPS = "contributors,media,product_attrs,product_desc,product_extended_attrs,rating,sample,series,category_ladders"

    private class Entry(val at: Long, val value: Any)
    private val cache = LinkedHashMap<String, Entry>()

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(key: String, load: suspend () -> T?): T? {
        synchronized(cache) {
            cache[key]?.let { if (System.currentTimeMillis() - it.at < TTL_MS) return it.value as T }
        }
        val value = load() ?: return null
        synchronized(cache) {
            cache[key] = Entry(System.currentTimeMillis(), value)
            if (cache.size > 120) cache.remove(cache.keys.first())
        }
        return value
    }

    /** Forget everything, for the refresh button. */
    fun clear() = synchronized(cache) { cache.clear() }

    // ------------------------------------------------------------------ Audible

    suspend fun search(query: String, limit: Int = 24): List<CatalogBook> =
        cached("search:$query:$limit") {
            products("$AUDIBLE/products?keywords=${query.encode()}&num_results=$limit&products_sort_by=Relevance&response_groups=$LIST_GROUPS&image_sizes=500")
        }.orEmpty()

    /** A search already made, from the cache only; null if it hasn't been. */
    fun cachedSearch(query: String, limit: Int = 24): List<CatalogBook>? {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        synchronized(cache) {
            val entry = cache["search:$q:$limit"] ?: return null
            @Suppress("UNCHECKED_CAST")
            return (entry.value as? List<CatalogBook>)?.takeIf { System.currentTimeMillis() - entry.at < TTL_MS }
        }
    }

    /** One book, with its category and series. */
    suspend fun product(asin: String): CatalogBook? = cached("product:$asin") {
        withContext(Dispatchers.IO) {
            getJson("$AUDIBLE/products/$asin?response_groups=$DETAIL_GROUPS&image_sizes=500")
                ?.optJSONObject("product")
                ?.let(::parseProduct)
        }
    }

    /**
     * Books like this one. [type] is one of Audible's similarity types:
     * RawSimilarities ("listeners also enjoyed"), InTheSameSeries,
     * ByTheSameAuthor, ByTheSameNarrator, NextInSameSeries.
     */
    suspend fun similar(asin: String, type: String = "RawSimilarities", limit: Int = 24): List<CatalogBook> =
        cached("sims:$asin:$type:$limit") {
            products("$AUDIBLE/products/$asin/sims?similarity_type=$type&num_results=$limit&response_groups=$SIMS_GROUPS&image_sizes=500")
        }.orEmpty()

    suspend fun byAuthor(author: String, limit: Int = 16): List<CatalogBook> =
        cached("author:$author:$limit") {
            products("$AUDIBLE/products?author=${author.encode()}&num_results=$limit&products_sort_by=BestSellers&response_groups=$LIST_GROUPS&image_sizes=500")
        }.orEmpty()

    /** The best sellers, overall or in one genre. */
    suspend fun bestSellers(categoryId: String? = null, limit: Int = 24): List<CatalogBook> =
        cached("best:${categoryId.orEmpty()}:$limit") {
            val category = categoryId?.let { "&category_id=$it" }.orEmpty()
            products("$AUDIBLE/products?products_sort_by=BestSellers&num_results=$limit$category&response_groups=$LIST_GROUPS&image_sizes=500")
        }.orEmpty()

    /** Audible's top-level genres. */
    suspend fun genres(): List<CatalogGenre> = cached("genres") {
        withContext(Dispatchers.IO) {
            val array = getJson("$AUDIBLE/categories?root=Genres")?.optJSONArray("categories") ?: return@withContext null
            (0 until array.length()).mapNotNull { i ->
                val c = array.optJSONObject(i) ?: return@mapNotNull null
                val id = c.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
                val name = c.optString("name").trim().ifBlank { return@mapNotNull null }
                CatalogGenre(id, name)
            }.takeIf { it.isNotEmpty() }
        }
    }.orEmpty()

    /**
     * The Audible edition of a book known by title and author: a book in your
     * library that was never matched, or a pick from Open Library. The first
     * result whose title agrees, so a search for one book doesn't land on a
     * summary of it or a different book by the same author.
     */
    suspend fun find(title: String, author: String): CatalogBook? {
        val wanted = normalizedTitle(title)
        if (wanted.isEmpty()) return null
        val results = search("$title $author".trim(), limit = 10)
        return results.firstOrNull { normalizedTitle(it.title) == wanted }
            ?: results.firstOrNull { val t = normalizedTitle(it.title); t.isNotEmpty() && (t.startsWith(wanted) || wanted.startsWith(t)) }
    }

    private suspend fun products(url: String): List<CatalogBook>? = withContext(Dispatchers.IO) {
        val json = getJson(url) ?: return@withContext null
        // /products answers with "products"; /sims with "similar_products".
        val array = json.optJSONArray("products") ?: json.optJSONArray("similar_products") ?: return@withContext null
        (0 until array.length())
            .mapNotNull { array.optJSONObject(it)?.let(::parseProduct) }
            .distinctBy { it.asin }
    }

    private fun parseProduct(p: JSONObject): CatalogBook? {
        val asin = p.optString("asin").trim().ifBlank { return null }
        val title = p.optString("title").trim().ifBlank { return null }
        // Podcasts and adult titles live in the same catalog; neither belongs here.
        if (p.optBoolean("is_adult_product", false)) return null
        val delivery = p.optString("content_delivery_type")
        if (delivery == "PodcastParent" || delivery == "PodcastEpisode" || p.optString("content_type") == "Podcast") return null

        val images = p.optJSONObject("product_images")
        val cover = images?.let { imgs ->
            imgs.optString("500").nullIfBlank()
                ?: imgs.keys().asSequence().mapNotNull { imgs.optString(it).nullIfBlank() }.firstOrNull()
        }
        val overall = p.optJSONObject("rating")?.optJSONObject("overall_distribution")
        val series = p.optJSONArray("series")?.optJSONObject(0)
        val ladder = p.optJSONArray("category_ladders")?.optJSONObject(0)?.optJSONArray("ladder")
        // The deepest rung is the most specific genre; the first is the broadest.
        val genre = ladder?.let { rungs ->
            (0 until rungs.length()).mapNotNull { rungs.optJSONObject(it) }.let { list ->
                list.getOrNull(1) ?: list.firstOrNull()
            }
        }

        return CatalogBook(
            asin = asin,
            title = title,
            subtitle = p.optString("subtitle").nullIfBlank(),
            authors = p.optJSONArray("authors").names(),
            narrators = p.optJSONArray("narrators").names(),
            coverUrl = cover,
            runtimeMin = p.optInt("runtime_length_min", 0),
            rating = overall?.optDouble("average_rating", 0.0)?.toFloat()?.takeIf { !it.isNaN() } ?: 0f,
            ratingCount = overall?.optInt("num_ratings", 0) ?: 0,
            sampleUrl = p.optString("sample_url").nullIfBlank(),
            summary = (p.optString("publisher_summary").nullIfBlank()
                ?: p.optString("merchandising_summary").nullIfBlank())?.stripHtml(),
            series = series?.let { s ->
                val name = s.optString("title").nullIfBlank() ?: return@let null
                val pos = s.optString("sequence").nullIfBlank()
                if (pos != null) "$name, Book $pos" else name
            },
            seriesAsin = series?.optString("asin")?.nullIfBlank(),
            releaseYear = p.optString("release_date").take(4).toIntOrNull(),
            categoryId = genre?.opt("id")?.toString()?.nullIfBlank()?.takeIf { it != "null" },
            categoryName = genre?.optString("name")?.nullIfBlank()
        )
    }

    // ------------------------------------------------------------------ Open Library

    /** What Open Library's readers are shelving this week. */
    suspend fun trending(limit: Int = 24): List<CatalogBook> = cached("trending:$limit") {
        withContext(Dispatchers.IO) {
            val works = getJson("https://openlibrary.org/trending/weekly.json?limit=$limit")
                ?.optJSONArray("works") ?: return@withContext null
            (0 until works.length()).mapNotNull { i ->
                val w = works.optJSONObject(i) ?: return@mapNotNull null
                val title = w.optString("title").nullIfBlank() ?: return@mapNotNull null
                val authors = w.optJSONArray("author_name")?.let { a ->
                    (0 until a.length()).mapNotNull { a.optString(it).nullIfBlank() }
                }.orEmpty()
                val coverId = w.optLong("cover_i", 0L)
                CatalogBook(
                    asin = null,
                    title = title,
                    authors = authors,
                    coverUrl = if (coverId > 0) "https://covers.openlibrary.org/b/id/$coverId-L.jpg" else null,
                    releaseYear = w.optInt("first_publish_year", 0).takeIf { it > 0 },
                    readers = w.optInt("already_read_count", 0) + w.optInt("currently_reading_count", 0) +
                        w.optInt("want_to_read_count", 0)
                )
            }.filter { it.coverUrl != null }.takeIf { it.isNotEmpty() }
        }
    }.orEmpty()

    // ------------------------------------------------------------------ plumbing

    private fun getJson(url: String): JSONObject? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            JSONObject(conn.inputStream.bufferedReader().readText())
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun JSONArray?.names(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optJSONObject(it)?.optString("name")?.nullIfBlank() }
    }

    private fun String.encode(): String = URLEncoder.encode(this, "UTF-8")
    private fun String.nullIfBlank(): String? = trim().takeIf { it.isNotEmpty() }
    private fun String.stripHtml(): String =
        replace(Regex("<br\\s*/?>|</p>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]*>"), "")
            .replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"")
            .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
}
