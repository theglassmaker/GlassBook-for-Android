package com.glassbook.app.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.glassbook.app.GlassBookApp
import com.glassbook.app.R
import com.glassbook.app.data.DriveUploadState
import com.glassbook.app.ui.tr

/**
 * Uploads the books waiting for Drive, one at a time (1.3, DriveStore).
 *
 * Runs as a foreground job with a quiet notification, so it keeps going
 * with the app closed; Android would otherwise stop it within seconds of
 * leaving the app. A failure ends the run and WorkManager tries again later
 * with backoff; each file carries on from what Drive already has.
 */
class DriveUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val app = context.applicationContext as GlassBookApp

    override suspend fun doWork(): Result {
        val drive = app.drive
        app.library.awaitLoaded()
        var left = drive.waiting()
        if (left.isEmpty()) return Result.success()
        runCatching { setForeground(info(tr("Uploading to Drive"), 0)) }
        while (left.isNotEmpty()) {
            val book = left.first()
            drive.setUploads(DriveUploadState(title = book.title, progress = 0f, queued = left.size - 1))
            val result = runCatching {
                var shown = -1
                drive.upload(book) { fraction ->
                    drive.setUploads(DriveUploadState(title = book.title, progress = fraction, queued = left.size - 1))
                    val percent = (fraction * 100).toInt()
                    if (percent != shown) {
                        shown = percent
                        runCatching { setForegroundAsync(info(book.title, percent)) }
                    }
                }
            }
            if (result.isFailure) {
                drive.setUploads(DriveUploadState(error = tr("Couldn't upload {0}", book.title)))
                return if (runAttemptCount < 8) Result.retry() else Result.failure()
            }
            left = drive.waiting()
        }
        drive.setUploads(DriveUploadState())
        // The new folders reach the account's library, so other phones see them.
        app.account.sync()
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(tr("Uploading to Drive"), 0)

    private fun info(title: String, percent: Int): ForegroundInfo {
        ensureChannel(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_drive)
            .setContentTitle(tr("Uploading to Drive"))
            .setContentText(title)
            .setProgress(100, percent, percent == 0)
            .setOngoing(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val CHANNEL = "drive"
        private const val NOTIFICATION_ID = 4107

        /** Uploads and downloads share one quiet channel, named in the app's language. */
        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL) == null) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Google Drive"), NotificationManager.IMPORTANCE_LOW))
            }
        }
    }
}
