package com.glassbook.app.tv

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassbook.app.GlassBookApp
import com.glassbook.app.data.Book
import com.glassbook.app.data.BookTranscript
import com.glassbook.app.data.SecretStore
import com.glassbook.app.data.TranscribeWith
import com.glassbook.app.data.TranscriptFlow
import com.glassbook.app.data.TranscriptJob
import com.glassbook.app.data.TranscriptMatch
import com.glassbook.app.ui.Artwork
import com.glassbook.app.ui.ArtworkColors
import com.glassbook.app.ui.OwnGlyphs
import com.glassbook.app.ui.Spinner
import com.glassbook.app.ui.TranscriptGlyph
import com.glassbook.app.ui.TranscriptReader
import com.glassbook.app.ui.failureText
import com.glassbook.app.ui.readerIndexAt
import com.glassbook.app.ui.requestWhenReady
import com.glassbook.app.ui.scenery.cover
import com.glassbook.app.ui.stageText
import com.glassbook.app.ui.tr
import com.glassbook.app.ui.transcriptCredit
import kotlinx.coroutines.delay

/**
 * Read along on the TV: the phone's reader, full screen. The cover and the
 * chapter sit on the left, the words on the right, the line being read lit
 * word by word, larger than on the phone and without the soft distant lines (a
 * TV's GPU has better things to do).
 *
 * The remote: up and down pick a line (OK plays from it), left and right skip
 * ten seconds, OK otherwise plays and pauses. Back lets go of a picked line
 * first, then closes. A picked line lets go by itself after a while.
 *
 * What the phone has transcribed comes through your Google account. A chapter
 * nobody has yet can be transcribed from here with the key you put in on the
 * phone; a TV is too slow to do it by itself, so without one it says so.
 */
