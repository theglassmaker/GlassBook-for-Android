package com.glassbook.app.tv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.glassbook.app.GlassBookActivity
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.ThemeMode
import com.glassbook.app.ui.LocalImageStore
import com.glassbook.app.ui.theme.GlassBookTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The TV entry point.
 *
 * An activity of its own in the same app, not an app of its own: the library,
 * the player and the account are the phone's, and only the drawing differs.
 * One APK for both, with one version number.
 *
 * `LEANBACK_LAUNCHER` is what puts it on the TV's home screen; the phone's
 * plain `LAUNCHER` is ignored there, so the two never collide.
 */
class TvActivity : ComponentActivity() {

    private val app: GlassBookApp get() = application as GlassBookApp

    /** How often the player was asked for from outside: the TV's own card for what's playing. */
    private val openPlayer = mutableIntStateOf(0)

    private fun handleIncoming(intent: Intent?) {
        if (intent?.action == GlassBookActivity.OPEN_PLAYER) openPlayer.intValue++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // A TV has no status bar to inset around and no notch to avoid; the
        // whole panel is the canvas and overscan is handled in layout instead.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        app.player.connect()
        if (savedInstanceState == null) handleIncoming(intent)
        // Sea Glass's shader compiles once; doing it now saves the first
        // screen a hitch.
        if (app.settings.look.value == com.glassbook.app.data.Look.SEA_GLASS) {
            lifecycleScope.launch(Dispatchers.Default) { com.glassbook.app.ui.seaglass.GlassBody.warm() }
            lifecycleScope.launch(Dispatchers.IO) { com.glassbook.app.ui.theme.SeaFaces.ready(applicationContext) }
        }

        setContent {
            val look by app.settings.look.collectAsStateWithLifecycle()
            /*
             * Always dark: every color here comes from a cover, and a light
             * screen this size in a dark room is no kindness. The look does
             * apply, and is the same setting as the phone's.
             */
            CompositionLocalProvider(LocalImageStore provides app.images) {
                GlassBookTheme(ThemeMode.DARK, look = look) {
                    ProvideTv {
                        TvRoot(app, openPlayer.intValue)
                    }
                }
            }
        }
    }

    // Signed in with Google: what the phone changed on the way in, and what
    // changed here on the way out (GoogleAccount.syncSoon, at most every two
    // minutes). Off the main thread: the first use reads the account's own file.
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch(Dispatchers.IO) { app.account.syncSoon() }
    }

    override fun onStop() {
        lifecycleScope.launch(Dispatchers.IO) { app.account.syncSoon() }
        super.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) app.player.release()
    }
}
