package com.glassbook.app.ui

import androidx.compose.material.icons.outlined.SignalCellularOff
import com.glassbook.app.data.SortMode
import com.glassbook.app.data.GridSize
import com.glassbook.app.data.Book
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.LinearScale
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.automirrored.outlined.List
import com.glassbook.app.ui.liquid.tonePiece
import com.glassbook.app.ui.liquid.liquidBackdrop
import com.glassbook.app.ui.liquid.liquidGlass
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VisibilityOff
import com.glassbook.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.data.Settings
import com.glassbook.app.data.ThemeMode
import com.glassbook.app.data.Look
import com.glassbook.app.ui.seaglass.seaGlass
import com.glassbook.app.ui.seaglass.chromePill
import com.glassbook.app.ui.scenery.cardOnPicture
import com.glassbook.app.ui.scenery.hasPicture
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

/**
 * Settings: a short list of what there is to set, each opening a page of its
 * own, and your Google account at the top of it. What belongs to the player
 * (shake to restart, skip silence, boost voices) stays with that part too.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(
    settings: Settings,
    appVersion: String,
    onCheckUpdates: () -> Unit,
    /** Where the update's tray grows from: the Check for updates row (2.4). */
    updateAnchor: MenuAnchor? = null,
    sort: SortMode,
    onSortChange: (SortMode) -> Unit,
    /** How many books are kept out of Discover, and the way to have them back. */
    hiddenCount: Int,
    onUnhideAll: () -> Unit,
    folders: Set<String>,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    bottomInset: Dp,
    /** Library as it is, for Appearance's little phones. */
    library: LittleLibrary,
    /** Replays the welcome tour (2.3). */
    onShowTour: () -> Unit = {}
) {
    val theme by settings.theme.collectAsStateWithLifecycle()
    val look by settings.look.collectAsStateWithLifecycle()
    val glassLiquid by settings.glassLiquid.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val background by settings.background.collectAsStateWithLifecycle()
    // The sky behind the pages settles the app's color, and light or dark, while it's there.
    val weatherColoring by settings.weatherColoring.collectAsStateWithLifecycle()
    val skied = background == com.glassbook.app.data.Background.WEATHER
    val customColorOn by settings.customColorOn.collectAsStateWithLifecycle()
    val customColor by settings.customColor.collectAsStateWithLifecycle()
    val adaptiveTabBar by settings.adaptiveTabBar.collectAsStateWithLifecycle()
    val amoledBlack by settings.amoledBlack.collectAsStateWithLifecycle()
    val hapticsOn by settings.haptics.collectAsStateWithLifecycle()
    val hapticStrength by settings.hapticStrength.collectAsStateWithLifecycle()
    var pickerOpen by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val skipSeconds by settings.skipSeconds.collectAsStateWithLifecycle()
    val skipSilence by settings.skipSilence.collectAsStateWithLifecycle()
    val voiceBoost by settings.voiceBoost.collectAsStateWithLifecycle()
    val gridSize by settings.gridSize.collectAsStateWithLifecycle()
    val autoMatch by settings.autoMatch.collectAsStateWithLifecycle()
    val matchChapters by settings.matchChapters.collectAsStateWithLifecycle()
    val showGoal by settings.showGoal.collectAsStateWithLifecycle()
    val showStreak by settings.showStreak.collectAsStateWithLifecycle()
    val scrubWholeBook by settings.scrubWholeBook.collectAsStateWithLifecycle()
    val hideStatusBar by settings.hideStatusBar.collectAsStateWithLifecycle()
    val waveLine by settings.waveLine.collectAsStateWithLifecycle()
    val simplePlayer by settings.simplePlayer.collectAsStateWithLifecycle()
    val simpleMenu by settings.simpleMenu.collectAsStateWithLifecycle()
    val fullCover by settings.fullCover.collectAsStateWithLifecycle()
    val crashReport by com.glassbook.app.data.CrashLog.report.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
    val clearScope = rememberCoroutineScope()
    // Material Glass: Settings is a grouped page, gray by day with white cards.
    val liquid = com.glassbook.app.ui.liquid.LocalLiquid.current
    val pageGround = liquid?.grouped ?: MaterialTheme.colorScheme.background
    val pictured = hasPicture()

    // Pages: a short list of what there is to set, each opening a page
    // of its own, the way iOS Settings does, instead of every setting on one
    // long page. Back leaves a page for the list.
    var page by rememberSaveable { mutableStateOf(SettingsPage.MAIN) }
    val open: (SettingsPage) -> Unit = { page = it }
    val back: () -> Unit = { page = page.parent ?: SettingsPage.MAIN }
    BackHandler(enabled = page != SettingsPage.MAIN) { back() }
    val app = context.applicationContext as com.glassbook.app.GlassBookApp
    val transcriptService by settings.transcriptService.collectAsStateWithLifecycle()
    val secretNames by app.secrets.names.collectAsStateWithLifecycle()
    val speechModel by settings.speechModel.collectAsStateWithLifecycle()
    val modelsChanged by app.transcripts.models.collectAsStateWithLifecycle()
    // The service with a key, or else the model on the phone once it's downloaded.
    val transcribing = transcriptService?.takeIf { com.glassbook.app.data.SecretStore.keyFor(it) in secretNames }?.label
        ?: remember(speechModel, modelsChanged) {
            speechModel.label.takeIf { com.glassbook.app.data.SpeechModels.isReady(app, speechModel) }
        }
    val account by app.account.state.collectAsStateWithLifecycle()

    @Composable
    fun Page(title: String, onBack: (() -> Unit)?, backTo: String = tr("Settings"), content: @Composable ColumnScope.() -> Unit) =
        SettingsPageFrame(title, onBack, backTo, pageGround, liquid != null && !pictured, bottomInset, content)

    AnimatedContent(
        targetState = page,
        transitionSpec = {
            // A page arrives from the right over
            // the list, which drifts a little left; Back reverses it.
            val push = targetState.depth > initialState.depth
            val enter = slideInHorizontally(settingsPageSpring()) { w -> if (push) w / 3 else -w / 6 } +
                fadeIn(tween(240, delayMillis = 40))
            val exit = slideOutHorizontally(settingsPageSpring()) { w -> if (push) -w / 6 else w / 3 } +
                fadeOut(tween(180))
            (enter togetherWith exit).apply { targetContentZIndex = if (push) 1f else -1f }
        },
        modifier = Modifier.fillMaxSize(),
        label = "settingsPage"
    ) { shown ->
        when (shown) {
            SettingsPage.MAIN -> Page(tr("Settings"), null) {
                // Your Google account, as a phone's own Settings opens with it.
                AccountCard()
                SettingsGroup(null) {
                    SettingsNav(
                        Icons.Outlined.Palette, Badge.Blue, tr("Appearance"),
                        value = when (look) {
                            Look.ORIGINAL -> tr("Original")
                            Look.SEA_GLASS -> tr("Sea Glass")
                            Look.LIQUID_GLASS -> tr("Material Glass")
                        }
                    ) { open(SettingsPage.APPEARANCE) }
                    GroupDivider()
                    SettingsNav(Icons.Outlined.PlayCircle, Badge.Orange, tr("Playback")) { open(SettingsPage.PLAYBACK) }
                    GroupDivider()
                    SettingsNav(
                        Icons.Outlined.Subtitles, Badge.Teal, tr("Transcripts"),
                        value = transcribing ?: tr("Off")
                    ) { open(SettingsPage.TRANSCRIPTS) }
                }
                SettingsGroup(null) {
                    SettingsNav(Icons.Outlined.LibraryBooks, Badge.Purple, tr("Library")) { open(SettingsPage.LIBRARY) }
                    GroupDivider()
                    SettingsNav(
                        Icons.Outlined.Sync, Badge.Indigo, tr("Sync & Backup"),
                        value = if (account.signedIn) tr("Google Drive") else null
                    ) { open(SettingsPage.SYNC) }
                }
                SettingsGroup(null) {
                    SettingsNav(Icons.Outlined.Info, Badge.Gray, tr("About"), value = appVersion) { open(SettingsPage.ABOUT) }
                    GroupDivider()
                        LinkRow(Icons.Outlined.Public, Badge.Blue, tr("Website"), THE_GLASS_MAKER, THE_GLASS_MAKER.substringAfter("://"))
                        GroupDivider()
                        // Where to say what's wrong with it, or right.
                        LinkRow(Icons.Outlined.ChatBubbleOutline, Badge.Teal, tr("Contact on X"), CONTACT, "@" + CONTACT.substringAfterLast('/'))
                        GroupDivider()
                        LinkRow(Icons.Outlined.LocalCafe, Badge.Yellow, tr("Buy Me a Coffee"), BUY_ME_A_COFFEE, glyph = ChromeInk)
                        // Only there after a crash (or a hang the system ended), and
                        // gone once sent. Sharing is the only way it leaves the device.
                        crashReport?.let { report ->
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Outlined.BugReport,
                                color = Badge.Orange,
                                label = tr("Crash Report"),
                                onClick = {
                                    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                                        .setType("text/plain")
                                        .putExtra(android.content.Intent.EXTRA_SUBJECT, "GlassBook crash")
                                        .putExtra(android.content.Intent.EXTRA_TEXT, report)
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent.createChooser(send, null)
                                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                        val app = context.applicationContext
                                        clearScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                            com.glassbook.app.data.CrashLog.clear(app)
                                        }
                                    }
                                },
                                trailing = {
                                    Text(
                                        text = tr("Send"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            )
                        }
                }
            }

            SettingsPage.APPEARANCE -> Page(tr("Appearance"), back) {
                    SettingsGroup(null) {
                        // The look first: Original, Sea Glass or Material Glass, each
                        // as a little phone with the app in it as it is now
                        // (LittlePhone), then the brightness in whichever was picked.
                        // One phone at a time, once the page has come in.
                        var phones by remember { mutableIntStateOf(0) }
                        val phoneContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
                        LaunchedEffect(Unit) {
                            // (Sea Glass's has its type to read first.)
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.glassbook.app.ui.theme.SeaFaces.ready(phoneContext) }
                            kotlinx.coroutines.delay(260)
                            repeat(Look.entries.size + 4) {
                                androidx.compose.runtime.withFrameNanos {}
                                phones++
                            }
                        }
                        val chosenDark = when (theme) {
                            ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
                            ThemeMode.LIGHT -> false
                            ThemeMode.DARK -> true
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Look.entries.forEach { option ->
                                LookTile(
                                    look = option,
                                    label = when (option) {
                                        Look.ORIGINAL -> tr("Original")
                                        Look.SEA_GLASS -> tr("Sea Glass")
                                        Look.LIQUID_GLASS -> tr("Material Glass")
                                    },
                                    selected = option == look,
                                    dark = chosenDark,
                                    library = library,
                                    ready = phones > option.ordinal,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (option == Look.SEA_GLASS) {
                                            clearScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                                                com.glassbook.app.ui.seaglass.GlassBody.warm()
                                            }
                                        }
                                        if (option == Look.LIQUID_GLASS) {
                                            clearScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                                                com.glassbook.app.ui.liquid.MeltShader.warm()
                                            }
                                        }
                                        settings.setLook(option)
                                    }
                                )
                            }
                        }
                        // Its edge comes frosted or liquid (GlassFinish).
                        if (look == Look.LIQUID_GLASS) {
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Outlined.Opacity,
                                color = Badge.Indigo,
                                label = tr("Glass"),
                                trailing = {
                                    Segmented(
                                        options = listOf(
                                            SegmentOption(tr("Frosted")),
                                            SegmentOption(tr("Liquid"))
                                        ),
                                        selected = if (glassLiquid) 1 else 0,
                                        onSelect = { settings.setGlassLiquid(it == 1) }
                                    )
                                }
                            )
                        }
                        GroupDivider()
                        // With the weather behind the pages it's light or dark by the sky, and this waits.
                        val bySky = skied && hasPicture()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 12.dp)
                                .graphicsLayer { alpha = if (bySky) 0.42f else 1f },
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                ThemeTile(
                                    mode = mode,
                                    look = look,
                                    library = library,
                                    ready = { phones > Look.entries.size + it },
                                    label = when (mode) {
                                        ThemeMode.SYSTEM -> tr("System")
                                        ThemeMode.LIGHT -> tr("Light")
                                        ThemeMode.DARK -> tr("Dark")
                                    },
                                    selected = mode == theme,
                                    modifier = Modifier.weight(1f),
                                    onClick = { settings.setTheme(mode) }
                                )
                            }
                        }
                        if (bySky) Text(
                            text = tr("Set by the weather"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp)
                        )
                        GroupDivider()
                        // What's behind the pages, a page of its own: there's a lot to look at.
                        SettingsNav(Icons.Outlined.Wallpaper, Badge.Green, tr("Background"), value = nameOf(background)) { open(SettingsPage.BACKGROUND) }
                        GroupDivider()
                        AppIconRow()
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.Palette,
                            color = Badge.Purple,
                            label = tr("Dynamic Color"),
                            checked = dynamicColor && !(skied && weatherColoring),
                            onChange = { on ->
                                if (on) settings.setWeatherColoring(false)
                                settings.setDynamicColor(on)
                            }
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.ViewDay,
                            color = Badge.Indigo,
                            label = tr("Adaptive Tab Bar"),
                            checked = adaptiveTabBar,
                            onChange = settings::setAdaptiveTabBar
                        )
                        // Pure black behind dark mode, for OLED screens.
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.DarkMode,
                            color = Badge.Gray,
                            label = tr("AMOLED Black"),
                            // It's dark mode's page, so there's nothing for it to do in light
                            // mode, or behind the weather, where the sky is the page.
                            enabled = !bySky && theme != ThemeMode.LIGHT,
                            checked = amoledBlack,
                            onChange = settings::setAmoledBlack
                        )
                        // Last: a color of its own, once the rest is settled.
                        GroupDivider()
                        // The row opens the picker; the switch turns the color on and
                        // off without picking again.
                        val swatch = Color(customColor)
                        GroupRow(
                            icon = Icons.Outlined.ColorLens,
                            color = Badge.Pink,
                            label = tr("Custom Color"),
                            onClick = { pickerOpen = true },
                            trailing = {
                                Box(
                                    Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape)
                                )
                                Spacer(Modifier.width(12.dp))
                                AppSwitch(
                                    checked = customColorOn && !(skied && weatherColoring),
                                    onCheckedChange = { on ->
                                        haptics.play(if (on) Haptic.ToggleOn else Haptic.ToggleOff)
                                        if (on) settings.setWeatherColoring(false)
                                        settings.setCustomColorOn(on)
                                    }
                                )
                            }
                        )
                    }
                    // How the player looks (2.3).
                    SettingsGroup(tr("Player")) {
                        GroupSwitch(
                            icon = Icons.Outlined.PlayCircle,
                            color = Badge.Purple,
                            label = tr("Simple Player"),
                            checked = simplePlayer,
                            onChange = settings::setSimplePlayer
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.TouchApp,
                            color = Badge.Orange,
                            label = tr("Simple Menu"),
                            checked = simpleMenu,
                            onChange = settings::setSimpleMenu
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.GraphicEq,
                            color = Badge.Teal,
                            label = tr("Wave Line"),
                            checked = waveLine,
                            onChange = settings::setWaveLine
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.Fullscreen,
                            color = Badge.Indigo,
                            label = tr("Full-Screen Cover"),
                            checked = fullCover,
                            onChange = settings::setFullCover
                        )
                        GroupDivider()
                        // A cover of your own for any book, a page of its own.
                        SettingsNav(Icons.Outlined.Image, Badge.Green, tr("Covers")) { open(SettingsPage.COVERS) }
                        // What the player's line is: the chapter, or all of the book.
                        GroupDivider()
                        GroupRow(
                            icon = Icons.Outlined.LinearScale,
                            color = Badge.Blue,
                            label = tr("Scrubber"),
                            trailing = {
                                Segmented(
                                    options = listOf(SegmentOption(tr("Chapter")), SegmentOption(tr("Whole Book"))),
                                    selected = if (scrubWholeBook) 1 else 0,
                                    onSelect = { settings.setScrubWholeBook(it == 1) }
                                )
                            }
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.SignalCellularOff,
                            color = Badge.Gray,
                            label = tr("Hide Status Bar"),
                            checked = hideStatusBar,
                            onChange = settings::setHideStatusBar
                        )
                    }
                    // Haptics: off, or as hard as this phone needs.
                    // Some motors play the same tick far softer than others.
                    SettingsGroup(tr("Haptics")) {
                        GroupSwitch(
                            icon = Icons.Outlined.Vibration,
                            color = Badge.Orange,
                            label = tr("Haptics"),
                            checked = hapticsOn,
                            onChange = settings::setHaptics
                        )
                        if (hapticsOn) {
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Outlined.GraphicEq,
                                color = Badge.Red,
                                label = tr("Strength"),
                                trailing = {
                                    Segmented(
                                        options = listOf(
                                            SegmentOption(tr("Soft")),
                                            SegmentOption(tr("Medium")),
                                            SegmentOption(tr("Strong"))
                                        ),
                                        selected = hapticStrength.ordinal,
                                        onSelect = {
                                            settings.setHapticStrength(com.glassbook.app.data.HapticStrength.entries[it])
                                            // Felt at the new strength straight away.
                                            haptics.play(Haptic.Select)
                                        }
                                    )
                                }
                            )
                        }
                    }

            }

            SettingsPage.BACKGROUND -> Page(tr("Background"), back, backTo = tr("Appearance")) { BackgroundPage(settings, look) }
            SettingsPage.COVERS -> Page(tr("Covers"), back, backTo = tr("Appearance")) { CoversPage(settings) }

            SettingsPage.PLAYBACK -> Page(tr("Playback"), back) {
                    SettingsGroup(null) {
                        GroupRow(
                            icon = skipForwardIcon(skipSeconds),
                            color = Badge.Orange,
                            label = tr("Skip Buttons"),
                            trailing = {
                                Segmented(
                                    options = listOf(
                                        SegmentOption(tr("{0}s", 15), skipBackIcon(15)),
                                        SegmentOption(tr("{0}s", 30), skipBackIcon(30))
                                    ),
                                    selected = if (skipSeconds == 15) 0 else 1,
                                    onSelect = { settings.setSkipSeconds(if (it == 0) 15 else 30) }
                                )
                            }
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.GraphicEq,
                            color = Badge.Teal,
                            label = tr("Skip Silence"),
                            checked = skipSilence,
                            onChange = settings::setSkipSilence
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.RecordVoiceOver,
                            color = Badge.Green,
                            label = tr("Boost Voices"),
                            checked = voiceBoost,
                            onChange = settings::setVoiceBoost
                        )
                    }
            }

            SettingsPage.TRANSCRIPTS -> Page(tr("Transcripts"), back) {
                TranscriptSettings()
            }

            SettingsPage.LIBRARY -> Page(tr("Library"), back) {
                    // Listen Now's daily goal: it can be put away altogether.
                    SettingsGroup(tr("Listen Now")) {
                        GroupSwitch(
                            icon = Icons.Outlined.TrackChanges,
                            color = Badge.Green,
                            label = tr("Daily Goal"),
                            checked = showGoal,
                            onChange = settings::setShowGoal
                        )
                        AnimatedVisibility(visible = showGoal) {
                            Column {
                                GroupDivider()
                                GroupSwitch(
                                    icon = Icons.Outlined.LocalFireDepartment,
                                    color = Badge.Orange,
                                    label = tr("Streak"),
                                    checked = showStreak,
                                    onChange = settings::setShowStreak
                                )
                            }
                        }
                    }
                    SettingsGroup(tr("Library")) {
                        GroupRow(icon = Icons.Outlined.SwapVert, color = Badge.Indigo, label = tr("Library Order"))
                        FlowRow(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = labelStart(), end = 16.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SortMode.entries.forEach { mode ->
                                Pill(label = mode.title(), active = mode == sort, onClick = { if (mode != sort) onSortChange(mode) })
                            }
                        }
                        GroupDivider()
                        // Also a pinch on the grid itself.
                        GroupRow(
                            icon = Icons.Outlined.GridView,
                            color = Badge.Purple,
                            label = tr("Grid Size"),
                            trailing = {
                                Segmented(
                                    options = listOf(
                                        SegmentOption(tr("Large")),
                                        SegmentOption(tr("Small"))
                                    ),
                                    selected = if (gridSize == GridSize.SMALL) 1 else 0,
                                    onSelect = { settings.setGridSize(if (it == 1) GridSize.SMALL else GridSize.LARGE) }
                                )
                            }
                        )
                    }
                    SettingsGroup(tr("Details")) {
                        // New books get theirs from Audible's catalog by themselves.
                        GroupSwitch(
                            icon = Icons.Outlined.Search,
                            color = Badge.Teal,
                            label = tr("Match New Books Online"),
                            checked = autoMatch,
                            onChange = settings::setAutoMatch
                        )
                        GroupDivider()
                        // Off, a match only changes the cover and details (GitHub issue #1).
                        GroupSwitch(
                            icon = Icons.AutoMirrored.Outlined.List,
                            color = Badge.Blue,
                            label = tr("Chapters from Matches"),
                            checked = matchChapters,
                            onChange = settings::setMatchChapters
                        )
                        // Only once something has been hidden: the way to undo Not interested.
                        if (hiddenCount > 0) {
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Outlined.VisibilityOff,
                                color = Badge.Pink,
                                label = tr("Hidden from Discover"),
                                onClick = {
                                    haptics.play(Haptic.ToggleOn)
                                    onUnhideAll()
                                },
                                trailing = {
                                    Text(
                                        text = tr("Show {0} again", hiddenCount),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            )
                        }
                    }

                    SettingsGroup(tr("Folders")) {
                        folders.sorted().forEach { folder ->
                            GroupRow(
                                icon = Icons.Outlined.Folder,
                                color = Badge.Yellow,
                                glyph = ChromeInk,
                                label = folderName(folder),
                                trailing = {
                                    Box(
                                        Modifier
                                            .size(34.dp)
                                            .buttonGlass(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), CircleShape)
                                            .clickable {
                                                haptics.play(Haptic.ToggleOff)
                                                onRemoveFolder(folder)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = tr("Stop watching"),
                                            tint = buttonInk(MaterialTheme.colorScheme.onSurfaceVariant),
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            )
                            GroupDivider()
                        }
                        GroupRow(
                            icon = Icons.Outlined.CreateNewFolder,
                            color = Badge.Blue,
                            label = tr("Add a Folder"),
                            onClick = {
                                haptics.play(Haptic.Tap)
                                onAddFolder()
                            },
                            trailing = { Chevron() }
                        )
                    }
            }

            SettingsPage.SYNC -> Page(tr("Sync & Backup"), back) {
                DriveGroup()
                BackupGroup()
            }

            SettingsPage.ABOUT -> Page(tr("About"), back) {
                    SettingsGroup(null) {
                        GroupRow(
                            icon = Icons.Outlined.WavingHand,
                            color = Badge.Purple,
                            label = tr("Welcome Tour"),
                            onClick = onShowTour,
                            trailing = { Chevron() }
                        )
                        GroupDivider()
                        GroupRow(
                            icon = Icons.Outlined.SystemUpdate,
                            color = Badge.Green,
                            label = tr("Check for Updates"),
                            onClick = onCheckUpdates,
                            modifier = if (updateAnchor != null) Modifier.menuAnchor(updateAnchor, 0.dp) else Modifier,
                            trailing = {
                                Text(
                                    text = appVersion,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
            }
        }
    }

    if (pickerOpen) {
        ColorPickerSheet(
            initial = customColor,
            onPick = { argb ->
                settings.setCustomColor(argb)
                settings.setCustomColorOn(true)
            },
            onDismiss = { pickerOpen = false }
        )
    }

}

// ------------------------------------------------------------------ pages

/** Settings' pages (2.5): the list of what there is to set, and a page for each. Back goes to [parent]. */
private enum class SettingsPage(val parent: SettingsPage?) {
    MAIN(null),
    APPEARANCE(MAIN),
    BACKGROUND(APPEARANCE),
    COVERS(APPEARANCE),
    PLAYBACK(MAIN),
    TRANSCRIPTS(MAIN),
    LIBRARY(MAIN),
    SYNC(MAIN),
    ABOUT(MAIN);

    val depth: Int get() = parent?.let { it.depth + 1 } ?: 0
}

private fun <T> settingsPageSpring() = spring<T>(dampingRatio = 0.92f, stiffness = 380f)

/**
 * One page of Settings: its big title, which hands over to a small one in the
 * bar as the page scrolls, and on every page but the first, a way back in
 * the bar's corner, named for where it goes.
 */
@Composable
private fun SettingsPageFrame(
    title: String,
    onBack: (() -> Unit)?,
    backTo: String,
    pageGround: Color,
    opaque: Boolean,
    bottomInset: Dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val scroll = rememberScrollState()
    val collapse = rememberTitleCollapse({ 0 }, { scroll.value })
    // Its tab tapped again: back to the list of settings, or up to the top of it.
    OnTabAgain(scroll, leave = { (onBack != null).also { if (it) onBack?.invoke() } })
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    val liquid = com.glassbook.app.ui.liquid.LocalLiquid.current
    // The way back and the small title are glass over the page, so they need the page to look through to.
    val pageGlass = com.glassbook.app.ui.liquid.rememberPageBackdrop(pageGround)
    val pageHaze = rememberPageHaze()
    Box(
        Modifier
            .fillMaxSize()
            .then(if (opaque) Modifier.background(pageGround) else Modifier)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .hazeSource(pageHaze)
                .liquidBackdrop(pageGlass)
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp)
                .padding(bottom = bottomInset + 24.dp)
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            Spacer(Modifier.statusRoomPadding().height(PageTitleTop))
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.bigTitleFade { collapse.value }
            )
            content()
        }

        TopGlassFade(
            hazeState = pageHaze,
            pageColor = pageGround,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )

        // The bar: the way back, and the small title once the big one has gone.
        Row(
            Modifier
                .fillMaxWidth()
                .statusRoomPadding()
                .height(60.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                SettingsBackPill(backTo, onBack, pageGlass)
                Spacer(Modifier.width(8.dp))
            }
            TitlePill(title, collapse, pageGlass)
        }
    }
}

/** Back to the list: a chevron and "Settings", in the bar's pill (glass over the page in Material Glass). */
@Composable
private fun SettingsBackPill(to: String, onBack: () -> Unit, page: com.glassbook.app.ui.liquid.LiquidBackdrop?) {
    val liquid = com.glassbook.app.ui.liquid.LocalLiquid.current
    val tint = liquid?.tones?.onContainer ?: MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .then(
                if (liquid != null) Modifier.liquidGlass(page, com.glassbook.app.ui.liquid.LiquidMaterial.regular(liquid.tones), dark = liquid.dark)
                else Modifier.chromePill(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f), seed = 13)
            )
            .clip(RoundedCornerShape(percent = 50))
            .clickable(onClick = onBack)
            .padding(start = 8.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(text = to, style = MaterialTheme.typography.titleMedium, color = tint)
    }
}