@Composable
internal fun TvTranscriptScreen(
    book: Book,
    app: GlassBookApp,
    colors: ArtworkColors,
    accent: Color,
    positionMs: Long,
    isPlaying: Boolean,
    speed: Float,
    onClose: () -> Unit
) {
    val transcripts = app.transcripts
    val changes by transcripts.changes.collectAsStateWithLifecycle()
    val jobs by transcripts.jobs.collectAsStateWithLifecycle()
    val service by app.settings.transcriptService.collectAsStateWithLifecycle()
    val keys by app.secrets.names.collectAsStateWithLifecycle()

    var transcript by remember(book.id) { mutableStateOf<BookTranscript?>(null) }
    LaunchedEffect(book.id, changes) { transcript = transcripts.load(book) }
    // Chapters made on another device, from the account's Drive.
    LaunchedEffect(book.id) { transcripts.syncWithDrive(book) }
    val ready = service?.let { SecretStore.keyFor(it) in keys } == true
    // No key here yet: one pasted on the phone may be in the account.
    LaunchedEffect(ready) { if (!ready) app.account.syncForKeys(changed = false) }

    val unit = remember(book.id, book.chapters, book.durationMs, positionMs / 1_000) { transcripts.unitAt(book, positionMs) }
    val job = unit?.let { jobs[transcripts.jobKey(book, it)] }
    val shown = transcript
    val covered = unit != null && shown != null && transcripts.isDone(unit, shown.covered)
    val lines = remember(shown) { shown?.let { TranscriptFlow.lines(it.cues) }.orEmpty() }
    val reading = covered && lines.isNotEmpty()

    // The line picked with up and down, or null while it follows the audio.
    var picked by remember(book.id) { mutableStateOf<Int?>(null) }
    var pickedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(picked, pickedAt) {
        if (picked != null) {
            delay(PICK_HOLD_MS)
            picked = null
        }
    }

    val focus = remember { FocusRequester() }
    // Whatever holds focus here: the reader, or the one button of a state without one.
    LaunchedEffect(reading, shown == null, job, ready) { focus.requestWhenReady() }
    BackHandler { if (picked != null) picked = null else onClose() }

    fun start() {
        val u = unit ?: return
        val with = service ?: return
        transcripts.dismiss(book, u)
        transcripts.transcribe(book, u, TranscribeWith.Service(with))
    }

    // Material Glass: the player's own layout, so opening this over it changes
    // only the right side. The words go over the foot of the cover.
    val hero = colors.tones != null
    val cover = book.coverPath.orEmpty()
    val chapter = book.chapterNow(positionMs)
    Box(
        Modifier
            .fillMaxSize()
            // Nothing behind this screen is reachable from it: the arrows stay here.
            .tvKeepsIn()
    ) {
        TvCoverBackdrop(url = cover, colors = colors, darken = 1.4f)
        if (hero) Artwork(
            url = cover, sizeDp = 540.dp, corner = 0.dp,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .graphicsLayer { alpha = 0.9f }
                .meltsInto(right = 0.52f, foot = 0.62f)
        )
        Row(
            Modifier
                .fillMaxSize()
                .padding(
                    start = if (hero) TvSpacing.overscanH else TvSpacing.overscanH * 1.4f,
                    end = if (hero) TvSpacing.overscanH else TvSpacing.overscanH * 1.4f,
                    top = TvSpacing.overscanV, bottom = TvSpacing.overscanV
                ),
            verticalAlignment = if (hero) Alignment.Bottom else Alignment.CenterVertically
        ) {
            Column(Modifier.width(if (hero) 330.dp else 300.dp)) {
                if (!hero) {
                    Artwork(url = cover, sizeDp = 300.dp, corner = 26.dp)
                    Spacer(Modifier.height(20.dp))
                }
                Text(
                    text = if (chapter.isBlank()) book.author else book.title,
                    style = MaterialTheme.typography.titleSmall, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = chapter.ifBlank { book.title },
                    style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(if (hero) 54.dp else 72.dp))
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (reading && shown != null) {
                    val p = picked?.coerceIn(0, lines.lastIndex)
                    TranscriptReader(
                        lines = lines,
                        positionMs = positionMs,
                        isPlaying = isPlaying,
                        speed = speed,
                        ink = Color.White,
                        accent = accent,
                        footer = transcriptCredit(shown),
                        // A picked line is shown the way a search match is: marked, and glided to.
                        matches = if (p != null) listOf(TranscriptMatch(p, 0 until lines[p].text.length)) else emptyList(),
                        selected = 0,
                        onSeek = app.player::seekTo,
                        blur = false,
                        textScale = 1.3f,
                        chapters = book.chapters.takeIf { book.hasChapters }.orEmpty(),
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRequester(focus)
                            .focusable()
                            .onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (e.key) {
                                    Key.DirectionUp, Key.DirectionDown -> {
                                        val from = picked ?: readerIndexAt(lines, positionMs).coerceAtLeast(0)
                                        val step = if (e.key == Key.DirectionUp) -1 else 1
                                        picked = (from + step).coerceIn(0, lines.lastIndex)
                                        pickedAt = SystemClock.uptimeMillis()
                                        true
                                    }
                                    Key.DirectionLeft -> {
                                        app.player.seekTo(positionMs - SKIP_MS)
                                        true
                                    }
                                    Key.DirectionRight -> {
                                        app.player.seekTo(positionMs + SKIP_MS)
                                        true
                                    }
                                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                        val chosen = picked
                                        if (chosen != null) {
                                            app.player.seekTo(lines[chosen.coerceIn(0, lines.lastIndex)].startMs)
                                            picked = null
                                        } else {
                                            app.player.togglePlayPause()
                                        }
                                        true
                                    }
                                    else -> false
                                }
                            }
                    )
                } else Column(
                    Modifier
                        .fillMaxSize()
                        // With nothing here to press, the page itself holds the
                        // remote, or the arrows moved about the player behind it.
                        .then(if (shown != null && (job != null || ready)) Modifier else Modifier.focusRequester(focus).focusTarget())
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    TranscriptGlyph(tint = Color.White.copy(alpha = 0.28f), size = 72.dp, contentDescription = null)
                    Spacer(Modifier.height(26.dp))
                    when {
                        shown == null -> ReadAlongStatus(accent, tr("Loading transcript…"))
                        job is TranscriptJob.Working -> {
                            ReadAlongStatus(accent, stageText(job))
                            Spacer(Modifier.height(22.dp))
                            TvChip(tr("Cancel"), selected = false, accent = accent, modifier = Modifier.focusRequester(focus)) { transcripts.cancel(book, unit) }
                        }
                        job is TranscriptJob.Failed -> {
                            ReadAlongNote(failureText(job.reason, service?.label.orEmpty()))
                            Spacer(Modifier.height(22.dp))
                            TvChip(tr("Try Again"), selected = true, accent = accent, modifier = Modifier.focusRequester(focus)) { start() }
                        }
                        ready -> {
                            TvChip(tr("Transcribe"), selected = true, accent = accent, modifier = Modifier.focusRequester(focus), icon = OwnGlyphs.Transcribe) { start() }
                            Spacer(Modifier.height(12.dp))
                            Text(service?.label.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.6f))
                        }
                        else -> ReadAlongNote(tr("Transcribe this chapter in GlassBook on your phone, and it shows here."))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadAlongStatus(accent: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Spinner(20.dp, accent)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.78f))
    }
}

@Composable
private fun ReadAlongNote(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.78f), textAlign = TextAlign.Center)

private const val SKIP_MS = 10_000L

/** How long a picked line waits for OK before the reader follows the audio again. */
private const val PICK_HOLD_MS = 8_000L
