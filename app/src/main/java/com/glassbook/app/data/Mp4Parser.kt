package com.glassbook.app.data

import android.content.Context
import android.net.Uri
import java.io.EOFException
import java.io.InputStream

/**
 * Minimal MP4/M4B box reader.
 *
 * Reads what MediaMetadataRetriever won't hand over:
 *   - the full `ilst` tag set (©nam, ©ART, aART, ©wrt, ©alb, desc, covr)
 *   - Nero chapter lists (`chpl`)
 *   - QuickTime chapter text tracks (a `text` trak referenced via `tref`/`chap`)
 *
 * The file is read once into a byte array. M4B headers put `moov` at the front or
 * the back; we scan top-level boxes and only materialise `moov`, so a 900 MB book
 * costs a few hundred KB of memory, not 900 MB.
 */
object Mp4Parser {

    data class Tags(
        val title: String? = null,
        val album: String? = null,
        val author: String? = null,
        val narrator: String? = null,
        val description: String? = null,
        val genre: String? = null,
        val year: String? = null,
        val cover: ByteArray? = null,
        val durationMs: Long = 0L,
        val chapters: List<Chapter> = emptyList()
    )

    fun parse(context: Context, uri: Uri, durationHintMs: Long = 0L): Tags {
        return runCatching {
            val moov = readMoov(context, uri) ?: return Tags()
            val ilst = findBox(moov, listOf("udta", "meta", "ilst"), metaBox = true)
            val tags = ilst?.let { readIlst(moov, it) } ?: mutableMapOf()

            // The file's own duration. MediaMetadataRetriever returns 0 for plenty of
            // M4B files, which silently breaks the scrubber, so never rely on it alone.
            val duration = readDuration(moov).takeIf { it > 0 } ?: durationHintMs

            val chapters = readNeroChapters(moov) ?: readTextTrackChapters(moov) ?: emptyList()

            Tags(
                title = tags["©nam"] as? String,
                album = tags["©alb"] as? String,
                author = (tags["aART"] as? String) ?: (tags["©ART"] as? String),
                narrator = (tags["©wrt"] as? String)
                    ?: (tags["©ART"] as? String)?.takeIf { it != tags["aART"] },
                description = (tags["desc"] as? String) ?: (tags["©cmt"] as? String),
                genre = (tags["©gen"] as? String) ?: (tags["gnre"] as? String),
                year = tags["©day"] as? String,
                cover = tags["covr"] as? ByteArray,
                durationMs = duration,
                chapters = closeChapters(chapters, duration)
            )
        }.getOrDefault(Tags())
    }

    // ---- box plumbing ---------------------------------------------------------

    private class Box(val type: String, val start: Int, val end: Int)

    /** Reads only the `moov` box off the stream, skipping `mdat` payload. */
    private fun readMoov(context: Context, uri: Uri): ByteArray? {
        context.contentResolver.openInputStream(uri).use { stream ->
            if (stream == null) return null
            var consumed = 0L
            while (true) {
                val header = stream.readFully(8) ?: return null
                consumed += 8
                var size = header.beInt(0).toLong() and 0xFFFFFFFFL
                val type = String(header, 4, 4, Charsets.ISO_8859_1)
                var headerLen = 8L
                if (size == 1L) {
                    val large = stream.readFully(8) ?: return null
                    size = large.beLong(0)
                    headerLen = 16L
                    consumed += 8
                }
                if (size < headerLen) return null
                val payload = size - headerLen
                if (type == "moov") {
                    if (payload > MAX_MOOV) return null
                    return stream.readFully(payload.toInt())
                }
                stream.skipExactly(payload)
                consumed += payload
            }
        }
    }

    private fun children(buf: ByteArray, from: Int, to: Int): List<Box> {
        val out = mutableListOf<Box>()
        var p = from
        while (p + 8 <= to) {
            var size = buf.beInt(p).toLong() and 0xFFFFFFFFL
            val type = String(buf, p + 4, 4, Charsets.ISO_8859_1)
            var header = 8
            if (size == 1L) {
                if (p + 16 > to) break
                size = buf.beLong(p + 8)
                header = 16
            }
            if (size == 0L) size = (to - p).toLong()
            if (size < header) break
            val end = (p + size).coerceAtMost(to.toLong()).toInt()
            out += Box(type, p + header, end)
            p = end
            if (size <= 0) break
        }
        return out
    }

