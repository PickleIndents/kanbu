package com.ricky.kanbu.data

import com.ricky.kanbu.data.local.EpisodeNote
import com.ricky.kanbu.data.local.FavoriteCharacter
import com.ricky.kanbu.data.local.FavoriteDao
import com.ricky.kanbu.data.local.NoteDao
import com.ricky.kanbu.data.sync.SyncRepository
import kotlinx.coroutines.flow.Flow

/**
 * The Kanon features: episode notes and favourite characters. Every change is stamped, marked
 * pending and followed by a (debounced) sync, so other devices pick it up.
 */
class KanonRepository(
    private val notes: NoteDao,
    private val favorites: FavoriteDao,
    private val sync: SyncRepository,
    /** Called after every change, so it still goes out if the app is closed before the in-app sync runs. */
    private val onChange: () -> Unit = {},
) {
    fun notesFor(animeId: Int): Flow<List<EpisodeNote>> = notes.forAnime(animeId)
    fun allNotes(): Flow<List<EpisodeNote>> = notes.all()
    fun allFavorites(): Flow<List<FavoriteCharacter>> = favorites.all()
    fun favoriteIds(): Flow<List<Int>> = favorites.ids()

    /** Saves a note; if the episode number changed, the note under the old number is removed. */
    suspend fun saveNote(animeId: Int, animeTitle: String, episode: Int, text: String, previousEpisode: Int? = null) {
        val now = System.currentTimeMillis()
        if (previousEpisode != null && previousEpisode != episode) notes.softDelete(animeId, previousEpisode, now)
        val existing = notes.get(animeId, episode)
        notes.upsert(
            EpisodeNote(
                animeId = animeId,
                animeTitle = animeTitle,
                episode = episode,
                text = text.take(512),
                createdAt = existing?.takeIf { !it.deleted }?.createdAt ?: now,
                updatedAt = now,
                deleted = false,
                pending = true,
            )
        )
        sync.requestSync()
        onChange()
    }

    suspend fun deleteNote(animeId: Int, episode: Int) {
        notes.softDelete(animeId, episode, System.currentTimeMillis())
        sync.requestSync()
        onChange()
    }

    suspend fun addFavorite(characterId: Int, animeId: Int, animeTitle: String, name: String, imageUrl: String?) {
        val now = System.currentTimeMillis()
        favorites.upsert(FavoriteCharacter(characterId, animeId, animeTitle, name, imageUrl, createdAt = now, updatedAt = now))
        sync.requestSync()
        onChange()
    }

    suspend fun removeFavorite(characterId: Int) {
        favorites.softDelete(characterId, System.currentTimeMillis())
        sync.requestSync()
        onChange()
    }
}
