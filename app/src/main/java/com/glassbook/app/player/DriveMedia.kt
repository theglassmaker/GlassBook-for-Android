package com.glassbook.app.player

import android.app.Notification
import android.content.Context
import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.scheduler.Scheduler
import com.glassbook.app.GlassBookApp
import com.glassbook.app.R
import com.glassbook.app.data.Book
import com.glassbook.app.data.DRIVE_SCHEME
import com.glassbook.app.data.GoogleAccount
import com.glassbook.app.data.driveFileId
import com.glassbook.app.ui.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Books from Drive, played and kept (1.3): "play while it downloads".
 *
 * A book from Drive has `gdrive://<file id>` addresses. The player reads
 * them through a cache that keeps everything (NoOpCacheEvictor): what you
 * hear is fetched from Drive and kept as it plays, and a download of the
 * whole book runs alongside (Media3's DownloadManager, into the same cache),
 * so after a while the book is all on the phone and plays offline. Playing
 * and downloading share what each has fetched; nothing is fetched twice.
 *
 * The address becomes Drive's media URL with a token only on its way to the
 * network (DriveAuthDataSource), so the cache knows a file by its Drive id
 * however often the token changes. A book on the phone's own storage never
 * goes near the cache (SwitchingDataSource).
 */
object DriveMedia {

    private lateinit var app: GlassBookApp
    private var cache: SimpleCache? = null
    private var database: StandaloneDatabaseProvider? = null
    private var manager: DownloadManager? = null

    /** How much of each Drive file is downloaded, 0 to 1, by file id. */
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    fun init(app: GlassBookApp) {
        this.app = app
    }

    @Synchronized
    private fun database(): StandaloneDatabaseProvider =
        database ?: StandaloneDatabaseProvider(app).also { database = it }

    @Synchronized
    fun cache(): SimpleCache =
        cache ?: SimpleCache(
            File(app.filesDir, "drive-books"),
            // A TV keeps what's been heard lately and lets the rest go; a phone keeps it all.
            if (app.onTv) androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor(TV_KEEPS) else NoOpCacheEvictor(),
            database()
        ).also { cache = it }

    private const val TV_KEEPS = 1_200L * 1024 * 1024

    /** Drive with a token, anything else as it is. */
    private fun network(context: Context): DataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("GlassBook/1.5 (Android)")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(30_000)
        val upstream = DefaultDataSource.Factory(context, http)
        return DataSource.Factory { DriveAuthDataSource(upstream.createDataSource()) }
    }

    /** Drive's media URL for a `gdrive://` address, with [token]; anything else unchanged. */
    internal fun resolve(spec: DataSpec, token: String): DataSpec {
        val id = driveFileId(spec.uri.toString()) ?: return spec
        return spec.buildUpon()
            .setUri(Uri.parse("${GoogleAccount.API}/files/$id?alt=media"))
            .setHttpRequestHeaders(spec.httpRequestHeaders + ("Authorization" to "Bearer $token"))
            .build()
    }

    internal fun token(): String = app.account.tokenBlocking() ?: throw IOException("Not signed in to Google")

    internal fun dropToken(token: String) = app.account.dropToken(token)

    /** Made the first time a book from Drive is opened, not for every listener. */
    private var cachedFactory: CacheDataSource.Factory? = null

    @Synchronized
    private fun cached(context: Context): CacheDataSource.Factory = cachedFactory ?: CacheDataSource.Factory()
        .setCache(cache())
        .setUpstreamDataSourceFactory(network(context))
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        .also { cachedFactory = it }

    /**
     * What the player reads through: the cache for Drive, straight from the
     * file for the rest. The cache (a folder and a small database) is only
     * set up once a book from Drive actually plays.
     */
    fun playbackFactory(context: Context): DataSource.Factory {
        val local = DefaultDataSource.Factory(context)
        return DataSource.Factory { SwitchingDataSource(local.createDataSource()) { cached(context).createDataSource() } }
    }

    // ------------------------------------------------------------ downloads

    @Synchronized
    fun manager(): DownloadManager = manager ?: DownloadManager(
        app,
        database(),
        cache(),
        network(app),
        Executors.newFixedThreadPool(2)
    ).apply {
        maxParallelDownloads = 2
        requirements = requirements()
        addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(manager: DownloadManager, download: Download, finalException: Exception?) {
                publish(download)
            }

            override fun onDownloadRemoved(manager: DownloadManager, download: Download) {
                _progress.update { it - download.request.id }
            }
        })
        // What's already there, from earlier runs.
        runCatching {
            downloadIndex.getDownloads().use { cursor ->
                while (cursor.moveToNext()) publish(cursor.download)
            }
        }
    }.also { manager = it }

    private fun publish(download: Download) {
        val fraction = when (download.state) {
            Download.STATE_COMPLETED -> 1f
            else -> (download.percentDownloaded / 100f).takeIf { it >= 0f } ?: 0f
        }
        _progress.update { it + (download.request.id to fraction.coerceIn(0f, 1f)) }
    }

    private fun requirements(): Requirements =
        Requirements(if (app.settings.driveWifiOnly.value) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)

    /** After the Wi-Fi setting changes. */
    fun applyRequirements() {
        if (manager == null) return
        runCatching { DownloadService.sendSetRequirements(app, DriveDownloadService::class.java, requirements(), false) }
    }

    /** Keep the whole of [book] on the phone (it plays meanwhile). */
    fun download(book: Book) {
        manager()
        book.playbackSources().forEach { part ->
            val id = driveFileId(part.uri) ?: return@forEach
            if ((_progress.value[id] ?: 0f) >= 1f) return@forEach
            val request = DownloadRequest.Builder(id, Uri.parse(part.uri)).build()
            runCatching { DownloadService.sendAddDownload(app, DriveDownloadService::class.java, request, false) }
        }
    }

    /**
     * Frees the space [book] takes here; it streams from Drive again next
     * time. A download is removed through the service; what was only kept
     * from playing (no download behind it) is cleared from the cache here.
     */
    fun removeDownload(book: Book) {
        book.playbackSources().forEach { part ->
            val id = driveFileId(part.uri) ?: return@forEach
            if (id in _progress.value) {
                runCatching { DownloadService.sendRemoveDownload(app, DriveDownloadService::class.java, id, false) }
            } else {
                cleaner.execute { runCatching { cache().removeResource(part.uri) } }
            }
        }
    }

    private val cleaner = Executors.newSingleThreadExecutor()

    /**
     * At app start with books from Drive in the library: reads what's
     * downloaded, so the library knows which are on the phone, and lets
     * downloads left waiting carry on. Off the main thread.
     */
    fun warm() {
        if (!app.onTv && app.library.books.value.any { it.fromDrive }) runCatching { manager() }
    }

    /** How much of [book] is on the phone, 0 to 1; null if it isn't a book from Drive. */
    fun downloaded(book: Book, progress: Map<String, Float> = _progress.value): Float? {
        if (!book.fromDrive) return null
        val parts = book.playbackSources()
        if (parts.isEmpty()) return null
        val total = parts.sumOf { it.durationMs.coerceAtLeast(1L) }.toFloat()
        return parts.sumOf { part ->
            val id = driveFileId(part.uri) ?: return@sumOf 0.0
            ((progress[id] ?: 0f) * part.durationMs.coerceAtLeast(1L)).toDouble()
        }.toFloat() / total
    }
}

