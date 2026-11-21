package com.glassbook.app.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.AccountState
import com.glassbook.app.data.GoogleAuth
import com.glassbook.app.ui.theme.ErrorRed
import kotlinx.coroutines.launch

/*
 * Settings' Google section (1.3), GlassCast's account card with GlassBook's
 * Drive group under it. See data/GoogleAccount and data/DriveStore.
 */

/**
 * The account card at the top of Settings. Signed out, "Sign in with
 * Google"; signed in, the photo, name and email, and when the library last
 * synced. Tapping it then opens the account sheet (Sync now, Sign out).
 */
@Composable
internal fun AccountCard() {
    val context = LocalContext.current
    val app = context.applicationContext as GlassBookApp
    val account by app.account.state.collectAsStateWithLifecycle()
    var sheetOpen by remember { mutableStateOf(false) }
    // Signed out, the card first shows what signing in does (Onboarding.kt).
    var introOpen by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }
    var signingIn by remember { mutableStateOf(false) }
    val access = rememberGoogleAccess(onError = {
        signingIn = false
        signInError = it
    })

    fun signIn() {
        signInError = null
        signingIn = true
        access { token ->
            app.account.onSignedIn(token)
            signingIn = false
            introOpen = false
        }
    }

    SettingsGroup(null) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable {
                    when {
                        account.signedIn && !account.needsSignIn -> sheetOpen = true
                        // Signed in before: straight back in, no need for the lines again.
                        account.needsSignIn -> signIn()
                        else -> {
                            signInError = null
                            introOpen = true
                        }
                    }
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(account.photoUrl.takeIf { account.signedIn }, 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (account.signedIn) {
                    Text(
                        text = account.name.ifBlank { account.email },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = account.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = tr("Sign in with Google"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                accountStatus(context, account, signInError)?.let { (text, error) ->
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            if (account.syncing || signingIn) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
                Chevron()
            }
        }
    }

    if (sheetOpen) AccountSheet(onDismiss = { sheetOpen = false })
    if (introOpen) {
        SyncIntroSheet(
            signingIn = signingIn,
            error = signInError,
            onSignIn = { if (!signingIn) signIn() },
            onDismiss = { introOpen = false }
        )
    }
}

/**
 * Signed in: your books in your own Drive. Keep books in Drive uploads
 * every book on this phone to the GlassBook folder; Wi-Fi only holds
 * uploads and the downloads of books from Drive for Wi-Fi.
 */
@Composable
internal fun DriveGroup() {
    val context = LocalContext.current
    val app = context.applicationContext as GlassBookApp
    val account by app.account.state.collectAsStateWithLifecycle()
    if (!account.signedIn) return
    val keep by app.settings.keepInDrive.collectAsStateWithLifecycle()
    val wifiOnly by app.settings.driveWifiOnly.collectAsStateWithLifecycle()
    val uploads by app.drive.uploads.collectAsStateWithLifecycle()
    val books by app.library.books.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val toUpload = remember(books) { books.count { !it.inDrive && !it.fromDrive } }

    fun setKeep(on: Boolean) {
        haptics.play(if (on) Haptic.ToggleOn else Haptic.ToggleOff)
        app.settings.setKeepInDrive(on)
        if (on) app.drive.uploadSoon() else app.drive.stopUploads()
    }

    fun setWifi(on: Boolean) {
        haptics.play(if (on) Haptic.ToggleOn else Haptic.ToggleOff)
        app.settings.setDriveWifiOnly(on)
        app.drive.uploadSoon()
        com.glassbook.app.player.DriveMedia.applyRequirements()
    }

    SettingsGroup(tr("GOOGLE DRIVE")) {
        GroupRow(
            icon = Icons.Outlined.CloudUpload,
            color = Badge.Blue,
            label = tr("Keep books in Drive"),
            detail = when {
                !keep -> null
                uploads.title != null -> tr("Uploading {0}", uploads.title.orEmpty())
                toUpload == 1 -> tr("1 book to upload")
                toUpload > 1 -> tr("{0} books to upload", toUpload)
                books.isNotEmpty() -> tr("All your books are in Drive")
                else -> null
            },
            onClick = { setKeep(!keep) },
            trailing = { AppSwitch(checked = keep, onCheckedChange = { setKeep(it) }) }
        )
        // The upload under way: how far through the book, and how many after it.
        if (keep && uploads.title != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 62.dp, end = 16.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LinearProgressIndicator(
                    progress = { uploads.progress },
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
                if (uploads.queued > 0) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = tr("{0} more", uploads.queued),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        uploads.error?.let { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 62.dp, end = 16.dp, bottom = 12.dp)
            )
        }
        GroupDivider()
        GroupRow(
            icon = Icons.Outlined.Wifi,
            color = Badge.Teal,
            label = tr("Wi-Fi only"),
            onClick = { setWifi(!wifiOnly) },
            trailing = { AppSwitch(checked = wifiOnly, onCheckedChange = { setWifi(it) }) }
        )
    }
}

/** The line under the name: syncing, when it last synced, or what went wrong. Second is "is an error". */
private fun accountStatus(context: Context, account: AccountState, signInError: String?): Pair<String, Boolean>? = when {
    signInError != null -> signInError to true
    !account.signedIn -> null
    account.needsSignIn -> tr("Sign in again to keep syncing") to true
    account.syncing -> tr("Syncing…") to false
    account.error != null -> account.error to true
    account.lastSyncAt > 0 -> tr("Synced {0}", formatBackupTime(context, account.lastSyncAt)) to false
    else -> null
}

/** The account's photo in a circle, or a person glyph until there is one. */
@Composable
private fun Avatar(url: String?, size: Dp) {
    val store = LocalImageStore.current
    var bitmap by remember(url) { mutableStateOf(url?.let { store.peek(it, 192) }) }
    LaunchedEffect(url) {
        if (bitmap == null && !url.isNullOrBlank()) bitmap = store.load(url, 192)
    }
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else {
            Icon(
                Icons.Outlined.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.5f)
            )
        }
    }
}

