package com.glassbook.app.data

import com.glassbook.app.GlassBookApp
import com.glassbook.app.sync.TranscribeWorker
import com.glassbook.app.ui.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** A stretch of a book that's transcribed as one: a chapter, or half an hour of a book without chapters. */
data class TranscriptUnit(val index: Int, val title: String, val fromMs: Long, val toMs: Long) {
    val durationMs: Long get() = toMs - fromMs
}

/** Everything transcribed of a book, as one transcript in the book's time. */
data class BookTranscript(
    val cues: List<TranscriptCue>,
    /** The stretches of the book it covers. */
    val covered: List<LongRange>,
    val sources: Set<TranscriptSource>,
    val models: Set<String>
) {
    val isEmpty: Boolean get() = cues.isEmpty()

    companion object {
        val NONE = BookTranscript(emptyList(), emptyList(), emptySet(), emptySet())
    }
}

/** A transcription asked for and not finished. */
sealed interface TranscriptJob {
    /** CHARGING: queued for while the phone charges. */
    enum class Stage { WAITING, CHARGING, DOWNLOADING, READING, TRANSCRIBING }

    /** [with]: how it's being done, to start it again the same way. */
    data class Working(val stage: Stage, val progress: Float = -1f, val with: TranscribeWith? = null) : TranscriptJob
    data class Failed(val reason: TranscriptionFailure.Reason, val with: TranscribeWith? = null) : TranscriptJob
}

/** How a chapter is to be transcribed: with a service's key, or by a model on the phone. */
sealed interface TranscribeWith {
    data class Service(val service: TranscriptService) : TranscribeWith
    data class OnDevice(val model: SpeechModel) : TranscribeWith

    val tag: String
        get() = when (this) {
            is Service -> service.name.lowercase(Locale.ROOT)
            is OnDevice -> "on-device:" + model.id
        }

    companion object {
        fun of(tag: String): TranscribeWith? = when {
            tag.startsWith("on-device:") -> SpeechModel.of(tag.removePrefix("on-device:"))?.let(::OnDevice)
            else -> TranscriptService.entries.firstOrNull { it.name.lowercase(Locale.ROOT) == tag }?.let(::Service)
        }
    }
}

/**
 * Books' transcripts (1.4), made a chapter at a time, kept on the phone and
 * in the listener's own Drive, and never shared with anyone: a book's text
 * belongs to its publisher.
 *
 * A chapter is transcribed by a model on the phone or with the listener's
 * own Groq or Deepgram key. Either way the work runs in TranscribeWorker, a
 * chapter a job, so it finishes with the app closed and a finished chapter
 * is never done twice. On the phone, the rest of the book follows as one
 * job while the phone charges, a chapter at a time, and only one chapter is
 * ever on the engine at once: a model can take most of a gigabyte.
 *
 * On the phone: files/transcripts/<book key>/<from>-<to>.vtt. In Drive: the
 * Transcripts folder in the GlassBook folder, one gzipped file per chapter
 * named by the book's key, so the listener's other phones and TV find them
 * (until 1.4 it was the app's hidden folder, which a TV can't open; what's
 * there is brought over once, see [moveOld]). The key is the book's ASIN when
 * matching found one, otherwise its title, author and length, so the same
 * book added on two phones has the same key.
 */
class BookTranscripts(private val app: GlassBookApp) {