/** A row on the first page: what it opens, with its current value on the right where that helps. */
@Composable
internal fun SettingsNav(icon: ImageVector, color: Color, label: String, value: String? = null, onClick: () -> Unit) {
    GroupRow(
        icon = icon,
        color = color,
        label = label,
        onClick = onClick,
        trailing = {
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.width(4.dp))
            }
            Chevron()
        }
    )
}

/** A way out of the app, to [url]. */
@Composable
private fun LinkRow(icon: ImageVector, color: Color, label: String, url: String, value: String? = null, glyph: Color = Color.White) {
    val context = androidx.compose.ui.platform.LocalContext.current
    GroupRow(
        icon = icon,
        color = color,
        glyph = glyph,
        label = label,
        onClick = {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        },
        trailing = {
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.width(8.dp))
            }
            Icon(
                Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    )
}

// ------------------------------------------------------------------ the parts

/** theglassmaker's site, his X, and his Buy Me a Coffee page: in Settings, and on TV in its About. (The X name has a capital I where you'd read an l.) */
internal const val THE_GLASS_MAKER = "https://theglassmaker.github.io"
internal const val CONTACT = "https://x.com/thegIassmaker"
internal const val BUY_ME_A_COFFEE = "https://buymeacoffee.com/theglassmaker"

/** The badge colors: Apple's system palette, which reads in light and dark alike. */

