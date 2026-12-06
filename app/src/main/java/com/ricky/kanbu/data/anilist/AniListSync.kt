package com.ricky.kanbu.data.anilist

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ricky.kanbu.appContainer
import com.ricky.kanbu.data.ListStatus
import com.ricky.kanbu.data.LibraryRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** What the Settings page shows about the AniList sync. */
data class AniListSyncState(
    val running: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val lastRun: Long = 0,
    val lastChanged: Int = 0,
    val error: String? = null,
    /** Titles of shows on the MAL list that AniList has no match for. */
    val unmatched: List<String> = emptyList(),
)

/**
 * One-way sync from the MyAnimeList list (as Kanbu holds it) to AniList. Each run reads the AniList list
 * and writes only what differs, slowly enough for AniList's rate limit. MAL stays the master: a change made
 * only on AniList is put back to MAL's version on the next run.
 */
class AniListSync(
    context: Context,
    private val api: AniListApi,
    private val auth: AniListAuth,
    private val library: LibraryRepository,
    private val json: Json,
) {
    private val prefs = context.getSharedPreferences("anilist_sync", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val again = AtomicBoolean(false)

    private val _state = MutableStateFlow(AniListSyncState(lastRun = prefs.getLong("last_run", 0), lastChanged = prefs.getInt("last_changed", 0)))
    val state: StateFlow<AniListSyncState> = _state.asStateFlow()

    /** Remove shows from AniList when they're no longer on MAL. Off unless chosen. */
    var removeMissing: Boolean
        get() = prefs.getBoolean("remove_missing", false)
        set(value) = prefs.edit().putBoolean("remove_missing", value).apply()

    /** Runs a sync, and another straight after if something changed while it ran. Returns how many shows were changed. */
    suspend fun sync(): Result<Int> {
        again.set(true)
        if (lock.isLocked) return Result.success(0) // the running sync picks this up when it finishes
        return lock.withLock {
            var changed = 0
            var result: Result<Int> = Result.success(0)
            while (again.getAndSet(false)) {
                result = runCatching { runOnce() }
                changed += result.getOrNull() ?: break
            }
            result.map { changed }
        }
    }

    private suspend fun runOnce(): Int {
        val token = auth.token ?: throw AniListException("Connect AniList again")
        val userId = auth.userId.takeIf { it > 0 } ?: api.viewer(token).also { auth.saveUser(it) }.id
        _state.value = _state.value.copy(running = true, done = 0, total = 0, error = null)
        try {
            val mal = library.all()

            // MAL ID → AniList ID, remembered so later runs only look up new shows.
            val ids = loadIds().toMutableMap()
            val unknown = mal.map { it.animeId }.filter { it !in ids }
            if (unknown.isNotEmpty()) {
                ids += api.idsForMal(unknown)
                saveIds(ids)
            }
            val unmatched = mal.filter { it.animeId !in ids }.map { it.titleEnglish ?: it.title }

            val remote = api.userList(token, userId).associateBy { it.mediaId }
            val writes = mal.mapNotNull { e ->
                val mediaId = ids[e.animeId] ?: return@mapNotNull null
                val status = aniListStatus(e.status)
                // MAL's 0 means "no score": leave whatever AniList has rather than wiping it.
                val score100 = e.score.takeIf { it > 0 }?.times(10)
                val r = remote[mediaId]
                val same = r != null && sameStatus(r.status, status) && r.progress == e.watched &&
                    (score100 == null || r.score.toInt() == score100)
                if (same) null else Write(mediaId, status, e.watched, score100)
            }
            val malAniListIds = mal.mapNotNull { ids[it.animeId] }.toSet()
            val deletes = if (removeMissing) remote.values.filter { it.mediaId !in malAniListIds }.map { it.id } else emptyList()

            val total = writes.size + deletes.size
            _state.value = _state.value.copy(total = total, unmatched = unmatched)
            var done = 0
            for (w in writes) {
                api.saveListEntry(token, w.mediaId, w.status, w.progress, w.score100)
                _state.value = _state.value.copy(done = ++done)
                if (done < total) delay(WRITE_GAP_MS)
            }
            for (id in deletes) {
                api.deleteListEntry(token, id)
                _state.value = _state.value.copy(done = ++done)
                if (done < total) delay(WRITE_GAP_MS)
            }
            val now = System.currentTimeMillis()
            prefs.edit().putLong("last_run", now).putInt("last_changed", total).apply()
            _state.value = _state.value.copy(running = false, lastRun = now, lastChanged = total)
            return total
        } catch (e: Throwable) {
            _state.value = _state.value.copy(running = false, error = e.message ?: "AniList sync failed")
            throw e
        }
    }

    fun disconnect() {
        prefs.edit().remove("last_run").remove("last_changed").apply()
        _state.value = AniListSyncState()
        auth.logout()
    }

    private data class Write(val mediaId: Int, val status: String, val progress: Int, val score100: Int?)

    private val idsSerializer = MapSerializer(Int.serializer(), Int.serializer())
    private fun loadIds(): Map<Int, Int> = prefs.getString("ids", null)?.let { runCatching { json.decodeFromString(idsSerializer, it) }.getOrNull() } ?: emptyMap()
    private fun saveIds(ids: Map<Int, Int>) = prefs.edit().putString("ids", json.encodeToString(idsSerializer, ids)).apply()

    companion object {
        /** AniList currently allows about 30 requests a minute. */
        private const val WRITE_GAP_MS = 2_100L
        private const val WORK = "kanbu-anilist-sync"

        fun aniListStatus(malStatus: String): String = when (ListStatus.of(malStatus)) {
            ListStatus.WATCHING -> "CURRENT"
            ListStatus.COMPLETED -> "COMPLETED"
            ListStatus.ON_HOLD -> "PAUSED"
            ListStatus.DROPPED -> "DROPPED"
            ListStatus.PLANNED -> "PLANNING"
        }

        /** Rewatching on AniList counts as Watching. */
        private fun sameStatus(remote: String?, wanted: String) = remote == wanted || (remote == "REPEATING" && wanted == "CURRENT")

        /** Syncs in the background soon, once online; repeated calls just keep one run queued. */
        fun schedule(context: Context, delaySeconds: Long = 20) {
            val request = OneTimeWorkRequestBuilder<AniListSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, request)
        }
    }
}

class AniListSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext.appContainer()
        if (!app.aniListAuth.loggedIn.value) return Result.success()
        val result = app.aniListSync.sync()
        val e = result.exceptionOrNull() ?: return Result.success()
        val retryable = (e as? AniListException)?.unreachable == true || e is java.io.IOException
        return if (retryable && runAttemptCount < 5) Result.retry() else Result.success()
    }
}
