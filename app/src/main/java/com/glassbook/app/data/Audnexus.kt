package com.glassbook.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Online metadata, the way Audiobookshelf does it:
 *   1. Audible's public catalog endpoint turns a title into candidate ASINs.
 *   2. audnex.us turns an ASIN into clean metadata — and, crucially, chapters.
 *
 * No key, no auth, no HTML scraping.
 */
object Audnexus {

    private const val AUDIBLE = "https://api.audible.com/1.0/catalog/products"
    private const val AUDNEX = "https://api.audnex.us"

    data class Match(
        val asin: String,
        val title: String,
        val subtitle: String?,
        val author: String?,
        val narrator: String?,
        val coverUrl: String?,
        val runtimeMin: Int?
    )

    data class Details(
        val asin: String,
        val title: String,
        val subtitle: String?,
        val author: String?,
        val narrator: String?,
        val description: String?,
        val series: String?,
        val genre: String?,
        val coverUrl: String?
    )

    /** Region matters — a book may only exist in one marketplace. */
    suspend fun search(query: String, region: String = "us"): List<Match> = withContext(Dispatchers.IO) {
        val tld = when (region) {
            "uk" -> "co.uk"; "de" -> "de"; "fr" -> "fr"; "jp" -> "co.jp"
            "ca" -> "ca"; "au" -> "com.au"; else -> "com"
        }
        val url = "https://api.audible.$tld/1.0/catalog/products" +
            "?keywords=${query.encode()}" +
            "&num_results=12&products_sort_by=Relevance" +
            "&response_groups=contributors,product_desc,media,product_attrs"

        val json = getJson(url) ?: return@withContext emptyList()
        val products = json.optJSONArray("products") ?: return@withContext emptyList()
        (0 until products.length()).mapNotNull { i ->
            val p = products.optJSONObject(i) ?: return@mapNotNull null
            val asin = p.optString("asin").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Match(
                asin = asin,
                title = p.optString("title").ifBlank { return@mapNotNull null },
                subtitle = p.optString("subtitle").nullIfBlank(),
                author = p.optJSONArray("authors").names(),
                narrator = p.optJSONArray("narrators").names(),
                coverUrl = p.optJSONObject("product_images")?.let { imgs ->
                    imgs.optString("500").nullIfBlank() ?: imgs.optString("315").nullIfBlank()
                },
                runtimeMin = p.optInt("runtime_length_min").takeIf { it > 0 }
            )
        }
    }

    suspend fun details(asin: String, region: String = "us"): Details? = withContext(Dispatchers.IO) {
        val json = getJson("$AUDNEX/books/$asin?region=$region") ?: return@withContext null
        Details(
            asin = asin,
            title = json.optString("title").ifBlank { return@withContext null },
            subtitle = json.optString("subtitle").nullIfBlank(),
            author = json.optJSONArray("authors").names(),
            narrator = json.optJSONArray("narrators").names(),
            description = (json.optString("summary").nullIfBlank()
                ?: json.optString("description").nullIfBlank())?.stripHtml(),
            series = json.optJSONObject("seriesPrimary")?.let { s ->
                val name = s.optString("name").nullIfBlank() ?: return@let null
                val pos = s.optString("position").nullIfBlank()
                if (pos != null) "$name, Book $pos" else name
            },
            genre = json.optJSONArray("genres")?.let { arr ->
                (0 until arr.length())
                    .mapNotNull { i -> arr.optJSONObject(i) }
                    .firstOrNull { it.optString("type") == "genre" }
                    ?.optString("name")?.nullIfBlank()
                    ?: arr.optJSONObject(0)?.optString("name")?.nullIfBlank()
            },
            coverUrl = json.optString("image").nullIfBlank()
        )
    }

    /**
     * Audnexus chapter offsets include Audible's brand intro, which a converted M4B
     * usually keeps. If the file is shorter than the reported runtime the intro was
     * stripped, so shift everything back by that amount.
     */
    suspend fun chapters(asin: String, fileDurationMs: Long, region: String = "us"): List<Chapter> =
        withContext(Dispatchers.IO) {
            val json = getJson("$AUDNEX/books/$asin/chapters?region=$region") ?: return@withContext emptyList()
            val arr = json.optJSONArray("chapters") ?: return@withContext emptyList()
            val runtime = json.optLong("runtimeLengthMs", 0L)
            val intro = json.optLong("brandIntroDurationMs", 0L)
            val shift = if (runtime > 0 && fileDurationMs > 0 && runtime - fileDurationMs > 1000) intro else 0L

            (0 until arr.length()).mapNotNull { i ->
                val c = arr.optJSONObject(i) ?: return@mapNotNull null
                val start = (c.optLong("startOffsetMs") - shift).coerceAtLeast(0L)
                Chapter(
                    index = i,
                    title = c.optString("title").nullIfBlank() ?: "Chapter ${i + 1}",
                    startMs = start,
                    endMs = start + c.optLong("lengthMs")
                )
            }
        }

    suspend fun downloadBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", UA)
            }
            conn.use { BufferedInputStream(it.inputStream).readBytes() }
        }.getOrNull()
    }

    // ---- plumbing -------------------------------------------------------------

    private const val UA = "GlassBook/1.4 (Android)"

    private fun getJson(url: String): JSONObject? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
        }
        conn.use {
            if (it.responseCode !in 200..299) return null
            JSONObject(it.inputStream.bufferedReader().readText())
        }
    }.getOrNull()

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T =
        try { block(this) } finally { disconnect() }

    private fun JSONArray?.names(): String? {
        if (this == null) return null
        val list = (0 until length()).mapNotNull { optJSONObject(it)?.optString("name")?.nullIfBlank() }
        return list.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    private fun String.encode(): String = URLEncoder.encode(this, "UTF-8")
    private fun String.nullIfBlank(): String? = trim().takeIf { it.isNotEmpty() }
    // Paragraphs kept as line breaks (1.4), for the description's own paragraphs.
    private fun String.stripHtml(): String =
        replace(Regex("<br\\s*/?>|</p>|</li>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<li[^>]*>", RegexOption.IGNORE_CASE), "• ")
            .replace(Regex("<[^>]*>"), "")
            .replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"")
            .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
}
