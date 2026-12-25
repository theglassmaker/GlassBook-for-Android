package com.glassbook.app.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.glassbook.app.GlassBookApp
import com.glassbook.app.R
import com.glassbook.app.data.SpeechModels
import com.glassbook.app.data.TranscribeWith
import com.glassbook.app.data.TranscriptJob
import com.glassbook.app.ui.tr
import java.util.concurrent.TimeUnit

/**
 * One chapter of a book transcribed (1.4, data/BookTranscripts): a job per
 * chapter, so a finished chapter is the checkpoint and the work goes on
 * with the app closed. It runs in the foreground with a quiet notification,
 * since a chapter on the phone can take a while; one chapter is well inside
 * what Android 15 allows such work in a day.
 *
 * The chapter being listened to can run any time. The rest of a book, asked
 * for in the background, waits for the phone to be charging with its battery
 * not low: with a service, a job a chapter; on the phone, one job for the
 * book that goes chapter by chapter (BookTranscripts.runBook). Out of a service's quota or offline, it tries again later; a key
 * turned down or anything else is left for the listener to retry.
 */
class TranscribeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as GlassBookApp
        val request = Request.from(inputData) ?: return Result.success()
        runCatching { setForeground(info(request.title, -1)) }
        suspend fun show(title: String, stage: TranscriptJob.Stage, progress: Float) {
            val percent = if (progress < 0f) -1 else (progress * 100).toInt()
            if (stage == TranscriptJob.Stage.TRANSCRIBING || stage == TranscriptJob.Stage.DOWNLOADING) {
                runCatching { setForeground(info(title, percent)) }
            }
        }
        val again = if (request.whole) {
            app.transcripts.runBook(request) { title, stage, progress -> show(title, stage, progress) }
        } else {
            app.transcripts.run(request) { stage, progress -> show(request.title, stage, progress) }
        }
        return if (again && runAttemptCount < (if (request.whole) 12 else 6)) Result.retry() else Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(tr("Transcribing"), -1)

    private fun info(title: String, percent: Int): ForegroundInfo {
        ensureChannel(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_transcript)
            .setContentTitle(tr("Transcribing"))
            .setContentText(title)
            .setProgress(100, percent.coerceAtLeast(0), percent < 0)
            .setOngoing(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    /** What the work needs, carried in its input so it doesn't depend on the library being loaded. */
    data class Request(
        val bookId: String,
        val fromMs: Long,
        val toMs: Long,
        val title: String,
        /** TranscribeWith.tag: a service, or a model on the phone. */
        val with: String,
        /** The whole book from [fromMs] on, on the phone. */
        val whole: Boolean = false
    ) {
        fun toData(): Data = workDataOf(
            BOOK to bookId,
            FROM to fromMs,
            TO to toMs,
            TITLE to title.take(300),
            WITH to with,
            WHOLE to whole
        )

        companion object {
            fun from(data: Data): Request? {
                val book = data.getString(BOOK) ?: return null
                val with = data.getString(WITH) ?: return null
                val to = data.getLong(TO, 0L)
                if (to <= 0L) return null
                return Request(book, data.getLong(FROM, 0L), to, data.getString(TITLE).orEmpty(), with, data.getBoolean(WHOLE, false))
            }
        }
    }

    companion object {
        private const val CHANNEL = "transcripts"
        private const val NOTIFICATION_ID = 4108
        private const val BOOK = "book"
        private const val FROM = "from"
        private const val TO = "to"
        private const val TITLE = "title"
        private const val WITH = "with"
        private const val WHOLE = "whole"

        private fun name(bookId: String, fromMs: Long) = "glassbook-transcribe-$bookId@$fromMs"
        private fun bookName(bookId: String) = "glassbook-transcribe-book-$bookId"

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL) == null) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Transcripts"), NotificationManager.IMPORTANCE_LOW))
            }
        }

        fun enqueue(context: Context, request: Request, background: Boolean) {
            val work = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
            val with = TranscribeWith.of(request.with)
            // A service needs the network; a model on the phone only to download it.
            val online = with !is TranscribeWith.OnDevice || !SpeechModels.isReady(context, with.model)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (online) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED)
                .setRequiresCharging(background)
                .setRequiresBatteryNotLow(background)
                .build()
            val job = OneTimeWorkRequestBuilder<TranscribeWorker>()
                .setConstraints(constraints)
                .setInputData(request.toData())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            // One per chapter, and one per book: asking twice is still one job.
            // Asked for now, one waiting for the charger is replaced by one that isn't.
            val name = if (request.whole) bookName(request.bookId) else name(request.bookId, request.fromMs)
            work.enqueueUniqueWork(name, if (background) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE, job)
        }

        fun cancel(context: Context, bookId: String, fromMs: Long) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(name(bookId, fromMs)) }
        }

        fun cancelBook(context: Context, bookId: String) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(bookName(bookId)) }
        }
    }
}
