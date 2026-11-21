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
    val stats: com.glassbook.app.data.ListenStats by lazy { com.glassbook.app.data.ListenStats(this) }

    /** Settings > Backup: the library's places, bookmarks and settings as a file. */
    val backup: com.glassbook.app.data.BackupManager by lazy { com.glassbook.app.data.BackupManager(this) }

    /** Match online, by hand and (1.2) by itself for new books. */
    val matcher: com.glassbook.app.data.BookMatcher by lazy { com.glassbook.app.data.BookMatcher(this) }

    /** Google sign-in and the library synced through the account's Drive (1.3). */
    val account: com.glassbook.app.data.GoogleAccount by lazy { com.glassbook.app.data.GoogleAccount(this) }

    /** Books kept in the account's own Drive (1.3). */
    val drive: com.glassbook.app.data.DriveStore by lazy { com.glassbook.app.data.DriveStore(this) }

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
        com.glassbook.app.ui.remoteImages = images

        // The service reads shake-to-restart off SleepTimer rather than taking
        // a dependency on Settings, so it's mirrored across as it changes.
        appScope.launch {
            settings.shakeToRestart.collect { SleepTimer.setShakeEnabled(it) }
        }

        // The Glass look's finish (Frosted or Liquid) for every piece of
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
