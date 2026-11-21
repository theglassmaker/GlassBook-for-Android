package com.glassbook.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How the app is drawn, apart from brightness (1.0, as GlassCast 2.0): the
 * original look, Sea Glass (paper grounds, serif titles, controls made of
 * frosted glass pebbles), or Glass (Apple's grounds and layout, Inter, and
 * chrome made of refracting glass, frosted or liquid). Stored by name.
 */
enum class Look { ORIGINAL, SEA_GLASS, LIQUID_GLASS }

/** Library's covers (1.0): Large is two across on a phone, Small three. A pinch switches them too. */
enum class GridSize { LARGE, SMALL }

/**
 * Brightness only. Artwork color is [Settings.dynamicColor], a separate switch,
 * so a book's colors work in light and dark alike rather than being a fourth
 * brightness that silently means "system".
 */
enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class GroupMode(val label: String) {
    NONE("All"),
    TITLE("Title"),
    AUTHOR("Author"),
    GENRE("Genre")
}

enum class SortMode(val label: String) {
    RECENT("Recently added"),
    TITLE("Title"),
    AUTHOR("Author"),
    GENRE("Genre"),
    PROGRESS("In progress");
}

class Settings(context: Context) {

    private val prefs = context.getSharedPreferences("glassbook.settings", Context.MODE_PRIVATE)

    private val storedTheme = prefs.getString(KEY_THEME, null)

    private val _theme = MutableStateFlow(
        when (storedTheme) {
            // Lights out is gone: it was a second dark that only differed in
            // how black it was, and the gray ground is the one worth keeping.
            "LIGHTS_OUT" -> ThemeMode.DARK
            // Book colors was a brightness that actually meant "follow the
            // system, and tint". The tint half becomes the switch below.
            null, "BOOK" -> ThemeMode.SYSTEM
            else -> ThemeMode.entries.firstOrNull { it.name == storedTheme } ?: ThemeMode.SYSTEM
        }
    )
    val theme: StateFlow<ThemeMode> = _theme.asStateFlow()

