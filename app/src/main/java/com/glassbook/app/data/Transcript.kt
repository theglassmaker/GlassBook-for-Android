package com.glassbook.app.data

import java.io.File
import java.util.Locale

/** One line of a transcript as stored: about a sentence, with its words' times where they're known. */
data class TranscriptCue(
    /** In the whole book's time, not the chapter's. */
    val startMs: Long,
    val text: String,
    /** When the line ends, or -1 where it isn't known (the next line's start stands in). */
    val endMs: Long = -1L,
    /** Who's talking, where the source says (Deepgram tells voices apart). */
    val speaker: String = "",
    /** When each word is said, where the source says; empty otherwise, and TranscriptFlow works them out. */
    val words: List<TranscriptWord> = emptyList()
)

/** One word and when it's said. [endMs] is -1 where only the start is known. */
data class TranscriptWord(val startMs: Long, val endMs: Long, val text: String)

/** Who made a transcript. */
enum class TranscriptSource(val tag: String) {
    GROQ("groq"),
    DEEPGRAM("deepgram"),
    ON_DEVICE("on-device");

    companion object {
        fun of(tag: String): TranscriptSource? = entries.firstOrNull { it.tag == tag.trim().lowercase(Locale.ROOT) }
    }
}

/**
 * One stretch of a book's transcript (1.4): a chapter, or for a book without
 * chapters a part of it. Times are the book's own, so a stretch stays right
 * when the book's chapters are matched or changed afterwards; [fromMs] and
 * [toMs] say which stretch of the audio it covers.
 */
data class Transcript(
    val cues: List<TranscriptCue>,
    val source: TranscriptSource,
    val fromMs: Long,
    val toMs: Long,
    val model: String = "",
    val language: String = "",
    val createdAt: Long = 0L
)

/**
 * GlassBook's transcript file (1.4): plain WebVTT, so anything can read it,
 * with a NOTE block at the top saying where it came from and which stretch
 * of the book it covers. One file per chapter; never shared with anyone, it
 * goes only to the listener's own Drive.
 *
 *     WEBVTT
 *
 *     NOTE
 *     GlassBook
 *     source: groq
 *     model: whisper-large-v3-turbo
 *     language: en
 *     created: 1764900000000
 *     range: 0 1843000
 *
 *     00:00:00.000 --> 00:00:04.200
 *     Chapter <00:00:00.620>one.
 *
 * The times inside a line are when each word is said, where that's known.
 */
object TranscriptFile {

    fun write(transcript: Transcript): String {
        val out = StringBuilder()
        out.append("WEBVTT\n\nNOTE\nGlassBook\n")
        out.append("source: ").append(transcript.source.tag).append('\n')
        if (transcript.model.isNotBlank()) out.append("model: ").append(clean(transcript.model)).append('\n')
        if (transcript.language.isNotBlank()) out.append("language: ").append(clean(transcript.language)).append('\n')
        if (transcript.createdAt > 0) out.append("created: ").append(transcript.createdAt).append('\n')
        out.append("range: ").append(transcript.fromMs).append(' ').append(transcript.toMs).append('\n')
        val cues = transcript.cues
        cues.forEachIndexed { i, cue ->
            val next = cues.getOrNull(i + 1)?.startMs ?: -1L
            val end = when {
                cue.endMs > cue.startMs -> cue.endMs
                next > cue.startMs -> next
                else -> cue.startMs + 4_000
            }
            out.append('\n')
            out.append(time(cue.startMs)).append(" --> ").append(time(end)).append('\n')
            val speaker = cue.speaker.replace(">", "").replace("\n", " ").trim()
            if (speaker.isNotEmpty()) out.append("<v ").append(speaker).append('>')
            if (cue.words.isEmpty()) {
                out.append(escape(cue.text))
            } else {
                // Karaoke-style WebVTT: each word after the time it's said.
                cue.words.forEachIndexed { k, word ->
                    if (k > 0) out.append(' ')
                    if (k > 0 || word.startMs != cue.startMs) out.append('<').append(time(word.startMs)).append('>')
                    out.append(escape(word.text.trim()))
                }
            }
            out.append('\n')
        }
        return out.toString()
    }

