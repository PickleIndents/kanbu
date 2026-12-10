package com.ricky.kanbu.data

import android.content.Context
import com.ricky.kanbu.data.local.LibraryEntry
import com.ricky.kanbu.data.local.ShowMark
import com.ricky.kanbu.data.local.ShowMarkDao
import com.ricky.kanbu.data.sync.SyncRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * Move To Top, Not Interested and the Dropped record: stored in Kanbu's database and synced through kanbu-sync,
 * so they follow the user's account to every device (MAL and AniList have nowhere to keep them).
 */
class MarksRepository(
    context: Context,
    private val dao: ShowMarkDao,
    private val sync: SyncRepository,
) {
    private val prefs = context.getSharedPreferences("kanbu_settings", Context.MODE_PRIVATE)

    init {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { runCatching { importOldSettings() } }
    }

    /** Shows moved to the top, MAL ID to when; latest first. */
    val pinned: Flow<Map<Int, Long>> = dao.observe(ShowMark.KIND_PINNED).map { list -> list.associate { it.animeId to it.value } }

    /** Shows marked Not Interested (MAL IDs). */
    val hidden: Flow<Set<Int>> = dao.observe(ShowMark.KIND_HIDDEN).map { list -> list.map { it.animeId }.toSet() }

    /** Kanbu's record of dropped shows, MAL ID to when they were dropped. */
    val dropped: Flow<Map<Int, Long>> = dao.observe(ShowMark.KIND_DROPPED).map { list -> list.associate { it.animeId to it.value } }

    suspend fun moveToTop(animeId: Int, title: String, imageUrl: String?) = set(animeId, ShowMark.KIND_PINNED, title, imageUrl)
    suspend fun removeFromTop(animeId: Int) = clear(animeId, ShowMark.KIND_PINNED)

    /** Returns true when the show is now marked Not Interested. */
    suspend fun toggleHidden(animeId: Int, title: String, imageUrl: String?): Boolean {
        val active = dao.get(animeId, ShowMark.KIND_HIDDEN)?.takeIf { !it.deleted } != null
        if (active) clear(animeId, ShowMark.KIND_HIDDEN) else set(animeId, ShowMark.KIND_HIDDEN, title, imageUrl)
        return !active
    }

    /**
     * Keeps the Dropped record in step with a status change made in Kanbu: dropping records when, anything else clears it.
     * MAL and AniList still get the Dropped status as before.
     */
    suspend fun onStatusChanged(entry: LibraryEntry, oldStatus: String?) {
        val dropped = ListStatus.DROPPED.key
        when {
            entry.status == dropped && oldStatus != dropped -> set(entry.animeId, ShowMark.KIND_DROPPED, entry.title, entry.imageUrl)
            entry.status != dropped && oldStatus == dropped -> clear(entry.animeId, ShowMark.KIND_DROPPED)
        }
    }

    /**
     * After a MAL sync: shows dropped on MAL (or another app) get a record, dated by MAL's own time; shows MAL now has
     * under another status lose theirs. Shows no longer on MAL keep their record.
     */
    suspend fun reconcileDropped(list: List<LibraryEntry>) {
        var changed = false
        for (e in list) {
            val mark = dao.get(e.animeId, ShowMark.KIND_DROPPED)?.takeIf { !it.deleted }
            if (e.status == ListStatus.DROPPED.key && mark == null) {
                dao.upsert(ShowMark(e.animeId, ShowMark.KIND_DROPPED, e.updatedAt, e.title, e.imageUrl, System.currentTimeMillis()))
                changed = true
            } else if (e.status != ListStatus.DROPPED.key && mark != null) {
                dao.softDelete(e.animeId, ShowMark.KIND_DROPPED, System.currentTimeMillis())
                changed = true
            }
        }
        if (changed) sync.requestSync()
    }

    /** One-time move of choices saved before marks lived in the database (the old settings-file lists). */
    suspend fun importOldSettings() {
        if (prefs.getBoolean("marks_imported", false)) return
        val json = Json { ignoreUnknownKeys = true }
        val now = System.currentTimeMillis()
        val pinned = runCatching { json.decodeFromString<Map<Int, Long>>(prefs.getString("pinned_top", null) ?: "{}") }.getOrDefault(emptyMap())
        val hidden = prefs.getStringSet("not_interested", emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }
        val marks = pinned.map { (id, at) -> ShowMark(id, ShowMark.KIND_PINNED, at, "", null, now) } +
            hidden.map { id -> ShowMark(id, ShowMark.KIND_HIDDEN, now, "", null, now) }
        if (marks.isNotEmpty()) dao.upsertAll(marks)
        prefs.edit().putBoolean("marks_imported", true).remove("pinned_top").remove("not_interested").apply()
        if (marks.isNotEmpty()) sync.requestSync()
    }

    private suspend fun set(animeId: Int, kind: String, title: String, imageUrl: String?) {
        val now = System.currentTimeMillis()
        dao.upsert(ShowMark(animeId, kind, now, title, imageUrl?.takeIf { it.startsWith("https://") }, now))
        sync.requestSync()
    }

    private suspend fun clear(animeId: Int, kind: String) {
        dao.softDelete(animeId, kind, System.currentTimeMillis())
        sync.requestSync()
    }
}
