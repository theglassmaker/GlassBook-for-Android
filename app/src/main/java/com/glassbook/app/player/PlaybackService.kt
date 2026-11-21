package com.glassbook.app.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.glassbook.app.GlassBookApp
import com.glassbook.app.GlassBookActivity
import com.glassbook.app.data.Book
import com.glassbook.app.data.chapterAt
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * One ExoPlayer behind a media library session: the app, the lock screen, the
 * notification and Android Auto all talk to this.
 *
 * What lives here and why:
 *
 * - **The audio chain.** A tap that measures the narrator's loudness for the
 *   wave (VoiceLevel), skip silence tuned for speech, and Boost voices on the
 *   player's audio session. Both sound settings apply live.
 * - **The session's player is [BookPlayer]**, which makes skip amounts follow
 *   the setting and previous/next move between chapters on every surface.
 * - **No custom notification buttons.** Three attempts at hand-laid back and
 *   forward buttons came out reversed on HyperOS, whose lock screen draws its
 *   own icons for those slots. The session says what it can do and each
 *   surface draws its own controls.
 * - **Positions are saved here**, in the whole book, every five seconds while
 *   playing and at every pause and seek. The app no longer saves them, so a
 *   book played from the car is remembered the same way.
 * - **The sleep timer runs here**, because it has to keep counting with the
 *   screen off and the activity gone.
 * - **Android Auto's browse tree**: Continue listening, Recently added and
 *   Library, with covers through [com.glassbook.app.data.CoverProvider].
 *   Everything waits for the library to finish loading first.
 */
class PlaybackService : MediaLibraryService() {

