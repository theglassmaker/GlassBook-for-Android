package com.glassbook.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File

/**
 * Covers live on disk, not in the library JSON — keeps the index small.
 *
 * Two things matter for performance and both were wrong before:
 *
 * 1. Decoding is downsampled to roughly the size actually drawn. A list row
 *    shows a 64dp thumbnail; decoding a 1500px jacket for it wastes ~9MB and
 *    several milliseconds each.
 * 2. The same path returns the *same* Bitmap instance. Handing Compose a fresh
 *    object every call makes every row look changed, so it recomposes, so it
 *    decodes again — a loop that gets worse with each book added.
 */
class CoverStore(context: Context) {

    private val dir = File(context.filesDir, DIR).apply { mkdirs() }

    /*
     * Sized by the heap: a sixth of what this app may use, between 8 and 64MB.
     * A quarter was generous on a phone and greedy on a tablet that shows
     * twice as many covers at twice the size, where the cache would grow until
     * the system started trimming the app instead.
     */
    private val cache = object : LruCache<String, Bitmap>(
        ((Runtime.getRuntime().maxMemory() / 1024) / 6).toInt().coerceIn(8 * 1024, 64 * 1024)
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    /**
     * Written to a *new* filename each time, not `{bookId}.img`.
     *
     * Re-matching a book replaced the bytes at a fixed path, so `coverPath` never
     * changed — and every cache keyed on that path (the decoded bitmap here, the
     * extracted palette in the UI) kept serving the old artwork's data. New
     * artwork, same key, stale colours. A changing path invalidates all of them
     * for free.
     */
    fun save(bookId: String, bytes: ByteArray): String? = runCatching {
        dir.listFiles()?.filter { it.name.startsWith("$bookId-") || it.name == "$bookId.img" }
            ?.forEach { old ->
                evict(old.absolutePath)
                old.delete()
            }
        val file = File(dir, "$bookId-${System.currentTimeMillis()}.img")
        file.writeBytes(bytes)
        evict(file.absolutePath)
        file.absolutePath
    }.getOrNull()

    /** The cover as a JPEG at most [px] a side, for Drive. */
    fun smaller(path: String?, px: Int): ByteArray? = runCatching {
        val bitmap = load(path, px) ?: return null
        val k = px.toFloat() / maxOf(bitmap.width, bitmap.height)
        val small = if (k >= 1f) bitmap else Bitmap.createScaledBitmap(bitmap, (bitmap.width * k).toInt(), (bitmap.height * k).toInt(), true)
        java.io.ByteArrayOutputStream().use { out ->
            small.compress(Bitmap.CompressFormat.JPEG, 86, out)
            out.toByteArray()
        }
    }.getOrNull()

    /** Raw bytes, for handing artwork to the media session. */
    fun bytes(path: String?): ByteArray? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { file.readBytes() }.getOrNull()
    }

    /**
     * Decoded at [targetPx] or the next power-of-two above it. Cached by path and
     * size, so repeated calls are a map lookup rather than a decode.
     *
     * Still touches disk on a miss — call it off the main thread.
     */
    fun load(path: String?, targetPx: Int = 512): Bitmap? {
        if (path.isNullOrBlank()) return null
        val key = "$path@$targetPx"
        cache.get(key)?.let { return it }

        val file = File(path)
        if (!file.exists()) return null

        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)

            var sample = 1
            var w = bounds.outWidth
            var h = bounds.outHeight
            while (w / 2 >= targetPx && h / 2 >= targetPx) {
                w /= 2; h /= 2; sample *= 2
            }

            BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565.takeIf { targetPx <= 256 }
                    ?: Bitmap.Config.ARGB_8888
            })
        }.getOrNull()?.also { cache.put(key, it) }
    }

    /** Cache-only lookup. Safe on the main thread; returns null on a miss. */
    fun peek(path: String?, targetPx: Int = 512): Bitmap? {
        if (path.isNullOrBlank()) return null
        return cache.get("$path@$targetPx")
    }

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        evict(path)
        runCatching { File(path).delete() }
    }

    companion object {
        /** The folder under filesDir, shared with [CoverProvider]. */
        const val DIR = "covers"
    }

    private fun evict(path: String) {
        cache.snapshot().keys
            .filter { it.startsWith("$path@") }
            .forEach { cache.remove(it) }
    }
}