internal object Badge {
    val Yellow = Color(0xFFFFCC00)
    val Orange = Color(0xFFFF9500)
    val Pink = Color(0xFFFF2D55)
    val Indigo = Color(0xFF5856D6)
    val Blue = Color(0xFF0A84FF)
    val Teal = Color(0xFF30B0C7)
    val Green = Color(0xFF34C759)
    val Purple = Color(0xFFAF52DE)
    val Red = Color(0xFFFF3B30)
    /** Apple's General and About: the gray of settings that are about the app itself. */
    val Gray = Color(0xFF8E8E93)
}

@Composable
internal fun IconBadge(icon: ImageVector, color: Color, size: Dp = 32.dp, glyph: Color = Color.White) {
    // Sea Glass: each badge is a small pebble of glass in its color, so a
    // setting is still found by color first.
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    if (tokens != null) {
        val pigment = com.glassbook.app.ui.seaglass.rememberPigment(color, tokens.dark)
        com.glassbook.app.ui.seaglass.GlassSurface(
            pigment = pigment,
            dark = tokens.dark,
            recipe = com.glassbook.app.ui.seaglass.GlassRecipe.Pebble,
            seed = icon.name.hashCode(),
            corner = 0.62f,
            modifier = Modifier.size(size)
        ) {
            Icon(icon, contentDescription = null, tint = pigment.ink, modifier = Modifier.size(size * 0.56f))
        }
        return
    }
    // Material Glass: a round of the same hue in the look's own tones, so
    // color still finds the setting but the page stays one family.
    val liquid = com.glassbook.app.ui.liquid.LocalLiquid.current
    if (liquid != null) {
        val t = remember(color, liquid.dark) { com.glassbook.app.ui.liquid.glassTones(color, liquid.dark) }
        Box(
            Modifier.size(size + 4.dp).tonePiece(t.container, light = 0.45f),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = t.onContainer, modifier = Modifier.size(size * 0.62f))
        }
        return
    }
    // Original: a flat round of the color itself.
    Box(
        Modifier.size(size + 4.dp).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = glyph, modifier = Modifier.size(size * 0.6f))
    }
}

