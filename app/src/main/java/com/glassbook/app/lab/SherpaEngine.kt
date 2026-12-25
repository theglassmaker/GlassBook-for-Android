package com.glassbook.app.lab

import com.glassbook.app.data.SpeechEngine
import com.glassbook.app.data.SpeechKind
import com.glassbook.app.data.SpeechModel
import com.glassbook.app.data.SpeechSegment
import com.glassbook.app.data.SpeechSession
import com.glassbook.app.data.TranscriptWord
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File

/**
 * sherpa-onnx (Apache 2.0) as GlassBook's engine on the phone (1.4). Silero
 * VAD cuts the audio at silences
 * into stretches of up to 20 seconds; each is recognized on its own, so the
 * lines' times are the stretches' and, where the model gives token times
 * (Parakeet, SenseVoice), each word's.
 *
 * Found by name from SpeechEngine.engine. Its native library loads with
 * the first model opened.
 */
class SherpaEngine : SpeechEngine {

    override fun open(model: SpeechModel, dir: File, vad: File, threads: Int): SpeechSession {
        fun path(name: String) = File(dir, name).path
        val modelConfig = when (model.kind) {
            SpeechKind.MOONSHINE -> OfflineModelConfig(
                moonshine = OfflineMoonshineModelConfig(
                    preprocessor = path("preprocess.onnx"),
                    encoder = path("encode.int8.onnx"),
                    uncachedDecoder = path("uncached_decode.int8.onnx"),
                    cachedDecoder = path("cached_decode.int8.onnx")
                ),
                tokens = path("tokens.txt"),
                numThreads = threads
            )
            SpeechKind.TRANSDUCER -> OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = path("encoder.int8.onnx"),
                    decoder = path("decoder.int8.onnx"),
                    joiner = path("joiner.int8.onnx")
                ),
                tokens = path("tokens.txt"),
                modelType = "nemo_transducer",
                numThreads = threads
            )
            SpeechKind.WHISPER -> OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = path("base-encoder.int8.onnx"),
                    decoder = path("base-decoder.int8.onnx"),
                    language = "",
                    task = "transcribe"
                ),
                tokens = path("base-tokens.txt"),
                modelType = "whisper",
                numThreads = threads
            )
            SpeechKind.SENSE_VOICE -> OfflineModelConfig(
                senseVoice = OfflineSenseVoiceModelConfig(
                    model = path("model.int8.onnx"),
                    language = "auto",
                    useInverseTextNormalization = true
                ),
                tokens = path("tokens.txt"),
                numThreads = threads
            )
        }
        val recognizer = OfflineRecognizer(
            config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = RATE, featureDim = 80),
                modelConfig = modelConfig
            )
        )
        val detector = try {
            Vad(
                config = VadModelConfig(
                    sileroVadModelConfig = SileroVadModelConfig(
                        model = vad.path,
                        threshold = 0.5f,
                        minSilenceDuration = 0.25f,
                        minSpeechDuration = 0.25f,
                        windowSize = WINDOW,
                        maxSpeechDuration = 20f
                    ),
                    sampleRate = RATE,
                    numThreads = 1
                )
            )
        } catch (e: Throwable) {
            recognizer.release()
            throw e
        }
        return Session(recognizer, detector)
    }

    private class Session(private val recognizer: OfflineRecognizer, private val vad: Vad) : SpeechSession {
        /** The detector takes whole windows; what's left of a chunk waits here for the next. */
        private val pending = FloatArray(WINDOW)
        private var held = 0

        override fun accept(samples: FloatArray): List<SpeechSegment> {
            var i = 0
            while (i < samples.size) {
                val n = minOf(WINDOW - held, samples.size - i)
                System.arraycopy(samples, i, pending, held, n)
                held += n
                i += n
                if (held == WINDOW) {
                    vad.acceptWaveform(pending.copyOf())
                    held = 0
                }
            }
            return drain()
        }

        override fun finish(): List<SpeechSegment> {
            if (held > 0) {
                vad.acceptWaveform(pending.copyOf(held))
                held = 0
            }
            vad.flush()
            return drain()
        }

        private fun drain(): List<SpeechSegment> {
            val out = ArrayList<SpeechSegment>()
            while (!vad.empty()) {
                val segment = vad.front()
                vad.pop()
                recognize(segment.start, segment.samples)?.let(out::add)
            }
            return out
        }

        private fun recognize(startSample: Long, samples: FloatArray): SpeechSegment? {
            if (samples.isEmpty()) return null
            val stream = recognizer.createStream()
            try {
                stream.acceptWaveform(samples, RATE)
                recognizer.decode(stream)
                val result = recognizer.getResult(stream)
                val text = clean(result.text)
                if (text.isEmpty()) return null
                val startMs = startSample * 1000L / RATE
                val endMs = startMs + samples.size * 1000L / RATE
                return SpeechSegment(
                    startMs = startMs,
                    endMs = endMs,
                    text = text,
                    words = words(result.tokens, result.timestamps, startMs, endMs),
                    language = clean(result.lang).lowercase()
                )
            } finally {
                stream.release()
            }
        }

        override fun close() {
            runCatching { vad.release() }
            runCatching { recognizer.release() }
        }
    }

    companion object {
        private const val RATE = 16_000
        private const val WINDOW = 512

        /** SenseVoice's tags ("<|en|><|NEUTRAL|>") and stray spaces off. */
        private fun clean(text: String) = text.replace(Regex("<\\|[^|]*\\|>"), "").replace(Regex("\\s+"), " ").trim()

        /**
         * Words from the model's tokens and their times (seconds into the
         * stretch): a token starting with a space or "▁" starts a word, the
         * rest join the one before. Empty when the model gives no times.
         */
        private fun words(tokens: Array<String>, times: FloatArray, startMs: Long, endMs: Long): List<TranscriptWord> {
            if (tokens.isEmpty() || tokens.size != times.size) return emptyList()
            val starts = ArrayList<Pair<Long, StringBuilder>>()
            tokens.forEachIndexed { i, token ->
                if (token.startsWith("<|") || token.isEmpty()) return@forEachIndexed
                val fresh = token.startsWith(' ') || token.startsWith('▁') || starts.isEmpty()
                val piece = token.trimStart(' ', '▁')
                val at = startMs + (times[i] * 1000).toLong()
                if (fresh) starts += at to StringBuilder(piece) else starts.last().second.append(piece)
            }
            val words = starts.filter { it.second.isNotBlank() }
            return words.mapIndexed { i, (at, text) ->
                TranscriptWord(at, words.getOrNull(i + 1)?.first ?: endMs, text.toString())
            }
        }
    }
}