    private val _dynamicColor = MutableStateFlow(
        if (prefs.contains(KEY_DYNAMIC)) prefs.getBoolean(KEY_DYNAMIC, false)
        else storedTheme == "BOOK"
    )
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    init {
        // Write the migrated pair back once, so the old value stops being read.
        if (storedTheme == "LIGHTS_OUT" || storedTheme == "BOOK") {
            prefs.edit()
                .putString(KEY_THEME, _theme.value.name)
                .putBoolean(KEY_DYNAMIC, _dynamicColor.value)
                .apply()
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        prefs.edit().putBoolean(KEY_DYNAMIC, enabled).apply()
        // One accent at a time: the cover's, or the one picked.
        if (enabled && _customColorOn.value) setCustomColorOn(false)
    }

    private val _look = MutableStateFlow(
        runCatching { Look.valueOf(prefs.getString(KEY_LOOK, null) ?: "ORIGINAL") }.getOrDefault(Look.ORIGINAL)
    )
    val look: StateFlow<Look> = _look.asStateFlow()

    fun setLook(look: Look) {
        _look.value = look
        prefs.edit().putString(KEY_LOOK, look.name).apply()
    }

    private val _glassLiquid = MutableStateFlow(prefs.getBoolean(KEY_GLASS_LIQUID, false))
    /**
     * The Glass look's finish: frosted (the default, the glass well blurred
     * and tinted so anything on it reads) or liquid (clear glass, barely
     * blurred, the page showing through, as Apple's clear option).
     */
    val glassLiquid: StateFlow<Boolean> = _glassLiquid.asStateFlow()

    fun setGlassLiquid(on: Boolean) {
        _glassLiquid.value = on
        prefs.edit().putBoolean(KEY_GLASS_LIQUID, on).apply()
    }

    /**
     * A color of the person's own for the accent (Settings > Appearance >
     * Custom color), as ARGB. Off by default; turning it on turns dynamic
     * color off, and the other way round.
     */
    private val _customColorOn = MutableStateFlow(prefs.getBoolean(KEY_CUSTOM_ON, false))
    val customColorOn: StateFlow<Boolean> = _customColorOn.asStateFlow()
    private val _customColor = MutableStateFlow(prefs.getInt(KEY_CUSTOM_COLOR, DEFAULT_CUSTOM))
    val customColor: StateFlow<Int> = _customColor.asStateFlow()

    fun setCustomColorOn(on: Boolean) {
        _customColorOn.value = on
        prefs.edit().putBoolean(KEY_CUSTOM_ON, on).apply()
        if (on && _dynamicColor.value) setDynamicColor(false)
    }

    fun setCustomColor(argb: Int) {
        _customColor.value = argb
        prefs.edit().putInt(KEY_CUSTOM_COLOR, argb).apply()
    }

    /**
     * The tab bar goes light over a dark page, as the mini player does. On by
     * default since 1.3: a dark bar on the dark theme was hard to make out.
     * The key changed with it, so everyone starts from on; turning it off
     * keeps the bar dark everywhere, as before.
     */
    private val _adaptiveTabBar = MutableStateFlow(prefs.getBoolean(KEY_ADAPTIVE_BAR, true))
    val adaptiveTabBar: StateFlow<Boolean> = _adaptiveTabBar.asStateFlow()

    fun setAdaptiveTabBar(on: Boolean) {
        _adaptiveTabBar.value = on
        prefs.edit().putBoolean(KEY_ADAPTIVE_BAR, on).apply()
    }

    /** Library's cover size (1.0): Large or Small, also switched by a pinch. */
    private val _gridSize = MutableStateFlow(
        runCatching { GridSize.valueOf(prefs.getString(KEY_GRID_SIZE, null) ?: "LARGE") }.getOrDefault(GridSize.LARGE)
    )
    val gridSize: StateFlow<GridSize> = _gridSize.asStateFlow()

    fun setGridSize(size: GridSize) {
        _gridSize.value = size
        prefs.edit().putString(KEY_GRID_SIZE, size.name).apply()
    }

    private val _sort = MutableStateFlow(
        runCatching { SortMode.valueOf(prefs.getString(KEY_SORT, null) ?: "RECENT") }
            .getOrDefault(SortMode.RECENT)
    )
    val sort: StateFlow<SortMode> = _sort.asStateFlow()

    private val _shakeToRestart = MutableStateFlow(prefs.getBoolean(KEY_SHAKE, false))
    val shakeToRestart: StateFlow<Boolean> = _shakeToRestart.asStateFlow()

    fun setShakeToRestart(enabled: Boolean) {
        _shakeToRestart.value = enabled
        prefs.edit().putBoolean(KEY_SHAKE, enabled).apply()
    }

    fun setTheme(mode: ThemeMode) {
        _theme.value = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    private val _group = MutableStateFlow(
        runCatching { GroupMode.valueOf(prefs.getString(KEY_GROUP, null) ?: "NONE") }
            .getOrDefault(GroupMode.NONE)
    )
    val group: StateFlow<GroupMode> = _group.asStateFlow()

    fun setGroup(mode: GroupMode) {
        _group.value = mode
        prefs.edit().putString(KEY_GROUP, mode.name).apply()
    }

    fun setSort(mode: SortMode) {
        _sort.value = mode
        prefs.edit().putString(KEY_SORT, mode.name).apply()
    }

    /**
     * How far the skip buttons jump: 15 or 30 seconds. The player's icons, the
     * notification and the car all follow it (see BookPlayer).
     */
    private val _skipSeconds = MutableStateFlow(
        prefs.getInt(KEY_SKIP, 30).takeIf { it == 15 || it == 30 } ?: 30
    )
    val skipSeconds: StateFlow<Int> = _skipSeconds.asStateFlow()

    fun setSkipSeconds(seconds: Int) {
        val value = if (seconds == 15) 15 else 30
        _skipSeconds.value = value
        prefs.edit().putInt(KEY_SKIP, value).apply()
    }

    /**
     * The welcome (1.3) has been seen, or skipped. Shown once: in full on a
     * new install, and only its Google and support steps to someone who had
     * books before 1.3.
     */
    private val _introSeen = MutableStateFlow(prefs.getBoolean(KEY_INTRO_SEEN, false))
    val introSeen: StateFlow<Boolean> = _introSeen.asStateFlow()

    fun setIntroSeen(seen: Boolean) {
        _introSeen.value = seen
        prefs.edit().putBoolean(KEY_INTRO_SEEN, seen).apply()
    }

    /** Every book uploaded to the GlassBook folder in the account's Drive (1.3). */
    private val _keepInDrive = MutableStateFlow(prefs.getBoolean(KEY_KEEP_IN_DRIVE, false))
    val keepInDrive: StateFlow<Boolean> = _keepInDrive.asStateFlow()

    fun setKeepInDrive(enabled: Boolean) {
        _keepInDrive.value = enabled
        prefs.edit().putBoolean(KEY_KEEP_IN_DRIVE, enabled).apply()
    }

    /** Uploads and downloads of books wait for Wi-Fi (1.3). */
    private val _driveWifiOnly = MutableStateFlow(prefs.getBoolean(KEY_DRIVE_WIFI_ONLY, true))
    val driveWifiOnly: StateFlow<Boolean> = _driveWifiOnly.asStateFlow()

    fun setDriveWifiOnly(enabled: Boolean) {
        _driveWifiOnly.value = enabled
        prefs.edit().putBoolean(KEY_DRIVE_WIFI_ONLY, enabled).apply()
    }

    /** New books get their details from the catalog by themselves (1.2). */
    private val _autoMatch = MutableStateFlow(prefs.getBoolean(KEY_AUTO_MATCH, true))
    val autoMatch: StateFlow<Boolean> = _autoMatch.asStateFlow()

    fun setAutoMatch(enabled: Boolean) {
        _autoMatch.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_MATCH, enabled).apply()
    }

    /** Listen Now's daily goal (1.2), in minutes. */
    private val _dailyGoal = MutableStateFlow(
        prefs.getInt(KEY_DAILY_GOAL, 30).takeIf { it in GOAL_CHOICES } ?: 30
    )
    val dailyGoal: StateFlow<Int> = _dailyGoal.asStateFlow()

    fun setDailyGoal(minutes: Int) {
        val value = minutes.takeIf { it in GOAL_CHOICES } ?: 30
        _dailyGoal.value = value
        prefs.edit().putInt(KEY_DAILY_GOAL, value).apply()
    }

    private val _skipSilence = MutableStateFlow(prefs.getBoolean(KEY_SKIP_SILENCE, false))
    val skipSilence: StateFlow<Boolean> = _skipSilence.asStateFlow()

    fun setSkipSilence(enabled: Boolean) {
        _skipSilence.value = enabled
        prefs.edit().putBoolean(KEY_SKIP_SILENCE, enabled).apply()
    }

    private val _voiceBoost = MutableStateFlow(prefs.getBoolean(KEY_VOICE_BOOST, false))
    val voiceBoost: StateFlow<Boolean> = _voiceBoost.asStateFlow()

    fun setVoiceBoost(enabled: Boolean) {
        _voiceBoost.value = enabled
        prefs.edit().putBoolean(KEY_VOICE_BOOST, enabled).apply()
    }

    /**
     * The book that was playing, so it's back in the mini player after the app
     * was closed. Written only when a book starts playing, never cleared by the
     * player connecting to an empty service: that ordering is what lost
     * GlassCast's queue on every relaunch.
     */
    var lastBookId: String?
        get() = prefs.getString(KEY_LAST_BOOK, null)
        set(value) {
            prefs.edit().putString(KEY_LAST_BOOK, value).apply()
        }

    /**
     * Folders picked with Choose a folder. Pulling the library down rescans
     * them for books that arrived since. Stored as tree URIs; each already
     * holds a persistable read grant.
     */
    private val _watchedFolders = MutableStateFlow(
        prefs.getStringSet(KEY_FOLDERS, emptySet()).orEmpty().toSet()
    )
    val watchedFolders: StateFlow<Set<String>> = _watchedFolders.asStateFlow()

    fun addWatchedFolder(treeUri: String) {
        val next = _watchedFolders.value + treeUri
        _watchedFolders.value = next
        prefs.edit().putStringSet(KEY_FOLDERS, next).apply()
    }

    fun removeWatchedFolder(treeUri: String) {
        val next = _watchedFolders.value - treeUri
        _watchedFolders.value = next
        prefs.edit().putStringSet(KEY_FOLDERS, next).apply()
    }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_DYNAMIC = "dynamic_color"
        const val KEY_SORT = "sort"
        const val KEY_SHAKE = "shake_to_restart"
        const val KEY_GROUP = "group"
        const val KEY_SKIP = "skip_seconds"
        const val KEY_SKIP_SILENCE = "skip_silence"
        const val KEY_VOICE_BOOST = "voice_boost"
        const val KEY_LAST_BOOK = "last_book"
        const val KEY_FOLDERS = "watched_folders"
        const val KEY_LOOK = "look"
        const val KEY_GLASS_LIQUID = "glass_liquid"
        const val KEY_CUSTOM_ON = "custom_color_on"
        const val KEY_CUSTOM_COLOR = "custom_color"
        const val KEY_ADAPTIVE_BAR = "adaptive_tab_bar_v2"
        const val KEY_GRID_SIZE = "grid_size"
        const val KEY_DAILY_GOAL = "daily_goal"
        const val KEY_INTRO_SEEN = "intro_seen"
        const val KEY_AUTO_MATCH = "auto_match"
        const val KEY_KEEP_IN_DRIVE = "keep_in_drive"
        const val KEY_DRIVE_WIFI_ONLY = "drive_wifi_only"
        /** The picker's starting point: GlassBook's orange. */
        const val DEFAULT_CUSTOM = 0xFFFF9500.toInt()
    }
}

