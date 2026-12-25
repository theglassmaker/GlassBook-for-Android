package com.glassbook.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The services a listener can bring their own key for (1.4), the fast way
 * to a book's transcript. Each chapter's audio is made small on the phone
 * (ChapterAudio) and uploaded; both send back times for every word.
 */
enum class TranscriptService(val label: String, val keyPage: String, val model: String) {
    /** Whisper large-v3-turbo. About four cents an hour of audio, with a free tier that limits how much an hour and a day. */
    GROQ("Groq", "https://console.groq.com/keys", "whisper-large-v3-turbo"),
    /** Nova-3. Dearer, and tells voices apart. */
    DEEPGRAM("Deepgram", "https://console.deepgram.com/", "nova-3");

    val source: TranscriptSource
        get() = when (this) {
            GROQ -> TranscriptSource.GROQ
            DEEPGRAM -> TranscriptSource.DEEPGRAM
        }
}

/** Why a transcription didn't come back, in terms the listener can act on. */
class TranscriptionFailure(val reason: Reason, detail: String = "") : Exception(detail) {
    enum class Reason {
        /** No service chosen, or no key for it. */
        NOT_SET_UP,
        /** The service turned the key down. */
        KEY_REJECTED,
        /** Out of quota or going too fast for the plan; worth trying later. */
        RATE_LIMITED,
        /** Bigger than the service takes. */
        TOO_LARGE,
        /** The chapter's audio couldn't be read on the phone. */
        AUDIO_UNREADABLE,
        /** It listened and found nothing to write down. */
        NO_SPEECH,
        /** This phone couldn't reach the service. */
        NETWORK,
        /** On the phone: it got too warm, so it stopped to cool down (1.4). */
        TOO_HOT,
        /** Anything else the service said no for. */
        SERVICE
    }
}

data class Transcription(
    val cues: List<TranscriptCue>,
    /** BCP-47 / ISO 639-1 where the service says, else blank. */
    val language: String,
    val model: String,
    /** How long the audio the service heard was, where it says; 0 when it doesn't. */
    val audioMs: Long = 0L
)

object Transcriber {

    private const val UA = "GlassBook (Android)"
    internal var groqUrl = "https://api.groq.com/openai/v1/audio/transcriptions"
    internal var deepgramUrl = "https://api.deepgram.com/v1/listen"

    /**
     * Transcribes [parts], a chapter's audio made small (ChapterAudio), each
     * starting [ChapterAudio.Part.startMs] into the book; the cues come back
     * in the book's time. [prompt] (the title and author) helps Whisper spell
     * names; [language] is passed on only when it isn't English.
     */
    suspend fun transcribe(
        service: TranscriptService,
        apiKey: String,
        parts: List<ChapterAudio.Part>,
        language: String,
        prompt: String
    ): Transcription {
        val hint = languageHint(language)
        val cues = ArrayList<TranscriptCue>()
        var heard = ""
        for (part in parts) {
            val got = when (service) {
                TranscriptService.GROQ -> groq(apiKey, part.file, hint, prompt)
                TranscriptService.DEEPGRAM -> deepgram(apiKey, part.file, hint)
            }
            if (heard.isEmpty()) heard = got.language
            got.cues.mapTo(cues) { it.shiftedBy(part.startMs) }
        }
        return Transcription(cues, heard, service.model, audioMs = parts.sumOf { it.durationMs })
    }

    private fun TranscriptCue.shiftedBy(ms: Long): TranscriptCue = if (ms == 0L) this else copy(
        startMs = startMs + ms,
        endMs = if (endMs >= 0) endMs + ms else endMs,
        words = words.map { it.copy(startMs = it.startMs + ms, endMs = it.endMs + ms) }
    )

