package com.glassbook.app

import androidx.compose.ui.graphics.graphicsLayer
import com.glassbook.app.ui.SplashScreen
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.player.SamplePlayer
import com.glassbook.app.ui.GlassBookRoot
import com.glassbook.app.ui.LocalImageStore
import com.glassbook.app.ui.rememberArtworkColors
import com.glassbook.app.ui.theme.GlassBookTheme
import com.glassbook.app.ui.theme.resolvesDark
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class GlassBookActivity : ComponentActivity() {

    private val app: GlassBookApp get() = application as GlassBookApp

    /** Counts "open the player" requests (the widget, the notification), for the root to act on each. */
    private val openPlayer = androidx.compose.runtime.mutableIntStateOf(0)

    /** A launcher shortcut to act on (Shortcuts), until the root has. */
    private val shortcut = androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIncoming(intent)
        enableEdgeToEdge()
        requestHighestRefreshRate()

        // The connection belongs to the Application; this only makes sure it's
        // live. If the service died while the app was away, this is where a
        // fresh controller gets built.
        app.player.connect()
        lifecycleScope.launch(Dispatchers.IO) { Shortcuts.publish(app, app.player.currentBook.value?.title) }
        // Sea Glass's shader and Material Glass's compile in the background, so
        // the first piece of glass doesn't wait on them.
        if (app.settings.look.value == com.glassbook.app.data.Look.SEA_GLASS) {
            lifecycleScope.launch(Dispatchers.Default) { com.glassbook.app.ui.seaglass.GlassBody.warm() }
            lifecycleScope.launch(Dispatchers.IO) { com.glassbook.app.ui.theme.SeaFaces.ready(applicationContext) }
        }
        if (app.settings.look.value == com.glassbook.app.data.Look.LIQUID_GLASS) {
            lifecycleScope.launch(Dispatchers.Default) { com.glassbook.app.ui.liquid.MeltShader.warm() }
        }

        setContent {
            val themeMode by app.settings.theme.collectAsStateWithLifecycle()
            val dynamicColor by app.settings.dynamicColor.collectAsStateWithLifecycle()
            val look by app.settings.look.collectAsStateWithLifecycle()
            val customColorOn by app.settings.customColorOn.collectAsStateWithLifecycle()
            val customColor by app.settings.customColor.collectAsStateWithLifecycle()
            val amoledBlack by app.settings.amoledBlack.collectAsStateWithLifecycle()
            val simpleMenu by app.settings.simpleMenu.collectAsStateWithLifecycle()
            // Only the playing cover matters up here (Dynamic color). The whole
            // book changes every five seconds while it plays (its saved place),
            // and collecting that redid this level, the theme included, each time.
            val coverFlow = remember { app.player.currentBook.map { it?.coverPath }.distinctUntilChanged() }
            val nowCover by coverFlow.collectAsStateWithLifecycle(initialValue = app.player.currentBook.value?.coverPath)

            // Once per process, not once per composition: a recreation not
            // caught by configChanges must not replay the opening animation.
            var launchDone by remember { mutableStateOf(app.launchAnimationPlayed) }
            var opened by remember { mutableStateOf(app.launchAnimationPlayed) }

            CompositionLocalProvider(LocalImageStore provides app.images) {
                // Above the theme, because with Dynamic color on the theme's
                // accent comes from the playing cover. Called unconditionally
                // and gated afterwards: inside an if, it would be thrown away
                // and re-read every time the switch was touched.
                // With the weather behind it, the app is light or dark as the sky is.
                val chosenDark = themeMode.resolvesDark()
                val background = com.glassbook.app.ui.scenery.rememberBackground(app, chosenDark)
                val sky = background?.sky
                val weatherColoring by app.settings.weatherColoring.collectAsStateWithLifecycle()
                val dark = sky?.dark ?: chosenDark
                val (playing, _) = rememberArtworkColors(nowCover, dark, com.glassbook.app.ui.theme.AccentOrange)
                // The cover's accent with Dynamic color on, or the one picked
                // with Custom color; the theme fits it to the look and mode.
                // The sky's comes before both, while the weather's behind it.
                val showAccent = sky?.takeIf { weatherColoring }?.let { androidx.compose.ui.graphics.Color(it.tint) }
                    ?: playing.accent.takeIf { dynamicColor && nowCover != null }
                    ?: androidx.compose.ui.graphics.Color(customColor).takeIf { customColorOn }

                GlassBookTheme(
                    if (sky == null) themeMode else if (sky.dark) com.glassbook.app.data.ThemeMode.DARK else com.glassbook.app.data.ThemeMode.LIGHT,
                    showAccent, look, black = amoledBlack && sky == null
                ) {
                    CompositionLocalProvider(com.glassbook.app.ui.LocalSimpleMenu provides simpleMenu) {
                        // The opening's clock: the app comes up to full size inside its ring.
                        val launchClock = remember { androidx.compose.animation.core.Animatable(0f) }
                        Box(Modifier.fillMaxSize()) {
                            Box(
                                Modifier.fillMaxSize().then(
                                    if (launchDone) Modifier else Modifier.graphicsLayer {
                                        val k = com.glassbook.app.ui.launchAppScale(launchClock.value)
                                        scaleX = k
                                        scaleY = k
                                    }
                                )
                            ) {
                                GlassBookRoot(
                                    app = app,
                                    opened = opened,
                                    openPlayer = openPlayer.intValue,
                                    shortcut = shortcut.value,
                                    onShortcutHandled = { shortcut.value = null },
                                    background = background
                                )
                            }

                            // Last child of the root, so the app underneath has
                            // already composed, decoded its covers and read its
                            // colors by the time this leaves.
                            if (!launchDone) {
                                SplashScreen(
                                    clock = launchClock,
                                    onOpening = { opened = true },
                                    onFinished = {
                                        launchDone = true
                                        app.launchAnimationPlayed = true
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.player.connect()
        // Coming to the front: what changed on another phone (at most every
        // two minutes; GoogleAccount.syncSoon).
        app.account.syncSoon()
    }

    override fun onResume() {
        super.onResume()
        requestHighestRefreshRate()
    }

    override fun onStop() {
        super.onStop()
        // A store sample has no notification and no lock screen controls, so
        // it shouldn't go on playing once the app is out of sight.
        SamplePlayer.pause()
        // Going to the back: what changed here, for your other phones.
        app.account.syncSoon()
        // Resume's long label names the book you were last in.
        val title = app.player.currentBook.value?.title
        lifecycleScope.launch(Dispatchers.IO) { Shortcuts.publish(app, title) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Coming back from the shade, a dialog or the recents screen.
        if (hasFocus) requestHighestRefreshRate()
    }

    /**
     * Ask for the panel's fastest mode at the current resolution, silently.
     * That covers 60, 90, 120 and 144Hz panels alike, since it takes whatever
     * the display reports. Modes are filtered to the active resolution, because
     * some panels only offer high rates at a lower one and picking blindly
     * would downgrade the whole display.
     *
     * Asked again on every resume and every return of focus, as GlassCast
     * does. 1.0 asked once and remembered it, but skins like HyperOS can put
     * an app back at 60Hz across lifecycle changes, and the remembered answer
     * meant GlassBook never asked again. Scrolling would still run fast, since
     * a finger on the screen raises the rate by itself, while everything that
     * moved on its own (page changes, the player, the panel settling) ran at
     * 60. That matches what 1.0 felt like.
     *
     * On Android 15 and up the frame-rate category says the same thing in the
     * newer API, on the view that actually draws (the Compose view), not only
     * the window's root: the system votes per view that invalidates, and an
     * animation with no vote counts as "normal", which a skin may serve at 60.
     */
    private fun requestHighestRefreshRate() {
        runCatching {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION") windowManager.defaultDisplay
            } ?: return

            val current = display.mode ?: return
            val best = display.supportedModes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxByOrNull { it.refreshRate } ?: return

            val attrs = window.attributes
            if (attrs.preferredDisplayModeId != best.modeId || attrs.preferredRefreshRate != best.refreshRate) {
                window.attributes = attrs.apply {
                    preferredDisplayModeId = best.modeId
                    preferredRefreshRate = best.refreshRate
                }
            } else {
                // Same values: set them again anyway, which is what makes the
                // window manager look at them again after a skin overrode them.
                window.attributes = attrs
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.decorView.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
                (findViewById<android.view.ViewGroup>(android.R.id.content))?.let { content ->
                    content.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
                    for (i in 0 until content.childCount) {
                        content.getChildAt(i).requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    /** The widget or the notification (the player), or a launcher shortcut. */
    private fun handleIncoming(intent: android.content.Intent?) {
        when (val action = intent?.action) {
            OPEN_PLAYER -> openPlayer.intValue++
            in Shortcuts.actions -> shortcut.value = action
        }
    }

    companion object {
        /** The action that opens the player over whatever page is showing. */
        const val OPEN_PLAYER = "com.glassbook.app.OPEN_PLAYER"
    }
}
