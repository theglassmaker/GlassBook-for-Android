package com.glassbook.app.data

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** One day's listening: time spent, time saved, and time by book. */
data class DayStats(
    val listenedMs: Long = 0L,
    /** Book time heard beyond the clock time it took: speed and Skip silence. */
    val savedMs: Long = 0L,
    val byBook: Map<String, Long> = emptyMap()
)

/** The week History's card shows: Monday (or the locale's first day) on. */
data class WeekStats(
    /** Seven days, from the week's first; days to come are zero. */
    val days: List<Long>,
    /** Which of [days] is today. */
    val today: Int,
    val totalMs: Long,
    val savedMs: Long,
    /** The book listened to most this week, by id; blank when none. */
    val topBook: String,
    /** Days of the week so far, today included, for the daily average. */
    val daysSoFar: Int,
    /** Each day's narrow name in the phone's language (M, T, W…). */
    val labels: List<String>,
    /** Each day's full name, for the goal card when a day is picked (1.3). */
    val names: List<String> = emptyList()
)

/** Listen Now's goal card (1.2): today against the goal, and the streak. */
data class GoalStats(
    val todayMs: Long,
    val goalMs: Long,
    /** Days in a row the goal was met, through today, or through yesterday while today isn't met yet. */
    val streak: Int,
    val longest: Int,
    val week: WeekStats
) {
    val met: Boolean get() = todayMs >= goalMs
    val fraction: Float get() = if (goalMs <= 0L) 0f else (todayMs.toFloat() / goalMs).coerceIn(0f, 1f)
}

/**
 * Listening time, by day (1.0, for History's card; GlassCast 2.1's). Counted
 * from the moment 1.0 is installed: nothing before it was ever measured.
 *
 * The playback service samples every few seconds while playing ([sample]).
 * Each sample adds the clock time since the last one, and the book time that
 * passed beyond it (speed and Skip silence) as time saved. A jump in the
 * book's position larger than any speed explains is a seek and counts as
 * nothing; a pause ([pause]) drops the last sample, so the gap isn't counted.
 *
 * In one small JSON file, a day per entry, the last [KEEP_DAYS] kept.
 */
class ListenStats(context: Context) {

    private val file = File(context.filesDir, "stats.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writing = Mutex()

    private val _days = MutableStateFlow<Map<String, DayStats>>(emptyMap())
    val days: StateFlow<Map<String, DayStats>> = _days.asStateFlow()

    private var lastBook: String? = null
    private var lastClock = 0L
    private var lastPosition = 0L
    private var lastWrite = 0L

    init {
        scope.launch {
            val read = runCatching { read() }.getOrDefault(emptyMap())
            // Anything counted before the file was read is added to it.
            val counted = _days.value
            _days.value = read + counted.mapValues { (day, s) -> read[day]?.plus(s) ?: s }
        }
    }

    /** Playing book [bookId] at [positionMs] in the whole book. Called on the main thread. */
    fun sample(bookId: String, positionMs: Long) {
        val now = SystemClock.elapsedRealtime()
        if (bookId == lastBook && lastClock > 0L) {
            val clock = now - lastClock
            val heard = positionMs - lastPosition
            // A sample late by more than a minute, or a position that moved
            // backwards or further than 4× would allow, isn't listening.
            if (clock in 1..60_000 && heard in 0..clock * 4) {
                add(bookId, clock, (heard - clock).coerceAtLeast(0L))
            }
        }
        lastBook = bookId
        lastClock = now
        lastPosition = positionMs
    }

    /** Playback stopped: the next sample starts a new stretch. */
    fun pause() {
        lastClock = 0L
        save()
    }

    private fun add(bookId: String, listened: Long, saved: Long) {
        val day = dayKey(System.currentTimeMillis())
        val current = _days.value[day] ?: DayStats()
        val books = current.byBook + (bookId to (current.byBook[bookId] ?: 0L) + listened)
        _days.value = _days.value + (day to DayStats(current.listenedMs + listened, current.savedMs + saved, books))
        // At most every half minute while playing; a pause writes at once.
        val now = SystemClock.elapsedRealtime()
        if (now - lastWrite > 30_000L) save()
    }

    /** This week, for History. */
    fun week(days: Map<String, DayStats> = _days.value): WeekStats {
        val cal = Calendar.getInstance()
        val todayKey = dayKey(cal.timeInMillis)
        cal.set(Calendar.HOUR_OF_DAY, 12)
        while (cal.get(Calendar.DAY_OF_WEEK) != cal.firstDayOfWeek) cal.add(Calendar.DAY_OF_YEAR, -1)
        val dates = List(7) { i ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, i)
            c.timeInMillis
        }
        val keys = dates.map { dayKey(it) }
        val narrow = SimpleDateFormat("EEEEE", Locale.getDefault())
        val today = keys.indexOf(todayKey).coerceAtLeast(0)
        val stats = keys.mapIndexed { i, k -> if (i > today) DayStats() else days[k] ?: DayStats() }
        val books = HashMap<String, Long>()
        stats.forEach { d -> d.byBook.forEach { (id, ms) -> books[id] = (books[id] ?: 0L) + ms } }
        return WeekStats(
            days = stats.map { it.listenedMs },
            today = today,
            totalMs = stats.sumOf { it.listenedMs },
            savedMs = stats.sumOf { it.savedMs },
            topBook = books.maxByOrNull { it.value }?.key.orEmpty(),
            daysSoFar = today + 1,
            labels = dates.map { narrow.format(java.util.Date(it)) },
            names = dates.map { SimpleDateFormat("EEEE", Locale.getDefault()).format(java.util.Date(it)) }
        )
    }