/** Signed in: the account, Sync now, and signing out. */
@Composable
private fun AccountSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as GlassBookApp
    val account by app.account.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()

    GlassSheet(onDismiss = onDismiss, padded = true) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(account.photoUrl, 76.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                text = account.name.ifBlank { account.email },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (account.name.isNotBlank()) {
                Text(
                    text = account.email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            accountStatus(context, account, null)?.let { (text, error) ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(22.dp))
            SheetPillButton(
                label = if (account.syncing) tr("Syncing…") else tr("Sync now"),
                icon = Icons.Outlined.Sync,
                fill = MaterialTheme.colorScheme.primary,
                ink = MaterialTheme.colorScheme.onPrimary,
                onClick = {
                    if (!account.syncing) {
                        haptics.play(Haptic.Tap)
                        app.account.syncNow()
                    }
                }
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = tr("Sign out"),
                style = MaterialTheme.typography.labelLarge,
                color = ErrorRed,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.play(Haptic.ToggleOff)
                        scope.launch {
                            app.account.signOut(context)
                            onDismiss()
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

/**
 * Asks Google for access, then runs the action with a token. The first
 * time, that's the account picker and the consent screen; after that it's
 * silent.
 */
@Composable
internal fun rememberGoogleAccess(onError: (String) -> Unit): (suspend (String) -> Unit) -> Unit {
    val context = LocalContext.current
    val app = context.applicationContext as GlassBookApp
    val scope = rememberCoroutineScope()
    var afterConsent by remember { mutableStateOf<(suspend (String) -> Unit)?>(null) }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val next = afterConsent
        afterConsent = null
        when (val auth = app.account.resultFrom(context, result.data)) {
            is GoogleAuth.Granted -> if (next != null) scope.launch { next(auth.token) }
            is GoogleAuth.Failed -> onError(auth.message)
            is GoogleAuth.NeedsConsent -> onError(tr("Couldn't sign in with Google"))
        }
    }
    return { then ->
        scope.launch {
            when (val auth = app.account.authorize(context)) {
                is GoogleAuth.Granted -> then(auth.token)
                is GoogleAuth.NeedsConsent -> {
                    afterConsent = then
                    runCatching {
                        consent.launch(IntentSenderRequest.Builder(auth.intent.intentSender).build())
                    }.onFailure { onError(tr("Couldn't sign in with Google")) }
                }
                is GoogleAuth.Failed -> onError(auth.message)
            }
        }
    }
}
