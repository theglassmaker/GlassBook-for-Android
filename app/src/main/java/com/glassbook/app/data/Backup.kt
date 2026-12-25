package com.glassbook.app.data

import android.net.Uri
import android.os.Build
import com.glassbook.app.GlassBookApp
import com.glassbook.app.ui.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** What a backup holds, for the sheet that asks before restoring it. */
data class BackupSummary(val books: Int, val bookmarks: Int, val createdAt: Long, val device: String)

/** Where a backup or restore stands, for Settings. */
sealed interface BackupStatus {
    data object Idle : BackupStatus
    data class Working(val label: String) : BackupStatus
    data class Done(val message: String) : BackupStatus
    data class Failed(val message: String) : BackupStatus
}

/**
 * Everything worth keeping when moving to a new phone, as one JSON file you
 * save where you like (1.0, Settings > Backup): each book's place, speed,
 * bookmarks and collection, what Match online found, Want to Listen and the
 * books you said no to, collections' own covers, and the settings.
 *
 * Not the audio (it's yours already, wherever you keep it) and not the
 * folders (a new phone has to be given them again). Nothing leaves the phone
 * except as the file you save.
 *
 * Restoring merges rather than replaces. A book already here takes the
 * backup's place only if it was listened to more recently there; a book not
 * here yet takes it when its file is added (LibraryStore.restore).
 */