/**
 * Picks the cache for a Drive address and the plain file reader for anything
 * else, once it sees the address at open(). The cache's reader is made the
 * first time it's needed.
 */
private class SwitchingDataSource(
    private val local: DataSource,
    private val makeDrive: () -> DataSource
) : DataSource {
    private val listeners = ArrayList<TransferListener>()
    private var drive: DataSource? = null
    private var current: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        local.addTransferListener(transferListener)
        drive?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val source = if (dataSpec.uri.toString().startsWith(DRIVE_SCHEME)) {
            drive ?: makeDrive().also { made ->
                listeners.forEach(made::addTransferListener)
                drive = made
            }
        } else {
            local
        }
        current = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        current?.read(buffer, offset, length) ?: throw IOException("Not open")

    override fun getUri(): Uri? = current?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = current?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            current?.close()
        } finally {
            current = null
        }
    }
}

/**
 * Drive's side of the cache: a `gdrive://` address becomes Drive's media URL
 * with a token as it goes to the network, so the cache keys a file by its
 * Drive id however often the token changes. A token Drive turns down (401,
 * revoked or expired early) is dropped and the request made once more with
 * a fresh one.
 */
private class DriveAuthDataSource(private val upstream: DataSource) : DataSource {

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        if (driveFileId(dataSpec.uri.toString()) == null) return upstream.open(dataSpec)
        val token = DriveMedia.token()
        return try {
            upstream.open(DriveMedia.resolve(dataSpec, token))
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode != 401) throw e
            runCatching { upstream.close() }
            DriveMedia.dropToken(token)
            upstream.open(DriveMedia.resolve(dataSpec, DriveMedia.token()))
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = upstream.read(buffer, offset, length)

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() = upstream.close()
}

/**
 * Media3's download service for books from Drive: it keeps downloads going
 * with the app closed, with a quiet progress notification.
 */
class DriveDownloadService : DownloadService(
    NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    // The channel is made here rather than by Media3, which can only name
    // it from a string resource; GlassBook's text comes from tr().
    null,
    0,
    0
) {
    override fun onCreate() {
        com.glassbook.app.sync.DriveUploadWorker.ensureChannel(this)
        super.onCreate()
    }

    override fun getDownloadManager(): DownloadManager = DriveMedia.manager()

    // No scheduler: a download waiting for Wi-Fi carries on the next time
    // the book plays or the app starts one. A scheduler would need to start
    // this service from the background, which Android 12 and up refuse.
    override fun getScheduler(): Scheduler? = null

    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        DownloadNotificationHelper(this, com.glassbook.app.sync.DriveUploadWorker.CHANNEL).buildProgressNotification(
            this,
            R.drawable.ic_stat_drive,
            null,
            tr("Downloading from Drive"),
            downloads,
            notMetRequirements
        )

    private companion object {
        const val NOTIFICATION_ID = 4108
    }
}
