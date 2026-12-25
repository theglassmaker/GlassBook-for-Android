package com.glassbook.app.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.glassbook.app.data.Book
import com.glassbook.app.data.LibraryStore
import com.glassbook.app.data.Settings
import com.glassbook.app.data.stepTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The app's view of the player: plain StateFlows, so no screen touches Media3.
 *
 * Owned by the Application, not a composable. The old connection lived in the
 * root composable and died with the activity, so every relaunch built a new
 * one from nothing.
 *
 * **Restoring the last book.** The saved book is read once, as soon as the
 * library has loaded, and shown in the mini player straight away at its saved
 * place. It's put into the player only when the player is empty, and nothing
 * plays until play is pressed. Nothing here ever writes "nothing is playing"
 * back to storage: GlassCast lost its queue on every relaunch by saving the new
 * service's empty playlist before restoring from it.
 *
 * **A dead controller is replaced.** When the service is killed (the app swiped
 * away while paused, a crash, the system reclaiming memory), the old
 * MediaController stays around but talks to nothing, and play silently did
 * nothing. [onDisconnected] drops it, and every command goes through
 * [withController], which reconnects first if it has to.
 *
 * **Positions are in the whole book.** For a book in several files, the player
 * reports a position in the current file; this converts both ways so the rest
 * of the app only ever sees book positions.
 */