/** The daily goals Listen Now offers, in minutes. */
val GOAL_CHOICES = listOf(10, 15, 20, 30, 45, 60, 90, 120)

/** Section headings for the grouped library views. */
fun Book.groupKey(mode: GroupMode): String = when (mode) {
    GroupMode.NONE -> ""
    GroupMode.TITLE -> title.trimStart().firstOrNull()
        ?.uppercaseChar()
        ?.let { if (it.isLetter()) it.toString() else "#" }
        ?: "#"
    GroupMode.AUTHOR -> author.ifBlank { "Unknown author" }
    GroupMode.GENRE -> genre?.takeIf { it.isNotBlank() } ?: "No genre"
}

/** Genre-less books sort to the end rather than under an empty heading. */
fun List<Book>.sortedBy(mode: SortMode): List<Book> = when (mode) {
    SortMode.RECENT -> sortedByDescending { it.addedAt }
    SortMode.TITLE -> sortedBy { it.title.stripArticle().lowercase() }
    SortMode.AUTHOR -> sortedWith(compareBy({ it.author.lowercase() }, { it.title.lowercase() }))
    SortMode.GENRE -> sortedWith(
        compareBy(
            { it.genre.isNullOrBlank() },
            { it.genre?.lowercase() ?: "" },
            { it.title.lowercase() }
        )
    )
    SortMode.PROGRESS -> sortedWith(
        compareBy<Book> { it.progress <= 0f || it.progress >= 0.999f }
            .thenByDescending { it.progress }
    )
}

private fun String.stripArticle(): String {
    val lower = lowercase()
    for (article in listOf("the ", "a ", "an ")) {
        if (lower.startsWith(article)) return substring(article.length)
    }
    return this
}
