package com.glassbook.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import com.glassbook.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.Book
import com.glassbook.app.data.BookTranscript
import com.glassbook.app.data.SecretStore
import com.glassbook.app.data.SpeechEngine
import com.glassbook.app.data.SpeechModel
import com.glassbook.app.data.SpeechModels
import com.glassbook.app.data.TranscribeWith
import com.glassbook.app.data.Transcriber
import com.glassbook.app.data.TranscriptFlow
import com.glassbook.app.data.TranscriptJob
import com.glassbook.app.data.TranscriptService
import com.glassbook.app.data.TranscriptSource
import com.glassbook.app.data.TranscriptionFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The player panel's transcript tab (1.4): the transcript, with the book's
 * details beside it on a second pill, and search over the top while it's open.
 */
@Composable
fun PanelTranscript(
    book: Book,
    accent: Color,
    onMatchOnline: () -> Unit,
    bottomInset: Dp,
    onSeekTo: (Long) -> Unit
) {
    var page by rememberSaveable(book.id) { mutableIntStateOf(0) }
    val search = remember(book.id) { TranscriptSearch() }
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(42.dp)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (search.open && page == 0) {
                TranscriptSearchBar(search, accent)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PanelChip(tr("Transcript"), active = page == 0, accent = accent) { page = 0 }
                        PanelChip(tr("Details"), active = page == 1, accent = accent) {
                            page = 1
                            search.close()
                        }
                    }
                    if (page == 0 && search.available) TranscriptSearchButton { search.open = true }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (page == 0) {
                TranscriptView(book = book, accent = accent, onSeekTo = onSeekTo, bottomInset = bottomInset, search = search)
            } else {
                PanelInfo(book = book, accent = accent, onMatchOnline = onMatchOnline, bottomInset = bottomInset, onSeekTo = onSeekTo)
            }
        }
    }
}

/**
 * A book's transcript (1.4), read along with as it plays.
 *
 * It shows every chapter transcribed so far as one, with the book's chapters
 * down the rail. Where the book is now hasn't been transcribed, it offers to
 * transcribe that chapter: with the listener's own key, or on the phone,
 * where the rest of the book follows while it charges. A chapter at work
 * says how far along it is.
 *
 * Where the book is comes from the player itself while it's the one playing,
 * not from what was passed in when the panel opened, so a chapter picked in
 * the Chapters tab finds the transcript at that chapter.
 */
