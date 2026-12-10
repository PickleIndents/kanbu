package com.ricky.kanbu.data.sync

import android.content.Context
import android.os.Build
import com.ricky.kanbu.data.local.EpisodeNote
import com.ricky.kanbu.data.local.FavoriteCharacter
import com.ricky.kanbu.data.local.FavoriteDao
import com.ricky.kanbu.data.local.NoteDao
import com.ricky.kanbu.data.local.ShowMark
import com.ricky.kanbu.data.local.ShowMarkDao
import com.ricky.kanbu.data.mal.MalAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SyncState(
    val enabled: Boolean,
    val running: Boolean = false,
    val lastSyncAt: Long = 0,
    val error: String? = null,
)

/** Notes, favourites and show marks sync with kanbu-sync, signed in via the MAL token; the anime list syncs with MAL directly. */
class SyncRepository(
    context: Context,
    private val api: SyncApi,
    private val auth: MalAuth,
    private val notes: NoteDao,
    private val favorites: FavoriteDao,
    private val marks: ShowMarkDao,
) {
    companion object {
        private const val MAX_PUSH = 500
        private const val DAY = 86_400_000L
        private const val TOMBSTONE_MS = 90 * DAY
        private const val DEBOUNCE_MS = 3_000L
    }

    private val prefs = context.getSharedPreferences("kanbu_sync", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var pendingJob: Job? = null

    private val _state = MutableStateFlow(SyncState(enabled = prefs.getBoolean("enabled", true), lastSyncAt = prefs.getLong("last_sync", 0)))
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private var token: String?
        get() = prefs.getString("token", null)
        set(value) = prefs.edit().putString("token", value).apply()

    private var cursor: Long
        get() = prefs.getLong("cursor", 0)
        set(value) = prefs.edit().putLong("cursor", value).apply()

    private var marksCursor: Long
        get() = prefs.getLong("marks_cursor", 0)
        set(value) = prefs.edit().putLong("marks_cursor", value).apply()

    private var lastSyncAt: Long
        get() = prefs.getLong("last_sync", 0)
        set(value) = prefs.edit().putLong("last_sync", value).apply()

    val canSync: Boolean get() = state.value.enabled && auth.loggedIn.value

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("enabled", enabled).apply()
        _state.update { it.copy(enabled = enabled, error = null) }
        if (enabled) requestSync(immediate = true)
    }

    /** Sync soon; edits call this so a burst of changes goes up in one request. */
    fun requestSync(immediate: Boolean = false) {
        if (!canSync) return
        pendingJob?.cancel()
        pendingJob = scope.launch {
            if (!immediate) delay(DEBOUNCE_MS)
            syncNow()
        }
    }

    suspend fun syncNow(): Result<Unit> {
        if (!canSync) return Result.success(Unit)
        return lock.withLock {
            _state.update { it.copy(running = true, error = null) }
            val result = runCatching { withSession { t -> pushAndPull(t) } }
            _state.update {
                it.copy(running = false, lastSyncAt = lastSyncAt, error = result.exceptionOrNull()?.message)
            }
            result
        }
    }

    /** Call right after a MAL sign-in: start a fresh sync session for that account. */
    suspend fun onMalSignIn(): Result<Unit> {
        lock.withLock { endSession(callServer = true) }
        return syncNow()
    }

    /** Call before MAL sign-out; local notes and favourites stay. */
    suspend fun onMalSignOut() = lock.withLock { endSession(callServer = true) }

    suspend fun export(): Result<String> = runCatching { lock.withLock { withSession { api.export(it) } } }

    suspend fun topFavorites(limit: Int = 25): List<TopCharacter> = lock.withLock { withSession { api.topFavorites(it, limit) } }

    /** Local data stays, marked to re-upload if sync is turned back on. */
    suspend fun deleteCloudData(): Result<Unit> = runCatching {
        lock.withLock {
            withSession { api.deleteAccount(it) }
            endSession(callServer = false)
            notes.markAllPending()
            favorites.markAllPending()
            marks.markAllPending()
            prefs.edit().putBoolean("enabled", false).apply()
            _state.update { it.copy(enabled = false, lastSyncAt = 0, error = null) }
        }
    }

    // Call these with [lock] held.

    private suspend fun pushAndPull(t: String) {
        val now = System.currentTimeMillis()
        // The server forgets deletions after 90 days, so a cursor that old could miss some: start over.
        if (lastSyncAt != 0L && now - lastSyncAt > TOMBSTONE_MS) { cursor = 0; marksCursor = 0 }

        // Push in chunks the server accepts.
        val (summaries, pendingNotes) = notes.pending().partition { it.episode == 0 }
        val pendingFavorites = favorites.pending()
        val items: List<Any> = pendingNotes + pendingFavorites
        // Summary notes (episode 0) go on their own: if the server refuses them they stay on this device and wait,
        // without holding up every other note.
        for (chunk in summaries.chunked(MAX_PUSH)) {
            runCatching { api.push(t, chunk.map { it.toWire() }, emptyList()) }
                .onSuccess { chunk.forEach { notes.markSynced(it.animeId, it.episode, it.updatedAt) } }
        }
        for (chunk in items.chunked(MAX_PUSH)) {
            val chunkNotes = chunk.filterIsInstance<EpisodeNote>()
            val chunkFavorites = chunk.filterIsInstance<FavoriteCharacter>()
            api.push(t, chunkNotes.map { it.toWire() }, chunkFavorites.map { it.toWire() })
            chunkNotes.forEach { notes.markSynced(it.animeId, it.episode, it.updatedAt) }
            chunkFavorites.forEach { favorites.markSynced(it.characterId, it.updatedAt) }
        }

        // Pull: newest edit wins; newer local pending edits survive.
        var since = cursor
        do {
            val page = api.pull(t, since)
            for (n in page.notes) {
                val local = notes.get(n.animeId, n.episode)
                if (n.deleted && local == null) continue
                if (local == null || n.updatedAt > local.updatedAt) {
                    notes.upsert(
                        EpisodeNote(
                            animeId = n.animeId,
                            animeTitle = n.animeTitle,
                            episode = n.episode,
                            text = n.text,
                            createdAt = local?.createdAt ?: n.updatedAt,
                            updatedAt = n.updatedAt,
                            deleted = n.deleted,
                            pending = false,
                        )
                    )
                }
            }
            for (f in page.favorites) {
                val local = favorites.get(f.characterId)
                if (f.deleted && local == null) continue
                if (local == null || f.updatedAt > local.updatedAt) {
                    favorites.upsert(
                        FavoriteCharacter(
                            characterId = f.characterId,
                            animeId = f.animeId,
                            animeTitle = f.animeTitle,
                            name = f.name,
                            imageUrl = f.imageUrl,
                            createdAt = local?.createdAt ?: f.updatedAt,
                            updatedAt = f.updatedAt,
                            deleted = f.deleted,
                            pending = false,
                        )
                    )
                }
            }
            since = page.cursor
            cursor = since
        } while (page.hasMore)

        syncMarks(t)

        // Drop deletions every device has had time to see.
        val cutoff = now - TOMBSTONE_MS
        notes.purgeDeleted(cutoff)
        favorites.purgeDeleted(cutoff)
        marks.purgeDeleted(cutoff)
        lastSyncAt = now
    }

    /**
     * Move To Top, Not Interested and Dropped records: same rules as notes (newest edit wins, pending edits survive).
     * A server that doesn't have marks yet (404) leaves them on this device, still pending, for a later sync.
     */
    private suspend fun syncMarks(t: String) {
        try {
            for (chunk in marks.pending().chunked(MAX_PUSH)) {
                api.pushMarks(t, chunk.map { it.toWire() })
                chunk.forEach { marks.markSynced(it.animeId, it.kind, it.updatedAt) }
            }
            var since = marksCursor
            do {
                val page = api.pullMarks(t, since)
                for (m in page.marks) {
                    val local = marks.get(m.animeId, m.kind)
                    if (m.deleted && local == null) continue
                    if (local == null || m.updatedAt > local.updatedAt) {
                        marks.upsert(
                            ShowMark(
                                animeId = m.animeId, kind = m.kind, value = m.value,
                                animeTitle = m.animeTitle.ifBlank { local?.animeTitle.orEmpty() },
                                imageUrl = m.imageUrl ?: local?.imageUrl,
                                updatedAt = m.updatedAt, deleted = m.deleted, pending = false,
                            )
                        )
                    }
                }
                since = page.cursor
                marksCursor = since
            } while (page.hasMore)
        } catch (e: SyncHttpException) {
            if (e.code != 404) throw e
        }
    }

    /** Signs in (again) with the MAL token when needed. */
    private suspend fun <T> withSession(block: suspend (String) -> T): T {
        val existing = token ?: signIn()
        return try {
            block(existing)
        } catch (e: SyncHttpException) {
            if (e.code != 401) throw e
            // Session gone (expired, signed out elsewhere, account deleted): sign in once more and retry.
            token = null
            block(signIn())
        }
    }

    private suspend fun signIn(): String {
        val malToken = auth.accessToken() ?: throw SyncHttpException(401, "Sign in to MyAnimeList to sync notes and favourites")
        val response = api.signIn(malToken, Build.MODEL ?: "Android")
        token = response.token
        return response.token
    }

    private suspend fun endSession(callServer: Boolean) {
        val t = token
        if (callServer && t != null) runCatching { api.signOut(t) }
        token = null
        cursor = 0
        marksCursor = 0
        lastSyncAt = 0
        _state.update { it.copy(lastSyncAt = 0, error = null) }
    }
}

private fun EpisodeNote.toWire() = SyncNote(animeId, episode, animeTitle, if (deleted) "" else text, updatedAt, deleted)

private fun ShowMark.toWire() = SyncMark(
    animeId, kind, value, animeTitle, imageUrl?.takeIf { it.startsWith("https://") }, updatedAt, deleted,
)

private fun FavoriteCharacter.toWire() = SyncFavorite(
    characterId, animeId, animeTitle, name, imageUrl?.takeIf { it.startsWith("https://") }, updatedAt, deleted,
)
