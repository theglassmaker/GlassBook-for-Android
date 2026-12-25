package com.glassbook.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Speech recognition on the phone (1.4), no service and no key: a model the
 * phone downloads once, run by an engine that cuts the audio at silences and
 * recognizes each stretch.
 *
 * The engine is sherpa-onnx (Apache 2.0), in every build since 1.4's speed
 * tests: about 10 MB of native code per ABI in the APK, compressed. Where
 * its library can't load (an emulator without its ABI), opening a model
 * fails and the chapter says so; nothing crashes.
 */
interface SpeechEngine {
    /** Opens [model], whose files are in [dir], with the voice detector at [vad]. */
    fun open(model: SpeechModel, dir: File, vad: File, threads: Int): SpeechSession

    companion object {
        /** The engine, found by name so the rest of the app doesn't depend on its classes. */
        val engine: SpeechEngine? by lazy {
            runCatching {
                Class.forName("com.glassbook.app.lab.SherpaEngine").getDeclaredConstructor().newInstance() as SpeechEngine
            }.getOrNull()
        }
    }
}

/** A recognizer at work on one stream of 16 kHz mono audio. Not thread-safe. */
interface SpeechSession : AutoCloseable {
    /** Takes the next samples; gives back the stretches of speech finished so far. */
    fun accept(samples: FloatArray): List<SpeechSegment>

    /** The end of the audio: whatever speech is left. */
    fun finish(): List<SpeechSegment>
}

/** A stretch of speech, in the stream's own time. */
data class SpeechSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    /** Each word's times, where the model gives token times; empty otherwise. */
    val words: List<TranscriptWord> = emptyList(),
    val language: String = ""
)

/** How a model's files are put together, for the engine. */
enum class SpeechKind { MOONSHINE, TRANSDUCER, WHISPER, SENSE_VOICE }

/**
 * A model the phone can download (1.4). Each comes from its own repository
 * at a fixed commit, so the files are always the ones tested against.
 */
enum class SpeechModel(
    val id: String,
    val label: String,
    val kind: SpeechKind,
    /** English only, or many languages. */
    val english: Boolean,
    val repo: String,
    val commit: String,
    /** File names and their sizes in bytes, which a download is checked against. */
    val files: List<Pair<String, Long>>
) {
    /** Fastest, English. No word times: they're spread across each line. */
    MOONSHINE_TINY(
        "moonshine-tiny", "Moonshine Tiny", SpeechKind.MOONSHINE, english = true,
        repo = "csukuangfj/sherpa-onnx-moonshine-tiny-en-int8",
        commit = "bf2b762c076d8ea61e2af0b3851c9564fb77552e",
        files = listOf(
            "preprocess.onnx" to 6_800_738L,
            "encode.int8.onnx" to 18_249_187L,
            "uncached_decode.int8.onnx" to 53_216_096L,
            "cached_decode.int8.onnx" to 45_264_830L,
            "tokens.txt" to 436_688L
        )
    ),

    /** Most accurate in English, with word times. Large. */
    PARAKEET(
        "parakeet-tdt-0.6b-v2", "Parakeet", SpeechKind.TRANSDUCER, english = true,
        repo = "csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8",
        commit = "84b478d541cdbf0c296a7ab5f1e20a6f8f998114",
        files = listOf(
            "encoder.int8.onnx" to 652_282_309L,
            "decoder.int8.onnx" to 7_257_753L,
            "joiner.int8.onnx" to 1_739_080L,
            "tokens.txt" to 9_384L
        )
    ),

    /** Many languages, Korean among them. */
    WHISPER_BASE(
        "whisper-base", "Whisper Base", SpeechKind.WHISPER, english = false,
        repo = "csukuangfj/sherpa-onnx-whisper-base",
        commit = "bb53ee204431c90d314c1cc08d28d23e5b7927cc",
        files = listOf(
            "base-encoder.int8.onnx" to 29_120_534L,
            "base-decoder.int8.onnx" to 130_672_026L,
            "base-tokens.txt" to 816_730L
        )
    ),

    /** Chinese, English, Japanese, Korean and Cantonese, and quick. */
    SENSE_VOICE(
        "sense-voice", "SenseVoice", SpeechKind.SENSE_VOICE, english = false,
        repo = "csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17",
        commit = "2365baeacb507f821a0c8120fcee3d484dba7a07",
        files = listOf(
            "model.int8.onnx" to 239_233_841L,
            "tokens.txt" to 315_894L
        )
    );

    val bytes: Long get() = files.sumOf { it.second }

    companion object {
        fun of(id: String): SpeechModel? = entries.firstOrNull { it.id == id }
    }
}

/**
 * The models on the phone (1.4): downloaded on first use into the app's own
 * files, never in the APK, and checked by size. The voice detector (Silero
 * VAD, 2 MB) comes with the first model.
 */
object SpeechModels {

    private const val VAD_REPO = "csukuangfj/vad"
    private const val VAD_COMMIT = "fba88cd2e921609e7675c3aaf51e0b9b295da4bc"
    private const val VAD_FILE = "silero_vad.onnx"
    private const val VAD_BYTES = 1_807_522L

    fun dir(context: Context, model: SpeechModel) = File(context.filesDir, "models/${model.id}")

    fun vad(context: Context) = File(context.filesDir, "models/$VAD_FILE")

    fun isReady(context: Context, model: SpeechModel): Boolean =
        vad(context).length() == VAD_BYTES &&
            model.files.all { (name, size) -> File(dir(context, model), name).length() == size }

    fun delete(context: Context, model: SpeechModel) {
        dir(context, model).deleteRecursively()
    }

    /** What's downloaded, in bytes. */
    fun used(context: Context): Long =
        File(context.filesDir, "models").walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /**
     * Downloads what's missing of [model], reporting the share done. Files
     * already whole are kept, so a download cut off picks up where it was.
     */
    suspend fun download(context: Context, model: SpeechModel, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val jobs = buildList {
            add(Triple(url(VAD_REPO, VAD_COMMIT, VAD_FILE), vad(context), VAD_BYTES))
            model.files.forEach { (name, size) -> add(Triple(url(model.repo, model.commit, name), File(dir(context, model), name), size)) }
        }
        val total = jobs.sumOf { it.third }.toFloat()
        var done = jobs.filter { (_, file, size) -> file.length() == size }.sumOf { it.third }
        onProgress(done / total)
        for ((url, file, size) in jobs) {
            if (file.length() == size) continue
            file.parentFile?.mkdirs()
            val part = File(file.path + ".part")
            part.delete()
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "GlassBook (Android)")
                }
                if (conn.responseCode !in 200..299) throw IOException("${conn.responseCode}")
                conn.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(1 shl 16)
                        var got = 0L
                        var last = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            got += n
                            if (got - last > 2_000_000L) {
                                last = got
                                onProgress((done + got) / total)
                            }
                        }
                    }
                }
                if (part.length() != size) throw IOException("size")
                if (!part.renameTo(file)) throw IOException("rename")
                done += size
                onProgress(done / total)
            } finally {
                conn?.disconnect()
                part.delete()
            }
        }
    }

    private fun url(repo: String, commit: String, name: String) = "https://huggingface.co/$repo/resolve/$commit/$name"
}
