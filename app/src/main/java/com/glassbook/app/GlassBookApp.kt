package com.glassbook.app

import android.app.Application
import android.content.Context
import com.glassbook.app.data.CoverStore
import com.glassbook.app.data.LibraryStore
import com.glassbook.app.data.Settings
import com.glassbook.app.data.Wishlist
import com.glassbook.app.player.PlayerConnection
import com.glassbook.app.player.SleepTimer
import com.glassbook.app.update.AppUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Owns the stores and the player connection. No Hilt: with a handful of
 * singletons a constructed graph costs more than it saves.
 *
 * Nothing here blocks the first frame. The library index and the crash
 * history are read on IO; settings are a small SharedPreferences file the
 * theme needs before anything can be drawn.
 */
class GlassBookApp : Application() {

    lateinit var library: LibraryStore
        private set
    lateinit var covers: CoverStore
        private set
    lateinit var settings: Settings
        private set
    lateinit var player: PlayerConnection
        private set
    lateinit var updates: AppUpdater
        private set
    lateinit var wishlist: Wishlist
        private set

    /** Collections' own covers (Library's folders). */
    val collectionArt: com.glassbook.app.data.CollectionArt by lazy { com.glassbook.app.data.CollectionArt(this) }

    /** Listening time by day, for History's week (1.0). */
    val stats: com.glassbook.app.data.ListenStats by lazy {
        com.glassbook.app.data.ListenStats(this, object : com.glassbook.app.data.ListenStats.Names {
            // A book in Drive is its folder there on every device; any other is
            // known by its file's name, or its title and author.
            override fun shared(id: String): String = library.get(id)?.let(com.glassbook.app.data.SavedBook::sharedName) ?: id
            override fun here(shared: String): String =
                library.books.value.firstOrNull { it.id == shared || com.glassbook.app.data.SavedBook.sharedName(it) == shared }?.id ?: shared
        })
    }

    /** The weather, for the background that follows it (1.5). Asks for nothing until that's the one on. */
    val weather: com.glassbook.app.data.WeatherStore by lazy { com.glassbook.app.data.WeatherStore(this, settings) }

    /** On a TV: it has its own way in (TvActivity), and streams rather than keeps. */
    val onTv: Boolean by lazy {
        packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK) ||
            (getSystemService(Context.UI_MODE_SERVICE) as android.app.UiModeManager).currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
    }

    /** Settings > Backup: the library's places, bookmarks and settings as a file. */
    val backup: com.glassbook.app.data.BackupManager by lazy { com.glassbook.app.data.BackupManager(this) }

    /** Match online, by hand and (1.2) by itself for new books. */
    val matcher: com.glassbook.app.data.BookMatcher by lazy { com.glassbook.app.data.BookMatcher(this) }

    /** Google sign-in and the library synced through the account's Drive (1.3). */
    val account: com.glassbook.app.data.GoogleAccount by lazy { com.glassbook.app.data.GoogleAccount(this) }

    /** Books kept in the account's own Drive (1.3). */
    val drive: com.glassbook.app.data.DriveStore by lazy { com.glassbook.app.data.DriveStore(this) }

    /** On a TV: the audiobooks on it, or on a drive in it (1.5). */
    val deviceBooks: com.glassbook.app.data.DeviceBooks by lazy { com.glassbook.app.data.DeviceBooks(this) }

    /** Transcription keys, encrypted with the Keystore (1.4). Changes go to the account at once. */
    val secrets: com.glassbook.app.data.SecretStore by lazy {
        com.glassbook.app.data.SecretStore(this).also { it.onChanged = { account.syncForKeys(changed = true) } }
    }

    /** Books' transcripts, kept here and in the account's own Drive (1.4). */
    val transcripts: com.glassbook.app.data.BookTranscripts by lazy { com.glassbook.app.data.BookTranscripts(this) }

    /** Books' covers changed for one of your own (Settings › Covers). */
    val ownCovers: com.glassbook.app.data.OwnCovers by lazy { com.glassbook.app.data.OwnCovers(this) }

    /** Covers by URL (the store's) and pictures in update notes. */
    val images: com.glassbook.app.data.ImageStore by lazy { com.glassbook.app.data.ImageStore(this) }

    /**
     * Whether the opening animation has already played in this process.
     *
     * It lives here rather than in the composable because the point is once per
     * *process*, not once per composition. A split-screen resize, a font-size
     * change or any other recreation not caught in configChanges would
     * otherwise replay it, and an opening animation on a resize reads as a
     * crash and restart.
     */
    @Volatile
    var launchAnimationPlayed: Boolean = false

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // Before onCreate, so a crash while the stores are being built is
        // still recorded.
        com.glassbook.app.data.CrashLog.install(this)
    }

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        library = LibraryStore(this)
        covers = CoverStore(this)
        player = PlayerConnection(this, library, settings)
        updates = AppUpdater(this)
        wishlist = Wishlist(this)

        // The service reads shake-to-restart off SleepTimer rather than taking
        // a dependency on Settings, so it's mirrored across as it changes.
        appScope.launch {
            settings.shakeToRestart.collect { SleepTimer.setShakeEnabled(it) }
        }

        // Material Glass's finish (Frosted or Liquid) for every piece of
        // glass: set before the first frame, then kept in step with the
        // setting. (An effect in the activity would read it once and never
        // again.)
        com.glassbook.app.ui.liquid.GlassFinish.liquid = settings.glassLiquid.value
        appScope.launch {
            settings.glassLiquid.collect { com.glassbook.app.ui.liquid.GlassFinish.liquid = it }
        }

        // Books from Drive play through a cache the download service shares.
        com.glassbook.app.player.DriveMedia.init(this)

        // Signed in: the account watches for removals from here on, and any
        // books still waiting to go to Drive carry on uploading.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            library.awaitLoaded()
            com.glassbook.app.player.DriveMedia.warm()
            if (account.state.value.signedIn) drive.uploadSoon()
        }

        // Reads disk and a hang trace. Nothing before the first frame waits on
        // it, and nothing on the main thread does either.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            com.glassbook.app.data.CrashLog.load(this@GlassBookApp)
        }
    }
}