/** Where a row's label starts, for what's under it to start there too. */
@Composable
internal fun labelStart(): Dp = if (inGroups()) 66.dp else 62.dp

/** A titled card of rows. */
@Composable
internal fun SettingsGroup(
    title: String?,
    content: @Composable ColumnScope.() -> Unit
) {
    if (title != null) {
        Caption(title, Modifier.padding(start = 14.dp, top = 22.dp, bottom = 8.dp))
    } else {
        Spacer(Modifier.height(16.dp))
    }
    val tokens = com.glassbook.app.ui.seaglass.LocalSea.current
    val grouped = inGroups()
    val cut = grouped && hasPicture()
    Box(
        Modifier
            .fillMaxWidth()
            // Drawn by itself first, so the gaps between its rows can be cut out of it ([GroupDivider]).
            .graphicsLayer {
                compositingStrategy = if (cut) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto
            }
            .clip(RoundedCornerShape(if (grouped) 28.dp else 24.dp))
            // Sea Glass: paper cards with a hairline edge.
            .then(if (tokens != null) Modifier.border(0.75.dp, tokens.hairline, RoundedCornerShape(24.dp)) else Modifier)
    ) {
        // A layer of its own: over a picture it's drawn again as the page scrolls, and the rows aren't.
        Box(Modifier.matchParentSize().graphicsLayer {}.cardOnPicture(MaterialTheme.colorScheme.surfaceContainerHigh, solid = true, corner = if (grouped) 28.dp else 24.dp))
        Column(Modifier.fillMaxWidth().graphicsLayer {}, content = content)
    }
}

