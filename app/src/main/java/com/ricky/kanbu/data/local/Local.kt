package com.ricky.kanbu.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

// ---- Entities ----

/** One show on the user's list. Works offline; [dirty] means it still has to be pushed to MyAnimeList. */
@Entity(tableName = "library")
data class LibraryEntry(
    @PrimaryKey val animeId: Int,
    val title: String,
    val imageUrl: String?,
    val type: String?,
    val totalEpisodes: Int?,
    val status: String,
    val watched: Int,
    val score: Int,
    val airing: Boolean,
    val updatedAt: Long,
    val dirty: Boolean = false,
)

/** A show removed locally that MyAnimeList hasn't been told about yet. */
@Entity(tableName = "pending_deletes")
data class PendingDelete(@PrimaryKey val animeId: Int)

/** Kanon feature: a note on one episode. Same shape as Kanon's UserEpisodeNotes table. */
@Entity(tableName = "notes", primaryKeys = ["animeId", "episode"])
data class EpisodeNote(
    val animeId: Int,
    val animeTitle: String,
    val episode: Int,
    val text: String,
    val createdAt: Long,
)

/** Kanon feature: a favourite character ("waifu"). Same shape as Kanon's UserWaifus table. */
@Entity(tableName = "favorites")
data class FavoriteCharacter(
    @PrimaryKey val characterId: Int,
    val animeId: Int,
    val animeTitle: String,
    val name: String,
    val imageUrl: String?,
    val createdAt: Long,
)

// ---- DAOs ----

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library WHERE status = :status ORDER BY updatedAt DESC")
    fun byStatus(status: String): Flow<List<LibraryEntry>>

    @Query("SELECT * FROM library")
    fun observeAll(): Flow<List<LibraryEntry>>

    @Query("SELECT * FROM library WHERE animeId = :id")
    fun observe(id: Int): Flow<LibraryEntry?>

    @Query("SELECT * FROM library WHERE animeId = :id")
    suspend fun get(id: Int): LibraryEntry?

    @Query("SELECT * FROM library")
    suspend fun all(): List<LibraryEntry>

    @Query("SELECT * FROM library WHERE dirty = 1")
    suspend fun dirty(): List<LibraryEntry>

    @Upsert
    suspend fun upsert(entry: LibraryEntry)

    @Upsert
    suspend fun upsertAll(entries: List<LibraryEntry>)

    @Query("DELETE FROM library WHERE animeId = :id")
    suspend fun delete(id: Int)

    @Query("DELETE FROM library WHERE animeId IN (:ids)")
    suspend fun deleteAll(ids: List<Int>)

    @Upsert
    suspend fun addPendingDelete(item: PendingDelete)

    @Query("SELECT * FROM pending_deletes")
    suspend fun pendingDeletes(): List<PendingDelete>

    @Query("DELETE FROM pending_deletes WHERE animeId = :id")
    suspend fun clearPendingDelete(id: Int)
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE animeId = :animeId ORDER BY episode")
    fun forAnime(animeId: Int): Flow<List<EpisodeNote>>

    @Query("SELECT * FROM notes ORDER BY createdAt DESC")
    fun all(): Flow<List<EpisodeNote>>

    @Upsert
    suspend fun upsert(note: EpisodeNote)

    @Query("DELETE FROM notes WHERE animeId = :animeId AND episode = :episode")
    suspend fun delete(animeId: Int, episode: Int)
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY createdAt DESC")
    fun all(): Flow<List<FavoriteCharacter>>

    @Query("SELECT characterId FROM favorites")
    fun ids(): Flow<List<Int>>

    @Upsert
    suspend fun upsert(favorite: FavoriteCharacter)

    @Query("DELETE FROM favorites WHERE characterId = :id")
    suspend fun delete(id: Int)
}

@Database(
    entities = [LibraryEntry::class, PendingDelete::class, EpisodeNote::class, FavoriteCharacter::class],
    version = 1,
    exportSchema = false,
)
abstract class KanbuDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun noteDao(): NoteDao
    abstract fun favoriteDao(): FavoriteDao
}
