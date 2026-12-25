package com.glassbook.app.data

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.glassbook.app.GlassBookApp
import com.glassbook.app.ui.tr
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The signed-in Google account, as Settings shows it. */
data class AccountState(
    val signedIn: Boolean = false,
    val name: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val lastSyncAt: Long = 0L,
    val syncing: Boolean = false,
    /** Google stopped handing out access (revoked, or the password changed): sign in again. */
    val needsSignIn: Boolean = false,
    /** The last sync's failure, for Settings; cleared by the next success. */
    val error: String? = null,
    /** The last sync found no library in the account (a TV signed in before any phone on 1.5). */
    val nothingThere: Boolean = false
)

/** The result of asking Google for access. */
sealed interface GoogleAuth {
    data class Granted(val token: String) : GoogleAuth
    /** Google needs to show the account picker or the consent screen first. */
    data class NeedsConsent(val intent: PendingIntent) : GoogleAuth
    data class Failed(val message: String) : GoogleAuth
}

/**
 * Sign in with Google (1.3), GlassCast's way, for GlassBook: your library
 * follows your Google account to every phone you sign in on, and your books
 * can live in your own Drive.
 *
 * There's no GlassBook server. It's one permission, `drive.file`, which
 * Google classes as non-sensitive: only the files GlassBook itself made.
 * They're all in the GlassBook folder in My Drive, which you can see and
 * manage like anything else: a folder per book (DriveStore), the transcripts
 * (BookTranscripts), the covers of books that aren't in Drive, and
 * "GlassBook library.json", the library document (places, bookmarks,
 * collections, what Match online found, Want to Listen, listening time).
 * GlassBook can't see the rest of your Drive.
 *
 * Until 1.4 the library document was in Drive's hidden app folder
 * (`drive.appdata`). Google's sign-in for TVs refuses that permission, but
 * takes `drive.file`, and both clients are in one Cloud project, so the
 * phones and the TV now share the file in the GlassBook folder (1.5). A phone
 * that finds no file there brings the old one over once ([legacyLibrary]),
 * silently, with the access it was already given.
 *
 * Access goes through Play services' AuthorizationClient: the account picker
 * and consent once, then short-lived tokens on request, silently. No password
 * or refresh token is stored. The calls are plain HTTPS.
 *
 * Syncing merges one document with this phone's library:
 *  - a book's place and speed: whichever was listened to more recently;
 *  - bookmarks: all of them, minus any deleted anywhere;
 *  - a book removed on one phone is removed on the others (unless it was
 *    added again there afterwards);
 *  - a book in Drive that isn't on this phone arrives as a book from Drive;
 *    one that isn't in Drive waits, like a restored backup's, for its file;
 *  - listening time (1.5): every device's, added up;
 *  - settings: taken from the account once, on a phone's first sign-in.
 * It runs on signing in, when the app comes to the front and goes to the
 * back, and from Sync now.
 *
 * Needs an OAuth client in a Google Cloud project for the package and the
 * signing key's SHA-1 (docs/GOOGLE-SETUP.md).
 */
class GoogleAccount(private val app: GlassBookApp) {