/**
 * Between two rows of a group. The card comes apart there into two, a hair of
 * the page between them, their corners just rounded; with a picture behind the
 * page it's the picture that's between them. Sea Glass has a hairline,
 * starting where the labels do, so the badges stay a column.
 */
@Composable
internal fun GroupDivider() {
    if (inGroups()) {
        val page = MaterialTheme.colorScheme.background
        val blend = if (hasPicture()) androidx.compose.ui.graphics.BlendMode.Clear else androidx.compose.ui.graphics.BlendMode.SrcOver
        val cut = remember { androidx.compose.ui.graphics.Path() }
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .drawBehind {
                    val r = 7.dp.toPx()
                    val w = size.width
                    val h = size.height
                    drawRect(page, blendMode = blend)
                    cut.reset()
                    // What rounding each of the four corners takes off.
                    for (left in listOf(true, false)) for (up in listOf(true, false)) {
                        val x = if (left) 0f else w
                        val dx = if (left) r else -r
                        val y = if (up) 0f else h
                        val dy = if (up) -r else r
                        cut.moveTo(x, y)
                        cut.lineTo(x + dx, y)
                        cut.quadraticTo(x + dx * 0.10f, y + dy * 0.10f, x, y + dy)
                        cut.close()
                    }
                    drawPath(cut, page, blendMode = blend)
                }
        )
        return
    }
    Box(
        Modifier
            .padding(start = 62.dp)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    )
}