    /**
     * Today against a daily goal of [goalMinutes], and the streak: the days
     * in a row it was met. A streak isn't broken until a whole day passes
     * without meeting it, so this morning still shows yesterday's.
     */
    fun goal(goalMinutes: Int, days: Map<String, DayStats> = _days.value): GoalStats {
        val goalMs = goalMinutes * 60_000L
        fun met(at: Calendar) = (days[dayKey(at.timeInMillis)]?.listenedMs ?: 0L) >= goalMs
        val cal = Calendar.getInstance()
        val todayMs = days[dayKey(cal.timeInMillis)]?.listenedMs ?: 0L
        var streak = if (todayMs >= goalMs) 1 else 0
        cal.add(Calendar.DAY_OF_YEAR, -1)
        while (streak < KEEP_DAYS && met(cal)) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        // The longest run in what's kept, oldest day first.
        var longest = 0
        var run = 0
        val walk = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -(KEEP_DAYS - 1)) }
        repeat(KEEP_DAYS) {
            run = if (met(walk)) run + 1 else 0
            if (run > longest) longest = run
            walk.add(Calendar.DAY_OF_YEAR, 1)
        }
        return GoalStats(todayMs, goalMs, streak, maxOf(longest, streak), week(days))
    }

    private fun save() {
        lastWrite = SystemClock.elapsedRealtime()
        val snapshot = _days.value
        scope.launch {
            writing.withLock { runCatching { write(snapshot) } }
        }
    }

    private fun read(): Map<String, DayStats> {
        if (!file.exists()) return emptyMap()
        val root = JSONObject(file.readText())
        val out = HashMap<String, DayStats>()
        root.keys().forEach { day ->
            val o = root.optJSONObject(day) ?: return@forEach
            val books = o.optJSONObject("books")
            val byBook = HashMap<String, Long>()
            books?.keys()?.forEach { id -> byBook[id] = books.optLong(id) }
            out[day] = DayStats(o.optLong("ms"), o.optLong("saved"), byBook)
        }
        return out
    }

    private fun write(days: Map<String, DayStats>) {
        val kept = days.keys.sortedDescending().take(KEEP_DAYS).toSet()
        val root = JSONObject()
        days.filterKeys { it in kept }.forEach { (day, s) ->
            root.put(day, JSONObject().apply {
                put("ms", s.listenedMs)
                put("saved", s.savedMs)
                put("books", JSONObject().apply { s.byBook.forEach { (id, ms) -> put(id, ms) } })
            })
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(root.toString())
            tmp.delete()
        }
    }

    private fun DayStats.plus(other: DayStats): DayStats {
        val books = HashMap(byBook)
        other.byBook.forEach { (id, ms) -> books[id] = (books[id] ?: 0L) + ms }
        return DayStats(listenedMs + other.listenedMs, savedMs + other.savedMs, books)
    }

    private companion object {
        const val KEEP_DAYS = 400
        private val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fun dayKey(at: Long): String = synchronized(format) { format.format(java.util.Date(at)) }
    }
}