    private val root = File(app.filesDir, "transcripts")
    private val prefs by lazy { app.getSharedPreferences("glassbook.transcripts", android.content.Context.MODE_PRIVATE) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _jobs = MutableStateFlow<Map<String, TranscriptJob>>(emptyMap())
    /** By book and chapter ([jobKey]): working, or failed and why. Gone once the chapter is saved. */
    val jobs: StateFlow<Map<String, TranscriptJob>> = _jobs.asStateFlow()

    private val _changes = MutableStateFlow(0)
    /** Goes up by one whenever a transcript is saved or deleted, for screens to read again. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    val speedLog by lazy { SpeedLog(app) }

    /** One chapter on the engine at a time, whichever job it's for. */
    private val engineLock = Mutex()
    /** One download of a model at a time, so two never write the same file. */
    private val downloadLock = Mutex()
    private val downloadJobs = ConcurrentHashMap<SpeechModel, Job>()
    /** By book: the chapters the book's job still has to do, to show them waiting. */
    private val queued = ConcurrentHashMap<String, MutableSet<String>>()

    private val _downloads = MutableStateFlow<Map<SpeechModel, Float>>(emptyMap())
    /** Models downloading, and how far along. */
    val downloads: StateFlow<Map<SpeechModel, Float>> = _downloads.asStateFlow()

    private val _models = MutableStateFlow(0)
    /** Goes up by one whenever a model is downloaded or deleted. */
    val models: StateFlow<Int> = _models.asStateFlow()

    fun jobKey(book: Book, unit: TranscriptUnit) = "${book.id}@${unit.fromMs}"

    /** The book's key, the same on every phone. */
    fun keyFor(book: Book): String {
        book.asin?.trim()?.takeIf { it.isNotEmpty() }?.let { return "asin-" + it.lowercase(Locale.ROOT).filter(Char::isLetterOrDigit) }
        val seconds = book.durationMs / 1000
        val text = listOf(book.title, book.author).joinToString("|") { it.trim().lowercase(Locale.ROOT) } + "|" + seconds
        val hash = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return "book-" + hash.take(10).joinToString("") { "%02x".format(it) }
    }

    private fun folder(book: Book) = File(root, keyFor(book))

    /** Chapters, or for a book without, half-hour parts. */
    fun units(book: Book): List<TranscriptUnit> {
        if (book.hasChapters) {
            return book.chapters.mapIndexedNotNull { i, chapter ->
                val end = book.endOf(chapter)
                if (end <= chapter.startMs) null else TranscriptUnit(i, chapter.title, chapter.startMs, end)
            }
        }
        val total = book.durationMs
        if (total <= 0) return emptyList()
        val count = ((total + PART_MS - 1) / PART_MS).toInt()
        return (0 until count).map { i ->
            TranscriptUnit(i, tr("Part {0}", i + 1), i * PART_MS, minOf(total, (i + 1) * PART_MS))
        }
    }

    /** The stretch [positionMs] is in. */
    fun unitAt(book: Book, positionMs: Long): TranscriptUnit? =
        units(book).lastOrNull { positionMs >= it.fromMs } ?: units(book).firstOrNull()

    /** Whether [unit] is transcribed: nine tenths of it covered. */
    fun isDone(unit: TranscriptUnit, covered: List<LongRange>): Boolean {
        val have = covered.sumOf { r -> (minOf(r.last + 1, unit.toMs) - maxOf(r.first, unit.fromMs)).coerceAtLeast(0L) }
        return have >= unit.durationMs * 9 / 10
    }

    /** Every stretch of [book] kept on the phone, by its header alone. */
    suspend fun covered(book: Book): List<LongRange> = withContext(Dispatchers.IO) {
        files(book).mapNotNull { TranscriptFile.rangeOf(it) }.sortedBy { it.first }
    }

    private fun files(book: Book): List<File> =
        folder(book).listFiles { f -> f.name.endsWith(".vtt") }.orEmpty().toList()

    /**
     * The book's transcript, all its chapters as one. Where two cover the
     * same stretch, the newer one's lines win there.
     */
    suspend fun load(book: Book): BookTranscript = withContext(Dispatchers.IO) {
        val read = files(book).mapNotNull { runCatching { TranscriptFile.read(it.readText()) }.getOrNull() }
        if (read.isEmpty()) return@withContext BookTranscript.NONE
        val claimed = ArrayList<LongRange>()
        val cues = ArrayList<TranscriptCue>()
        for (t in read.sortedByDescending { it.createdAt }) {
            t.cues.filterTo(cues) { cue -> claimed.none { cue.startMs in it } }
            claimed += t.fromMs until t.toMs
        }
        BookTranscript(
            cues = cues.sortedBy { it.startMs },
            covered = read.map { it.fromMs until it.toMs }.sortedBy { it.first },
            sources = read.mapTo(HashSet()) { it.source },
            models = read.mapNotNullTo(HashSet()) { it.model.takeIf(String::isNotBlank) }
        )
    }

    /** A service is chosen and there's a key for it. */
    fun serviceReady(): TranscriptService? {
        val service = app.settings.transcriptService.value ?: return null
        return service.takeIf { app.secrets.has(SecretStore.keyFor(it)) }
    }

    /**
     * Starts transcribing [unit] of [book], unless it already is. [background]:
     * only while charging. One waiting for the charger starts now when asked
     * again without [background].
     */
    fun transcribe(book: Book, unit: TranscriptUnit, with: TranscribeWith, background: Boolean = false) {
        val key = jobKey(book, unit)
        val now = _jobs.value[key]
        if (now is TranscriptJob.Working && (background || now.stage != TranscriptJob.Stage.CHARGING)) return
        _jobs.update { it + (key to TranscriptJob.Working(waitingStage(background), with = with)) }
        TranscribeWorker.enqueue(
            app,
            TranscribeWorker.Request(book.id, unit.fromMs, unit.toMs, unit.title, with.tag),
            background = background
        )
    }

    private fun waitingStage(background: Boolean) =
        if (background && !PhoneState.charging(app)) TranscriptJob.Stage.CHARGING else TranscriptJob.Stage.WAITING

    /**
     * The whole book on the phone (1.4): [from] now, then the rest as one
     * job while the phone charges, from [from] on and then the chapters
     * before it. Chapters already done are skipped.
     */
    fun transcribeBook(book: Book, from: TranscriptUnit, model: SpeechModel) {
        val with = TranscribeWith.OnDevice(model)
        scope.launch {
            val covered = covered(book)
            if (!isDone(from, covered)) transcribe(book, from, with)
            val rest = units(book).filter { it.fromMs != from.fromMs && !isDone(it, covered) }
            if (rest.isEmpty()) return@launch
            val keys = rest.mapTo(ConcurrentHashMap.newKeySet()) { jobKey(book, it) }
            queued.merge(book.id, keys) { a, b -> a.apply { addAll(b) } }
            val stage = waitingStage(background = true)
            _jobs.update { jobs -> jobs + keys.filter { jobs[it] == null }.map { it to TranscriptJob.Working(stage, with = with) } }
            TranscribeWorker.enqueue(
                app,
                TranscribeWorker.Request(book.id, from.fromMs, book.durationMs.coerceAtLeast(1L), book.title, with.tag, whole = true),
                background = true
            )
        }
    }

    /** Stops [unit]'s job, and the book's on the phone with it. */
    fun cancel(book: Book, unit: TranscriptUnit) {
        TranscribeWorker.cancel(app, book.id, unit.fromMs)
        TranscribeWorker.cancelBook(app, book.id)
        val left = queued.remove(book.id).orEmpty()
        _jobs.update { it - jobKey(book, unit) - left }
    }

    // --------------------------------------------------------------- models

    /** Downloads [model] for Settings, unless it's on the phone or on its way. */
    fun downloadModel(model: SpeechModel) {
        if (SpeechModels.isReady(app, model) || downloadJobs.containsKey(model)) return
        downloadJobs[model] = scope.launch {
            try {
                fetchModel(model)
            } catch (_: Exception) {
                // Offline or cut off: Download is offered again, and picks up the files already whole.
            } finally {
                downloadJobs.remove(model)
            }
        }
    }

    fun cancelDownload(model: SpeechModel) {
        downloadJobs.remove(model)?.cancel()
    }

    fun deleteModel(model: SpeechModel) {
        cancelDownload(model)
        SpeechModels.delete(app, model)
        _models.update { it + 1 }
    }

    /** Makes sure [model] is on the phone, downloading what's missing. Throws if it can't. */
    private suspend fun fetchModel(model: SpeechModel, onProgress: (Float) -> Unit = {}) {
        _downloads.update { it + (model to (it[model] ?: 0f)) }
        try {
            downloadLock.withLock {
                if (SpeechModels.isReady(app, model)) return@withLock
                var shown = -1f
                SpeechModels.download(app, model) { p ->
                    if (p - shown >= 0.01f || p >= 1f) {
                        shown = p
                        _downloads.update { it + (model to p) }
                        onProgress(p)
                    }
                }
            }
        } finally {
            _downloads.update { it - model }
            _models.update { it + 1 }
        }
    }

    /** Forgets a failure, so the chapter offers to transcribe again. */
    fun dismiss(book: Book, unit: TranscriptUnit) {
        val key = jobKey(book, unit)
        _jobs.update { if (it[key] is TranscriptJob.Failed) it - key else it }
    }

    private fun setJob(key: String, job: TranscriptJob?) {
        _jobs.update { if (job == null) it - key else it + (key to job) }
    }

    /**
     * The work itself, from TranscribeWorker. Never throws but to cancel;
     * true when it's worth trying again later (out of quota, offline).
     */
    internal suspend fun run(
        request: TranscribeWorker.Request,
        /** The caller holds the engine already (the book's job). */
        locked: Boolean = false,
        onStage: suspend (TranscriptJob.Stage, Float) -> Unit
    ): Boolean {
        val book = app.library.get(request.bookId) ?: return false
        val with = TranscribeWith.of(request.with)
        // On the phone, one chapter at a time: this one waits its turn.
        return if (with is TranscribeWith.OnDevice && !locked) {
            engineLock.withLock { work(book, request, with, onStage) }
        } else {
            work(book, request, with, onStage)
        }
    }

    private suspend fun work(
        book: Book,
        request: TranscribeWorker.Request,
        with: TranscribeWith?,
        onStage: suspend (TranscriptJob.Stage, Float) -> Unit
    ): Boolean {
        val unit = TranscriptUnit(-1, request.title, request.fromMs, request.toMs)
        val key = jobKey(book, unit)
        suspend fun stage(s: TranscriptJob.Stage, p: Float = -1f) {
            setJob(key, TranscriptJob.Working(s, p, with))
            onStage(s, p)
        }
        return try {
            if (with == null) throw TranscriptionFailure(TranscriptionFailure.Reason.NOT_SET_UP)
            // Done meanwhile (by the book's job, or on another phone): not twice.
            if (isDone(unit, covered(book))) {
                setJob(key, null)
                return false
            }
            val made = when (with) {
                is TranscribeWith.Service -> withService(book, unit, with.service) { s, p -> stage(s, p) }
                is TranscribeWith.OnDevice -> onDevice(book, unit, with.model) { s, p -> stage(s, p) }
            }
            // Stopped to cool down: what's done is kept, and the chapter is tried again later.
            if (made.toMs < unit.toMs) {
                if (made.cues.isNotEmpty()) save(book, made)
                throw TranscriptionFailure(TranscriptionFailure.Reason.TOO_HOT)
            }
            if (made.cues.isEmpty()) throw TranscriptionFailure(TranscriptionFailure.Reason.NO_SPEECH)
            save(book, made)
            setJob(key, null)
            scope.launch { runCatching { upload(book) } }
            false
        } catch (e: CancellationException) {
            setJob(key, null)
            throw e
        } catch (f: TranscriptionFailure) {
            setJob(key, TranscriptJob.Failed(f.reason, with))
            f.reason == TranscriptionFailure.Reason.RATE_LIMITED ||
                f.reason == TranscriptionFailure.Reason.NETWORK ||
                f.reason == TranscriptionFailure.Reason.TOO_HOT
        } catch (_: Exception) {
            setJob(key, TranscriptJob.Failed(TranscriptionFailure.Reason.SERVICE, with))
            false
        }
    }

    /**
     * The book's job on the phone (1.4): every chapter not yet done, one at a
     * time, from where it was asked for. True to try again later: too warm,
     * or offline for the model. A chapter that can't be done (no speech in
     * it, say) keeps its message and the book goes on. Unplugged, WorkManager
     * stops it, and the chapters left wait for the charger again.
     */
    internal suspend fun runBook(
        request: TranscribeWorker.Request,
        onStage: suspend (String, TranscriptJob.Stage, Float) -> Unit
    ): Boolean {
        val book = app.library.get(request.bookId) ?: return false
        val with = TranscribeWith.of(request.with) as? TranscribeWith.OnDevice ?: return false
        val all = units(book)
        val order = all.filter { it.fromMs >= request.fromMs } + all.filter { it.fromMs < request.fromMs }
        val left = queued.getOrPut(book.id) { ConcurrentHashMap.newKeySet() }
        try {
            for (u in order) {
                val key = jobKey(book, u)
                if (isDone(u, covered(book))) {
                    left.remove(key)
                    continue
                }
                if (PhoneState.tooHot(app)) return true
                val part = TranscribeWorker.Request(book.id, u.fromMs, u.toMs, u.title, with.tag)
                val again = engineLock.withLock { run(part, locked = true) { s, p -> onStage(u.title, s, p) } }
                if (again) return true
                left.remove(key)
            }
            queued.remove(book.id)
            return false
        } catch (e: CancellationException) {
            // Still wanted (not cancelled by the listener): back to waiting.
            queued[book.id]?.let { keys ->
                _jobs.update { jobs -> jobs + keys.filter { jobs[it] == null }.map { it to TranscriptJob.Working(TranscriptJob.Stage.CHARGING, with = with) } }
            }
            throw e
        }
    }

    private suspend fun withService(
        book: Book,
        unit: TranscriptUnit,
        service: TranscriptService,
        stage: suspend (TranscriptJob.Stage, Float) -> Unit
    ): Transcript {
        val name = SecretStore.keyFor(service)
        val apiKey = app.secrets.get(name) ?: run {
            // Stored but unreadable: the Keystore key is gone. Ask again.
            app.secrets.remove(name)
            throw TranscriptionFailure(TranscriptionFailure.Reason.NOT_SET_UP)
        }
        stage(TranscriptJob.Stage.READING, -1f)
        val scratch = File(app.cacheDir, "transcribe-${System.nanoTime()}")
        try {
            val parts = ChapterAudio.shrink(app, book, unit.fromMs, unit.toMs, scratch)
            stage(TranscriptJob.Stage.TRANSCRIBING, -1f)
            val result = Transcriber.transcribe(
                service = service,
                apiKey = apiKey,
                parts = parts,
                language = "",
                prompt = listOf(book.title, book.author).filter { it.isNotBlank() }.joinToString(". ")
            )
            return Transcript(result.cues, service.source, unit.fromMs, unit.toMs, result.model, result.language, System.currentTimeMillis())
        } finally {
            scratch.deleteRecursively()
        }
    }

    /**
     * A chapter on the phone, measured as it goes: each run is a speed test
     * too (SpeedLog). Stops when the phone gets too hot, keeping what's done.
     */
    private suspend fun onDevice(
        book: Book,
        unit: TranscriptUnit,
        model: SpeechModel,
        stage: suspend (TranscriptJob.Stage, Float) -> Unit
    ): Transcript {
        val engine = SpeechEngine.engine ?: throw TranscriptionFailure(TranscriptionFailure.Reason.NOT_SET_UP)
        if (!SpeechModels.isReady(app, model)) {
            stage(TranscriptJob.Stage.DOWNLOADING, 0f)
            try {
                val with = TranscribeWith.OnDevice(model)
                fetchModel(model) { p -> setJob(jobKey(book, unit), TranscriptJob.Working(TranscriptJob.Stage.DOWNLOADING, p, with)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw TranscriptionFailure(TranscriptionFailure.Reason.NETWORK, e.message.orEmpty())
            }
        }
        stage(TranscriptJob.Stage.TRANSCRIBING, 0f)
        // All but one core: the phone stays usable, and the last core adds little.
        val threads = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 6)
        val batteryStart = PhoneState.battery(app)
        val tempStart = PhoneState.temperature(app)
        val thermalStart = PhoneState.thermal(app)
        var thermalMax = thermalStart
        val charging = PhoneState.charging(app)
        val pieces = ArrayList<Cues.CuePiece>()
        var language = ""
        var recognizeNs = 0L
        var samples = 0L
        var hot = false
        val started = System.nanoTime()

        fun take(segments: List<SpeechSegment>) {
            for (s in segments) {
                if (s.text.isBlank()) continue
                if (language.isEmpty()) language = s.language
                val shift = unit.fromMs
                pieces += Cues.CuePiece(
                    s.startMs + shift, s.endMs + shift, s.text.trim(), "",
                    s.words.map { it.copy(startMs = it.startMs + shift, endMs = it.endMs + shift) }
                )
            }
        }

        // A library that can't load here is an Error, not an Exception: caught too.
        val opened = try {
            engine.open(model, SpeechModels.dir(app, model), SpeechModels.vad(app), threads)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            throw TranscriptionFailure(TranscriptionFailure.Reason.SERVICE)
        }
        opened.use { session ->
            var checked = 0L
            try {
                ChapterAudio.decode(app, book, unit.fromMs, unit.toMs) { chunk ->
                    if (hot) return@decode
                    val t = System.nanoTime()
                    take(session.accept(chunk))
                    recognizeNs += System.nanoTime() - t
                    samples += chunk.size
                    // Every ten seconds of audio: progress, and the phone's temperature.
                    if (samples - checked >= ChapterAudio.RATE * 10L) {
                        checked = samples
                        val status = PhoneState.thermal(app)
                        if (status > thermalMax) thermalMax = status
                        if (PhoneState.tooHot(app)) hot = true
                        val done = samples * 1000f / ChapterAudio.RATE / unit.durationMs
                        setJob(
                            jobKey(book, unit),
                            TranscriptJob.Working(TranscriptJob.Stage.TRANSCRIBING, done.coerceIn(0f, 1f), TranscribeWith.OnDevice(model))
                        )
                    }
                }
            } finally {
                val t = System.nanoTime()
                runCatching { take(session.finish()) }
                recognizeNs += System.nanoTime() - t
            }
        }
        val totalMs = (System.nanoTime() - started) / 1_000_000
        val audioMs = samples * 1000L / ChapterAudio.RATE
        val recognizeMs = recognizeNs / 1_000_000
        val cues = Cues.joinPieces(pieces)
        speedLog.add(
            SpeedRecord(
                at = System.currentTimeMillis(),
                book = book.title,
                chapter = unit.title,
                model = model.label,
                threads = threads,
                audioMs = audioMs,
                readMs = (totalMs - recognizeMs).coerceAtLeast(0L),
                recognizeMs = recognizeMs,
                words = cues.sumOf { c -> c.text.split(' ').count { it.isNotBlank() } },
                batteryStart = batteryStart,
                batteryEnd = PhoneState.battery(app),
                tempStart = tempStart,
                tempEnd = PhoneState.temperature(app),
                thermalStart = thermalStart,
                thermalMax = maxOf(thermalMax, PhoneState.thermal(app)),
                thermalEnd = PhoneState.thermal(app),
                charging = charging,
                stoppedHot = hot
            )
        )
        // Stopped hot: what's done is kept, as far as it got.
        val to = if (hot) unit.fromMs + audioMs else unit.toMs
        return Transcript(cues, TranscriptSource.ON_DEVICE, unit.fromMs, to, model.id, language, System.currentTimeMillis())
    }

    private suspend fun save(book: Book, transcript: Transcript) = withContext(Dispatchers.IO) {
        val dir = folder(book)
        dir.mkdirs()
        // A newer one of the same stretch replaces the old.
        files(book).forEach { f ->
            val r = TranscriptFile.rangeOf(f)
            if (r != null && r.first >= transcript.fromMs && r.last < transcript.toMs) f.delete()
        }
        val name = "${transcript.fromMs}-${transcript.toMs}.vtt"
        // Written aside and moved in, so a reader never sees half a file.
        val temp = File(dir, "$name.part")
        temp.writeText(TranscriptFile.write(transcript))
        val file = File(dir, name)
        if (!temp.renameTo(file)) {
            file.delete()
            temp.renameTo(file)
        }
        markUploaded(file, false)
        _changes.update { it + 1 }
    }

    fun delete(book: Book) {
        folder(book).deleteRecursively()
        _changes.update { it + 1 }
    }

    /** How many books have transcripts, and their size in bytes. */
    fun usage(): Pair<Int, Long> {
        val books = root.listFiles { f -> f.isDirectory }.orEmpty()
        return books.count { b -> b.listFiles().orEmpty().any { it.name.endsWith(".vtt") } } to
            books.sumOf { b -> b.listFiles().orEmpty().sumOf { it.length() } }
    }

    fun clear() {
        root.deleteRecursively()
        _changes.update { it + 1 }
    }

    // ------------------------------------------------------------- chapters

    /**
     * Chapters heard in the transcript (1.4), for a book whose file has
     * none: the narrator saying "Chapter One", "Part Two", "Prologue" and the
     * like at the start of a sentence. Lines run across sentences, so the
     * words are read as one stream, not line by line. Two or more, or none.
     */
    fun chaptersHeard(transcript: BookTranscript, durationMs: Long): List<Chapter> {
        val words = TranscriptFlow.lines(transcript.cues).flatMap { line ->
            line.words.map { w -> w.startMs to line.text.substring(w.from, w.to) }
        }
        val found = ArrayList<Pair<Long, String>>()
        var sentenceStart = true
        for (i in words.indices) {
            val (at, raw) = words[i]
            val word = raw.trim('"', '\'', '“', '”', '‘', '’', '(', ')', ',', ':', ';', '-')
            if (sentenceStart) {
                val lower = word.lowercase(Locale.ROOT).trimEnd('.', '!', '?')
                val heading = when (lower) {
                    "chapter", "part", "book" -> {
                        val next = words.getOrNull(i + 1)?.second?.trim('.', ',', ':', ';', '"')?.lowercase(Locale.ROOT).orEmpty()
                        val n = next.toIntOrNull() ?: NUMBERS[next] ?: tens(next, words.getOrNull(i + 2)?.second)
                        n?.let { "${lower.replaceFirstChar { c -> c.titlecase(Locale.ROOT) }} $it" }
                    }
                    "prologue", "epilogue", "introduction", "foreword", "afterword", "preface", "interlude", "acknowledgments", "acknowledgements" ->
                        lower.replaceFirstChar { it.titlecase(Locale.ROOT) }
                    else -> null
                }
                // Not the same heading said twice in a row ("Chapter One. Chapter One.").
                if (heading != null && found.lastOrNull()?.second != heading) found += at to heading
            }
            sentenceStart = raw.trimEnd('"', '\'', '”', '’', ')').lastOrNull()?.let { it in ".?!…" } ?: false
        }
        if (found.size < 2) return emptyList()
        val starts = found.mapIndexed { i, (at, title) -> (if (i == 0) 0L else (at - 400).coerceAtLeast(0L)) to title }
        return starts.mapIndexed { i, (at, title) ->
            Chapter(i, title, at, starts.getOrNull(i + 1)?.first ?: durationMs)
        }
    }

    /** "twenty" followed by "one" is 21. */
    private fun tens(word: String, after: String?): Int? {
        // "twenty-one", written as one word.
        if ('-' in word) {
            val (a, b) = word.split('-', limit = 2)
            val t = TENS[a] ?: return null
            return t + (NUMBERS[b]?.takeIf { it < 10 } ?: 0)
        }
        val t = TENS[word] ?: return null
        val unit = after?.trim('.', ',', ':', ';', '"')?.lowercase(Locale.ROOT)?.let { NUMBERS[it] }
        return if (unit != null && unit < 10) t + unit else t
    }

    // ---------------------------------------------------------------- Drive

    // "in:" and not 1.4's "up:": those were sent to the hidden folder, and go to the new one again.
    private fun uploadedKey(file: File) = "in:" + file.parentFile?.name + "/" + file.name

    private fun markUploaded(file: File, done: Boolean) {
        prefs.edit().apply { if (done) putBoolean(uploadedKey(file), true) else remove(uploadedKey(file)) }.apply()
    }

    private fun driveName(book: Book, file: File) = "transcript-${keyFor(book)}-${file.name}.gz"

    /** Sends [book]'s chapters not yet in the account's Drive. Quiet when not signed in. */
    suspend fun upload(book: Book) {
        if (!app.account.signedIn) return
        val waiting = withContext(Dispatchers.IO) { files(book).filter { !prefs.getBoolean(uploadedKey(it), false) } }
        if (waiting.isEmpty()) return
        app.account.withToken { token ->
            val existing = list(token, book)
            for (file in waiting) {
                val name = driveName(book, file)
                val metadata = JSONObject()
                    .put("name", name)
                    .put("mimeType", "application/gzip")
                    .put("parents", JSONArray().put(app.drive.folder(token, FOLDER)))
                app.account.multipart(token, metadata, gzip(file.readBytes()), "application/gzip")
                // The one it replaces, after, so there's never a moment with none.
                existing.filter { it.second == name }.forEach { (id, _) ->
                    runCatching { app.account.call("DELETE", "${GoogleAccount.API}/files/$id", token) }
                }
                markUploaded(file, true)
            }
        }
    }

    /** When each book last asked Drive, so opening the transcript doesn't ask every time. */
    private val asked = ConcurrentHashMap<String, Long>()

    /**
     * Brings [book]'s chapters from the account's Drive that this phone
     * doesn't have (made on another phone), and sends the ones it has that
     * Drive doesn't. At most every ten minutes a book. True when any came.
     */
    suspend fun syncWithDrive(book: Book): Boolean {
        if (!app.account.signedIn) return false
        val now = System.currentTimeMillis()
        if (now - (asked[book.id] ?: 0L) < 10 * 60_000L) return false
        asked[book.id] = now
        var came = false
        runCatching {
            app.account.withToken { token ->
                val here = withContext(Dispatchers.IO) { files(book).map { it.name }.toSet() }
                val prefix = "transcript-${keyFor(book)}-"
                for ((id, name) in list(token, book)) {
                    val local = name.removePrefix(prefix).removeSuffix(".gz")
                    if (!local.endsWith(".vtt") || local in here) continue
                    val body = String(gunzip(app.account.fetch("${GoogleAccount.API}/files/$id?alt=media", token)), Charsets.UTF_8)
                    val transcript = TranscriptFile.read(body) ?: continue
                    withContext(Dispatchers.IO) {
                        val dir = folder(book)
                        dir.mkdirs()
                        val file = File(dir, "${transcript.fromMs}-${transcript.toMs}.vtt")
                        file.writeText(body)
                        markUploaded(file, true)
                    }
                    came = true
                }
            }
            upload(book)
        }
        if (came) _changes.update { it + 1 }
        return came
    }

    /** The account's transcript files for [book]: id and name. */
    private suspend fun list(token: String, book: Book): List<Pair<String, String>> =
        app.account.list(token, "drive", "name contains 'transcript-${keyFor(book)}-' and trashed = false", 1000).map { it.id to it.name }

    /**
     * What 1.4 kept in Drive's hidden folder, copied to the GlassBook folder
     * once (1.5): a phone has its own chapters to send again, but one made on
     * another phone may only be there. Quiet; it picks up where it stopped if
     * it's cut off. The old files stay where they are, for a phone still on 1.4.
     */
    suspend fun moveOld(token: String) {
        if (prefs.getBoolean(KEY_MOVED, false)) return
        val old = app.account.legacyToken() ?: return
        val files = app.account.list(old, "appDataFolder", "name contains 'transcript-'", 1000)
        if (files.isNotEmpty()) {
            val there = app.account.list(token, "drive", "name contains 'transcript-' and trashed = false", 1000).mapTo(HashSet()) { it.name }
            val folder = app.drive.folder(token, FOLDER)
            for (f in files) {
                if (!there.add(f.name)) continue
                val body = app.account.fetch("${GoogleAccount.API}/files/${f.id}?alt=media", old)
                app.account.multipart(
                    token,
                    JSONObject().put("name", f.name).put("mimeType", "application/gzip").put("parents", JSONArray().put(folder)),
                    body, "application/gzip"
                )
            }
        }
        prefs.edit().putBoolean(KEY_MOVED, true).apply()
    }

    private fun gzip(bytes: ByteArray): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()

    private fun gunzip(bytes: ByteArray): ByteArray = GZIPInputStream(bytes.inputStream()).use { it.readBytes() }

    private companion object {
        const val PART_MS = 30 * 60_000L
        const val FOLDER = "Transcripts"
        const val KEY_MOVED = "moved_to_folder"
        val NUMBERS = mapOf(
            "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
            "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13,
            "fourteen" to 14, "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18,
            "nineteen" to 19, "i" to 1, "ii" to 2, "iii" to 3, "iv" to 4, "v" to 5, "vi" to 6, "vii" to 7,
            "viii" to 8, "ix" to 9, "x" to 10
        )
        val TENS = mapOf(
            "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60,
            "seventy" to 70, "eighty" to 80, "ninety" to 90
        )
    }
}