@Composable
internal fun GroupRow(
    icon: ImageVector,
    color: Color,
    label: String,
    glyph: Color = Color.White,
    onClick: (() -> Unit)? = null,
    /** A second, smaller line under the label. */
    detail: String? = null,
    /** Red for an action that removes something; the theme's ink otherwise. */
    labelColor: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, color, glyph = glyph)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = labelColor ?: MaterialTheme.colorScheme.onSurface,
                // Beside a wide pair of choices, a long name takes a second line.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!detail.isNullOrBlank()) Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { trailing() }
        }
    }
}

/** A row whose whole width toggles its switch. */
@Composable
internal fun GroupSwitch(
    icon: ImageVector,
    color: Color,
    label: String,
    checked: Boolean,
    /** Off for now, because of something else that's set: it dims, and its switch rests where it was. */
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    val haptics = rememberHaptics()
    val shown by animateFloatAsState(if (enabled) 1f else 0.42f, tween(220), label = "switchRow")
    GroupRow(
        icon = icon,
        color = color,
        label = label,
        onClick = if (!enabled) null else ({
            haptics.play(if (!checked) Haptic.ToggleOn else Haptic.ToggleOff)
            onChange(!checked)
        }),
        // (The switch has a feel of its own.)
        trailing = { AppSwitch(checked = checked && enabled, onCheckedChange = if (enabled) onChange else null) },
        modifier = Modifier.graphicsLayer { alpha = shown }
    )
}