    private val prefs = app.getSharedPreferences("glassbook.account", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val syncLock = Mutex()

    private val _state = MutableStateFlow(
        AccountState(
            signedIn = prefs.getBoolean(KEY_SIGNED_IN, false),
            name = prefs.getString(KEY_NAME, "").orEmpty(),
            email = prefs.getString(KEY_EMAIL, "").orEmpty(),
            photoUrl = prefs.getString(KEY_PHOTO, "").orEmpty(),
            lastSyncAt = prefs.getLong(KEY_LAST_SYNC, 0L),
            needsSignIn = prefs.getBoolean(KEY_NEEDS_SIGN_IN, false)
        )
    )
    val state: StateFlow<AccountState> = _state.asStateFlow()

    val signedIn: Boolean get() = _state.value.signedIn && !_state.value.needsSignIn

    /** The TV's way in: a code typed on a phone (see TvSignIn). */
    val tv = TvSignIn(app, prefs)

    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(SCOPE)))
        .build()

    /** The hidden app folder of 1.3 and 1.4, only to read the old library and transcripts from. */
    private val legacyRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(LEGACY_SCOPE)))
        .build()

    init {
        // The library tells the account what was removed, so other phones hear of it.
        app.library.onRemoved = { book -> if (_state.value.signedIn) recordRemoved(book) }
        app.library.onBookmarkRemoved = { id -> if (_state.value.signedIn) recordBookmarkDeleted(id) }
    }

    // ---------------------------------------------------------------- access

    /** Asks for access. From an activity this can come back needing consent; from the background it never shows anything. */
    suspend fun authorize(context: Context): GoogleAuth = try {
        val result = Identity.getAuthorizationClient(context).authorize(request).await()
        val token = result.accessToken
        val pending = result.pendingIntent
        when {
            result.hasResolution() && pending != null -> GoogleAuth.NeedsConsent(pending)
            token != null -> GoogleAuth.Granted(token).also { remember(token) }
            else -> GoogleAuth.Failed(tr("Couldn't sign in with Google"))
        }
    } catch (e: ApiException) {
        GoogleAuth.Failed(describe(e))
    } catch (e: Exception) {
        GoogleAuth.Failed(tr("Couldn't sign in with Google"))
    }

    /** The answer from the account picker or consent screen. */
    fun resultFrom(context: Context, data: Intent?): GoogleAuth = try {
        val token = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken
        if (token != null) GoogleAuth.Granted(token).also { remember(token) }
        else GoogleAuth.Failed(tr("Couldn't sign in with Google"))
    } catch (e: ApiException) {
        GoogleAuth.Failed(describe(e))
    }

    private fun describe(e: ApiException): String = when (e.statusCode) {
        // DEVELOPER_ERROR: no OAuth client for this package and signing key.
        10 -> tr("Google sign-in isn't set up for this build (code 10)")
        // CANCELED, or the picker closed.
        16, 12501 -> tr("Canceled")
        7 -> tr("No connection")
        else -> tr("Couldn't sign in with Google (code {0})", e.message?.trim()?.takeIf { it.isNotBlank() } ?: e.statusCode)
    }

    /*
     * A token for the player's loader threads, which can't suspend (see
     * DriveMedia). Tokens last an hour; one is reused for 40 minutes, and
     * a fresh one asked for silently after that, or after Drive turns one
     * down. Never on the main thread.
     */
    @Volatile private var cachedToken: String? = null
    @Volatile private var cachedAt = 0L

    private fun remember(token: String) {
        cachedToken = token
        cachedAt = System.currentTimeMillis()
    }

    fun tokenBlocking(): String? {
        if (!_state.value.signedIn) return null
        // Signed in on a TV: tokens come from the kept refresh token instead.
        if (tv.signedIn) return runCatching { kotlinx.coroutines.runBlocking { tv.token() } }.getOrNull()
        cachedToken?.takeIf { System.currentTimeMillis() - cachedAt < TOKEN_REUSE_MS }?.let { return it }
        val result = runCatching {
            Tasks.await(Identity.getAuthorizationClient(app).authorize(request), 20, TimeUnit.SECONDS)
        }.getOrNull() ?: return null
        if (result.hasResolution()) {
            scope.launch { setNeedsSignIn(true) }
            return null
        }
        return result.accessToken?.also { remember(it) }
    }

    /** Drive said no to [token]: forget it, so the next request gets another. */
    fun dropToken(token: String) {
        if (tv.signedIn) {
            kotlinx.coroutines.runBlocking { tv.invalidate() }
            return
        }
        if (cachedToken == token) cachedToken = null
        runCatching {
            Identity.getAuthorizationClient(app).clearToken(ClearTokenRequest.builder().setToken(token).build())
        }
    }

    class Unauthorized : Exception()
    /** Drive took the request for a wrong one (4xx), rather than not being reached. */
    class Refused(code: Int) : Exception("Drive $code")
    class NeedsSignIn : Exception()
    /** Google said no, with a message fit for Settings. */
    class AuthFailed(message: String) : Exception(message)

    /**
     * Runs [block] with a token, silently. A token Drive turns down is
     * cleared and asked for once more; if Google needs the person, the
     * account is marked as needing to sign in again.
     */
    suspend fun <T> withToken(block: suspend (String) -> T): T {
        if (tv.signedIn) {
            repeat(2) { attempt ->
                val token = tv.token() ?: run {
                    setNeedsSignIn(true)
                    throw NeedsSignIn()
                }
                try {
                    return block(token)
                } catch (e: Unauthorized) {
                    tv.invalidate()
                    if (attempt == 1) throw e
                }
            }
        }
        repeat(2) { attempt ->
            when (val auth = authorize(app)) {
                is GoogleAuth.Granted -> try {
                    return block(auth.token)
                } catch (e: Unauthorized) {
                    cachedToken = null
                    runCatching {
                        Identity.getAuthorizationClient(app)
                            .clearToken(ClearTokenRequest.builder().setToken(auth.token).build())
                            .await()
                    }
                    if (attempt == 1) throw e
                }
                is GoogleAuth.NeedsConsent -> {
                    setNeedsSignIn(true)
                    throw NeedsSignIn()
                }
                is GoogleAuth.Failed -> throw AuthFailed(auth.message)
            }
        }
        error("unreachable")
    }

    // --------------------------------------------------------------- signing

    /** After access is granted: who it is, then the first sync. */
    suspend fun onSignedIn(token: String) {
        val user = runCatching {
            JSONObject(call("GET", "$API/about?fields=user(displayName,emailAddress,photoLink)", token).second)
                .optJSONObject("user")
        }.getOrNull()
        prefs.edit()
            .putBoolean(KEY_SIGNED_IN, true)
            .putString(KEY_NAME, user?.optString("displayName").orEmpty())
            .putString(KEY_EMAIL, user?.optString("emailAddress").orEmpty())
            .putString(KEY_PHOTO, user?.optString("photoLink").orEmpty())
            .putBoolean(KEY_NEEDS_SIGN_IN, false)
            .apply()
        _state.value = _state.value.copy(
            signedIn = true,
            name = user?.optString("displayName").orEmpty(),
            email = user?.optString("emailAddress").orEmpty(),
            photoUrl = user?.optString("photoLink").orEmpty(),
            needsSignIn = false,
            error = null
        )
        // In the account's own scope: leaving Settings mustn't cut it short.
        scope.launch {
            sync()
            app.drive.uploadSoon()
        }
    }

    /**
     * Signs out: Google forgets GlassBook's access, and the phone forgets the
     * account. The library stays on the phone, and what's in Drive stays
     * there. Books this phone only had from Drive can't play until you sign
     * in again (their downloaded copies stay).
     */
    suspend fun signOut(context: Context) {
        val email = _state.value.email
        if (tv.signedIn) {
            tv.signOut()
        } else if (email.isNotBlank()) {
            // Each on its own: an account that never gave the old folder
            // mustn't stop the main permission being taken back.
            for (s in listOf(SCOPE, LEGACY_SCOPE)) {
                runCatching {
                    Identity.getAuthorizationClient(context).revokeAccess(
                        RevokeAccessRequest.builder()
                            .setAccount(Account(email, "com.google"))
                            .setScopes(listOf(Scope(s)))
                            .build()
                    ).await()
                }
            }
        }
        cachedToken = null
        prefs.edit().clear().apply()
        app.drive.forget()
        _state.value = AccountState()
    }

    private fun setNeedsSignIn(on: Boolean) {
        prefs.edit().putBoolean(KEY_NEEDS_SIGN_IN, on).apply()
        _state.value = _state.value.copy(needsSignIn = on)
    }

    // ------------------------------------------------------------- journal

    /** A book removed here, so other phones remove it too. */
    private fun recordRemoved(book: Book, at: Long = System.currentTimeMillis()) {
        val list = readRemoved()
        list += SavedBook.of(book).copy(bookmarks = emptyList(), description = null, chapters = emptyList()) to at
        writeRemoved(list)
    }

    /** A bookmark deleted here. */
    private fun recordBookmarkDeleted(id: String) {
        val ids = readIds()
        ids += id
        writeIds(ids)
    }

    private fun readRemoved(): MutableList<Pair<SavedBook, Long>> = runCatching {
        val a = JSONArray(prefs.getString(KEY_REMOVED, "[]") ?: "[]")
        (0 until a.length()).mapNotNullTo(ArrayList()) { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNullTo null
            val book = o.optJSONObject("book")?.let(SavedBook::fromJson) ?: return@mapNotNullTo null
            book to o.optLong("at")
        }
    }.getOrDefault(ArrayList())

    private fun writeRemoved(list: List<Pair<SavedBook, Long>>) {
        prefs.edit().putString(KEY_REMOVED, removedJson(list).toString()).apply()
    }

    private fun removedJson(list: List<Pair<SavedBook, Long>>) = JSONArray().apply {
        // The newest few hundred: a removal older than that has long reached every phone.
        list.sortedByDescending { it.second }.take(400).forEach { (book, at) ->
            put(JSONObject().put("book", book.toJson()).put("at", at))
        }
    }

    private fun readIds(): MutableSet<String> = runCatching {
        val a = JSONArray(prefs.getString(KEY_DELETED_BOOKMARKS, "[]"))
        (0 until a.length()).mapTo(LinkedHashSet()) { a.getString(it) }
    }.getOrDefault(LinkedHashSet())

    private fun writeIds(ids: Set<String>) {
        prefs.edit().putString(KEY_DELETED_BOOKMARKS, JSONArray(ids.toList().takeLast(2000)).toString()).apply()
    }

    // ----------------------------------------------------------------- sync

    /** Syncs now, in the account's scope (Sync now, signing in). */
    fun syncNow() {
        scope.launch { sync() }
    }

    private var lastKeysAsk = 0L

    /**
     * Transcription keys (1.4). [changed]: one was set or removed here, and
     * goes to the account now rather than at the next sync. Otherwise this
     * phone is about to need one and has none: ask the account, at most every
     * 20 seconds, so a key pasted on another phone turns up here.
     */
    fun syncForKeys(changed: Boolean) {
        val s = _state.value
        if (!s.signedIn || s.needsSignIn) return
        val now = System.currentTimeMillis()
        if (!changed && now - maxOf(lastKeysAsk, s.lastSyncAt) < 20_000L) return
        lastKeysAsk = now
        syncNow()
    }

    /** When the app comes to the front or goes to the back: not more than once every two minutes. */
    fun syncSoon() {
        val s = _state.value
        if (!s.signedIn || s.needsSignIn || s.syncing) return
        if (System.currentTimeMillis() - s.lastSyncAt < 2 * 60 * 1000L) return
        syncNow()
    }

    /** One sync: fetch the account's library, merge it here, send the result back. True on success. */
    suspend fun sync(): Boolean {
        if (!_state.value.signedIn) return false
        return syncLock.withLock {
            _state.value = _state.value.copy(syncing = true)
            var found = false
            val result = runCatching {
                withToken { token ->
                    app.library.awaitLoaded()
                    val existing = listRemote(token)
                    val remote = existing.firstOrNull()?.let { download(token, it) }
                        ?: if (!tv.signedIn) legacyLibrary() else null
                    found = remote != null
                    val firstTime = !prefs.getBoolean(KEY_SYNCED_ONCE, false)
                    if (remote != null) merge(token, JSONObject(remote), existing.firstOrNull()?.properties.orEmpty(), firstTime)
                    app.drive.refreshCovers(token)
                    runCatching { app.transcripts.moveOld(token) }
                    // Nothing worth sending from a phone with no library and no
                    // account copy yet.
                    if (remote != null || app.library.books.value.isNotEmpty()) {
                        upload(token, document(), existing)
                    }
                }
            }
            val now = System.currentTimeMillis()
            if (result.isSuccess) {
                prefs.edit().putLong(KEY_LAST_SYNC, now).putBoolean(KEY_SYNCED_ONCE, true).apply()
                _state.value = _state.value.copy(syncing = false, lastSyncAt = now, error = null, needsSignIn = false, nothingThere = !found)
            } else {
                val e = result.exceptionOrNull()
                _state.value = _state.value.copy(
                    syncing = false,
                    error = when (e) {
                        is NeedsSignIn -> null
                        is AuthFailed -> e.message
                        else -> tr("Couldn't sync") + (e?.message?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
                    }
                )
            }
            result.isSuccess
        }
    }

    /** This phone's library as the account document: the backup document, plus removals and deleted bookmarks. */
    private suspend fun document(): String {
        val root = JSONObject(app.backup.build())
        root.put("kind", "library")
        root.put("removed", removedJson(readRemoved()))
        root.put("deletedBookmarks", JSONArray(readIds().toList()))
        // Listening time by day, each device's under its own name (1.5).
        root.put("stats", app.stats.syncedJson())
        // Transcription (1.4): the service chosen, so the account's other
        // devices can transcribe. Not the keys, which aren't for a file that
        // can be opened and shared (see [upload]), nor the transcripts
        // themselves, which go to Drive as files of their own.
        root.put(
            "transcription",
            JSONObject()
                .put("service", app.settings.transcriptService.value?.name ?: JSONObject.NULL)
                .put("at", app.settings.transcriptServiceAt)
        )
        return root.toString()
    }

    private suspend fun merge(token: String, remote: JSONObject, properties: Map<String, String>, firstTime: Boolean) {
        if (firstTime) remote.optJSONObject("settings")?.let { app.backup.applySettings(it) }
        app.wishlist.merge(remote.optJSONObject("wishlist"))
        app.collectionArt.merge(remote.optJSONArray("collectionCovers"))
        // A file a phone on 1.4 wrote last has none, and changes nothing here.
        app.stats.mergeSynced(remote.optJSONObject("stats"))

        // Transcription (1.4): keys and the service, whichever was set last.
        app.secrets.mergeProperties(properties)
        remote.optJSONObject("transcription")?.let { t ->
            // (In the file itself only in 1.4's, which was in the hidden folder.)
            app.secrets.mergeSynced(t.optJSONObject("keys"))
            val at = t.optLong("at")
            val name = t.optString("service").takeIf { !t.isNull("service") && it.isNotBlank() }
            val service = name?.let { runCatching { TranscriptService.valueOf(it) }.getOrNull() }
            // A phone that never chose takes the account's choice however old
            // it is: one with no time ("at" 0) would never win otherwise.
            val neverChose = app.settings.transcriptService.value == null && app.settings.transcriptServiceAt == 0L
            if (at > app.settings.transcriptServiceAt || (neverChose && service != null)) {
                app.settings.setTranscriptService(service, maxOf(at, 1L))
            }
        }
        // Still never chosen, with exactly one service's key here: that one.
        if (app.settings.transcriptService.value == null && app.settings.transcriptServiceAt == 0L) {
            TranscriptService.entries.singleOrNull { app.secrets.has(SecretStore.keyFor(it)) }
                ?.let { app.settings.setTranscriptService(it, 1L) }
        }

        // Removals, both ways: the account's join this phone's.
        val removed = readRemoved()
        remote.optJSONArray("removed")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val book = o.optJSONObject("book")?.let(SavedBook::fromJson) ?: continue
                val at = o.optLong("at")
                if (removed.none { (b, t) -> b.key == book.key && b.driveFolder == book.driveFolder && t == at }) removed += book to at
            }
        }
        writeRemoved(removed)

        val deleted = readIds()
        remote.optJSONArray("deletedBookmarks")?.let { a -> for (i in 0 until a.length()) deleted += a.optString(i) }
        writeIds(deleted)

        val records = withContext(Dispatchers.Default) {
            val a = remote.optJSONArray("books") ?: JSONArray()
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(SavedBook::fromJson) }
        }

        fun removedAfter(record: SavedBook, addedAt: Long): Boolean = removed.any { (gone, at) ->
            at > addedAt && (
                (gone.driveFolder.isNotBlank() && gone.driveFolder == record.driveFolder) ||
                    (gone.key == record.key && gone.title == record.title)
                )
        }

        val library = app.library
        // A book removed elsewhere after it was added here goes here too.
        var books = library.books.value.filterNot { book -> removedAfter(SavedBook.of(book), book.addedAt) }
        val waiting = library.pending().toMutableList()
        val newFromDrive = ArrayList<Book>()
        for (record in records) {
            if (removedAfter(record, record.addedAt)) continue
            val i = books.indexOfFirst { record.matches(it) }
            if (i >= 0) {
                books = books.toMutableList().also { it[i] = record.applyTo(it[i]) }
                continue
            }
            val fromDrive = record.toDriveBook(coverPath = null)
            if (fromDrive != null) {
                books = books + fromDrive
                newFromDrive += fromDrive
            } else {
                waiting.removeAll { it.key == record.key }
                waiting += record
            }
        }
        books = books.map { b ->
            if (b.bookmarks.any { it.id in deleted }) b.copy(bookmarks = b.bookmarks.filterNot { it.id in deleted }) else b
        }
        library.replaceAll(books)
        library.setPending(waiting)
        withContext(Dispatchers.Main) { app.player.goToSaved() }
        app.stats.booksChanged()

        // Covers for books that just arrived from Drive.
        newFromDrive.forEach { book -> app.drive.fetchCover(token, book) }
    }

    // ------------------------------------------------------------------ REST

    /** [properties] are the file's private ones, which only GlassBook sees (see [SecretStore.syncedProperties]). */
    internal data class RemoteFile(val id: String, val modifiedTime: String, val name: String, val properties: Map<String, String> = emptyMap())

    /**
     * The account's library files, newest first (normally one). `drive.file`
     * only ever lists files GlassBook made, on any of the project's clients.
     */
    private suspend fun listRemote(token: String): List<RemoteFile> =
        list(token, "drive", "name = '$FILE_NAME' and trashed = false", 20)

    /** GlassBook's files in one of Drive's two places, newest first. */
    internal suspend fun list(token: String, spaces: String, query: String, size: Int): List<RemoteFile> {
        val q = URLEncoder.encode(query, "UTF-8")
        val fields = URLEncoder.encode("files(id,name,modifiedTime,appProperties)", "UTF-8")
        val (_, body) = call("GET", "$API/files?spaces=$spaces&q=$q&fields=$fields&orderBy=modifiedTime%20desc&pageSize=$size", token)
        val files = JSONObject(body).optJSONArray("files") ?: JSONArray()
        return (0 until files.length()).mapNotNull { i ->
            val f = files.optJSONObject(i) ?: return@mapNotNull null
            val own = f.optJSONObject("appProperties")
            RemoteFile(
                f.optString("id"), f.optString("modifiedTime"), f.optString("name"),
                own?.keys()?.asSequence()?.associateWith { own.optString(it) }.orEmpty()
            )
        }
    }

    /**
     * The library 1.3 and 1.4 kept in the hidden app folder, for an account
     * with none in the GlassBook folder yet. Null when there's none or it
     * can't be read.
     */
    private suspend fun legacyLibrary(): String? = runCatching {
        val token = legacyToken() ?: return@runCatching null
        list(token, "appDataFolder", "name = '$LEGACY_FILE_NAME'", 1).firstOrNull()?.let { download(token, it) }
    }.getOrNull()

    /**
     * Access to the hidden folder, for what 1.3 and 1.4 left there. Never
     * asks: it's only there for someone who gave it to one of those, and
     * someone who didn't has nothing in it. Never on a TV, which can't have it.
     */
    internal suspend fun legacyToken(): String? {
        if (tv.signedIn) return null
        val result = Identity.getAuthorizationClient(app).authorize(legacyRequest).await()
        return result.accessToken?.takeIf { !result.hasResolution() }
    }

    private suspend fun download(token: String, file: RemoteFile): String =
        call("GET", "$API/files/${file.id}?alt=media", token).second

    /** Writes the new document, then removes the old ones, so there's never a moment with none. */
    private suspend fun upload(token: String, json: String, old: List<RemoteFile>) {
        // In the GlassBook folder, where someone may come across it, so it says what it is.
        val metadata = JSONObject().apply {
            put("name", FILE_NAME)
            put("mimeType", "application/json")
            put("parents", JSONArray().put(app.drive.rootFolder(token)))
            put("description", "GlassBook keeps your books, places, bookmarks and collections here so they follow you to your other phones and your TV.")
            put("appProperties", JSONObject(app.secrets.syncedProperties()))
        }
        val content = json.toByteArray()
        val created = try {
            multipart(token, metadata, content, "application/json; charset=UTF-8")
        } catch (e: Refused) {
            // The keys are extra. If they were what Drive didn't like, the library goes without them.
            if (metadata.remove("appProperties") == null) throw e
            multipart(token, metadata, content, "application/json; charset=UTF-8")
        }
        old.filter { it.id != created }.forEach { f -> runCatching { call("DELETE", "$API/files/${f.id}", token) } }
    }

    /** Creates a file in one request (metadata and content together). Returns its id. */
    suspend fun multipart(token: String, metadata: JSONObject, content: ByteArray, contentType: String): String {
        val boundary = "glassbook" + UUID.randomUUID().toString().replace("-", "")
        val body = ByteArrayOutputStream().apply {
            fun line(s: String) = write((s + "\r\n").toByteArray())
            line("--$boundary")
            line("Content-Type: application/json; charset=UTF-8")
            line("")
            line(metadata.toString())
            line("--$boundary")
            line("Content-Type: $contentType")
            line("")
            write(content)
            write("\r\n".toByteArray())
            line("--$boundary--")
        }.toByteArray()
        val (_, created) = call(
            "POST", "$UPLOAD/files?uploadType=multipart&fields=id", token,
            body = body, contentType = "multipart/related; boundary=$boundary"
        )
        return JSONObject(created).optString("id")
    }

    /** One request. Returns the status and the body; throws on anything but 2xx. */
    suspend fun call(
        method: String,
        url: String,
        token: String,
        body: ByteArray? = null,
        contentType: String? = null
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", contentType ?: "application/json")
                setFixedLengthStreamingMode(body.size)
            }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            if (code == 401) throw Unauthorized()
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { String(it.readBytes(), Charsets.UTF_8) }.orEmpty()
            if (code in 400..499) throw Refused(code)
            if (code !in 200..299) error("Drive $code")
            code to text
        } finally {
            conn.disconnect()
        }
    }

    /** A file's bytes. */
    suspend fun fetch(url: String, token: String): ByteArray = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val code = conn.responseCode
            if (code == 401) throw Unauthorized()
            if (code !in 200..299) error("Drive $code")
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.file"
        const val LEGACY_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val API = "https://www.googleapis.com/drive/v3"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        private const val FILE_NAME = "GlassBook library.json"
        private const val LEGACY_FILE_NAME = "glassbook-library.json"
        private const val KEY_SIGNED_IN = "signed_in"
        private const val KEY_NAME = "name"
        private const val KEY_EMAIL = "email"
        private const val KEY_PHOTO = "photo"
        private const val KEY_LAST_SYNC = "last_sync"
        private const val KEY_SYNCED_ONCE = "synced_once"
        private const val KEY_NEEDS_SIGN_IN = "needs_sign_in"
        private const val KEY_REMOVED = "removed"
        private const val KEY_DELETED_BOOKMARKS = "deleted_bookmarks"
        private const val TOKEN_REUSE_MS = 40 * 60 * 1000L
    }
}

/** A Play services Task as a suspend call. */
suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
