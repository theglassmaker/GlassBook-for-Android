package com.glassbook.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.ui.theme.Orange500
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.AppIcons

/*
 * The welcome (1.3): a few short steps the first time GlassBook opens, each
 * one screen with a button to go on. Not a carousel: there's nothing to swipe,
 * and Skip ends it at any point.
 *
 *   1. GlassBook, with the app icon you'd have picked
 *   2. How books come in: a folder, covers found for you, your place kept
 *   3. Sync with Google, said plainly, with Sign in or Not now
 *   4. Free with no ads, and Buy me a coffee
 *
 * Someone who had books before 1.3 gets only 3 and 4: the rest they know.
 * The same three lines about Google come up again before signing in from
 * Settings (SyncIntroSheet), so nobody signs in without seeing them.
 */

private enum class IntroStep { WELCOME, BOOKS, SYNC, SUPPORT }

@Composable
fun Onboarding(updateOnly: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as GlassBookApp
    val uri = LocalUriHandler.current
    val haptics = rememberHaptics()
    val account by app.account.state.collectAsStateWithLifecycle()
    val steps = remember(updateOnly) {
        if (updateOnly) listOf(IntroStep.SYNC, IntroStep.SUPPORT) else IntroStep.entries.toList()
    }
    var index by remember { mutableIntStateOf(0) }
    val step = steps[index]
    var signingIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }
    val access = rememberGoogleAccess(onError = {
        signingIn = false
        signInError = it
    })

    // Back goes a step back; on the first step it leaves the app as usual.
    androidx.activity.compose.BackHandler(enabled = index > 0) { index-- }

    fun next() {
        haptics.play(Haptic.Tap)
        if (index < steps.lastIndex) index++ else onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // Every touch is the welcome's while it's up.
            .pointerInput(Unit) {}
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 28.dp)
        ) {
            // Skip, on every step but the last.
            Box(Modifier.fillMaxWidth().height(52.dp)) {
                if (step != IntroStep.SUPPORT) {
                    Text(
                        text = tr("Skip"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.play(Haptic.Tap)
                                onDone()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (slideInHorizontally(tween(360)) { it / 6 } + fadeIn(tween(300))) togetherWith
                        (slideOutHorizontally(tween(300)) { -it / 6 } + fadeOut(tween(180)))
                },
                modifier = Modifier.weight(1f),
                label = "intro"
            ) { shown ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center
                ) {
                    when (shown) {
                        IntroStep.WELCOME -> WelcomeStep()
                        IntroStep.BOOKS -> BooksStep()
                        IntroStep.SYNC -> SyncStep(updateOnly)
                        IntroStep.SUPPORT -> SupportStep()
                    }
                }
            }

            // The buttons for the step.
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                signInError?.takeIf { step == IntroStep.SYNC }?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
                when (step) {
                    IntroStep.WELCOME -> IntroButton(tr("Get started"), onClick = ::next)
                    IntroStep.BOOKS -> IntroButton(tr("Continue"), onClick = ::next)
                    IntroStep.SYNC -> {
                        if (account.signedIn) {
                            IntroButton(tr("Continue"), onClick = ::next)
                        } else {
                            IntroButton(tr("Sign in with Google"), busy = signingIn) {
                                if (signingIn) return@IntroButton
                                signInError = null
                                signingIn = true
                                access { token ->
                                    app.account.onSignedIn(token)
                                    signingIn = false
                                    next()
                                }
                            }
                            IntroTextButton(tr("Not now"), onClick = ::next)
                        }
                    }
                    IntroStep.SUPPORT -> {
                        IntroButton(tr("Start listening"), onClick = ::next)
                        IntroTextButton(tr("Buy me a coffee")) {
                            haptics.play(Haptic.Tap)
                            runCatching { uri.openUri(BUY_ME_A_COFFEE) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    val context = LocalContext.current
    val icon = remember { runCatching { AppIcons.current(context).preview }.getOrNull() }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (icon != null) {
            Box(
                Modifier
                    .size(112.dp)
                    .shadow(24.dp, RoundedCornerShape(30.dp), ambientColor = Orange500, spotColor = Orange500)
                    .clip(RoundedCornerShape(30.dp))
            ) {
                // The preview is the whole adaptive canvas; a launcher shows
                // its middle two thirds.
                Image(
                    painter = painterResource(icon),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(112.dp)
                        .graphicsLayer {
                            scaleX = 1.5f
                            scaleY = 1.5f
                        }
                )
            }
        }
        Spacer(Modifier.height(28.dp))
        IntroTitle("GlassBook", center = true)
        Spacer(Modifier.height(10.dp))
        IntroBody(tr("An audiobook player for the books you have."), center = true)
    }
}

@Composable
private fun BooksStep() {
    Column(Modifier.fillMaxWidth()) {
        IntroTitle(tr("Your books"))
        Spacer(Modifier.height(26.dp))
        IntroPoint(Icons.Outlined.FolderOpen, Badge.Orange, tr("Choose a folder"), tr("Every audiobook in it comes in, with its chapters."))
        IntroPoint(Icons.Outlined.Image, Badge.Blue, tr("Covers found for you"), tr("From Audible's catalog, when it's plainly the same book."))
        IntroPoint(Icons.Outlined.Bookmarks, Badge.Green, tr("Your place, kept"), tr("To the second, in every book, with bookmarks."))
    }
}

@Composable
private fun SyncStep(updateOnly: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        if (updateOnly) {
            Text(
                text = tr("NEW IN 1.3"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
        }
        IntroTitle(tr("Sync with Google"))
        Spacer(Modifier.height(26.dp))
        SyncPoints()
    }
}

@Composable
private fun SupportStep() {
    Column(Modifier.fillMaxWidth()) {
        IconBadge(Icons.Outlined.LocalCafe, Badge.Yellow, size = 56.dp)
        Spacer(Modifier.height(24.dp))
        IntroTitle(tr("Free, with no ads"))
        Spacer(Modifier.height(10.dp))
        IntroBody(tr("GlassBook is made by one person. If you enjoy it, you can support it with a coffee."))
    }
}

/**
 * What signing in with Google does, in three lines: the onboarding's sync
 * step and the sheet before signing in from Settings both show these.
 */
@Composable
internal fun SyncPoints() {
    IntroPoint(Icons.Outlined.Sync, Badge.Blue, tr("Your library on every phone"), tr("Where you are, bookmarks, collections and Want to Listen."))
    IntroPoint(Icons.Outlined.CloudUpload, Badge.Teal, tr("Your books in your Drive, if you like"), tr("In a GlassBook folder. Another phone plays them while they download."))
    IntroPoint(Icons.Outlined.Lock, Badge.Gray, tr("Only in your account"), tr("There's no GlassBook server. It only sees what it puts in your Drive."))
}

/**
 * Before signing in from Settings (1.3): the same three lines as the
 * welcome's sync step, then Google's own screens.
 */
@Composable
internal fun SyncIntroSheet(signingIn: Boolean, error: String?, onSignIn: () -> Unit, onDismiss: () -> Unit) {
    GlassSheet(onDismiss = onDismiss, padded = true) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = tr("Sync with Google"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(20.dp))
            SyncPoints()
            error?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            IntroButton(tr("Sign in with Google"), busy = signingIn, onClick = onSignIn)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun IntroTitle(text: String, center: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = if (center) Modifier.fillMaxWidth() else Modifier
    )
}

@Composable
private fun IntroBody(text: String, center: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = if (center) Modifier.fillMaxWidth() else Modifier
    )
}

/** One line of a step: a badge in its color, a short title, and a line under it. */
@Composable
private fun IntroPoint(icon: ImageVector, color: androidx.compose.ui.graphics.Color, title: String, detail: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 22.dp),
        verticalAlignment = Alignment.Top
    ) {
        IconBadge(icon, color, size = 40.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** The step's main button: a full-width capsule in the accent. */
@Composable
private fun IntroButton(label: String, busy: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (busy) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}

/** The quieter choice under it: Not now, or Buy me a coffee. */
@Composable
private fun IntroTextButton(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 12.dp)
    )
}