@Composable
internal fun Chevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/*
 * The Appearance choices (2.0, round two). Each is a little screen in a
 * frame, the name under it, and the chosen one ringed in the accent with a
 * check. One design for every look: in the first 2.0 build each look drew
 * its own (Liquid Glass had radio buttons under narrower screens), so the
 * tiles jumped in size and style as you picked between them.
 *
 * What's on them is the app itself, made of its own pieces (LittlePhone, 2.7):
 * your Library as each look has it, with its background, its colors and what's
 * playing. The brightness tiles show the look you're in. Each look's name is
 * set in its own typeface.
 */

/** One Appearance choice: the little phone in its frame, the check when it's chosen, the name under it. */
@Composable
private fun AppearanceTile(
    label: String,
    labelStyle: androidx.compose.ui.text.TextStyle,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    phone: @Composable () -> Unit
) {
    val haptics = rememberHaptics()
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable {
                if (!selected) haptics.play(Haptic.Select)
                onClick()
            }
            .semantics {
                role = androidx.compose.ui.semantics.Role.RadioButton
                this.selected = selected
            }
            .padding(start = 7.dp, end = 7.dp, top = 7.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(LittlePhoneShape)
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) accent else ink.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(4.dp)
                    .clip(RoundedCornerShape(14.dp))
            ) { phone() }
            if (selected) {
                Box(
                    Modifier
                        // On the frame's corner, off the page's own buttons.
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-4).dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = labelStyle,
            color = if (selected) accent else ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A look's name in that look's own typeface, the same whichever look you're in. */
@Composable
internal fun lookLabelStyle(look: Look, selected: Boolean): androidx.compose.ui.text.TextStyle = when (look) {
    Look.ORIGINAL -> com.glassbook.app.ui.theme.GlassType.labelLarge.copy(
        fontSize = 14.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
    )
    Look.SEA_GLASS -> MaterialTheme.typography.labelLarge.copy(
        fontFamily = com.glassbook.app.ui.theme.SeaSerif,
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
        fontSynthesis = androidx.compose.ui.text.font.FontSynthesis.None
    )
    Look.LIQUID_GLASS -> MaterialTheme.typography.labelLarge.copy(
        fontFamily = com.glassbook.app.ui.theme.GlassSans,
        fontSize = 14.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        letterSpacing = 0.sp
    )
}

@Composable
private fun LookTile(
    look: Look,
    label: String,
    selected: Boolean,
    /** By the Theme setting. The sky decides where it's behind this look's pages. */
    dark: Boolean,
    library: LittleLibrary,
    ready: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) = AppearanceTile(
    label = label,
    labelStyle = lookLabelStyle(look, selected),
    selected = selected,
    modifier = modifier,
    onClick = onClick
) {
    val wish = rememberWish(look, dark)
    LittlePhone(look, wish?.sky?.dark ?: dark, library, wish, Modifier.fillMaxSize(), ready)
}

@Composable
private fun ThemeTile(
    mode: ThemeMode,
    look: Look,
    label: String,
    selected: Boolean,
    library: LittleLibrary,
    /** Whether the [n]th of these tiles' phones may be set out yet; System has two. */
    ready: (n: Int) -> Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) = AppearanceTile(
    label = label,
    labelStyle = MaterialTheme.typography.labelLarge.copy(
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
    ),
    selected = selected,
    modifier = modifier,
    onClick = onClick
) {
    // The weather settles light or dark by itself, so there's no sky in these.
    @Composable
    fun Phone(dark: Boolean, n: Int, modifier: Modifier = Modifier) =
        LittlePhone(look, dark, library, rememberWish(look, dark).takeIf { it?.sky == null }, modifier.fillMaxSize(), ready(n))
    when (mode) {
        ThemeMode.SYSTEM -> {
            Phone(false, 0)
            Phone(true, 1, Modifier.drawWithContent { clipRect(left = size.width / 2f) { this@drawWithContent.drawContent() } })
        }
        ThemeMode.LIGHT -> Phone(false, 2)
        ThemeMode.DARK -> Phone(true, 3)
    }
}

/** The library order's name, in the phone's language. */
internal fun SortMode.title(): String = when (this) {
    SortMode.RECENT -> tr("Recently added")
    SortMode.TITLE -> tr("Title")
    SortMode.AUTHOR -> tr("Author")
    SortMode.GENRE -> tr("Genre")
    SortMode.PROGRESS -> tr("In progress")
}
