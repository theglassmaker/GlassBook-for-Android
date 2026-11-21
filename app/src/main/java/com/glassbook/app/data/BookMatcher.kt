package com.glassbook.app.data

import com.glassbook.app.GlassBookApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Normalizer
import kotlin.math.abs

/**
 * Details from Audible's catalog, for a book: the title, author, narrator,
 * series, description, genre, cover, and chapters where the file has none.
 *
 * Two ways in. Match online (the sheet) applies the match you pick. And, from
 * 1.2, a book that's just been added is matched by itself ([enqueue]): the
 * catalog is searched with its title and author, and the top result is
 * applied if it's plainly the same book. If nothing is close enough it's left
 * as the file describes it, rather than given someone else's cover; Match
 * online is always there to pick by hand, and the cover can be set from
 * your photos.
 */
class BookMatcher(private val app: GlassBookApp) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val queue = Channel<String>(Channel.UNLIMITED)

    init {
        // One at a time, a moment apart, so a folder of fifty books doesn't
        // send fifty searches at once.
        scope.launch {
            for (id in queue) {
                runCatching { autoMatch(id) }
                delay(700)
            }
        }
    }

    /** Match a newly added book in the background, if Settings allows it. */
    fun enqueue(bookId: String) {
        if (app.settings.autoMatch.value) queue.trySend(bookId)
    }

    private suspend fun autoMatch(bookId: String) {
        val book = app.library.get(bookId) ?: return
        if (!book.asin.isNullOrBlank()) return
        val match = best(book) ?: return
        // It may have been matched by hand, or removed, while this searched.
        val now = app.library.get(bookId) ?: return
        if (!now.asin.isNullOrBlank()) return
        apply(now, match)
    }

    /**
     * Applies [match] to [book]: details from Audnexus where it has them,
     * the catalog's search result otherwise. The file's own chapters are kept
     * when it has them. Returns the updated book, already saved.
     */
    suspend fun apply(book: Book, match: Audnexus.Match): Book {
        val details = Audnexus.details(match.asin)
        val chapters = if (book.hasChapters) emptyList() else Audnexus.chapters(match.asin, book.durationMs)
        val art = (details?.coverUrl ?: match.coverUrl)?.let { Audnexus.downloadBytes(it) }
        val path = art?.let {
            withContext(Dispatchers.IO) {
                app.covers.delete(book.coverPath)
                app.covers.save(book.id, it)
            }
        } ?: book.coverPath
        val latest = app.library.get(book.id) ?: book
        val updated = latest.copy(
            title = details?.title ?: match.title,
            author = details?.author ?: match.author ?: latest.author,
            narrator = details?.narrator ?: match.narrator ?: latest.narrator,
            series = details?.series ?: latest.series,
            description = details?.description ?: latest.description,
            asin = match.asin,
            coverPath = path,
            genre = details?.genre ?: latest.genre,
            chapters = if (latest.hasChapters) latest.chapters else chapters.ifEmpty { latest.chapters }
        )
        app.library.update(updated)
        app.player.refreshMetadata(updated)
        return updated
    }

    /**
     * The catalog's best result for [book], or null when none is plainly the
     * same book: the titles have to share most of their words, the author
     * (when the file names one) has to share a name, and a length far off
     * the file's counts against it.
     */
    suspend fun best(book: Book): Audnexus.Match? {
        val title = cleanTitle(book.title)
        if (title.isBlank()) return null
        val author = book.author.takeIf { it.isNotBlank() && it != "Unknown author" }
        val results = buildList {
            addAll(runCatching { Audnexus.search(listOfNotNull(title, author).joinToString(" ")) }.getOrDefault(emptyList()))
            if (isEmpty() && author != null) addAll(runCatching { Audnexus.search(title) }.getOrDefault(emptyList()))
        }
        val wanted = words(title)
        val authorWords = author?.let { words(it) }.orEmpty()
        return results.take(6)
            .map { match ->
                val theirs = words(match.title) + words(match.subtitle.orEmpty())
                val titleScore = overlap(wanted, words(match.title)).coerceAtLeast(overlap(wanted, theirs))
                val authorScore = when {
                    authorWords.isEmpty() -> 0.5f
                    match.author.isNullOrBlank() -> 0.3f
                    else -> overlap(authorWords, words(match.author))
                }
                val lengthScore = run {
                    val minutes = match.runtimeMin ?: return@run 0f
                    if (book.durationMs <= 0L || minutes <= 0) return@run 0f
                    val ours = book.durationMs / 60_000f
                    val off = abs(ours - minutes) / maxOf(ours, minutes.toFloat())
                    when {
                        off < 0.06f -> 0.3f
                        off < 0.2f -> 0.1f
                        off > 0.45f -> -0.4f
                        else -> 0f
                    }
                }
                Triple(match, titleScore, titleScore + authorScore * 0.6f + lengthScore)
            }
            .filter { (_, titleScore, _) -> titleScore >= 0.6f }
            .filter { (match, _, _) ->
                authorWords.isEmpty() || match.author.isNullOrBlank() || overlap(authorWords, words(match.author)) > 0f
            }
            .maxByOrNull { it.third }
            ?.first
    }

    private companion object {
        val NOISE = setOf(
            "the", "a", "an", "unabridged", "abridged", "audiobook", "audio", "book",
            "edition", "mp3", "m4b", "part", "disc", "cd", "of", "and", "by"
        )

        /** "107_Days (Unabridged) [m4b]" → "107 Days". */
        fun cleanTitle(raw: String): String = raw
            .replace('_', ' ')
            .replace(Regex("""\[[^\]]*]|\([^)]*\)|\{[^}]*}"""), " ")
            .replace(Regex("""\s*[-–:]\s*(part|disc|cd)\s*\d+.*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+"""), " ")
            .trim()

        fun words(text: String): Set<String> =
            Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
                .replace(Regex("""\p{Mn}+"""), "")
                .split(Regex("""[^\p{L}\p{N}]+"""))
                .filter { it.isNotBlank() && it !in NOISE }
                .toSet()

        /** How much of [ours] the other has, 0 to 1: "107 Days" is all in "107 Days: A Memoir", but "Days" is only half of it. */
        fun overlap(ours: Set<String>, theirs: Set<String>): Float {
            if (ours.isEmpty() || theirs.isEmpty()) return 0f
            return ours.count { it in theirs }.toFloat() / ours.size
        }
    }
}