    private val app: GlassBookApp get() = application as GlassBookApp
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())

    private var exo: ExoPlayer? = null
    private var player: BookPlayer? = null
    private var session: MediaLibrarySession? = null
    private var voiceBoost: LoudnessEnhancer? = null

    private var shakeDetector: ShakeDetector? = null
    private var shakeWindowOpen = false
    private var lastSavedPositionMs = -1L

    override fun onCreate() {
        super.onCreate()

        // The audio pipeline with one addition: a pass-through tap ahead of
        // skip-silence and speed that measures the voice for the wave.
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessorChain(
                    DefaultAudioSink.DefaultAudioProcessorChain(
                        arrayOf<AudioProcessor>(TeeAudioProcessor(VoiceLevel)),
                        speechSilenceSkipper(),
                        SonicAudioProcessor()
                    )
                )
                .build()
        }

        val exo = ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            // Books from Drive read through DriveMedia's cache (1.3); files
            // on the phone are read straight, as before.
            .setMediaSourceFactory(DefaultMediaSourceFactory(DriveMedia.playbackFactory(this)))
            .build()
        this.exo = exo

        /*
         * Boost voices is Android's LoudnessEnhancer on the player's own audio
         * session: quiet passages come up, loud ones are limited. The session
         * id is fixed before anything plays so the effect is attached from the
         * first sound. A DynamicsProcessing speech chain was tried in GlassCast
         * and sounded worse at the same loudness, so this stays simple.
         */
        val audioSession = (getSystemService(AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        exo.setAudioSessionId(audioSession)
        voiceBoost = runCatching { LoudnessEnhancer(audioSession) }.getOrNull()
        scope.launch {
            app.settings.skipSilence.collect { on -> exo.skipSilenceEnabled = on }
        }
        scope.launch {
            app.settings.voiceBoost.collect { on ->
                voiceBoost?.let { effect ->
                    runCatching {
                        effect.setTargetGain(if (on) VOICE_BOOST_MB else 0)
                        effect.setEnabled(on)
                    }
                }
            }
        }

        val bookPlayer = BookPlayer(
            exo = exo,
            bookOf = { mediaId -> BookItems.bookIdOf(mediaId)?.let { app.library.get(it) } },
            skipMs = { app.settings.skipSeconds.value * 1_000L }
        )
        player = bookPlayer
        exo.addListener(listener)

        val activityIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, GlassBookActivity::class.java).apply {
                action = GlassBookActivity.OPEN_PLAYER
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE
        )

        session = MediaLibrarySession.Builder(this, bookPlayer, LibraryCallback())
            .setSessionActivity(activityIntent)
            .build()

        // The car's lists follow the library: a book added, finished or
        // matched online shows up there without reconnecting.
        scope.launch {
            app.library.books.drop(1).collect {
                val s = session ?: return@collect
                listOf(ROOT_CONTINUE, ROOT_RECENT, ROOT_LIBRARY).forEach { id ->
                    s.notifyChildrenChanged(id, childrenOf(id).size, null)
                }
            }
        }

        shakeDetector = ShakeDetector(this) { onShake() }
        handler.postDelayed(positionTick, POSITION_SAVE_MS)
        handler.postDelayed(sleepTick, SLEEP_TICK_MS)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    // ------------------------------------------------------------ the player

    private fun currentBook(): Book? =
        BookItems.bookIdOf(exo?.currentMediaItem?.mediaId)?.let { app.library.get(it) }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) reconcileDuration()
            if (state == Player.STATE_ENDED) {
                savePosition(force = true)
                if (SleepTimer.isArmed) disarmAndPause()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            refreshWidget()
            if (isPlaying) {
                // Started from anywhere (the app, the car, a headset button):
                // this is now the book to restore and the top of Continue
                // listening.
                currentBook()?.let { book ->
                    app.settings.lastBookId = book.id
                    app.library.markPlayed(book.id)
                }
                sampleStats()
            } else {
                savePosition(force = true)
                app.stats.pause()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            refreshWidget()
            // A different book: it plays at its own saved speed.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                val book = currentBook() ?: return
                val p = exo ?: return
                if (p.playbackParameters.speed != book.speed) {
                    p.playbackParameters = PlaybackParameters(book.speed)
                }
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            val book = currentBook() ?: return
            if (book.speed != playbackParameters.speed) app.library.saveSpeed(book.id, playbackParameters.speed)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            savePosition(force = true)
            // A seek or a new part: listening time starts over from here.
            app.stats.pause()
            if (exo?.isPlaying == true) sampleStats()
        }
    }

    /**
     * The file's tags lie about duration often enough to matter, and a zero
     * duration breaks the scrubber (a bar that never moves, "-0:00"). Once
     * the player has prepared a single-file book it knows the truth. A
     * multi-file book's length is the sum of its parts, measured at import.
     */
    private fun reconcileDuration() {
        val p = exo ?: return
        val book = currentBook() ?: return
        if (book.isMultiFile) return
        val real = p.duration
        if (real > 0 && real != C.TIME_UNSET) app.library.reconcileDuration(book.id, real)
    }

    /**
     * Saved in the whole book. Skipped while the player is idle, which is
     * exactly when a restored book has been handed over but not prepared: a
     * zero read then would overwrite the place it was restored to.
     */
    private fun savePosition(force: Boolean = false) {
        val p = exo ?: return
        val bp = player ?: return
        if (p.playbackState == Player.STATE_IDLE || p.currentTimeline.isEmpty) return
        val book = currentBook() ?: return
        val pos = bp.bookPosition()
        if (!force && kotlin.math.abs(pos - lastSavedPositionMs) < POSITION_SAVE_MS) return
        lastSavedPositionMs = pos
        app.library.savePosition(book.id, pos)
    }

    /** The home-screen widget follows the book and play/pause (see NowPlayingWidget). */
    private fun refreshWidget() {
        val p = exo ?: return
        com.glassbook.app.widget.NowPlayingWidget.onPlayer(this, currentBook()?.id, p.playWhenReady)
    }

    /** History's listening time (ListenStats): where in the book playback is now. */
    private fun sampleStats() {
        val p = exo ?: return
        val bp = player ?: return
        if (p.playbackState == Player.STATE_IDLE || p.currentTimeline.isEmpty) return
        val book = currentBook() ?: return
        app.stats.sample(book.id, bp.bookPosition())
    }

    private val positionTick = object : Runnable {
        override fun run() {
            if (exo?.isPlaying == true) {
                savePosition()
                sampleStats()
            }
            handler.postDelayed(this, POSITION_SAVE_MS)
        }
    }

    // ------------------------------------------------------------ sleep timer

    /**
     * Four times a second: how long is left, and what to do about it. The last
     * fifteen seconds fade the volume rather than cutting mid-word, since being
     * woken by audio stopping defeats the point. End of chapter is converted to
     * a position in the book once, then measured against the playhead at the
     * current speed.
     */
    private val sleepTick = object : Runnable {
        override fun run() {
            val p = exo
            val bp = player
            if (p != null && bp != null) {
                val remaining: Long? = when {
                    SleepTimer.endsAtMs.value != null -> SleepTimer.clockRemainingMs()
                    SleepTimer.endOfChapter.value -> currentBook()?.let { book ->
                        val position = bp.bookPosition()
                        val target = SleepTimer.chapterTargetMs ?: run {
                            val chapter = book.chapters.chapterAt(position)
                            val end = chapter?.let { book.endOf(it) } ?: book.durationMs
                            SleepTimer.resolveChapterTarget(end)
                            end
                        }
                        val speed = p.playbackParameters.speed.coerceAtLeast(0.1f)
                        ((target - position) / speed).toLong().coerceAtLeast(0L)
                    }
                    else -> null
                }
                SleepTimer.publishRemaining(remaining)
                when {
                    remaining == null -> {
                        if (p.volume < 1f) p.volume = 1f
                        if (!shakeWindowOpen) shakeDetector?.stop()
                    }
                    remaining <= 0L -> disarmAndPause()
                    remaining <= FADE_MS -> p.volume = (remaining.toFloat() / FADE_MS).coerceIn(0f, 1f)
                    else -> {
                        if (p.volume < 1f) p.volume = 1f
                        if (SleepTimer.shakeEnabled.value) shakeDetector?.start() else shakeDetector?.stop()
                    }
                }
            }
            handler.postDelayed(this, SLEEP_TICK_MS)
        }
    }

    private fun disarmAndPause() {
        val p = exo ?: return
        p.pause()
        p.volume = 1f
        SleepTimer.cancel()
        savePosition(force = true)

        if (SleepTimer.shakeEnabled.value) {
            // Listening for a couple of minutes after it stops: the moment you
            // notice you're still awake is just after the audio goes quiet.
            shakeWindowOpen = true
            shakeDetector?.start()
            handler.removeCallbacks(closeShakeWindow)
            handler.postDelayed(closeShakeWindow, SHAKE_GRACE_MS)
        } else {
            shakeDetector?.stop()
        }
    }

    private val closeShakeWindow = Runnable {
        shakeWindowOpen = false
        if (!SleepTimer.isArmed) shakeDetector?.stop()
    }

    /**
     * A shake means "I'm still awake": the same timer again, and the book picks
     * up where the fade left it. Works during the fade as well as after.
     */
    private fun onShake() {
        val p = exo ?: return
        if (!SleepTimer.isArmed && !shakeWindowOpen) return
        shakeWindowOpen = false
        handler.removeCallbacks(closeShakeWindow)
        p.volume = 1f
        if (!p.isPlaying) p.play()
        SleepTimer.rearm()
    }

    // ------------------------------------------------------------ the car

    private fun childrenOf(parentId: String): List<MediaItem> {
        val books = app.library.books.value
        return when (parentId) {
            ROOT -> listOf(
                BookItems.folder(ROOT_CONTINUE, com.glassbook.app.ui.tr("Continue listening")),
                BookItems.folder(ROOT_RECENT, com.glassbook.app.ui.tr("Recently added")),
                BookItems.folder(ROOT_LIBRARY, "Library")
            )
            ROOT_CONTINUE -> books.filter { it.inProgress }
                .sortedByDescending { it.lastPlayedAt }
                .map { BookItems.browsable(this, it) }
            ROOT_RECENT -> books.sortedByDescending { it.addedAt }
                .take(RECENT_COUNT)
                .map { BookItems.browsable(this, it) }
            ROOT_LIBRARY -> books.sortedBy { it.title.lowercase() }
                .map { BookItems.browsable(this, it) }
            ROOT_RESUME -> listOfNotNull(resumeBook()?.let { BookItems.browsable(this, it) })
            else -> emptyList()
        }
    }

    private fun search(query: String): List<Book> {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return app.library.books.value.filter { book ->
            val haystack = listOfNotNull(book.title, book.author, book.narrator, book.series)
                .joinToString(" ").lowercase()
            words.all { it in haystack }
        }.sortedByDescending { it.lastPlayedAt }
    }

    /** What "play" with nothing chosen means: the last book, or the most recent one in progress. */
    private fun resumeBook(): Book? =
        app.settings.lastBookId?.let { app.library.get(it) }
            ?: app.library.books.value.filter { it.inProgress }.maxByOrNull { it.lastPlayedAt }

    private fun itemsFor(book: Book): MediaSession.MediaItemsWithStartPosition {
        val (index, offset) = BookItems.startOf(book)
        return MediaSession.MediaItemsWithStartPosition(BookItems.playable(this, book), index, offset)
    }

    /** Runs [block] once the library has loaded, answering through a future. */
    private fun <T> afterLoad(block: () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        scope.launch {
            app.library.awaitLoaded()
            runCatching(block)
                .onSuccess { future.set(it) }
                .onFailure { future.setException(it) }
        }
        return future
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            // System UI asks for a "recent" root to offer a resume card after a
            // reboot; that root holds just the book to resume.
            val id = if (params?.isRecent == true) ROOT_RESUME else ROOT
            return Futures.immediateFuture(LibraryResult.ofItem(BookItems.folder(id, "GlassBook"), params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = afterLoad {
            val all = childrenOf(parentId)
            val from = (page.toLong() * pageSize).coerceAtMost(all.size.toLong()).toInt()
            val to = (from + pageSize).coerceAtMost(all.size)
            LibraryResult.ofItemList(all.subList(from, to), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = afterLoad {
            val folder = childrenOf(ROOT).firstOrNull { it.mediaId == mediaId }
            val book = BookItems.bookIdOf(mediaId)?.let { app.library.get(it) }
            when {
                folder != null -> LibraryResult.ofItem(folder, null)
                book != null -> LibraryResult.ofItem(BookItems.browsable(this@PlaybackService, book), null)
                else -> LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
            }
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> = afterLoad {
            session.notifySearchResultChanged(browser, query, search(query).size, params)
            LibraryResult.ofVoid(params)
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = afterLoad {
            val all = search(query).map { BookItems.browsable(this@PlaybackService, it) }
            val from = (page.toLong() * pageSize).coerceAtMost(all.size.toLong()).toInt()
            val to = (from + pageSize).coerceAtMost(all.size)
            LibraryResult.ofItemList(all.subList(from, to), params)
        }

        /*
         * The app hands over playable items with their start already worked
         * out; those pass straight through. The car and voice commands send
         * only an id or a search ("play The Hobbit on GlassBook"), which is
         * resolved here to the book's files at its saved place. An empty search
         * means "play something": the book you were last listening to.
         */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            if (mediaItems.isNotEmpty() && mediaItems.all { it.localConfiguration != null }) {
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs)
                )
            }
            return afterLoad {
                val first = mediaItems.firstOrNull()
                val query = first?.requestMetadata?.searchQuery
                val book = BookItems.bookIdOf(first?.mediaId)?.let { app.library.get(it) }
                    ?: query?.takeIf { it.isNotBlank() }?.let { search(it).firstOrNull() }
                    ?: resumeBook().takeIf { query != null || first?.mediaId.isNullOrBlank() }
                    ?: throw UnsupportedOperationException("Nothing in the library matches")
                itemsFor(book)
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            if (mediaItems.all { it.localConfiguration != null }) return Futures.immediateFuture(mediaItems)
            return afterLoad {
                mediaItems.flatMap { item ->
                    if (item.localConfiguration != null) listOf(item)
                    else BookItems.bookIdOf(item.mediaId)?.let { app.library.get(it) }
                        ?.let { BookItems.playable(this@PlaybackService, it) }
                        .orEmpty()
                }.toMutableList()
            }
        }

        /** The system's resume button, a headset press with nothing loaded, or the car reconnecting. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = afterLoad {
            val book = resumeBook() ?: throw UnsupportedOperationException("Nothing to resume")
            itemsFor(book)
        }
    }

    // ------------------------------------------------------------ lifecycle

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = exo
        // Nothing playing and the task is gone: don't leave a dead notification behind.
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            savePosition(force = true)
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        savePosition(force = true)
        exo?.let { com.glassbook.app.widget.NowPlayingWidget.onPlayer(this, currentBook()?.id, false) }
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        runCatching { voiceBoost?.release() }
        voiceBoost = null
        SleepTimer.cancel()
        shakeDetector?.stop()
        shakeDetector = null
        session?.release()
        session = null
        exo?.removeListener(listener)
        exo?.release()
        exo = null
        player = null
        super.onDestroy()
    }

    private companion object {
        const val ROOT = "root"
        const val ROOT_CONTINUE = "continue"
        const val ROOT_RECENT = "recent"
        const val ROOT_LIBRARY = "library"
        const val ROOT_RESUME = "resume"
        const val RECENT_COUNT = 24

        const val POSITION_SAVE_MS = 5_000L
        const val SLEEP_TICK_MS = 250L
        const val FADE_MS = 15_000L
        const val SHAKE_GRACE_MS = 120_000L

        /** +7dB, with the enhancer's own limiting: noticeable on quiet narrators, never harsh. */
        const val VOICE_BOOST_MB = 700

        /**
         * Skip silence tuned for speech: pauses over 0.2s are trimmed to 30%,
         * never more than a second kept, quiet stretches muted to 10% rather
         * than cut, and a threshold of 768 so soft words aren't taken for
         * silence. Gentle on purpose: a narrator's pauses are part of the
         * reading.
         */
        fun speechSilenceSkipper() = SilenceSkippingAudioProcessor(
            /* minimumSilenceDurationUs = */ 200_000L,
            /* silenceRetentionRatio = */ 0.3f,
            /* maxSilenceToKeepDurationUs = */ 1_000_000L,
            /* minVolumeToKeepPercentageWhenMuting = */ 10,
            /* silenceThresholdLevel = */ 768.toShort()
        )
    }
}
