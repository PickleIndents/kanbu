package com.ricky.kanbu.data

import com.ricky.kanbu.data.jikan.Anime
import com.ricky.kanbu.data.local.LibraryDao
import com.ricky.kanbu.data.local.LibraryEntry
import com.ricky.kanbu.data.local.PendingDelete
import com.ricky.kanbu.data.mal.MalApi
import com.ricky.kanbu.data.mal.MalAuth
import kotlinx.coroutines.flow.Flow

/** In tab order. */
enum class ListStatus(val key: String, val label: String) {
    WATCHING("watching", "Watching"),
    COMPLETED("completed", "Completed"),
    ON_HOLD("on_hold", "On hold"),
    DROPPED("dropped", "Dropped"),
    PLANNED("plan_to_watch", "Planned");

    companion object {
        fun of(key: String): ListStatus = entries.firstOrNull { it.key == key } ?: PLANNED
    }
}

/** Local first: changes land in Room, then go to MAL; failed pushes stay dirty until the next sync. */
class LibraryRepository(
    private val dao: LibraryDao,
    private val mal: MalApi,
    private val auth: MalAuth,
    /** Called when a change couldn't reach MAL yet, so it can be retried in the background. */
    private val onUnsentChange: () -> Unit = {},
    /** Called after any change to the list, from Kanbu or a MAL sync (the AniList sync listens). */
    private val onChanged: () -> Unit = {},
    /** Kanbu's own Dropped record (kept on kanbu-sync next to MAL's Dropped status). */
    private val marks: MarksRepository? = null,
) {
    fun byStatus(status: ListStatus): Flow<List<LibraryEntry>> = dao.byStatus(status.key)
    fun observeAll(): Flow<List<LibraryEntry>> = dao.observeAll()
    fun observe(animeId: Int): Flow<LibraryEntry?> = dao.observe(animeId)
    suspend fun all(): List<LibraryEntry> = dao.all()

    suspend fun add(anime: Anime, status: ListStatus) = save(newEntry(anime, status, dao.get(anime.malId)))

    /** The entry [add] would save; nothing is stored. */
    fun newEntry(anime: Anime, status: ListStatus, existing: LibraryEntry? = null): LibraryEntry {
        val watched = when {
            status == ListStatus.COMPLETED -> anime.episodes ?: existing?.watched ?: 0
            else -> existing?.watched ?: 0
        }
        return LibraryEntry(
            animeId = anime.malId,
            title = anime.title,
            titleEnglish = anime.titleEnglish ?: existing?.titleEnglish,
            titleNative = anime.titleNative ?: existing?.titleNative,
            imageUrl = anime.imageUrl,
            type = anime.type,
            totalEpisodes = anime.episodes,
            status = status.key,
            watched = watched,
            score = existing?.score ?: 0,
            airing = anime.airing,
            updatedAt = System.currentTimeMillis(),
        )
    }

    suspend fun setStatus(entry: LibraryEntry, status: ListStatus) = save(withStatus(entry, status))

    /** [entry] with [status], as [setStatus] would save it; nothing is stored. */
    fun withStatus(entry: LibraryEntry, status: ListStatus): LibraryEntry {
        val watched = if (status == ListStatus.COMPLETED) entry.totalEpisodes ?: entry.watched else entry.watched
        return entry.copy(status = status.key, watched = watched)
    }

    suspend fun setProgress(entry: LibraryEntry, watched: Int) = save(withProgress(entry, watched))

    /** [entry] with [watched] episodes, as [setProgress] would save it; nothing is stored. */
    fun withProgress(entry: LibraryEntry, watched: Int): LibraryEntry {
        val total = entry.totalEpisodes
        val clamped = if (total != null && total > 0) watched.coerceIn(0, total) else watched.coerceAtLeast(0)
        // Finishing the last episode moves the show to Completed, like MAL does.
        val status = if (total != null && total > 0 && clamped == total) ListStatus.COMPLETED.key
        else if (entry.status == ListStatus.PLANNED.key && clamped > 0) ListStatus.WATCHING.key
        else entry.status
        return entry.copy(watched = clamped, status = status)
    }

    /** Saves the status, episode count and score from [edit] onto [saved] (or adds [edit] when the show isn't on the list). */
    suspend fun applyEdit(saved: LibraryEntry?, edit: LibraryEntry) =
        save(saved?.copy(status = edit.status, watched = edit.watched, score = edit.score) ?: edit)

    suspend fun fixEpisodes(entry: LibraryEntry, total: Int?) {
        val t = total?.takeIf { it > 0 } ?: entry.totalEpisodes
        save(entry.copy(totalEpisodes = t, watched = if (t != null && t > 0) entry.watched.coerceAtMost(t) else entry.watched))
    }

    suspend fun setScore(entry: LibraryEntry, score: Int) = save(withScore(entry, score))

    fun withScore(entry: LibraryEntry, score: Int): LibraryEntry = entry.copy(score = score.coerceIn(0, 10))

    suspend fun remove(animeId: Int) {
        dao.delete(animeId)
        dao.addPendingDelete(PendingDelete(animeId))
        onChanged()
        if (auth.loggedIn.value) {
            runCatching { mal.delete(animeId) }
                .onSuccess { dao.clearPendingDelete(animeId) }
                .onFailure { onUnsentChange() }
        }
    }

    private suspend fun save(entry: LibraryEntry) {
        val old = dao.get(entry.animeId)
        val updatedAt = if (old != null && onlyRescored(old, entry)) old.updatedAt else System.currentTimeMillis()
        val dirty = entry.copy(updatedAt = updatedAt, dirty = true)
        dao.upsert(dirty)
        marks?.onStatusChanged(dirty, old?.status)
        onChanged()
        if (auth.loggedIn.value) {
            runCatching { mal.updateStatus(dirty.animeId, dirty.status, dirty.watched, dirty.score) }
                .onSuccess { dao.upsert(dirty.copy(dirty = false)) }
                .onFailure { onUnsentChange() }
        }
    }

    /** Push before pull. Returns how many shows are on the list. */
    suspend fun sync(): Result<Int> = runCatching {
        check(auth.loggedIn.value) { "Sign in to MyAnimeList first" }

        for (pending in dao.pendingDeletes()) {
            mal.delete(pending.animeId)
            dao.clearPendingDelete(pending.animeId)
        }
        for (entry in dao.dirty()) {
            mal.updateStatus(entry.animeId, entry.status, entry.watched, entry.score)
            dao.upsert(entry.copy(dirty = false))
        }

        val remote = mal.myList()
        val local = dao.all().associateBy { it.animeId }
        val now = System.currentTimeMillis()
        val merged = remote.map { item ->
            val old = local[item.node.id]
            LibraryEntry(
                animeId = item.node.id,
                title = item.node.title,
                titleEnglish = item.node.alternativeTitles?.en?.takeIf { it.isNotBlank() } ?: old?.titleEnglish,
                titleNative = item.node.alternativeTitles?.ja?.takeIf { it.isNotBlank() } ?: old?.titleNative,
                imageUrl = item.node.mainPicture?.large ?: item.node.mainPicture?.medium ?: old?.imageUrl,
                type = item.node.mediaType?.uppercase() ?: old?.type,
                totalEpisodes = item.node.numEpisodes.takeIf { it > 0 } ?: old?.totalEpisodes,
                status = item.listStatus.status,
                watched = item.listStatus.watched,
                score = item.listStatus.score,
                airing = item.node.status == "currently_airing",
                // MAL's own time, so changes made on the website or in other apps show when they happened.
                updatedAt = item.listStatus.updatedAtMillis ?: old?.updatedAt ?: now,
                dirty = false,
            ).let { if (old != null && onlyRescored(old, it)) it.copy(updatedAt = old.updatedAt) else it }
        }
        // Everything local was pushed above, so anything MAL no longer has was removed on MAL's side.
        val removedRemotely = local.keys - merged.map { it.animeId }.toSet()
        if (removedRemotely.isNotEmpty()) dao.deleteAll(removedRemotely.toList())
        dao.upsertAll(merged)
        marks?.reconcileDropped(merged)
        onChanged()
        merged.size
    }

    /** Rating a show you already finished isn't new activity, so it keeps its last-updated time. */
    private fun onlyRescored(old: LibraryEntry, new: LibraryEntry): Boolean =
        old.status == ListStatus.COMPLETED.key && new.status == old.status && new.watched == old.watched
}