    /**
     * Whether [apiKey] works with [service]: true, false when it's turned
     * down, null when the service couldn't be asked (offline, say).
     */
    suspend fun checkKey(service: TranscriptService, apiKey: String): Boolean? = withContext(Dispatchers.IO) {
        val (url, auth) = when (service) {
            TranscriptService.GROQ -> "https://api.groq.com/openai/v1/models" to "Bearer $apiKey"
            TranscriptService.DEEPGRAM -> "https://api.deepgram.com/v1/projects" to "Token $apiKey"
        }
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Authorization", auth)
                setRequestProperty("User-Agent", UA)
            }
            when (conn.responseCode) {
                in 200..299 -> true
                // Deepgram answers a working key that may not list projects with 403.
                403 -> if (service == TranscriptService.DEEPGRAM) true else false
                401 -> false
                else -> null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    // ------------------------------------------------------------------ Groq

    private suspend fun groq(apiKey: String, upload: File, hint: String, prompt: String): Transcription {
        val boundary = "glassbook" + System.nanoTime()
        val fields = buildList {
            add("model" to TranscriptService.GROQ.model)
            add("response_format" to "verbose_json")
            // Both: segments for the lines (and Whisper's own sense of what
            // was noise), words for following along word by word.
            add("timestamp_granularities[]" to "segment")
            add("timestamp_granularities[]" to "word")
            add("temperature" to "0")
            if (hint.isNotEmpty()) add("language" to hint)
            if (prompt.isNotBlank()) add("prompt" to prompt.take(200))
        }
        val head = StringBuilder()
        for ((name, value) in fields) {
            head.append("--").append(boundary).append("\r\n")
            head.append("Content-Disposition: form-data; name=\"").append(name).append("\"\r\n\r\n")
            head.append(value).append("\r\n")
        }
        run {
            head.append("--").append(boundary).append("\r\n")
            head.append("Content-Disposition: form-data; name=\"file\"; filename=\"")
                .append(upload.name.replace("\"", "")).append("\"\r\n")
            head.append("Content-Type: ").append(mimeFor(upload)).append("\r\n\r\n")
        }
        val headBytes = head.toString().toByteArray(Charsets.UTF_8)
        val tailBytes = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val length = headBytes.size + upload.length() + tailBytes.size

        val body = request(groqUrl, "Bearer $apiKey", "multipart/form-data; boundary=$boundary", length) { out ->
            out.write(headBytes)
            upload.inputStream().use { it.copyTo(out, 64 * 1024) }
            out.write(tailBytes)
        }
        return parseGroq(body)
    }

    /**
     * Whisper's verbose_json: segments with start and end in seconds. Whisper
     * is known to write things that weren't said over music and silence
     * ("Thanks for watching!", a line repeated on a loop), so segments it
     * itself thinks were no speech, that compress like a loop, or that repeat
     * the one before are left out.
     */
    internal fun parseGroq(body: String): Transcription {
        val root = JSONObject(body)
        val segments = root.optJSONArray("segments") ?: JSONArray()
        // Whisper's word list: times, but often without the punctuation the
        // segments have. Each segment's own words are matched up with it.
        val timed = mutableListOf<TranscriptWord>()
        root.optJSONArray("words")?.let { list ->
            for (i in 0 until list.length()) {
                val w = list.optJSONObject(i) ?: continue
                val text = w.optString("word").trim()
                if (text.isEmpty()) continue
                timed += TranscriptWord((w.optDouble("start", 0.0) * 1000).toLong(), (w.optDouble("end", -1.0) * 1000).toLong(), text)
            }
        }
        val pieces = mutableListOf<Cues.CuePiece>()
        var previous = ""
        for (i in 0 until segments.length()) {
            val seg = segments.optJSONObject(i) ?: continue
            val text = seg.optString("text").trim()
            if (text.isEmpty() || isNoise(text)) continue
            val noSpeech = seg.optDouble("no_speech_prob", 0.0)
            val logProb = seg.optDouble("avg_logprob", 0.0)
            if (noSpeech > 0.6 && logProb < -1.0) continue
            if (seg.optDouble("compression_ratio", 1.0) > 2.4) continue
            val normal = text.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
            if (normal.isNotEmpty() && normal == previous) continue
            previous = normal
            val startMs = (seg.optDouble("start", 0.0) * 1000).toLong()
            val endMs = (seg.optDouble("end", -1.0) * 1000).toLong()
            val inside = timed.filter { (it.startMs + maxOf(it.endMs, it.startMs)) / 2 in startMs until maxOf(endMs, startMs + 1) }
            pieces += Cues.CuePiece(
                startMs = startMs,
                endMs = endMs,
                text = text,
                words = alignWords(text, inside, startMs, endMs)
            )
        }
        return Transcription(
            cues = Cues.joinPieces(pieces),
            language = languageCode(root.optString("language")),
            model = TranscriptService.GROQ.model,
            audioMs = (root.optDouble("duration", 0.0) * 1000).toLong().coerceAtLeast(0L)
        )
    }

    /**
     * The words of [text], as written (punctuation and all), with the times
     * from [timed], Whisper's list for the same stretch. They're matched by
     * their letters, a few words ahead at most; a word that can't be matched
     * takes the time after the one before it. Without [timed], the words
     * share [startMs]..[endMs] evenly.
     */
    internal fun alignWords(text: String, timed: List<TranscriptWord>, startMs: Long, endMs: Long): List<TranscriptWord> {
        val tokens = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        if (timed.isEmpty()) return Cues.spread(text, startMs, endMs)
        fun letters(s: String) = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
        val out = ArrayList<TranscriptWord>(tokens.size)
        var j = 0
        var after = startMs
        for (token in tokens) {
            val key = letters(token)
            var match = -1
            if (key.isNotEmpty()) {
                for (k in j until minOf(j + 4, timed.size)) {
                    if (letters(timed[k].text) == key) { match = k; break }
                }
                // Not found by its letters: take the next timed word, if the
                // counts line up closely enough for that to be right.
                if (match < 0 && j < timed.size && timed.size - j >= tokens.size - out.size) match = j
            }
            if (match >= 0) {
                val w = timed[match]
                out += TranscriptWord(w.startMs, w.endMs, token)
                after = maxOf(w.endMs, w.startMs)
                j = match + 1
            } else {
                // Punctuation on its own, or a word Whisper didn't time.
                out += TranscriptWord(after, after, token)
            }
        }
        return out
    }

    // -------------------------------------------------------------- Deepgram

    private suspend fun deepgram(apiKey: String, upload: File, hint: String): Transcription {
        suspend fun ask(language: String): String {
            val query = buildList {
                add("model=${TranscriptService.DEEPGRAM.model}")
                add("smart_format=true")
                add("paragraphs=true")
                add("diarize=true")
                // Detection falls back to an older model by itself when Nova-3
                // doesn't have the language; a named one might not.
                if (language.isNotEmpty()) add("language=" + URLEncoder.encode(language, "UTF-8"))
                else add("detect_language=true")
            }.joinToString("&")
            val url = "$deepgramUrl?$query"
            return request(url, "Token $apiKey", mimeFor(upload) ?: "audio/mp4", upload.length()) { out ->
                upload.inputStream().use { it.copyTo(out, 64 * 1024) }
            }
        }
        val body = try {
            ask(hint)
        } catch (f: TranscriptionFailure) {
            // A language Nova-3 doesn't have is a 400; ask again and let it choose.
            if (hint.isNotEmpty() && f.reason == TranscriptionFailure.Reason.SERVICE) ask("") else throw f
        }
        return parseDeepgram(body)
    }

    /**
     * Deepgram's paragraphs, each with sentences timed in seconds and a
     * speaker number. Speakers are named "Speaker 1", "Speaker 2"…, and left
     * off entirely when there's only one, since a label on every line of a
     * one-voice book says nothing. Falls back to the word list when
     * paragraphs aren't there.
     */
    internal fun parseDeepgram(body: String): Transcription {
        val root = JSONObject(body)
        val channel = root.optJSONObject("results")
            ?.optJSONArray("channels")?.optJSONObject(0)
        val alt = channel?.optJSONArray("alternatives")?.optJSONObject(0)
        val pieces = mutableListOf<Cues.CuePiece>()
        // Every word with its time, as written (punctuation and capitals).
        val timed = mutableListOf<TranscriptWord>()
        alt?.optJSONArray("words")?.let { list ->
            for (w in 0 until list.length()) {
                val word = list.optJSONObject(w) ?: continue
                val text = word.optString("punctuated_word").ifEmpty { word.optString("word") }.trim()
                if (text.isEmpty()) continue
                timed += TranscriptWord((word.optDouble("start", 0.0) * 1000).toLong(), (word.optDouble("end", -1.0) * 1000).toLong(), text)
            }
        }
        val paragraphs = alt?.optJSONObject("paragraphs")?.optJSONArray("paragraphs")
        if (paragraphs != null && paragraphs.length() > 0) {
            for (p in 0 until paragraphs.length()) {
                val para = paragraphs.optJSONObject(p) ?: continue
                val who = if (para.has("speaker")) "Speaker ${para.optInt("speaker") + 1}" else ""
                val sentences = para.optJSONArray("sentences") ?: continue
                for (s in 0 until sentences.length()) {
                    val sentence = sentences.optJSONObject(s) ?: continue
                    val text = sentence.optString("text").trim()
                    if (text.isEmpty()) continue
                    val startMs = (sentence.optDouble("start", 0.0) * 1000).toLong()
                    val endMs = (sentence.optDouble("end", -1.0) * 1000).toLong()
                    val inside = timed.filter { it.startMs in startMs - 20 until maxOf(endMs, startMs + 1) }
                    pieces += Cues.CuePiece(
                        startMs = startMs,
                        endMs = endMs,
                        text = text,
                        speaker = who,
                        words = alignWords(text, inside, startMs, endMs)
                    )
                }
            }
        } else {
            val words = alt?.optJSONArray("words") ?: JSONArray()
            for (w in 0 until words.length()) {
                val word = words.optJSONObject(w) ?: continue
                val text = word.optString("punctuated_word").ifEmpty { word.optString("word") }.trim()
                if (text.isEmpty()) continue
                val startMs = (word.optDouble("start", 0.0) * 1000).toLong()
                val endMs = (word.optDouble("end", -1.0) * 1000).toLong()
                pieces += Cues.CuePiece(
                    startMs = startMs,
                    endMs = endMs,
                    text = text,
                    speaker = if (word.has("speaker")) "Speaker ${word.optInt("speaker") + 1}" else "",
                    words = listOf(TranscriptWord(startMs, endMs, text))
                )
            }
        }
        val speakers = pieces.mapTo(HashSet()) { it.speaker }
        val named = if (speakers.size <= 1) pieces.map { it.copy(speaker = "") } else pieces
        return Transcription(
            cues = Cues.joinPieces(named),
            language = channel?.optString("detected_language").orEmpty().lowercase(Locale.ROOT),
            model = TranscriptService.DEEPGRAM.model,
            audioMs = ((root.optJSONObject("metadata")?.optDouble("duration", 0.0) ?: 0.0) * 1000).toLong().coerceAtLeast(0L)
        )
    }

    // ----------------------------------------------------------------- shared

    /**
     * One POST. A blocking read can't be interrupted, so cancelling (Cancel
     * in the player, or WorkManager stopping the job) closes the connection
     * underneath it the moment it happens, which ends the read straight away
     * instead of at the timeout. 
     */
    internal suspend fun request(
        url: String,
        auth: String,
        contentType: String,
        length: Long,
        write: (java.io.OutputStream) -> Unit
    ): String {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw TranscriptionFailure(TranscriptionFailure.Reason.NETWORK, e.message.orEmpty())
        }
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { conn.disconnect() } }
            val result = runCatching { send(conn, auth, contentType, length, write) }
            conn.disconnect()
            // Once cancelled, the outcome is ignored and the caller sees the cancellation.
            result.fold({ cont.resume(it) }, { cont.resumeWithException(it) })
        }
    }

    private fun send(
        conn: HttpURLConnection,
        auth: String,
        contentType: String,
        length: Long,
        write: (java.io.OutputStream) -> Unit
    ): String {
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 20_000
        // An hour of audio takes the services from seconds to a couple of minutes.
        conn.readTimeout = 10 * 60_000
        conn.setFixedLengthStreamingMode(length)
        conn.setRequestProperty("Authorization", auth)
        conn.setRequestProperty("Content-Type", contentType)
        conn.setRequestProperty("Accept", "application/json")
        conn.setRequestProperty("User-Agent", UA)
        try {
            conn.outputStream.use(write)
        } catch (e: IOException) {
            // A server that rejects the request early can close the upload;
            // its status code below says why.
            if (runCatching { conn.responseCode }.getOrDefault(-1) < 0) {
                throw TranscriptionFailure(TranscriptionFailure.Reason.NETWORK, e.message.orEmpty())
            }
        }
        val code = try {
            conn.responseCode
        } catch (e: IOException) {
            throw TranscriptionFailure(TranscriptionFailure.Reason.NETWORK, e.message.orEmpty())
        }
        if (code in 200..299) {
            return try {
                conn.inputStream.bufferedReader().use { it.readText() }
            } catch (e: IOException) {
                throw TranscriptionFailure(TranscriptionFailure.Reason.NETWORK, e.message.orEmpty())
            }
        }
        val error = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
        throw TranscriptionFailure(reasonFor(code, error), "$code $error".take(500))
    }

    internal fun reasonFor(code: Int, error: String): TranscriptionFailure.Reason {
        val said = error.lowercase(Locale.ROOT)
        return when {
            code == 401 || code == 403 -> TranscriptionFailure.Reason.KEY_REJECTED
            code == 402 || code == 429 -> TranscriptionFailure.Reason.RATE_LIMITED
            code == 413 -> TranscriptionFailure.Reason.TOO_LARGE
            // Size first: "couldn't download the url: file too large" is about size.
            code == 400 && ("too large" in said || "too long" in said || "size" in said || "exceed" in said) ->
                TranscriptionFailure.Reason.TOO_LARGE
            code == 400 && ("decode" in said || "audio file" in said || "invalid file" in said) ->
                TranscriptionFailure.Reason.AUDIO_UNREADABLE
            else -> TranscriptionFailure.Reason.SERVICE
        }
    }

    /** "♪", "[Music]", "(upbeat music)" - sound, not words. */
    private fun isNoise(text: String): Boolean {
        val bare = text.trim().trim('.', ' ')
        if (bare.all { !it.isLetterOrDigit() }) return true
        val lower = bare.lowercase(Locale.ROOT)
        if ((lower.startsWith("[") && lower.endsWith("]")) || (lower.startsWith("(") && lower.endsWith(")"))) {
            return "music" in lower || "silence" in lower || "applause" in lower || "laugh" in lower
        }
        return lower in HALLUCINATIONS
    }

    private val HALLUCINATIONS = setOf(
        "thank you for watching", "thanks for watching", "thank you for watching!",
        "thanks for watching!", "please subscribe", "subtitles by the amara.org community"
    )

    /** "en-us" → "", "ko-kr" → "ko": only languages worth forcing. */
    internal fun languageHint(language: String): String {
        val code = language.trim().lowercase(Locale.ROOT).substringBefore('-').substringBefore('_')
        return if (code.length in 2..3 && code.all { it in 'a'..'z' } && code != "en") code else ""
    }

    /** Whisper says "english"; the cache wants "en". */
    internal fun languageCode(name: String): String {
        val lower = name.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return ""
        if (lower.length <= 3) return lower
        return Locale.getAvailableLocales()
            .firstOrNull { it.getDisplayLanguage(Locale.ENGLISH).lowercase(Locale.ROOT) == lower }
            ?.language ?: lower
    }

    internal fun mimeFor(file: File): String? = when (file.extension.lowercase(Locale.ROOT)) {
        "mp3", "mpga", "mpeg" -> "audio/mpeg"
        "m4a", "mp4", "m4b" -> "audio/mp4"
        "ogg", "oga", "opus" -> "audio/ogg"
        "wav" -> "audio/wav"
        "webm" -> "audio/webm"
        "flac" -> "audio/flac"
        else -> null
    }
}
