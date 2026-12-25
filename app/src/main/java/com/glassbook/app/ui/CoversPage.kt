package com.glassbook.app.ui

import kotlinx.coroutines.CoroutineScope
import com.glassbook.app.data.OwnCovers
import com.glassbook.app.data.Book
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.GlassBookApp
import com.glassbook.app.R
import com.glassbook.app.data.CoverPrompt
import com.glassbook.app.data.CoverResult
import com.glassbook.app.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Settings › Appearance › Covers: any book's cover changed for one of your
 * own. The way there is an AI app of your choosing: the book's cover goes to
 * it with a prompt (CoverPrompt), and the picture that comes back is chosen
 * here, or from the book's own ⋯. It can as well be any picture on the phone.
 */

/**
 * Choosing a picture for a book's cover: call what's returned with the book.
 * The picker outlives the menu it was called from, which closes as it opens,
 * so it's kept by whoever has the page. One that can't be a cover says what's
 * wrong with it, and offers another go.
 */
@Composable
internal fun rememberCoverChooser(app: GlassBookApp, toast: ToastState): (Book) -> Unit {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var refused by remember { mutableStateOf<Refused?>(null) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }

    fun set(bookId: String, picture: Uri, middle: Boolean = false) {
        scope.launch {
            when (val it = app.ownCovers.set(bookId, picture, middle)) {
                is CoverResult.Done -> {
                    haptics.play(Haptic.ToggleOn)
                    toast.show(text = tr("Cover changed"), artUrl = it.book.coverPath.orEmpty(), icon = Icons.Outlined.Image)
                }
                is CoverResult.NotSquare -> refused = Refused(bookId, picture, it.width, it.height)
                is CoverResult.TooSmall -> refused = Refused(bookId, picture, it.width, it.height)
                CoverResult.Unreadable -> toast.show(text = tr("Couldn't use that picture"), icon = Icons.Outlined.Image)
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = picking
        picking = null
        if (uri != null && id != null) set(id, uri)
    }
    fun choose(bookId: String) {
        picking = bookId
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    // A picture that can't be a cover: what's wrong with it, and another go.
    refused?.let { no ->
        // One big enough across has a middle that will do.
        val cut = no.width != no.height && minOf(no.width, no.height) >= OwnCovers.LEAST
        SheetPanel(
            onDismiss = { refused = null },
            title = tr(if (no.width != no.height) "That one isn't square" else "That one is too small")
        ) { c, close ->
            RefusedPicture(no, c)
            Spacer(Modifier.height(16.dp))
            PanelNote(
                if (cut) tr("It's {0} × {1}. A cover is square, so only its middle would show.", no.width, no.height)
                else tr("It's {0} × {1}. A cover has to be square, and at least {2} × {2}.", no.width, no.height, OwnCovers.LEAST),
                c
            )
            Spacer(Modifier.height(18.dp))
            PanelButtons {
                PanelButton(if (cut) tr("Use the Middle") else tr("Cancel"), c, Modifier.weight(1f)) {
                    close()
                    if (cut) set(no.bookId, no.picture, middle = true)
                }
                PanelButton(tr("Choose Another"), c, Modifier.weight(1f), fill = c.accent) {
                    close()
                    choose(no.bookId)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
    return { book -> choose(book.id) }
}

/** What can be done about [book]'s cover: a page of its ⋯, and the whole of a tile's menu in Settings › Covers. */
internal fun coverChoices(
    book: Book,
    app: GlassBookApp,
    toast: ToastState,
    scope: CoroutineScope,
    onChoose: (Book) -> Unit
): List<MenuItem> {
    val changed = book.id in app.ownCovers.changed.value
    val named = app.settings.coverTitles.value
    return buildList {
        // With no cover there's nothing to send, only one to choose.
        if (book.coverPath != null) {
            add(MenuItem(tr("Send to an AI App"), Icons.Outlined.AutoAwesome, detail = tr("Its cover and the prompt")) {
                scope.launch {
                    if (!CoverPrompt.send(app, book, CoverPrompt.of(book, named))) toast.show(text = tr("Couldn't get the cover"), icon = Icons.Outlined.Image)
                }
            })
            add(MenuItem(tr("Copy Prompt"), Icons.Outlined.ContentCopy) {
                CoverPrompt.copy(app, CoverPrompt.of(book, named))
                toast.show(text = tr("Prompt copied"), icon = Icons.Outlined.ContentCopy)
            })
            if (CoverPrompt.canSave) add(MenuItem(tr("Save Cover"), Icons.Outlined.Download) {
                scope.launch {
                    val saved = CoverPrompt.save(app, book)
                    toast.show(text = if (saved) tr("Saved to your pictures") else tr("Couldn't get the cover"), artUrl = book.coverPath, icon = Icons.Outlined.Download)
                }
            })
        }
        add(MenuItem(tr("Choose a Picture"), Icons.Outlined.Image) { onChoose(book) })
        if (changed) add(MenuItem(tr("Use Its Own Cover"), Icons.Outlined.RestartAlt) {
            scope.launch {
                val back = app.ownCovers.remove(book.id)
                toast.show(text = tr("Back to its own cover"), artUrl = back?.coverPath.orEmpty(), icon = Icons.Outlined.RestartAlt)
            }
        })
    }
}

/** The same, as a page of a book's ⋯. */
internal fun coverPage(book: Book, app: GlassBookApp, toast: ToastState, scope: CoroutineScope, onChoose: (Book) -> Unit): MenuPage {
    val all = coverChoices(book, app, toast, scope, onChoose)
    val pick = all.indexOfFirst { it.label == tr("Choose a Picture") }
    return MenuPage(title = tr("Cover"), groups = listOf(all.drop(pick), all.take(pick)).filter { it.isNotEmpty() })
}

@Composable
internal fun CoversPage(settings: Settings) {
    val context = LocalContext.current
    val app = context.applicationContext as GlassBookApp
    val library by app.library.books.collectAsStateWithLifecycle()
    val books = remember(library) { library.sortedBy { it.title.lowercase() } }
    val changed by app.ownCovers.changed.collectAsStateWithLifecycle()
    val named by settings.coverTitles.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var reading by remember { mutableStateOf(false) }
    val choose = rememberCoverChooser(app, toast)

    SettingsGroup(null) {
        // How a cover comes out, with the title and without: the switch under it changes this one.
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Crossfade(named, animationSpec = tween(260), label = "coverSample") { with ->
                Image(
                    painter = painterResource(if (with) R.drawable.cover_sample_named else R.drawable.cover_sample_plain),
                    contentDescription = null,
                    modifier = Modifier.size(112.dp).clip(RoundedCornerShape(18.dp))
                )
            }
            Spacer(Modifier.width(16.dp))
            Text(
                text = tr("Make your own cover for any book. Send its cover to an AI app with this prompt, then choose the picture you get back."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        GroupDivider()
        SettingsNav(Icons.AutoMirrored.Outlined.Article, Badge.Purple, tr("The Prompt")) { reading = true }
        GroupDivider()
        GroupSwitch(
            icon = Icons.Outlined.Title,
            color = Badge.Pink,
            label = tr("Keep the Title"),
            checked = named,
            onChange = settings::setCoverTitles
        )
    }
    Text(
        text = tr("Some AI apps take only the picture. The prompt is copied too, so you can paste it in."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)
    )

    val prompt = remember(named) { CoverPrompt.of(null, named) }
    GlassPanel(
        expanded = reading,
        onDismiss = { reading = false },
        header = MenuHeader(tr("The Prompt"), tr("In English, which image tools follow best")),
        anchor = TouchedAnchor,
        wide = MenuItem(tr("Copy Prompt"), Icons.Outlined.ContentCopy) {
            CoverPrompt.copy(context, prompt)
            toast.show(text = tr("Prompt copied"), icon = Icons.Outlined.ContentCopy)
        }
    ) { c ->
        SelectionContainer {
            Text(text = prompt, style = MaterialTheme.typography.bodyMedium, color = c.ink.copy(alpha = 0.88f), modifier = Modifier.padding(horizontal = 4.dp))
        }
    }

    if (books.isEmpty()) return
    Caption(tr("Books"), Modifier.padding(start = 14.dp, top = 22.dp, bottom = 10.dp))
    // The first of them come in with the page, and the rest once it's there.
    var all by remember { mutableStateOf(books.size <= 12) }
    LaunchedEffect(Unit) {
        delay(320)
        all = true
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val across = (maxWidth / 116.dp).toInt().coerceIn(3, 6)
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            (if (all) books else books.take(12)).chunked(across).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { book ->
                        androidx.compose.runtime.key(book.id) {
                            CoverTile(
                                book = book,
                                changed = book.id in changed,
                                choices = { coverChoices(book, app, toast, scope, choose) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** A book, with what can be done about its cover behind a tap. A brush on it says it has one of yours. */
@Composable
private fun CoverTile(
    book: Book,
    changed: Boolean,
    choices: () -> List<MenuItem>,
    modifier: Modifier
) {
    val anchor = rememberMenuAnchor()
    var open by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val said = if (changed) book.title + ", " + tr("changed") else book.title
    Column(
        modifier
            .semantics(mergeDescendants = true) { contentDescription = said }
            .holdForMenu(
                anchor,
                onClick = {
                    scope.launch {
                        // Back at its own size first: the menu lifts the cover out of the page as it is there.
                        anchor.lift.snapTo(1f)
                        anchor.tapped()
                        open = true
                    }
                },
                onHold = { open = true }
            )
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .menuAnchor(anchor, corner = 18.dp)
        ) {
            // A new one comes up over the one it's in place of.
            Crossfade(book.coverPath, animationSpec = tween(420), label = "cover") { Artwork(url = it, sizeDp = 120.dp, corner = 18.dp, fill = true) }
            if (changed) Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Brush, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(15.dp))
            }
            GlassMenu(
                expanded = open,
                onDismiss = { open = false },
                anchor = PressedAnchor,
                content = {
                    val all = choices()
                    val pick = all.indexOfFirst { it.label == tr("Choose a Picture") }
                    val send = all.take(pick)
                    MenuContent(
                        header = MenuHeader(book.title, book.author, book.coverPath.orEmpty()),
                        groups = listOf(send, all.drop(pick)).filter { it.isNotEmpty() },
                        glass = (listOf(send.take(1), send.drop(1)) + all.drop(pick).map { listOf(it) }).filter { it.isNotEmpty() }
                    )
                }()
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = book.title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 3.dp).clearAndSetSemantics {}
        )
    }
}

/** A picture that was turned down: which book it was for, and its size. */
private class Refused(val bookId: String, val picture: Uri, val width: Int, val height: Int)

/** The picture that was turned down, in its own shape, with the square it would have had to fill round it. */
@Composable
private fun RefusedPicture(no: Refused, c: TrayColors) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, no) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val options = BitmapFactory.Options().apply { inSampleSize = (maxOf(no.width, no.height) / 480).coerceAtLeast(1) }
                context.contentResolver.openInputStream(no.picture)?.use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(148.dp).clip(RoundedCornerShape(22.dp)).background(c.tile),
            contentAlignment = Alignment.Center
        ) {
            // Too small is shown at its share of the least it could be; not square, as big as fits.
            val share = if (no.width == no.height) (no.width / OwnCovers.LEAST.toFloat()).coerceIn(0.2f, 1f) else 1f
            picture?.let {
                Image(it, contentDescription = null, modifier = Modifier.size(148.dp * share), contentScale = ContentScale.Fit)
            }
        }
    }
}
