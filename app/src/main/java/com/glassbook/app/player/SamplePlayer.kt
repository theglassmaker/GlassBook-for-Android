package com.glassbook.app.player

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Store samples: the few minutes of narration Audible offers for each book.
 *
 * A small player of its own, apart from the book's, so a sample never touches
 * your place in a book, its speed or the lock screen. It asks for audio focus
 * like any player, which pauses the book while a sample plays; pressing play
 * on the book takes focus back and the sample stops.
 *
 * Main thread only, like any ExoPlayer.
 */
object SamplePlayer {

    @Immutable
    data class State(
        val url: String? = null,
        val playing: Boolean = false,
        val loading: Boolean = false,
        val progress: Float = 0f,
        /** The last sample that wouldn't play. */
        val failedUrl: String? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var ticker: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(playing = isPlaying, loading = if (isPlaying) false else _state.value.loading)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.value = _state.value.copy(loading = true)
                Player.STATE_READY -> _state.value = _state.value.copy(loading = false)
                Player.STATE_ENDED -> {
                    ticker?.cancel()
                    _state.value = State()
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            ticker?.cancel()
            _state.value = State(failedUrl = _state.value.url)
        }
    }

    /** Play [url], or pause and resume it if it's the one already loaded. */
    fun toggle(context: Context, url: String) {
        val now = _state.value
        when {
            now.url != url -> play(context, url)
            now.playing || now.loading -> player?.pause()
            else -> player?.play()
        }
    }

    fun pause() {
        player?.pause()
    }

    fun stop() {
        ticker?.cancel()
        player?.stop()
        player?.clearMediaItems()
        if (_state.value.url != null) _state.value = State()
    }

    private fun play(context: Context, url: String) {
        val p = player ?: ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also {
                it.addListener(listener)
                player = it
            }
        _state.value = State(url = url, loading = true)
        p.setMediaItem(MediaItem.fromUri(url))
        p.prepare()
        p.play()

        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val duration = p.duration
                if (duration > 0 && duration != C.TIME_UNSET) {
                    val progress = (p.currentPosition.toFloat() / duration).coerceIn(0f, 1f)
                    if (_state.value.url == url) _state.value = _state.value.copy(progress = progress)
                }
                delay(if (p.isPlaying) 120 else 400)
            }
        }
    }
}