class BackupManager(private val app: GlassBookApp) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _status = MutableStateFlow<BackupStatus>(BackupStatus.Idle)
    val status: StateFlow<BackupStatus> = _status.asStateFlow()

    fun clearStatus() {
        if (_status.value !is BackupStatus.Working) _status.value = BackupStatus.Idle
    }

    internal fun setStatus(status: BackupStatus) {
        _status.value = status
    }

    // ------------------------------------------------------------- writing

    suspend fun build(): String {
        val library = app.library
        library.awaitLoaded()
        // Books not added again since the last restore are kept too, so a
        // backup made on the new phone before they're back doesn't lose them.
        val books = library.books.value.map(SavedBook::of) + library.pending()
        val wishlist = app.wishlist.toJson()
        val covers = app.collectionArt.toJson()
        val s = app.settings
        return withContext(Dispatchers.Default) {
            JSONObject().apply {
                put("app", "GlassBook")
                put("format", FORMAT)
                put("version", appVersion())
                put("createdAt", System.currentTimeMillis())
                put("device", deviceName())
                put("books", JSONArray().apply { books.forEach { put(it.toJson()) } })
                put("wishlist", wishlist)
                put("collectionCovers", covers)
                put("settings", JSONObject().apply {
                    put("theme", s.theme.value.name)
                    put("look", s.look.value.name)
                    put("glassLiquid", s.glassLiquid.value)
                    put("backgrounds", JSONObject().apply { Look.entries.forEach { put(it.name, s.backgroundOf(it).name) } })
                    put("weatherSky", s.weatherSky.value?.name.orEmpty())
                    put("weatherReal", s.weatherReal.value)
                    put("weatherColoring", s.weatherColoring.value)
                    put("backgroundMotion", s.backgroundMotion.value)
                    put("dynamicColor", s.dynamicColor.value)
                    put("customColorOn", s.customColorOn.value)
                    put("customColor", s.customColor.value)
                    put("adaptiveTabBar", s.adaptiveTabBar.value)
                    put("sort", s.sort.value.name)
                    put("group", s.group.value.name)
                    put("gridSize", s.gridSize.value.name)
                    put("shake", s.shakeToRestart.value)
                    put("skipSeconds", s.skipSeconds.value)
                    put("skipSilence", s.skipSilence.value)
                    put("voiceBoost", s.voiceBoost.value)
                    put("dailyGoal", s.dailyGoal.value)
                    put("autoMatch", s.autoMatch.value)
                    put("matchChapters", s.matchChapters.value)
                    put("showStreak", s.showStreak.value)
                    put("showGoal", s.showGoal.value)
                    put("waveLine", s.waveLine.value)
                    put("fullCover", s.fullCover.value)
                    put("simplePlayer", s.simplePlayer.value)
                    put("simpleMenu", s.simpleMenu.value)
                    put("coverTitles", s.coverTitles.value)
                    put("scrubWholeBook", s.scrubWholeBook.value)
                    put("hideStatusBar", s.hideStatusBar.value)
                    put("amoledBlack", s.amoledBlack.value)
                    put("haptics", s.haptics.value)
                    put("hapticStrength", s.hapticStrength.value.name)
                })
            }.toString()
        }
    }

    /** Saves a backup to the file picked in the system's Save dialog. */
    fun saveTo(uri: Uri) {
        if (_status.value is BackupStatus.Working) return
        scope.launch {
            _status.value = BackupStatus.Working(tr("Saving backup…"))
            val result = runCatching {
                val json = build()
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray()) }
                        ?: error("no stream")
                }
            }
            _status.value = if (result.isSuccess) BackupStatus.Done(tr("Backup saved"))
            else BackupStatus.Failed(tr("Couldn't save the backup"))
        }
    }

    /** Reads a backup file that was picked; null if it isn't one. */
    suspend fun readFile(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            app.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > MAX_BYTES) null else String(bytes, Charsets.UTF_8)
            }
        }.getOrNull()?.takeIf { summarize(it) != null }
    }

    // ------------------------------------------------------------- reading

    fun summarize(json: String): BackupSummary? = runCatching {
        val root = JSONObject(json)
        if (root.optString("app") != "GlassBook") return null
        val books = root.optJSONArray("books") ?: JSONArray()
        val marks = (0 until books.length()).sumOf { books.optJSONObject(it)?.optJSONArray("bookmarks")?.length() ?: 0 }
        BackupSummary(books.length(), marks, root.optLong("createdAt"), root.optString("device"))
    }.getOrNull()

    fun restore(json: String) {
        if (_status.value is BackupStatus.Working) return
        scope.launch {
            _status.value = BackupStatus.Working(tr("Restoring…"))
            val result = runCatching { restoreNow(json) }
            _status.value = result.fold(
                onSuccess = { waiting ->
                    when (waiting) {
                        0 -> BackupStatus.Done(tr("Backup restored"))
                        1 -> BackupStatus.Done(tr("Backup restored · 1 book picks up its place once it's added"))
                        else -> BackupStatus.Done(tr("Backup restored · {0} books pick up their place once they're added", waiting))
                    }
                },
                onFailure = { BackupStatus.Failed(tr("Couldn't restore that backup")) }
            )
        }
    }

    /** Returns how many books are waiting for their files. */
    private suspend fun restoreNow(json: String): Int {
        val root = withContext(Dispatchers.Default) { JSONObject(json) }
        if (root.optString("app") != "GlassBook") error("not a GlassBook backup")
        app.library.awaitLoaded()
        root.optJSONObject("settings")?.let(::applySettings)
        app.wishlist.merge(root.optJSONObject("wishlist"))
        app.collectionArt.merge(root.optJSONArray("collectionCovers"))
        val books = root.optJSONArray("books") ?: JSONArray()
        val saved = withContext(Dispatchers.Default) {
            (0 until books.length()).mapNotNull { books.optJSONObject(it)?.let(SavedBook::fromJson) }
        }
        return app.library.restore(saved)
    }

    internal fun applySettings(o: JSONObject) {
        val s = app.settings
        fun <T : Enum<T>> enumOf(values: Array<T>, name: String?): T? = values.firstOrNull { it.name == name }
        enumOf(ThemeMode.entries.toTypedArray(), o.optString("theme"))?.let(s::setTheme)
        enumOf(Look.entries.toTypedArray(), o.optString("look"))?.let(s::setLook)
        if (o.has("glassLiquid")) s.setGlassLiquid(o.optBoolean("glassLiquid"))
        // Where the weather is looked up isn't in a backup: it's the phone's own.
        o.optJSONObject("backgrounds")?.let { kept ->
            Look.entries.forEach { look -> enumOf(Background.entries.toTypedArray(), kept.optString(look.name))?.let { s.setBackground(it, look) } }
        }
        if (o.has("weatherSky")) s.setWeatherSky(enumOf(Sky.entries.toTypedArray(), o.optString("weatherSky")))
        if (o.has("weatherReal")) s.setWeatherReal(o.optBoolean("weatherReal"))
        if (o.has("weatherColoring")) s.setWeatherColoring(o.optBoolean("weatherColoring"))
        if (o.has("backgroundMotion")) s.setBackgroundMotion(o.optBoolean("backgroundMotion"))
        if (o.has("dynamicColor")) s.setDynamicColor(o.optBoolean("dynamicColor"))
        if (o.has("customColor")) s.setCustomColor(o.optInt("customColor"))
        if (o.has("customColorOn")) s.setCustomColorOn(o.optBoolean("customColorOn"))
        if (o.has("adaptiveTabBar")) s.setAdaptiveTabBar(o.optBoolean("adaptiveTabBar"))
        enumOf(SortMode.entries.toTypedArray(), o.optString("sort"))?.let(s::setSort)
        enumOf(GroupMode.entries.toTypedArray(), o.optString("group"))?.let(s::setGroup)
        enumOf(GridSize.entries.toTypedArray(), o.optString("gridSize"))?.let(s::setGridSize)
        if (o.has("shake")) s.setShakeToRestart(o.optBoolean("shake"))
        if (o.has("skipSeconds")) s.setSkipSeconds(o.optInt("skipSeconds", 30))
        if (o.has("skipSilence")) s.setSkipSilence(o.optBoolean("skipSilence"))
        if (o.has("voiceBoost")) s.setVoiceBoost(o.optBoolean("voiceBoost"))
        if (o.has("dailyGoal")) s.setDailyGoal(o.optInt("dailyGoal", 30))
        if (o.has("autoMatch")) s.setAutoMatch(o.optBoolean("autoMatch", true))
        if (o.has("matchChapters")) s.setMatchChapters(o.optBoolean("matchChapters", true))
        if (o.has("showStreak")) s.setShowStreak(o.optBoolean("showStreak", true))
        if (o.has("showGoal")) s.setShowGoal(o.optBoolean("showGoal", true))
        if (o.has("waveLine")) s.setWaveLine(o.optBoolean("waveLine", true))
        if (o.has("fullCover")) s.setFullCover(o.optBoolean("fullCover", true))
        if (o.has("simplePlayer")) s.setSimplePlayer(o.optBoolean("simplePlayer"))
        if (o.has("simpleMenu")) s.setSimpleMenu(o.optBoolean("simpleMenu"))
        if (o.has("coverTitles")) s.setCoverTitles(o.optBoolean("coverTitles"))
        if (o.has("scrubWholeBook")) s.setScrubWholeBook(o.optBoolean("scrubWholeBook"))
        if (o.has("hideStatusBar")) s.setHideStatusBar(o.optBoolean("hideStatusBar"))
        if (o.has("amoledBlack")) s.setAmoledBlack(o.optBoolean("amoledBlack"))
        if (o.has("haptics")) s.setHaptics(o.optBoolean("haptics", true))
        enumOf(HapticStrength.entries.toTypedArray(), o.optString("hapticStrength"))?.let(s::setHapticStrength)
    }

    // --------------------------------------------------------------- misc

    /** "GlassBook backup 2026-11-19.json", for the Save dialog. */
    fun fileName(): String {
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        return "GlassBook backup $day.json"
    }

    private fun appVersion(): String = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName
    }.getOrNull().orEmpty()

    private fun deviceName(): String {
        val maker = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        return if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model".trim()
    }

    private companion object {
        const val FORMAT = 1
        const val MAX_BYTES = 64 * 1024 * 1024
    }
}