    /** Null when there's nothing to read, or it isn't one of GlassBook's. */
    fun read(body: String): Transcript? {
        val cues = Cues.parse(body)
        val header = body.substringBefore("-->")
        fun field(name: String) = Regex("(?m)^$name:\\s*(.+)$").find(header)?.groupValues?.get(1)?.trim().orEmpty()
        val range = field("range").split(' ').mapNotNull { it.toLongOrNull() }
        if (range.size != 2 || range[1] <= range[0]) return null
        return Transcript(
            cues = cues,
            source = TranscriptSource.of(field("source")) ?: TranscriptSource.ON_DEVICE,
            fromMs = range[0],
            toMs = range[1],
            model = field("model"),
            language = field("language"),
            createdAt = field("created").toLongOrNull() ?: 0L
        )
    }

    /** Just the header of a kept file, without reading the cues: its range, for the chapter list. */
    fun rangeOf(file: File): LongRange? = runCatching {
        file.bufferedReader().use { reader ->
            generateSequence { reader.readLine() }
                .take(12)
                .firstOrNull { it.startsWith("range:") }
                ?.removePrefix("range:")?.trim()?.split(' ')?.mapNotNull { it.toLongOrNull() }
                ?.takeIf { it.size == 2 && it[1] > it[0] }
                ?.let { it[0] until it[1] }
        }
    }.getOrNull()

    private fun time(ms: Long): String {
        val t = ms.coerceAtLeast(0L)
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", t / 3_600_000, (t / 60_000) % 60, (t / 1000) % 60, t % 1000)
    }

    /**
     * Cue text is one line, with markup characters escaped. That covers the
     * arrow too: "-->" read aloud is written "--&gt;", which can't be taken
     * for a cue's times, and reads back as it was.
     */
    private fun escape(text: String) = text
        .replace("\r", " ").replace("\n", " ")
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun clean(value: String) = value.replace("-->", " ").replace(Regex("\\s+"), " ").trim()
}

/**
 * Reading WebVTT back into cues, and joining what a transcription service
 * sends into lines (1.4).
 */
object Cues {

