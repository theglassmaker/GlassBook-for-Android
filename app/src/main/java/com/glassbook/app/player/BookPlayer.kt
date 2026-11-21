package com.glassbook.app.player

import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.glassbook.app.data.Book
import com.glassbook.app.data.stepTarget

/**
 * The player the media session sees: ExoPlayer, with a book's rules on top.
 *
 * **Skip amounts follow the setting.** ExoPlayer's seek increments are fixed
 * when it's built, so changing Settings > Skip buttons would leave the
 * notification and the car jumping 30 seconds forever. Here seekBack,
 * seekForward and the increment getters read the setting each time.
 *
 * **Previous and next move between chapters.** A book is one item (or one item
 * per file), so the stock previous/next either did nothing or jumped whole
 * files. Every surface that draws transport (stock Android, HyperOS, a car, a
 * watch) now gets chapter stepping from the same rule the app's own buttons use
 * ([stepTarget]), without a single custom button.
 *
 * **Positions are in the whole book.** For a book in several files, seeking
 * converts a book position to (file, offset), so a skip across a file boundary
 * lands where it should instead of stopping at the end of the file.
 */
class BookPlayer(
    private val exo: ExoPlayer,
    private val bookOf: (mediaId: String?) -> Book?,
    private val skipMs: () -> Long
) : ForwardingPlayer(exo) {

    private fun book(): Book? = bookOf(exo.currentMediaItem?.mediaId)

    /** Position in the whole book, across files. */
    fun bookPosition(): Long {
        val b = book() ?: return exo.currentPosition.coerceAtLeast(0L)
        return if (b.isMultiFile) b.globalPosition(exo.currentMediaItemIndex, exo.currentPosition)
        else exo.currentPosition.coerceAtLeast(0L)
    }

    /** The book's length: the sum of its files, or the player's measurement of the one. */
    fun bookDuration(): Long {
        val b = book()
        if (b != null && b.isMultiFile) return b.durationMs
        val d = exo.duration
        return if (d > 0 && d != C.TIME_UNSET) d else b?.durationMs ?: 0L
    }

    fun seekInBook(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        val b = book()
        if (b != null && b.isMultiFile) {
            val (index, offset) = b.locate(target)
            exo.seekTo(index, offset)
        } else {
            exo.seekTo(target)
        }
    }

    override fun getSeekBackIncrement(): Long = skipMs()
    override fun getSeekForwardIncrement(): Long = skipMs()

    override fun seekBack() {
        seekInBook(bookPosition() - skipMs())
    }

    override fun seekForward() {
        val end = bookDuration()
        val target = bookPosition() + skipMs()
        seekInBook(if (end > 0) target.coerceAtMost(end - 500) else target)
    }

    override fun seekToPrevious() {
        val b = book() ?: return super.seekToPrevious()
        seekInBook(b.chapters.stepTarget(bookPosition(), -1) ?: 0L)
    }

    override fun seekToNext() {
        val b = book() ?: return
        val target = b.chapters.stepTarget(bookPosition(), +1) ?: return
        seekInBook(target)
    }

    /*
     * What the session advertises. Previous is always there once a book is
     * loaded (it restarts the chapter at worst); next only when there is a next
     * chapter. Item-to-item commands are withdrawn: the files of a book aren't
     * something to skip between, its chapters are.
     */
    override fun getAvailableCommands(): Player.Commands {
        val builder = super.getAvailableCommands().buildUpon()
            .remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
        val b = book()
        if (b != null && !exo.currentTimeline.isEmpty) {
            val hasNext = b.chapters.stepTarget(bookPosition(), +1) != null
            builder.add(Player.COMMAND_SEEK_TO_PREVIOUS)
            if (hasNext) builder.add(Player.COMMAND_SEEK_TO_NEXT) else builder.remove(Player.COMMAND_SEEK_TO_NEXT)
        }
        return builder.build()
    }

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)
}
