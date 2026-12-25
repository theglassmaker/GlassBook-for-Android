package com.glassbook.app.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One run of on-device transcription, measured (1.4): how fast against the
 * audio's own length, what it cost in battery, and how hot the phone got.
 * This is the speed test the rest waits on: whether a whole book in the
 * background is an hour's work or a day's.
 */
data class SpeedRecord(
    val at: Long,
    val book: String,
    val chapter: String,
    val model: String,
    val threads: Int,
    /** How long the audio was. */
    val audioMs: Long,
    /** Reading and decoding it, apart from recognizing. */
    val readMs: Long,
    /** Recognizing, apart from reading. */
    val recognizeMs: Long,
    val words: Int,
    val batteryStart: Int,
    val batteryEnd: Int,
    /** The battery's temperature, °C. */
    val tempStart: Float,
    val tempEnd: Float,
    /** PowerManager's thermal status (0 none to 6 shutdown); -1 before Android 10. */
    val thermalStart: Int,
    val thermalMax: Int,
    val thermalEnd: Int,
    val charging: Boolean,
    /** Stopped partway because the phone got too hot. */
    val stoppedHot: Boolean,
    val device: String = "${Build.MANUFACTURER} ${Build.MODEL}",
    val chip: String = if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE,
    val cores: Int = Runtime.getRuntime().availableProcessors()
) {
    /** Times faster than real time, all told. */
    val speed: Float get() = if (readMs + recognizeMs <= 0) 0f else audioMs.toFloat() / (readMs + recognizeMs)

    /** Times faster than real time, recognizing alone. */
    val recognizeSpeed: Float get() = if (recognizeMs <= 0) 0f else audioMs.toFloat() / recognizeMs

    fun toJson(): JSONObject = JSONObject()
        .put("at", at).put("book", book).put("chapter", chapter).put("model", model).put("threads", threads)
        .put("audioMs", audioMs).put("readMs", readMs).put("recognizeMs", recognizeMs).put("words", words)
        .put("batteryStart", batteryStart).put("batteryEnd", batteryEnd)
        .put("tempStart", tempStart.toDouble()).put("tempEnd", tempEnd.toDouble())
        .put("thermalStart", thermalStart).put("thermalMax", thermalMax).put("thermalEnd", thermalEnd)
        .put("charging", charging).put("stoppedHot", stoppedHot)
        .put("device", device).put("chip", chip).put("cores", cores)

    /** As plain lines, for reading or pasting. */
    fun describe(): String = buildString {
        append("$device, $chip, $cores cores\n")
        append("$model, $threads threads\n")
        append("$book: $chapter\n")
        append(String.format(java.util.Locale.US, "%.1fx real time (%.1fx recognizing alone)\n", speed, recognizeSpeed))
        append("Audio ${minutes(audioMs)}, read ${minutes(readMs)}, recognized ${minutes(recognizeMs)}, $words words\n")
        append("Battery $batteryStart% to $batteryEnd%${if (charging) ", charging" else ""}\n")
        append(String.format(java.util.Locale.US, "Battery %.1f to %.1f °C\n", tempStart, tempEnd))
        append("Thermal $thermalStart to $thermalEnd, highest $thermalMax")
        if (stoppedHot) append(", stopped hot")
    }

    private fun minutes(ms: Long) = String.format(java.util.Locale.US, "%d:%02d", ms / 60_000, (ms / 1000) % 60)

    companion object {
        fun from(o: JSONObject) = SpeedRecord(
            at = o.optLong("at"), book = o.optString("book"), chapter = o.optString("chapter"),
            model = o.optString("model"), threads = o.optInt("threads"), audioMs = o.optLong("audioMs"),
            readMs = o.optLong("readMs"), recognizeMs = o.optLong("recognizeMs"), words = o.optInt("words"),
            batteryStart = o.optInt("batteryStart"), batteryEnd = o.optInt("batteryEnd"),
            tempStart = o.optDouble("tempStart").toFloat(), tempEnd = o.optDouble("tempEnd").toFloat(),
            thermalStart = o.optInt("thermalStart"), thermalMax = o.optInt("thermalMax"), thermalEnd = o.optInt("thermalEnd"),
            charging = o.optBoolean("charging"), stoppedHot = o.optBoolean("stoppedHot"),
            device = o.optString("device"), chip = o.optString("chip"), cores = o.optInt("cores")
        )
    }
}

/** The phone's readings, for a [SpeedRecord]. */
object PhoneState {
    fun battery(context: Context): Int =
        (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1

    private fun sticky(context: Context): Intent? =
        runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()

    fun temperature(context: Context): Float =
        (sticky(context)?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f

    fun charging(context: Context): Boolean =
        (sticky(context)?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0

    fun thermal(context: Context): Int =
        if (Build.VERSION.SDK_INT >= 29) {
            (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.currentThermalStatus ?: -1
        } else {
            -1
        }

    /** Severe or worse: time to stop and let the phone cool. */
    fun tooHot(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 29 && thermal(context) >= PowerManager.THERMAL_STATUS_SEVERE
}

/** Every speed test run on this phone, newest first, kept in the app's files. */
class SpeedLog(context: Context) {
    private val file = File(context.filesDir, "lab/speed-tests.json")

    private val _records = MutableStateFlow(read())
    val records: StateFlow<List<SpeedRecord>> = _records.asStateFlow()

    private fun read(): List<SpeedRecord> = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(SpeedRecord::from) }
    }.getOrDefault(emptyList())

    @Synchronized
    fun add(record: SpeedRecord) {
        val all = listOf(record) + _records.value
        file.parentFile?.mkdirs()
        file.writeText(JSONArray().apply { all.take(50).forEach { put(it.toJson()) } }.toString())
        _records.value = all.take(50)
    }
}