    /** `meta` carries 4 bytes of version/flags before its children. */
    private fun findBox(moov: ByteArray, path: List<String>, metaBox: Boolean = false): Box? {
        var scope = children(moov, 0, moov.size)
        var found: Box? = null
        for (name in path) {
            val box = scope.firstOrNull { it.type == name } ?: return null
            found = box
            val start = if (metaBox && name == "meta") box.start + 4 else box.start
            scope = children(moov, start, box.end)
        }
        return found
    }

    private fun readIlst(moov: ByteArray, ilst: Box): MutableMap<String, Any> {
        val out = mutableMapOf<String, Any>()
        for (entry in children(moov, ilst.start, ilst.end)) {
            val data = children(moov, entry.start, entry.end).firstOrNull { it.type == "data" } ?: continue
            // data box: 1 byte version, 3 bytes flags (type indicator), 4 bytes locale
            if (data.start + 8 > data.end) continue
            val typeIndicator = moov.beInt(data.start) and 0x00FFFFFF
            val payloadStart = data.start + 8
            val len = data.end - payloadStart
            if (len <= 0) continue
            when (typeIndicator) {
                1 -> out[entry.type] = String(moov, payloadStart, len, Charsets.UTF_8).trim()
                13, 14 -> out[entry.type] = moov.copyOfRange(payloadStart, data.end) // jpeg / png cover
                else -> if (entry.type == "covr") {
                    out[entry.type] = moov.copyOfRange(payloadStart, data.end)
                }
            }
        }
        return out
    }

    /** `mvhd`: movie header. Duration in `timescale` units. */
    private fun readDuration(moov: ByteArray): Long {
        val mvhd = findBox(moov, listOf("mvhd")) ?: return 0L
        if (mvhd.start + 4 > mvhd.end) return 0L
        val version = moov[mvhd.start].toInt() and 0xFF
        return runCatching {
            if (version == 1) {
                val timescale = moov.beInt(mvhd.start + 20)
                val duration = moov.beLong(mvhd.start + 24)
                if (timescale > 0) duration * 1000L / timescale else 0L
            } else {
                val timescale = moov.beInt(mvhd.start + 12)
                val duration = moov.beInt(mvhd.start + 16).toLong() and 0xFFFFFFFFL
                if (timescale > 0) duration * 1000L / timescale else 0L
            }
        }.getOrDefault(0L)
    }

    // ---- chapters -------------------------------------------------------------

    /** Nero `chpl`: timestamps in 100-nanosecond units. */
    private fun readNeroChapters(moov: ByteArray): List<Chapter>? {
        val chpl = findBox(moov, listOf("udta", "chpl")) ?: return null
        var p = chpl.start
        if (p + 4 > chpl.end) return null
        val version = moov[p].toInt() and 0xFF
        p += 4 // version + flags
        if (version >= 1) {
            if (p + 4 > chpl.end) return null
            p += 4 // reserved
        }
        if (p >= chpl.end) return null
        val count = moov[p].toInt() and 0xFF
        p += 1

        val out = mutableListOf<Chapter>()
        for (i in 0 until count) {
            if (p + 9 > chpl.end) break
            val start100ns = moov.beLong(p)
            p += 8
            val titleLen = moov[p].toInt() and 0xFF
            p += 1
            if (p + titleLen > chpl.end) break
            val title = String(moov, p, titleLen, Charsets.UTF_8).trim()
            p += titleLen
            out += Chapter(i, title.ifEmpty { "Chapter ${i + 1}" }, start100ns / 10_000L, 0L)
        }
        return out.takeIf { it.isNotEmpty() }
    }