class PlayerConnection(
    private val context: Context,
    private val library: LibraryStore,
    private val settings: Settings
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var connecting = false
    private val pending = mutableListOf<(MediaController) -> Unit>()

    private val _currentBookId = MutableStateFlow<String?>(null)
    val currentBookId: StateFlow<String?> = _currentBookId.asStateFlow()

    /** Resolved against the library, so a match or a new cover shows at once. */
    val currentBook: StateFlow<Book?> =
        combine(_currentBookId, library.books) { id, books -> id?.let { wanted -> books.firstOrNull { it.id == wanted } } }
            .stateIn(scope, SharingStarted.Eagerly, null)

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _buffering = MutableStateFlow(false)
    val buffering: StateFlow<Boolean> = _buffering.asStateFlow()

    /** Position in the whole book. Ticks while playing; read it only where it's drawn. */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _speed = MutableStateFlow(1f)
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            pullState()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // The car, a headset or the system's resume card may have started
            // a different book; the app follows whatever the player holds.
            BookItems.bookIdOf(mediaItem?.mediaId)?.let { _currentBookId.value = it }
            pullState()
        }

        override fun onPlaybackStateChanged(state: Int) {
            _buffering.value = state == Player.STATE_BUFFERING
            pullState()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _speed.value = playbackParameters.speed
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) = pullState()
    }

    init {
        // The restore, shown before the service is even connected.
        scope.launch {
            library.awaitLoaded()
            if (_currentBookId.value == null) {
                settings.lastBookId?.let { id ->
                    library.get(id)?.let { book ->
                        _currentBookId.value = book.id
                        _positionMs.value = BookItems.startOf(book).let { book.globalPosition(it.first, it.second) }
                        _durationMs.value = book.durationMs
                        _speed.value = book.speed
                    }
                }
            }
            controller?.let { loadRestoredIfEmpty(it) }
        }
        startTicker()
    }

    fun connect() {
        if (controller?.isConnected == true || connecting) return
        connecting = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    // The service died under us. Drop this controller so the
                    // next command connects a fresh one rather than talking to
                    // nothing.
                    controller.removeListener(listener)
                    if (this@PlayerConnection.controller === controller) this@PlayerConnection.controller = null
                    _isPlaying.value = false
                    _buffering.value = false
                }
            })
            .buildAsync()
        future.addListener({
            connecting = false
            val c = runCatching { future.get() }.getOrNull() ?: run {
                pending.clear()
                return@addListener
            }
            controller = c
            c.addListener(listener)
            BookItems.bookIdOf(c.currentMediaItem?.mediaId)?.let { _currentBookId.value = it }
            pullState()
            loadRestoredIfEmpty(c)
            val queued = pending.toList()
            pending.clear()
            queued.forEach { it(c) }
        }, ContextCompat.getMainExecutor(context))
    }

    fun release() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }

    /** Runs [action] on a live controller, connecting a new one first if the old one died. */
    private fun withController(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null && c.isConnected) {
            action(c)
        } else {
            pending += action
            connect()
        }
    }

    /**
     * A restored book goes into the player only if the player is empty (the
     * service may still be playing it from before), and it is prepared but not
     * played.
     */
    private fun loadRestoredIfEmpty(c: MediaController) {
        if (c.mediaItemCount > 0) return
        val book = _currentBookId.value?.let { library.get(it) } ?: return
        val (index, offset) = BookItems.startOf(book)
        c.setMediaItems(BookItems.playable(context, book), index, offset)
        c.playbackParameters = PlaybackParameters(book.speed)
        c.prepare()
    }

    private fun currentBookNow(): Book? = _currentBookId.value?.let { library.get(it) }

    // ------------------------------------------------------------ playback

    /**
     * A book from Drive plays from the first moment and downloads in full
     * alongside, so it's on the phone after a while (1.3, DriveMedia).
     * Started from here, the app in front, because Android won't let a
     * download service start from the background.
     */
    private fun keepDriveCopy(book: Book) {
        // (A TV has little room, and is always at home: there it only streams.)
        if (book.fromDrive && !(context.applicationContext as com.glassbook.app.GlassBookApp).onTv) DriveMedia.download(book)
    }

    /** Plays [book] from its saved place, or carries on if it's already the one loaded. */
    fun play(book: Book) {
        keepDriveCopy(book)
        _currentBookId.value = book.id
        _durationMs.value = book.durationMs
        settings.lastBookId = book.id
        withController { c ->
            val loaded = BookItems.bookIdOf(c.currentMediaItem?.mediaId)
            if (loaded != book.id || c.mediaItemCount == 0) {
                val (index, offset) = BookItems.startOf(book)
                c.setMediaItems(BookItems.playable(context, book), index, offset)
                c.playbackParameters = PlaybackParameters(book.speed)
                c.prepare()
                _positionMs.value = book.globalPosition(index, offset)
            } else if (c.playbackState == Player.STATE_ENDED) {
                seekInBook(c, book, 0L)
            }
            c.play()
        }
    }

    /** Plays [book] from [positionMs] in it, for a chapter or a bookmark. */
    fun playFrom(book: Book, positionMs: Long) {
        keepDriveCopy(book)
        _currentBookId.value = book.id
        _durationMs.value = book.durationMs
        settings.lastBookId = book.id
        withController { c ->
            val loaded = BookItems.bookIdOf(c.currentMediaItem?.mediaId)
            if (loaded != book.id || c.mediaItemCount == 0) {
                val (index, offset) = book.locate(positionMs)
                c.setMediaItems(BookItems.playable(context, book), index, offset)
                c.playbackParameters = PlaybackParameters(book.speed)
                c.prepare()
            } else {
                seekInBook(c, book, positionMs)
            }
            _positionMs.value = positionMs
            c.play()
        }
    }

    fun togglePlayPause() {
        withController { c ->
            if (c.mediaItemCount == 0) {
                currentBookNow()?.let { play(it) }
                return@withController
            }
            // Loading counts as playing: it isn't yet, so a pause pressed then
            // used to ask it to play again.
            if (c.isPlaying || c.playWhenReady && c.playbackState == Player.STATE_BUFFERING) c.pause() else {
                if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0L)
                c.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val book = currentBookNow() ?: return
        _positionMs.value = positionMs.coerceAtLeast(0L)
        withController { c -> seekInBook(c, book, positionMs) }
    }

    /** Back or forward by the skip setting, through the session, which knows the amount. */
    fun skip(forward: Boolean) {
        val step = settings.skipSeconds.value * 1_000L
        _positionMs.value = (_positionMs.value + if (forward) step else -step)
            .coerceIn(0L, _durationMs.value.takeIf { it > 0 } ?: Long.MAX_VALUE)
        withController { c ->
            // Until a book has loaded the player drops a skip, so it's moved
            // by its place in the book instead, which is always taken.
            if (!c.isCommandAvailable(Player.COMMAND_SEEK_FORWARD)) currentBookNow()?.let { seekInBook(c, it, _positionMs.value) }
            else if (forward) c.seekForward() else c.seekBack()
        }
    }

    /** Previous or next chapter, by the same rule the notification and the car use. */
    fun stepChapter(step: Int) {
        val book = currentBookNow() ?: return
        val target = book.chapters.stepTarget(_positionMs.value, step) ?: return
        seekTo(target)
    }

    fun setSpeed(speed: Float) {
        HeldFast.from = null
        val clamped = speed.coerceIn(0.5f, 3f)
        _speed.value = clamped
        currentBookNow()?.let { library.saveSpeed(it.id, clamped) }
        withController { c -> c.playbackParameters = PlaybackParameters(clamped) }
    }

    /**
     * Next held down (1.5): twice the speed, or half as much again when it's
     * past that already, until it's let go. The book's own speed is as it was.
     */
    fun holdFast(on: Boolean) {
        val c = controller ?: return
        if (on) {
            if (HeldFast.from != null) return
            val now = c.playbackParameters.speed
            HeldFast.from = now
            c.setPlaybackSpeed(if (now < 2f) 2f else (now * 1.5f).coerceAtMost(3f))
        } else {
            val back = HeldFast.from ?: return
            HeldFast.from = null
            c.setPlaybackSpeed(back)
        }
    }

    /** Stops and forgets [bookId] if it's the one loaded: it's being removed from the library. */
    fun forget(bookId: String) {
        if (_currentBookId.value != bookId) return
        _currentBookId.value = null
        settings.lastBookId = null
        controller?.let { c ->
            c.stop()
            c.clearMediaItems()
        }
    }

    /**
     * After a match or a new cover: swap the session's items in place so the
     * lock screen updates, keeping the place and the play state.
     */
    fun refreshMetadata(book: Book) {
        val c = controller ?: return
        if (BookItems.bookIdOf(c.currentMediaItem?.mediaId) != book.id) return
        val items = BookItems.playable(context, book)
        if (items.size != c.mediaItemCount) return
        val index = c.currentMediaItemIndex
        val position = c.currentPosition
        val wasPlaying = c.isPlaying
        items.forEachIndexed { i, item -> c.replaceMediaItem(i, item) }
        c.seekTo(index, position)
        if (wasPlaying) c.play()
    }

    /**
     * After a sync (1.5): the book that's loaded but not playing goes to where
     * another device has left it since. Play on the TV used to carry on from
     * where the TV was, however far the phone had read on.
     */
    fun goToSaved() {
        val c = controller ?: return
        val book = currentBookNow() ?: return
        if (c.playWhenReady || BookItems.bookIdOf(c.currentMediaItem?.mediaId) != book.id) return
        if (kotlin.math.abs(book.positionMs - _positionMs.value) < 2_000L) return
        _positionMs.value = book.positionMs
        seekInBook(c, book, book.positionMs)
    }

    private fun seekInBook(c: MediaController, book: Book, positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        if (book.isMultiFile) {
            val (index, offset) = book.locate(target)
            c.seekTo(index, offset)
        } else if (c.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            c.seekTo(target)
        } else {
            // Until it has loaded, a plain seek is dropped. By its place in the playlist it's always taken.
            c.seekTo(c.currentMediaItemIndex, target)
        }
    }

    // ------------------------------------------------------------ state

    private fun pullState() {
        val c = controller ?: return
        if (!c.isConnected) return
        _isPlaying.value = c.isPlaying
        _speed.value = c.playbackParameters.speed
        val book = currentBookNow()
        if (book != null && BookItems.bookIdOf(c.currentMediaItem?.mediaId) == book.id) {
            _positionMs.value = if (book.isMultiFile) {
                book.globalPosition(c.currentMediaItemIndex, c.currentPosition.coerceAtLeast(0L))
            } else {
                c.currentPosition.coerceAtLeast(0L)
            }
            _durationMs.value = when {
                book.isMultiFile -> book.durationMs
                c.duration > 0 && c.duration != C.TIME_UNSET -> c.duration
                else -> book.durationMs
            }
        }
    }

    /**
     * One clock for the whole app. Fast enough for a moving scrubber while
     * playing, slow while paused; only the composables that draw the position
     * collect it, so a tick redraws them and nothing else.
     */
    private fun startTicker() {
        scope.launch {
            while (true) {
                pullState()
                delay(if (_isPlaying.value) 250L else 1_000L)
            }
        }
    }
}

/** Next is being held to play faster, and this is the speed it goes back to. Never saved as the book's own. */
internal object HeldFast {
    @Volatile
    var from: Float? = null
}