    fun parse(body: String): List<TranscriptCue> {
        return try {
            val cues = mutableListOf<TranscriptCue>()
            var pendingStart = -1L
            var pendingEnd = -1L
            var speaker = ""
            val text = StringBuilder()
            // The cue as written, tags and all, for its inline word times.
            val written = StringBuilder()

            fun flush() {
                if (pendingStart >= 0 && text.isNotBlank()) {
                    val words = inlineWords(written.toString(), pendingStart, pendingEnd)
                    cues += TranscriptCue(pendingStart, text.toString().trim(), pendingEnd, speaker, words)
                }
                pendingStart = -1L
                pendingEnd = -1L
                speaker = ""
                text.setLength(0)
                written.setLength(0)
            }

            body.lineSequence().forEach { raw ->
                val line = raw.trim()
                when {
                    line.isEmpty() -> flush()
                    line.contains("-->") -> {
                        flush()
                        pendingStart = parseCueTime(line.substringBefore("-->").trim())
                        // "00:00:04.200 align:start": settings can follow the end time.
                        pendingEnd = parseCueTime(line.substringAfter("-->").trim().substringBefore(' '))
                    }
                    // Cue numbers in SRT, the WEBVTT header, NOTE and STYLE blocks.
                    pendingStart < 0 -> Unit
                    else -> {
                        VOICE.find(line)?.let { if (speaker.isEmpty()) speaker = it.groupValues[1].trim() }
                        if (text.isNotEmpty()) text.append(' ')
                        text.append(stripTags(line))
                        if (written.isNotEmpty()) written.append(' ')
                        written.append(line)
                    }
                }
            }
            flush()
            cues
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** A WebVTT voice span, "<v Speaker 1>" or "<v.loud Ana>". */
    private val VOICE = Regex("""<v(?:\.[\w.]+)?\s+([^>]+)>""")

    /** A WebVTT inline time, "<00:00:01.400>": the words after it are said from then. */
    private val INLINE_TIME = Regex("""<((?:\d+:)?\d{1,2}:\d{2}[.,]\d{3})>""")

    /**
     * The words of a cue with inline times (karaoke-style WebVTT, and
     * GlassBook's own files): each word starts at the time before it, the
     * first at the cue's start; words between two times share the stretch
     * evenly. Empty when the cue has no inline times.
     */
    internal fun inlineWords(raw: String, startMs: Long, endMs: Long): List<TranscriptWord> {
        val marks = INLINE_TIME.findAll(raw).toList()
        if (marks.isEmpty()) return emptyList()
        val chunks = mutableListOf<Pair<Long, String>>()
        var at = startMs
        var from = 0
        for (m in marks) {
            chunks += at to raw.substring(from, m.range.first)
            at = parseCueTime(m.groupValues[1].replace(',', '.'))
            from = m.range.last + 1
        }
        chunks += at to raw.substring(from)
        val starts = mutableListOf<Pair<Long, String>>()
        chunks.forEachIndexed { i, (time, chunk) ->
            val words = stripTags(chunk).split(SPACE).filter { it.isNotBlank() }
            if (words.isEmpty()) return@forEachIndexed
            val until = chunks.getOrNull(i + 1)?.first ?: if (endMs > time) endMs else time + 300L * words.size
            val step = (until - time).coerceAtLeast(0L) / words.size
            words.forEachIndexed { k, word -> starts += (time + k * step) to word }
        }
        return starts.mapIndexed { i, (time, word) ->
            val next = starts.getOrNull(i + 1)?.first
            val end = when {
                next != null && next > time -> next
                endMs > time && next == null -> endMs
                else -> time + 300L
            }
            TranscriptWord(time, end, word)
        }
    }

    private val SPACE = Regex("\\s+")

    /** A stretch of speech before it's joined into a line: a word, a phrase, a sentence. */
    data class CuePiece(
        val startMs: Long,
        val endMs: Long,
        val text: String,
        val speaker: String = "",
        val words: List<TranscriptWord> = emptyList()
    )

    /** [text]'s words over [startMs]..[endMs], evenly: a segment's best guess at its own words. */
    internal fun spread(text: String, startMs: Long, endMs: Long): List<TranscriptWord> {
        val words = text.split(SPACE).filter { it.isNotBlank() }
        if (words.isEmpty() || endMs <= startMs) return emptyList()
        val step = (endMs - startMs) / words.size
        return words.mapIndexed { i, w ->
            TranscriptWord(startMs + i * step, if (i == words.lastIndex) endMs else startMs + (i + 1) * step, w)
        }
    }

    /**
     * Joins pieces into lines you can read along with: a line ends at a change
     * of speaker, at the end of a sentence once it's long enough to be worth a
     * line of its own, or at about twelve seconds whatever happens. Used for
     * what the transcription services and the on-device engine send back.
     */
    fun joinPieces(pieces: List<CuePiece>): List<TranscriptCue> {
        val cues = mutableListOf<TranscriptCue>()
        var start = -1L
        var end = -1L
        var speaker = ""
        val text = StringBuilder()
        val pieceWords = mutableListOf<TranscriptWord>()
        fun flush() {
            if (start >= 0 && text.isNotBlank()) cues += TranscriptCue(start, text.toString().trim(), end, speaker, pieceWords.toList())
            start = -1L
            end = -1L
            text.setLength(0)
            pieceWords.clear()
        }
        for (piece in pieces.sortedBy { it.startMs }) {
            val words = piece.text.trim()
            if (words.isEmpty()) continue
            if (piece.speaker.isNotEmpty() && piece.speaker != speaker && text.isNotEmpty()) flush()
            if (piece.speaker.isNotEmpty()) speaker = piece.speaker
            if (start < 0) start = piece.startMs
            if (text.isNotEmpty()) text.append(' ')
            text.append(words)
            pieceWords += piece.words
            if (piece.endMs > end) end = piece.endMs
            val last = words.last()
            val sentenceEnds = last == '.' || last == '?' || last == '!' || last == '。' || last == '…'
            val span = (if (end > 0) end else piece.startMs) - start
            val worthALine = span >= 2_000 || text.length >= 30
            if ((sentenceEnds && worthALine) || span > 12_000 || text.length > 220) flush()
        }
        flush()
        return cues
    }

    /** "00:01:23,456" or "01:23.456". */
    private fun parseCueTime(raw: String): Long {
        val normalized = raw.replace(',', '.')
        val parts = normalized.split(":").mapNotNull { it.trim().toDoubleOrNull() }
        return when (parts.size) {
            3 -> ((parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000).toLong()
            2 -> ((parts[0] * 60 + parts[1]) * 1000).toLong()
            1 -> (parts[0] * 1000).toLong()
            else -> -1L
        }
    }

    /** Markup off, and WebVTT's escapes back to characters (&amp; last, so "&amp;lt;" stays "&lt;"). */
    private fun stripTags(s: String) = s.replace(Regex("<[^>]*>"), "")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'").replace("&nbsp;", " ")
        .replace("&lrm;", "").replace("&rlm;", "").replace("&amp;", "&")
        .trim()
}