    /** Apple style: a `text` handler track whose samples are the chapter titles. */
    private fun readTextTrackChapters(moov: ByteArray): List<Chapter>? {
        for (trak in children(moov, 0, moov.size).filter { it.type == "trak" }) {
            val mdia = children(moov, trak.start, trak.end).firstOrNull { it.type == "mdia" } ?: continue
            val mdiaKids = children(moov, mdia.start, mdia.end)

            val hdlr = mdiaKids.firstOrNull { it.type == "hdlr" } ?: continue
            if (hdlr.start + 12 > hdlr.end) continue
            val handler = String(moov, hdlr.start + 8, 4, Charsets.ISO_8859_1)
            if (handler != "text") continue

            val mdhd = mdiaKids.firstOrNull { it.type == "mdhd" } ?: continue
            val mdhdVersion = moov[mdhd.start].toInt() and 0xFF
            val timescale = if (mdhdVersion == 1) moov.beInt(mdhd.start + 20) else moov.beInt(mdhd.start + 12)
            if (timescale <= 0) continue

            val minf = mdiaKids.firstOrNull { it.type == "minf" } ?: continue
            val stbl = children(moov, minf.start, minf.end).firstOrNull { it.type == "stbl" } ?: continue
            val stblKids = children(moov, stbl.start, stbl.end)

            val starts = readStts(moov, stblKids.firstOrNull { it.type == "stts" } ?: continue, timescale)
            val sizes = readStsz(moov, stblKids.firstOrNull { it.type == "stsz" } ?: continue)
            val chunks = readChunkOffsets(moov, stblKids)
            val stsc = readStsc(moov, stblKids.firstOrNull { it.type == "stsc" } ?: continue)
            if (starts.isEmpty() || sizes.isEmpty() || chunks.isEmpty()) continue

            val offsets = sampleOffsets(sizes, chunks, stsc)
            // Titles live in mdat, which we deliberately did not read. Offsets are
            // returned so the caller can pull just those few bytes.
            return starts.mapIndexed { i, startMs ->
                Chapter(
                    index = i,
                    title = "Chapter ${i + 1}",
                    startMs = startMs,
                    endMs = 0L
                )
            }.also { pendingTextSamples = offsets.zip(sizes) }
        }
        return null
    }

    /** Byte ranges of chapter-title samples found by [readTextTrackChapters]. */
    @Volatile
    private var pendingTextSamples: List<Pair<Long, Int>> = emptyList()

    /**
     * Second pass: chapter titles sit in `mdat`, so read just those byte ranges and
     * fill in the names. Sample layout is a 2-byte big-endian length then the text.
     */
    fun fillTextTrackTitles(context: Context, uri: Uri, chapters: List<Chapter>): List<Chapter> {
        val samples = pendingTextSamples
        if (samples.isEmpty() || chapters.isEmpty()) return chapters
        return runCatching {
            context.contentResolver.openInputStream(uri).use { stream ->
                if (stream == null) return chapters
                var cursor = 0L
                val titles = mutableListOf<String>()
                for ((offset, size) in samples.sortedBy { it.first }) {
                    if (offset < cursor) { titles += ""; continue }
                    stream.skipExactly(offset - cursor)
                    val raw = stream.readFully(size) ?: break
                    cursor = offset + size
                    titles += decodeTextSample(raw)
                }
                chapters.mapIndexed { i, c ->
                    val t = titles.getOrNull(i)?.trim().orEmpty()
                    if (t.isEmpty()) c else c.copy(title = t)
                }
            }
        }.getOrDefault(chapters).also { pendingTextSamples = emptyList() }
    }

    private fun decodeTextSample(raw: ByteArray): String {
        if (raw.size < 2) return ""
        val len = ((raw[0].toInt() and 0xFF) shl 8) or (raw[1].toInt() and 0xFF)
        val safe = len.coerceAtMost(raw.size - 2)
        if (safe <= 0) return ""
        // A BOM means UTF-16.
        val body = raw.copyOfRange(2, 2 + safe)
        return if (body.size >= 2 && body[0] == 0xFE.toByte() && body[1] == 0xFF.toByte()) {
            String(body, 2, body.size - 2, Charsets.UTF_16BE)
        } else {
            String(body, Charsets.UTF_8)
        }.trim()
    }

    private fun readStts(moov: ByteArray, stts: Box, timescale: Int): List<Long> {
        val out = mutableListOf<Long>()
        var p = stts.start + 4
        if (p + 4 > stts.end) return out
        val entries = moov.beInt(p); p += 4
        var t = 0L
        repeat(entries.coerceAtMost(MAX_ENTRIES)) {
            if (p + 8 > stts.end) return@repeat
            val count = moov.beInt(p); p += 4
            val delta = moov.beInt(p); p += 4
            repeat(count.coerceAtMost(MAX_ENTRIES)) {
                out += t * 1000L / timescale
                t += delta.toLong()
            }
        }
        return out
    }