@Composable
internal fun TranscriptView(
    book: Book,
    accent: Color,
    onSeekTo: (Long) -> Unit,
    bottomInset: Dp,
    search: TranscriptSearch
) {
    val app = LocalContext.current.applicationContext as GlassBookApp
    val transcripts = app.transcripts
    val ink = panelInk
    val changes by transcripts.changes.collectAsStateWithLifecycle()
    val jobs by transcripts.jobs.collectAsStateWithLifecycle()
    val service by app.settings.transcriptService.collectAsStateWithLifecycle()
    val keys by app.secrets.names.collectAsStateWithLifecycle()
    val model by app.settings.speechModel.collectAsStateWithLifecycle()
    val playing by app.player.currentBookId.collectAsStateWithLifecycle()
    val playerAt by app.player.positionMs.collectAsStateWithLifecycle()
    val isPlaying by app.player.isPlaying.collectAsStateWithLifecycle()
    val speed by app.player.speed.collectAsStateWithLifecycle()
    val live = playing == book.id
    val at = if (live) playerAt else book.positionMs

    val transcript by produceState<BookTranscript?>(null, book.id, changes) { value = transcripts.load(book) }
    // Chapters made on another phone, from the account's Drive.
    LaunchedEffect(book.id) { transcripts.syncWithDrive(book) }

    val ready = service?.let { SecretStore.keyFor(it) in keys } == true
    // No key here yet: one pasted on another phone may be in the account.
    LaunchedEffect(ready) { if (!ready) app.account.syncForKeys(changed = false) }
    val engine = SpeechEngine.engine != null
    val unit = remember(book.id, book.chapters, book.durationMs, at / 1000) { transcripts.unitAt(book, at) }
    val job = unit?.let { jobs[transcripts.jobKey(book, it)] }
    var setupOpen by remember { mutableStateOf(false) }

    fun start(with: TranscribeWith?) {
        val u = unit ?: return
        transcripts.dismiss(book, u)
        when (with) {
            null -> setupOpen = true
            // On the phone, the whole book: this chapter now, the rest while charging.
            is TranscribeWith.OnDevice -> transcripts.transcribeBook(book, u, with.model)
            else -> transcripts.transcribe(book, u, with)
        }
    }
    val fallback: TranscribeWith? = if (ready) TranscribeWith.Service(service!!) else if (engine) TranscribeWith.OnDevice(model) else null

    val shown = transcript
    val covered = unit != null && shown != null && transcripts.isDone(unit, shown.covered)
    val listModifier = Modifier
        .fillMaxSize()
        .padding(bottom = bottomInset)
    when {
        shown == null -> Unit
        covered || (job == null && unit == null && !shown.isEmpty) -> {
            val lines = remember(shown) { TranscriptFlow.lines(shown.cues) }
            val matches = remember(lines, search.query) { TranscriptFlow.matches(lines, search.query) }
            LaunchedEffect(matches) {
                search.count = matches.size
                if (search.selected >= matches.size) search.selected = 0
            }
            DisposableEffect(lines) {
                search.available = lines.isNotEmpty()
                onDispose { search.available = false }
            }
            // A book without chapter marks: the ones heard in the transcript.
            val heard = remember(shown, book.chapters) {
                if (book.hasChapters) emptyList() else transcripts.chaptersHeard(shown, book.durationMs)
            }
            TranscriptReader(
                lines = lines,
                positionMs = at,
                isPlaying = live && isPlaying,
                speed = speed,
                ink = ink,
                accent = accent,
                footer = transcriptCredit(shown),
                matches = if (search.open) matches else emptyList(),
                selected = search.selected,
                onSeek = {
                    search.close()
                    onSeekTo(it)
                },
                modifier = listModifier,
                chapters = if (book.hasChapters) book.chapters else heard,
                footerAction = if (heard.size >= 2) {
                    {
                        TranscriptLink(tr("Use as Chapters"), accent) {
                            app.library.update(book.copy(chapters = heard))
                        }
                    }
                } else {
                    null
                }
            )
        }
        job is TranscriptJob.Working -> TranscriptEmpty(listModifier, ink, icon = false) {
            ShapeLoader(progress = job.progress.takeIf { it >= 0f }, size = 104.dp, accent = accent)
            Spacer(Modifier.height(20.dp))
            Text(text = stageText(job), style = MaterialTheme.typography.bodyLarge, color = ink.copy(alpha = 0.7f))
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (job.stage == TranscriptJob.Stage.CHARGING) {
                    TranscriptButton(tr("Start Now"), accent, ink, primary = true) {
                        val with = job.with ?: fallback
                        unit?.let { u -> if (with != null) transcripts.transcribe(book, u, with) }
                    }
                }
                TranscriptButton(tr("Cancel"), accent, ink) { unit?.let { transcripts.cancel(book, it) } }
            }
        }
        job is TranscriptJob.Failed -> TranscriptEmpty(listModifier, ink) {
            Text(
                text = failureText(job.reason, service?.label.orEmpty()),
                style = MaterialTheme.typography.bodyLarge,
                color = ink.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TranscriptButton(tr("Try Again"), accent, ink, primary = true) {
                    val again = job.with?.takeIf { it !is TranscribeWith.Service || ready } ?: fallback
                    unit?.let { u ->
                        transcripts.dismiss(book, u)
                        if (again == null) setupOpen = true else transcripts.transcribe(book, u, again)
                    }
                }
                if (job.with !is TranscribeWith.OnDevice &&
                    (job.reason == TranscriptionFailure.Reason.KEY_REJECTED || job.reason == TranscriptionFailure.Reason.NOT_SET_UP)
                ) {
                    TranscriptButton(tr("Change Key"), accent, ink) {
                        unit?.let { transcripts.dismiss(book, it) }
                        setupOpen = true
                    }
                }
            }
        }
        else -> TranscriptEmpty(listModifier, ink) {
            unit?.takeIf { book.hasChapters }?.let {
                Text(
                    text = it.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = ink.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
                Spacer(Modifier.height(14.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TranscriptButton(tr("Transcribe"), accent, ink, primary = true, icon = OwnGlyphs.Transcribe) {
                    start(if (ready) TranscribeWith.Service(service!!) else null)
                }
                if (engine) {
                    TranscriptButton(tr("On This Phone"), accent, ink) { start(TranscribeWith.OnDevice(model)) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = listOfNotNull(service?.takeIf { ready }?.label, if (engine) model.label else null).joinToString(" · "),
                style = MaterialTheme.typography.labelLarge,
                color = ink.copy(alpha = 0.6f)
            )
            // With a key, the rest of the book can follow, a chapter at a time while charging.
            if (ready && shown.covered.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                TranscriptLink(tr("Transcribe Whole Book"), accent) {
                    val with = TranscribeWith.Service(service!!)
                    transcripts.units(book).filter { !transcripts.isDone(it, shown.covered) }.forEach { u ->
                        transcripts.transcribe(book, u, with, background = u != unit)
                    }
                }
            }
        }
    }
    if (setupOpen) {
        TranscriptSetupSheet(
            onDismiss = { setupOpen = false },
            onReady = { chosen ->
                setupOpen = false
                unit?.let { transcripts.transcribe(book, it, TranscribeWith.Service(chosen)) }
            }
        )
    }
}

internal fun stageText(job: TranscriptJob.Working): String {
    val percent = if (job.progress >= 0f) " ${(job.progress * 100).toInt()}%" else ""
    return when (job.stage) {
        TranscriptJob.Stage.WAITING -> tr("Waiting…")
        TranscriptJob.Stage.CHARGING -> tr("Waiting for charger")
        TranscriptJob.Stage.DOWNLOADING -> tr("Downloading model") + percent
        TranscriptJob.Stage.READING -> tr("Reading audio…")
        TranscriptJob.Stage.TRANSCRIBING -> tr("Transcribing") + if (percent.isEmpty()) "…" else percent
    }
}

/** Why a transcription failed, said so the listener knows what to do next. */
internal fun failureText(reason: TranscriptionFailure.Reason, service: String): String = when (reason) {
    TranscriptionFailure.Reason.NOT_SET_UP -> tr("Add a key to transcribe.")
    TranscriptionFailure.Reason.KEY_REJECTED -> tr("{0} didn't accept your key.", service)
    TranscriptionFailure.Reason.RATE_LIMITED -> tr("You've reached {0}'s limit for now. Try again later.", service)
    TranscriptionFailure.Reason.TOO_LARGE -> tr("This chapter is too long for {0}.", service)
    TranscriptionFailure.Reason.AUDIO_UNREADABLE -> tr("This chapter's audio couldn't be read.")
    TranscriptionFailure.Reason.NO_SPEECH -> tr("No speech was found in this chapter.")
    TranscriptionFailure.Reason.NETWORK -> tr("Couldn't connect. Check your connection.")
    TranscriptionFailure.Reason.TOO_HOT -> tr("Paused while the phone cools down.")
    TranscriptionFailure.Reason.SERVICE -> tr("This chapter couldn't be transcribed.")
}

/** Who made the transcript, under its last line. */
internal fun transcriptCredit(transcript: BookTranscript): String {
    val by = transcript.sources.map {
        when (it) {
            TranscriptSource.GROQ -> TranscriptService.GROQ.label
            TranscriptSource.DEEPGRAM -> TranscriptService.DEEPGRAM.label
            TranscriptSource.ON_DEVICE -> tr("this phone")
        }
    }.sorted()
    return if (by.isEmpty()) "" else tr("Transcribed with {0}", by.joinToString(", "))
}

/**
 * Where the transcript would be, while there isn't one: the transcript mark,
 * large and faint, with what's happening or what to do under it, a little
 * above the middle of the space the transcript would fill.
 */
@Composable
private fun TranscriptEmpty(listModifier: Modifier, ink: Color, icon: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Box(
        listModifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 28.dp),
        contentAlignment = BiasAlignment(0f, -0.45f)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (icon) {
                TranscriptGlyph(tint = ink.copy(alpha = 0.22f), size = 56.dp, contentDescription = null)
                Spacer(Modifier.height(20.dp))
            }
            content()
        }
    }
}

@Composable
private fun TranscriptLink(label: String, accent: Color, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = accent,
        modifier = Modifier
            .padding(start = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    )
}

/**
 * A search through the transcript (1.4), shared by the bar above it and the
 * reader: the bar holds what's typed and which match is chosen; the reader
 * says how many there are, and whether there's a transcript to search at all.
 */
@Stable
internal class TranscriptSearch {
    var open by mutableStateOf(false)
    var query by mutableStateOf("")
    var selected by mutableIntStateOf(0)
    var count by mutableIntStateOf(0)
    var available by mutableStateOf(false)

    fun close() {
        open = false
        query = ""
        selected = 0
    }

    /** The next match ([by] 1) or the one before (-1), round from the end. */
    fun step(by: Int) {
        if (count > 0) selected = ((selected + by) % count + count) % count
    }
}

@Composable
private fun TranscriptButton(
    label: String,
    accent: Color,
    ink: Color,
    primary: Boolean = false,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = if (primary) accent else ink.copy(alpha = 0.10f)
    val kind = if (primary) ButtonGlass.Filled else ButtonGlass.Quiet
    val fg = buttonInk(if (primary) glyphOn(accent) else ink, kind)
    Row(
        Modifier
            .buttonGlass(if (enabled) bg else bg.copy(alpha = bg.alpha * 0.4f), RoundedCornerShape(22.dp), kind, enabled = enabled)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = if (enabled) fg else fg.copy(alpha = 0.5f))
    }
}

/**
 * Choosing a service and pasting its key (1.4). The key is checked with the
 * service before it's kept, so a typo is caught here rather than on the
 * first chapter; offline, it's kept unchecked. [onReady] runs once a
 * service with a key is chosen — from the player, that starts transcribing.
 */
@Composable
internal fun TranscriptSetupSheet(onDismiss: () -> Unit, onReady: ((TranscriptService) -> Unit)? = null) {
    val app = LocalContext.current.applicationContext as GlassBookApp
    val context = LocalContext.current
    val current by app.settings.transcriptService.collectAsStateWithLifecycle()
    val names by app.secrets.names.collectAsStateWithLifecycle()
    var service by remember { mutableStateOf(current ?: TranscriptService.GROQ) }
    var typed by remember(service) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember(service) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val secretName = SecretStore.keyFor(service)
    val stored = secretName in names

    SheetPanel(
        onDismiss = onDismiss,
        title = tr("Bring your own key"),
        subtitle = tr("Transcripts"),
        typing = true
    ) { c, close ->
        // Where a service with a key leads: the player starts on it.
        fun finish() {
            app.settings.setTranscriptService(service)
            app.account.syncForKeys(changed = true)
            haptics.play(Haptic.ToggleOn)
            onReady?.invoke(service)
            close()
        }
        fun save() {
            val key = typed.trim()
            if (busy || (key.isEmpty() && !stored)) return
            // Switching to a service whose key is already kept.
            if (key.isEmpty()) return finish()
            busy = true
            error = null
            scope.launch {
                val ok = Transcriber.checkKey(service, key)
                busy = false
                if (ok == false) {
                    error = tr("{0} didn't accept that key.", service.label)
                } else {
                    app.secrets.put(secretName, key)
                    finish()
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TranscriptService.entries.forEach { s ->
                Pill(label = s.label, active = s == service, onClick = { service = s })
            }
        }
        Spacer(Modifier.height(8.dp))
        PanelNote(
            when (service) {
                TranscriptService.GROQ -> tr("Fast and inexpensive, with a free tier.")
                TranscriptService.DEEPGRAM -> tr("Tells speakers apart.")
            },
            c
        )
        Spacer(Modifier.height(12.dp))
        PanelField(
            value = typed,
            onChange = {
                typed = it
                error = null
            },
            hint = if (stored) "•••• " + app.secrets.hint(secretName) else tr("API key"),
            c = c,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            actions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
            secret = true
        )
        PanelError(error)
        Spacer(Modifier.height(10.dp))
        PanelButton(tr("Save"), c, fill = c.accent, busy = busy, enabled = typed.isNotBlank() || stored) { save() }
        Spacer(Modifier.height(8.dp))
        PanelButtons {
            PanelButton(tr("Get a key"), c, Modifier.weight(1f)) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(service.keyPage))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
            if (stored) PanelButton(tr("Remove"), c, Modifier.weight(1f), destructive = true) {
                app.secrets.remove(secretName)
                if (current == service) {
                    app.settings.setTranscriptService(null)
                    app.account.syncSoon()
                }
                haptics.play(Haptic.ToggleOff)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = tr("Your key and your transcripts go only to the service you choose and to your own Google Drive."),
            style = MaterialTheme.typography.bodySmall,
            color = c.muted,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(4.dp))
    }
}

/**
 * Settings › Transcripts (1.4): which service, if any; the models for the
 * phone, each downloaded here or on first use and deleted here; the speed
 * tests; and the transcripts kept on the phone, with a way to clear them
 * (asked twice).
 */
@Composable
internal fun TranscriptSettings(title: String? = null) {
    val app = LocalContext.current.applicationContext as GlassBookApp
    val service by app.settings.transcriptService.collectAsStateWithLifecycle()
    val names by app.secrets.names.collectAsStateWithLifecycle()
    val changes by app.transcripts.changes.collectAsStateWithLifecycle()
    val records by app.transcripts.speedLog.records.collectAsStateWithLifecycle()
    val usage by produceState(0 to 0L, changes) {
        value = withContext(Dispatchers.IO) { app.transcripts.usage() }
    }
    var setupOpen by remember { mutableStateOf(false) }
    var testsOpen by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    LaunchedEffect(confirming) {
        if (confirming) {
            delay(3_000)
            confirming = false
        }
    }
    val active = service?.takeIf { SecretStore.keyFor(it) in names }
    val engine = SpeechEngine.engine != null

    SettingsGroup(title) {
        GroupRow(
            icon = Icons.Outlined.Subtitles,
            color = Badge.Blue,
            label = tr("Service"),
            onClick = { setupOpen = true },
            trailing = {
                Text(
                    text = active?.label ?: tr("Off"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(4.dp))
                Chevron()
            }
        )
    }

    if (engine) SpeechModelGroup()

    if (engine && records.isNotEmpty() || usage.first > 0) {
        SettingsGroup(null) {
            if (engine && records.isNotEmpty()) {
                GroupRow(
                    icon = Icons.Outlined.Speed,
                    color = Badge.Orange,
                    label = tr("Speed Tests"),
                    onClick = { testsOpen = true },
                    trailing = {
                        Text("${records.size}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(4.dp))
                        Chevron()
                    }
                )
            }
            if (usage.first > 0) {
                if (engine && records.isNotEmpty()) GroupDivider()
                GroupRow(
                    icon = Icons.Outlined.Description,
                    color = Badge.Indigo,
                    label = tr("Saved Transcripts"),
                    detail = "${usage.first} · ${android.text.format.Formatter.formatShortFileSize(app, usage.second)}",
                    trailing = {
                        Text(
                            text = if (confirming) tr("Delete all?") else tr("Delete"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (confirming) {
                                        app.transcripts.clear()
                                        confirming = false
                                    } else {
                                        confirming = true
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                )
            }
        }
    }

    if (setupOpen) TranscriptSetupSheet(onDismiss = { setupOpen = false })
    if (testsOpen) SpeedTestSheet(onDismiss = { testsOpen = false })
}

/**
 * The models for the phone (1.4), one row each: tap to use it; Download,
 * how far along (tap to stop), or Delete at the end.
 */
@Composable
private fun SpeechModelGroup() {
    val app = LocalContext.current.applicationContext as GlassBookApp
    val chosen by app.settings.speechModel.collectAsStateWithLifecycle()
    val downloads by app.transcripts.downloads.collectAsStateWithLifecycle()
    val changed by app.transcripts.models.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    SettingsGroup(tr("On This Phone")) {
        SpeechModel.entries.forEachIndexed { i, m ->
            if (i > 0) GroupDivider()
            val ready = remember(m, changed) { SpeechModels.isReady(app, m) }
            val progress = downloads[m]
            GroupRow(
                icon = if (m == chosen) Icons.Filled.Check else Icons.Outlined.Memory,
                color = if (m == chosen) Badge.Green else Badge.Gray,
                label = m.label,
                detail = listOf(
                    if (m.english) tr("English") else tr("Many languages"),
                    android.text.format.Formatter.formatShortFileSize(app, m.bytes)
                ).joinToString(" · "),
                onClick = {
                    haptics.play(Haptic.Select)
                    app.settings.setSpeechModel(m)
                },
                trailing = {
                    val (label, color, action) = when {
                        progress != null -> Triple(
                            "${(progress * 100).toInt()}%",
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            { app.transcripts.cancelDownload(m) }
                        )
                        ready -> Triple(tr("Delete"), MaterialTheme.colorScheme.error, { app.transcripts.deleteModel(m) })
                        else -> Triple(tr("Download"), MaterialTheme.colorScheme.primary, {
                            haptics.play(Haptic.Tap)
                            app.transcripts.downloadModel(m)
                        })
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = color,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = action)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            )
        }
    }
}

/** Every speed test on this phone, newest first, as text to read or copy (1.4). */
@Composable
private fun SpeedTestSheet(onDismiss: () -> Unit) {
    val app = LocalContext.current.applicationContext as GlassBookApp
    val records by app.transcripts.speedLog.records.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val toast = LocalToast.current
    SheetPanel(onDismiss = onDismiss, title = tr("Speed Tests"), tall = true) { c, _ ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (records.isEmpty()) {
                Text("-", style = MaterialTheme.typography.bodyLarge, color = c.muted)
            }
            records.forEach { r ->
                Column {
                    Text(
                        text = String.format(java.util.Locale.US, "%.1fx", r.speed),
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.accent
                    )
                    Text(r.describe(), style = MaterialTheme.typography.bodySmall, color = c.ink)
                }
            }
        }
        if (records.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            PanelButton(tr("Copy"), c, fill = c.accent) {
                clipboard.setText(AnnotatedString(records.joinToString("\n\n") { it.describe() }))
                toast.show(tr("Copied"))
            }
        }
    }
}

/** The magnifier beside the transcript's pills. */
@Composable
internal fun TranscriptSearchButton(onClick: () -> Unit) {
    val ink = panelInk
    Box(
        Modifier
            .size(38.dp)
            .buttonGlass(ink.copy(alpha = 0.08f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.Search, tr("Search Transcript"), tint = ink, modifier = Modifier.size(20.dp))
    }
}

/**
 * Searching the transcript, in place of the pills: what to find, which match
 * of how many with the way to the one before or after, and Done. The reader
 * marks every match and glides to the chosen one; tapping a line plays from
 * it and ends the search, as does Back.
 */
@Composable
internal fun TranscriptSearchBar(search: TranscriptSearch, accent: Color) {
    val ink = panelInk
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler { search.close() }
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .buttonGlass(ink.copy(alpha = 0.10f), RoundedCornerShape(21.dp))
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = ink.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (search.query.isEmpty()) {
                Text(
                    text = tr("Search Transcript"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = ink.copy(alpha = 0.5f),
                    maxLines = 1
                )
            }
            BasicTextField(
                value = search.query,
                onValueChange = {
                    search.query = it
                    search.selected = 0
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                // Search hides the keyboard, to show the transcript the matches are in.
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
            )
        }
        if (search.query.isNotBlank()) {
            Text(
                text = if (search.count == 0) tr("No matches") else "${search.selected + 1}/${search.count}",
                style = MaterialTheme.typography.labelMedium,
                color = ink.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            SearchStep(Icons.Rounded.KeyboardArrowUp, tr("Previous match"), ink, enabled = search.count > 1) { search.step(-1) }
            SearchStep(Icons.Rounded.KeyboardArrowDown, tr("Next match"), ink, enabled = search.count > 1) { search.step(1) }
        }
        SearchStep(Icons.Rounded.Close, tr("Done"), ink) {
            keyboard?.hide()
            search.close()
        }
    }
}

@Composable
private fun SearchStep(icon: ImageVector, label: String, ink: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, tint = ink.copy(alpha = if (enabled) 0.9f else 0.3f), modifier = Modifier.size(20.dp))
    }
}

/** The transcript's button: a page of lines. */
@Composable
internal fun TranscriptGlyph(tint: Color, size: Dp, contentDescription: String?) {
    Icon(MaterialGlyphs.named("Transcript") ?: Icons.Outlined.Subtitles, contentDescription, tint = tint, modifier = Modifier.size(size))
}
