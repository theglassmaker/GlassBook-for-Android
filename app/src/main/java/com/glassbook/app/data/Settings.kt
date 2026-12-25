package com.glassbook.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How the app is drawn, apart from brightness (1.0, as GlassCast 2.0): the
 * original look, Sea Glass (paper grounds, serif titles, controls made of
 * frosted glass pebbles), or Material Glass (1.5: flat color taken from the
 * cover, Google Sans, and see-through glass, frosted or liquid, wherever
 * something floats). Stored by name.
 */
enum class Look { ORIGINAL, SEA_GLASS, LIQUID_GLASS }

/**
 * What's behind the pages (1.5; Settings > Appearance > Background). Each
 * drawn one was made for a look, which offers it first, but any look can have
 * any of them.
 */
enum class Background(val look: Look?) {
    NONE(null), WEATHER(null),
    LEMON_GROVE(Look.ORIGINAL), PEACHES(Look.ORIGINAL), STRAWBERRIES(Look.ORIGINAL),
    GREEN_APPLES(Look.ORIGINAL), WILDFLOWERS(Look.ORIGINAL), BOOK_NOOK(Look.ORIGINAL),
    TUMBLED(Look.SEA_GLASS), LOW_TIDE(Look.SEA_GLASS), KELP_GARDEN(Look.SEA_GLASS),
    COOKIES(Look.LIQUID_GLASS), DEWDROPS(Look.LIQUID_GLASS), GLASS_PETALS(Look.LIQUID_GLASS)
}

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
        _background.value = backgroundOf(look)
        prefs.edit().putString(KEY_LOOK, look.name).apply()
    }

    /** What [look] has behind its pages: each keeps its own. */
    fun backgroundOf(look: Look): Background =
        runCatching { Background.valueOf(prefs.getString(KEY_BACKGROUND + look.name, null) ?: "NONE") }.getOrDefault(Background.NONE)

    private val _background = MutableStateFlow(backgroundOf(_look.value))

    /** The one behind the look that's on. */
    val background: StateFlow<Background> = _background.asStateFlow()

    fun setBackground(background: Background, look: Look = _look.value) {
        prefs.edit().putString(KEY_BACKGROUND + look.name, background.name).apply()
        if (look == _look.value) _background.value = background
    }

    private val _weatherSky = MutableStateFlow(
        prefs.getString(KEY_WEATHER_SKY, null)?.let { runCatching { Sky.valueOf(it) }.getOrNull() }
    )

    /** The weather background held to one sky, whatever it's doing outside. Null, and it follows the weather. */
    val weatherSky: StateFlow<Sky?> = _weatherSky.asStateFlow()

    fun setWeatherSky(sky: Sky?) {
        _weatherSky.value = sky
        prefs.edit().putString(KEY_WEATHER_SKY, sky?.name).apply()
    }

    private val _weatherReal = MutableStateFlow(prefs.getBoolean(KEY_WEATHER_REAL, true))

    /** The weather in pictures. Off, and it's drawn, like the other backgrounds. */
    val weatherReal: StateFlow<Boolean> = _weatherReal.asStateFlow()

    fun setWeatherReal(on: Boolean) {
        _weatherReal.value = on
        prefs.edit().putBoolean(KEY_WEATHER_REAL, on).apply()
    }

    private val _weatherColoring = MutableStateFlow(prefs.getBoolean(KEY_WEATHER_COLORING, true))

    /** The app takes its color from the sky while the weather is behind it, before the cover's or the one picked. */
    val weatherColoring: StateFlow<Boolean> = _weatherColoring.asStateFlow()

    fun setWeatherColoring(on: Boolean) {
        _weatherColoring.value = on
        prefs.edit().putBoolean(KEY_WEATHER_COLORING, on).apply()
    }

    private val _backgroundMotion = MutableStateFlow(prefs.getBoolean(KEY_BACKGROUND_MOTION, true))

    /** The background slides as the tabs change, and its rain and snow fall. */
    val backgroundMotion: StateFlow<Boolean> = _backgroundMotion.asStateFlow()

    fun setBackgroundMotion(on: Boolean) {
        _backgroundMotion.value = on
        prefs.edit().putBoolean(KEY_BACKGROUND_MOTION, on).apply()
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

    /**
     * Dark mode on pure black (1.4) for the Original and Sea Glass looks, for
     * OLED screens; Glass is already black. Off by default.
     */
    private val _amoledBlack = MutableStateFlow(prefs.getBoolean(KEY_AMOLED_BLACK, false))
    val amoledBlack: StateFlow<Boolean> = _amoledBlack.asStateFlow()

    fun setAmoledBlack(on: Boolean) {
        _amoledBlack.value = on
        prefs.edit().putBoolean(KEY_AMOLED_BLACK, on).apply()
    }

    /**
     * Transcripts (1.4): the service a listener brings their own key for, or
     * none. The key itself is in SecretStore, never in these settings.
     */
    private val _transcriptService = MutableStateFlow(
        prefs.getString(KEY_TRANSCRIPT_SERVICE, null)?.let { runCatching { TranscriptService.valueOf(it) }.getOrNull() }
    )
    val transcriptService: StateFlow<TranscriptService?> = _transcriptService.asStateFlow()

    fun setTranscriptService(service: TranscriptService?, at: Long = System.currentTimeMillis()) {
        _transcriptService.value = service
        prefs.edit().putString(KEY_TRANSCRIPT_SERVICE, service?.name).putLong(KEY_TRANSCRIPT_SERVICE_AT, at).apply()
    }

    /** When the service was last chosen, so the account's choice and this phone's can be told apart. 0: never. */
    val transcriptServiceAt: Long get() = prefs.getLong(KEY_TRANSCRIPT_SERVICE_AT, 0L)

    /** The model for transcribing on the phone (1.4), in builds that have the engine. */
    private val _speechModel = MutableStateFlow(
        prefs.getString(KEY_SPEECH_MODEL, null)?.let { SpeechModel.of(it) } ?: SpeechModel.MOONSHINE_TINY
    )
    val speechModel: StateFlow<SpeechModel> = _speechModel.asStateFlow()

    fun setSpeechModel(model: SpeechModel) {
        _speechModel.value = model
        prefs.edit().putString(KEY_SPEECH_MODEL, model.id).apply()
    }

    /** Taps and ticks under the finger (1.4). On unless turned off. */
    private val _haptics = MutableStateFlow(prefs.getBoolean(KEY_HAPTICS, true))
    val haptics: StateFlow<Boolean> = _haptics.asStateFlow()

    fun setHaptics(on: Boolean) {
        _haptics.value = on
        prefs.edit().putBoolean(KEY_HAPTICS, on).apply()
    }

    /** How hard they strike (1.4): some phones play the same haptics far softer than others. */
    private val _hapticStrength = MutableStateFlow(
        prefs.getString(KEY_HAPTIC_STRENGTH, null)?.let { runCatching { HapticStrength.valueOf(it) }.getOrNull() }
            ?: HapticStrength.MEDIUM
    )
    val hapticStrength: StateFlow<HapticStrength> = _hapticStrength.asStateFlow()

    fun setHapticStrength(strength: HapticStrength) {
        _hapticStrength.value = strength
        prefs.edit().putString(KEY_HAPTIC_STRENGTH, strength.name).apply()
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

    /** The player's progress line as a wave (1.4: it can be a plain line). On unless turned off. */
    private val _waveLine = MutableStateFlow(prefs.getBoolean(KEY_WAVE_LINE, true))
    val waveLine: StateFlow<Boolean> = _waveLine.asStateFlow()

    fun setWaveLine(on: Boolean) {
        _waveLine.value = on
        prefs.edit().putBoolean(KEY_WAVE_LINE, on).apply()
    }

    /**
     * The player's cover across the top of the screen, fading into its own
     * blur (1.4: it can be a card instead, whole, on the blur). On unless
     * turned off. Sea Glass's cover is a card either way.
     */
    private val _fullCover = MutableStateFlow(prefs.getBoolean(KEY_FULL_COVER, true))
    val fullCover: StateFlow<Boolean> = _fullCover.asStateFlow()

    fun setFullCover(on: Boolean) {
        _fullCover.value = on
        prefs.edit().putBoolean(KEY_FULL_COVER, on).apply()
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

    /**
     * Whether a match brings its chapters to a book whose file has none (1.4,
     * GitHub issue #1). Off, matching only ever changes the cover and details.
     */
    private val _matchChapters = MutableStateFlow(prefs.getBoolean(KEY_MATCH_CHAPTERS, true))
    val matchChapters: StateFlow<Boolean> = _matchChapters.asStateFlow()

    fun setMatchChapters(enabled: Boolean) {
        _matchChapters.value = enabled
        prefs.edit().putBoolean(KEY_MATCH_CHAPTERS, enabled).apply()
    }

    /**
     * Whether Listen Now's goal shows the streak (1.4, a GitHub request: not
     * everyone listens every day, and a streak that keeps resetting is only
     * a reminder of that). Off, the goal and the week stay.
     */
    private val _showStreak = MutableStateFlow(prefs.getBoolean(KEY_SHOW_STREAK, true))
    val showStreak: StateFlow<Boolean> = _showStreak.asStateFlow()

    fun setShowStreak(enabled: Boolean) {
        _showStreak.value = enabled
        prefs.edit().putBoolean(KEY_SHOW_STREAK, enabled).apply()
    }

    /**
     * What the player's scrubber spans (1.4, a GitHub request): the chapter
     * playing, or the whole book. It was a button under the scrubber; it's a
     * setting now, and the chapter's name has that place.
     */
    private val _scrubWholeBook = MutableStateFlow(prefs.getBoolean(KEY_SCRUB_WHOLE_BOOK, false))
    val scrubWholeBook: StateFlow<Boolean> = _scrubWholeBook.asStateFlow()

    fun setScrubWholeBook(on: Boolean) {
        _scrubWholeBook.value = on
        prefs.edit().putBoolean(KEY_SCRUB_WHOLE_BOOK, on).apply()
    }

    /** The status bar hidden while the player is open (1.4, a GitHub request); a swipe shows it for a moment. */
    private val _hideStatusBar = MutableStateFlow(prefs.getBoolean(KEY_HIDE_STATUS_BAR, false))
    val hideStatusBar: StateFlow<Boolean> = _hideStatusBar.asStateFlow()

    fun setHideStatusBar(on: Boolean) {
        _hideStatusBar.value = on
        prefs.edit().putBoolean(KEY_HIDE_STATUS_BAR, on).apply()
    }

    /** Listen Now's daily goal card (1.4): off, Listen Now has no goal at all. */
    private val _showGoal = MutableStateFlow(prefs.getBoolean(KEY_SHOW_GOAL, true))
    val showGoal: StateFlow<Boolean> = _showGoal.asStateFlow()

    fun setShowGoal(on: Boolean) {
        _showGoal.value = on
        prefs.edit().putBoolean(KEY_SHOW_GOAL, on).apply()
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

    /**
     * Simple Menu (1.5): a book's choices as round buttons fanned round
     * the finger, in place of a list. Off unless turned on.
     */
    private val _simpleMenu = MutableStateFlow(prefs.getBoolean(KEY_SIMPLE_MENU, false))
    val simpleMenu: StateFlow<Boolean> = _simpleMenu.asStateFlow()

    fun setSimpleMenu(on: Boolean) {
        _simpleMenu.value = on
        prefs.edit().putBoolean(KEY_SIMPLE_MENU, on).apply()
    }

    /** A cover of your own: whether the prompt for a new one asks for the title on it. On unless turned off. */
    private val _coverTitles = MutableStateFlow(prefs.getBoolean(KEY_COVER_TITLES, true))
    val coverTitles: StateFlow<Boolean> = _coverTitles.asStateFlow()

    fun setCoverTitles(on: Boolean) {
        _coverTitles.value = on
        prefs.edit().putBoolean(KEY_COVER_TITLES, on).apply()
    }

    /**
     * Simple Player: three big buttons under the title, and no volume line.
     * The pull-up tab stays. In every look. Off unless turned on.
     */
    private val _simplePlayer = MutableStateFlow(prefs.getBoolean(KEY_SIMPLE_PLAYER, false))
    val simplePlayer: StateFlow<Boolean> = _simplePlayer.asStateFlow()

    fun setSimplePlayer(on: Boolean) {
        _simplePlayer.value = on
        prefs.edit().putBoolean(KEY_SIMPLE_PLAYER, on).apply()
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

    /** On a TV: look for audiobooks on the TV itself and on a USB drive in it (data/DeviceBooks.kt). */
    /** On a TV: the screen goes dark a few minutes into a book, until a button is pressed (1.5). */
    private val _dimWhileListening = MutableStateFlow(prefs.getBoolean(KEY_DIM_WHILE_LISTENING, true))
    val dimWhileListening: StateFlow<Boolean> = _dimWhileListening.asStateFlow()

    fun setDimWhileListening(on: Boolean) {
        _dimWhileListening.value = on
        prefs.edit().putBoolean(KEY_DIM_WHILE_LISTENING, on).apply()
    }

    private val _deviceBooks = MutableStateFlow(prefs.getBoolean(KEY_DEVICE_BOOKS, false))
    val deviceBooks: StateFlow<Boolean> = _deviceBooks.asStateFlow()

    fun setDeviceBooks(on: Boolean) {
        _deviceBooks.value = on
        prefs.edit().putBoolean(KEY_DEVICE_BOOKS, on).apply()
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
        const val KEY_BACKGROUND = "background_"
        const val KEY_WEATHER_SKY = "weather_sky"
        const val KEY_WEATHER_REAL = "weather_real"
        const val KEY_WEATHER_COLORING = "weather_coloring"
        const val KEY_BACKGROUND_MOTION = "background_motion"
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
        const val KEY_WAVE_LINE = "wave_line"
        const val KEY_SIMPLE_PLAYER = "simple_player"
        const val KEY_SIMPLE_MENU = "simple_menu"
        const val KEY_COVER_TITLES = "cover_titles"
        const val KEY_FULL_COVER = "full_cover"
        const val KEY_AUTO_MATCH = "auto_match"
        const val KEY_MATCH_CHAPTERS = "match_chapters"
        const val KEY_SHOW_STREAK = "show_streak"
        const val KEY_SHOW_GOAL = "show_goal"
        const val KEY_SCRUB_WHOLE_BOOK = "scrub_whole_book"
        const val KEY_HIDE_STATUS_BAR = "hide_status_bar"
        const val KEY_DEVICE_BOOKS = "device_books"
        const val KEY_DIM_WHILE_LISTENING = "dim_while_listening"
        const val KEY_KEEP_IN_DRIVE = "keep_in_drive"
        const val KEY_DRIVE_WIFI_ONLY = "drive_wifi_only"
        const val KEY_AMOLED_BLACK = "amoled_black"
        const val KEY_HAPTICS = "haptics"
        const val KEY_HAPTIC_STRENGTH = "haptic_strength"
        const val KEY_TRANSCRIPT_SERVICE = "transcript_service"
        const val KEY_TRANSCRIPT_SERVICE_AT = "transcript_service_at"
        const val KEY_SPEECH_MODEL = "speech_model"
        /** The picker's starting point: GlassBook's orange. */
        const val DEFAULT_CUSTOM = 0xFFFF9500.toInt()
    }
}

/** Settings › Haptics' strength (1.4). "Soft", not "Light", which is the theme's. */
enum class HapticStrength { SOFT, MEDIUM, STRONG }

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

/**
 * Genre-less books sort to the end rather than under an empty heading.
 *
 * By title and by author, books sort as a person reads a shelf (1.4): case
 * and accents aside, so Ángel files with Angel, and a leading "The", "A" or
 * "An" skipped, so The Divorce files under D. Korean and other scripts sort
 * by the phone's own rules.
 */
fun List<Book>.sortedBy(mode: SortMode): List<Book> = when (mode) {
    SortMode.RECENT -> sortedByDescending { it.addedAt }
    SortMode.TITLE -> sortedWith(compareBy(shelfOrder) { it.title.stripArticle() })
    SortMode.AUTHOR -> sortedWith(
        compareBy<Book, String>(shelfOrder) { it.author }
            .thenBy(shelfOrder) { it.title.stripArticle() }
    )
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

/** Case and accents aside, and each script by the phone's own rules. */
private val shelfOrder: Comparator<String> =
    java.text.Collator.getInstance().apply { strength = java.text.Collator.PRIMARY }
        .let { collator -> Comparator { a, b -> collator.compare(a.trim(), b.trim()) } }

private fun String.stripArticle(): String {
    val lower = lowercase()
    for (article in listOf("the ", "a ", "an ")) {
        if (lower.startsWith(article)) return substring(article.length)
    }
    return this
}