    private fun readStsz(moov: ByteArray, stsz: Box): List<Int> {
        var p = stsz.start + 4
        if (p + 8 > stsz.end) return emptyList()
        val uniform = moov.beInt(p); p += 4
        val count = moov.beInt(p); p += 4
        if (uniform != 0) return List(count.coerceAtMost(MAX_ENTRIES)) { uniform }
        val out = mutableListOf<Int>()
        repeat(count.coerceAtMost(MAX_ENTRIES)) {
            if (p + 4 > stsz.end) return@repeat
            out += moov.beInt(p); p += 4
        }
        return out
    }

    private fun readChunkOffsets(moov: ByteArray, kids: List<Box>): List<Long> {
        kids.firstOrNull { it.type == "stco" }?.let { stco ->
            var p = stco.start + 4
            if (p + 4 > stco.end) return emptyList()
            val n = moov.beInt(p); p += 4
            val out = mutableListOf<Long>()
            repeat(n.coerceAtMost(MAX_ENTRIES)) {
                if (p + 4 > stco.end) return@repeat
                out += moov.beInt(p).toLong() and 0xFFFFFFFFL; p += 4
            }
            return out
        }
        kids.firstOrNull { it.type == "co64" }?.let { co64 ->
            var p = co64.start + 4
            if (p + 4 > co64.end) return emptyList()
            val n = moov.beInt(p); p += 4
            val out = mutableListOf<Long>()
            repeat(n.coerceAtMost(MAX_ENTRIES)) {
                if (p + 8 > co64.end) return@repeat
                out += moov.beLong(p); p += 8
            }
            return out
        }
        return emptyList()
    }

    private data class StscEntry(val firstChunk: Int, val samplesPerChunk: Int)

    private fun readStsc(moov: ByteArray, stsc: Box): List<StscEntry> {
        var p = stsc.start + 4
        if (p + 4 > stsc.end) return emptyList()
        val n = moov.beInt(p); p += 4
        val out = mutableListOf<StscEntry>()
        repeat(n.coerceAtMost(MAX_ENTRIES)) {
            if (p + 12 > stsc.end) return@repeat
            val first = moov.beInt(p); p += 4
            val per = moov.beInt(p); p += 4
            p += 4 // sample description index
            out += StscEntry(first, per)
        }
        return out
    }

    private fun sampleOffsets(
        sizes: List<Int>,
        chunkOffsets: List<Long>,
        stsc: List<StscEntry>
    ): List<Long> {
        val out = mutableListOf<Long>()
        var sample = 0
        for (chunkIndex in chunkOffsets.indices) {
            val perChunk = stsc.lastOrNull { it.firstChunk <= chunkIndex + 1 }?.samplesPerChunk ?: 1
            var offset = chunkOffsets[chunkIndex]
            repeat(perChunk) {
                if (sample >= sizes.size) return out
                out += offset
                offset += sizes[sample]
                sample++
            }
        }
        return out
    }

    private fun closeChapters(chapters: List<Chapter>, durationMs: Long): List<Chapter> {
        if (chapters.isEmpty()) return chapters
        return chapters.mapIndexed { i, c ->
            val end = chapters.getOrNull(i + 1)?.startMs ?: durationMs.takeIf { it > 0 } ?: c.startMs
            c.copy(index = i, endMs = end)
        }
    }

    // ---- byte helpers ---------------------------------------------------------

    private const val MAX_MOOV = 64 * 1024 * 1024
    private const val MAX_ENTRIES = 20_000

    private fun ByteArray.beInt(at: Int): Int =
        ((this[at].toInt() and 0xFF) shl 24) or
            ((this[at + 1].toInt() and 0xFF) shl 16) or
            ((this[at + 2].toInt() and 0xFF) shl 8) or
            (this[at + 3].toInt() and 0xFF)

    private fun ByteArray.beLong(at: Int): Long =
        (beInt(at).toLong() and 0xFFFFFFFFL shl 32) or (beInt(at + 4).toLong() and 0xFFFFFFFFL)

    private fun InputStream.readFully(n: Int): ByteArray? {
        if (n < 0) return null
        val buf = ByteArray(n)
        var read = 0
        while (read < n) {
            val r = read(buf, read, n - read)
            if (r < 0) return null
            read += r
        }
        return buf
    }

    private fun InputStream.skipExactly(n: Long) {
        var left = n
        while (left > 0) {
            val skipped = skip(left)
            if (skipped <= 0) {
                if (read() < 0) throw EOFException()
                left -= 1
            } else {
                left -= skipped
            }
        }
    }
}
