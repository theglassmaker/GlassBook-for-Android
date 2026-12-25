package com.glassbook.app.player

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The sleep timer's target, shared by the UI and [PlaybackService].
 *
 * The counting, the fade and the pause all happen in the service, which keeps
 * running with the screen off and the activity gone. This object only holds
 * what was asked for. It's a process-wide object rather than a pair of session
 * commands because the service runs in the app's own process; the old version
 * passed the deadline through session extras and had to read it back on every
 * poll.
 *
 * Deadlines are on [SystemClock.elapsedRealtime], which keeps counting in deep
 * sleep and doesn't jump when the wall clock is changed.
 */
object SleepTimer {

    /** Wall-clock deadline, or null when nothing is armed by minutes. */
    private val _endsAtMs = MutableStateFlow<Long?>(null)
    val endsAtMs: StateFlow<Long?> = _endsAtMs.asStateFlow()

    /**
     * Stop at the end of the chapter that's playing. The service turns this
     * into a position in the book on its next tick ([chapterTargetMs]), so the
     * timer doesn't keep moving out as playback crosses into the next chapter,
     * and works out the time left at the current speed: at 1.5× the chapter
     * ends two thirds as soon.
     */
    private val _endOfChapter = MutableStateFlow(false)
    val endOfChapter: StateFlow<Boolean> = _endOfChapter.asStateFlow()

    /** The book position end of chapter stops at, once the service has resolved it. */
    @Volatile
    var chapterTargetMs: Long? = null
        private set

    /** Time left as the service last measured it, rounded to the second, for display. */
    private val _remainingMs = MutableStateFlow<Long?>(null)
    val remainingMs: StateFlow<Long?> = _remainingMs.asStateFlow()

    /** What a shake re-arms: the same minutes, or the end of the next chapter. The rail starts here too. */
    var lastMinutes = 0
        private set
    private var lastWasChapter = false

    /** Mirrored from Settings by the app; read by the service. */
    private val _shakeEnabled = MutableStateFlow(false)
    val shakeEnabled: StateFlow<Boolean> = _shakeEnabled.asStateFlow()

    fun setShakeEnabled(enabled: Boolean) {
        _shakeEnabled.value = enabled
    }

    val isArmed: Boolean
        get() = _endsAtMs.value != null || _endOfChapter.value

    fun armMinutes(minutes: Int) {
        lastMinutes = minutes
        lastWasChapter = false
        _endOfChapter.value = false
        chapterTargetMs = null
        _endsAtMs.value = SystemClock.elapsedRealtime() + minutes * 60_000L
        _remainingMs.value = minutes * 60_000L
    }

    fun armEndOfChapter() {
        lastWasChapter = true
        _endsAtMs.value = null
        chapterTargetMs = null
        _endOfChapter.value = true
    }

    /** Re-arm whatever was last chosen, for shake to restart. */
    fun rearm() {
        if (lastWasChapter) armEndOfChapter()
        else armMinutes(lastMinutes.takeIf { it > 0 } ?: DEFAULT_MINUTES)
    }

    fun cancel() {
        _endsAtMs.value = null
        _endOfChapter.value = false
        chapterTargetMs = null
        _remainingMs.value = null
    }

    // ---- written by the service ----

    internal fun resolveChapterTarget(positionMs: Long) {
        chapterTargetMs = positionMs
    }

    internal fun publishRemaining(ms: Long?) {
        val rounded = ms?.let { (it + 999) / 1_000 * 1_000 }
        if (_remainingMs.value != rounded) _remainingMs.value = rounded
    }

    /** Milliseconds left on a minutes timer, or null when none is armed. */
    fun clockRemainingMs(): Long? =
        _endsAtMs.value?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0L) }

    private const val DEFAULT_MINUTES = 15
}
