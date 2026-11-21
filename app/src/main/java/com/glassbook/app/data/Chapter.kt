package com.glassbook.app.data

data class Chapter(
    val index: Int,
    val title: String,
    val startMs: Long,
    val endMs: Long
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0)
}

fun List<Chapter>.chapterAt(positionMs: Long): Chapter? =
    lastOrNull { positionMs >= it.startMs } ?: firstOrNull()

/**
 * Where the previous or next chapter button lands from [positionMs] (a position
 * in the whole book). Previous restarts the chapter you're in once you're more
 * than three seconds into it, and only steps back from its first moments. Null
 * when there is nowhere to go.
 *
 * One rule for every surface: the player's buttons, the notification and the
 * car all call this, so they can't disagree about what "previous" means.
 */
fun List<Chapter>.stepTarget(positionMs: Long, step: Int): Long? {
    if (isEmpty()) return if (step < 0) 0L else null
    val here = indexOfLast { positionMs >= it.startMs }.coerceAtLeast(0)
    return if (step < 0) {
        if (positionMs - this[here].startMs > 3_000) this[here].startMs
        else getOrNull(here - 1)?.startMs ?: 0L
    } else {
        getOrNull(here + 1)?.startMs
    }
}
