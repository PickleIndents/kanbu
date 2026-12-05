package com.ricky.kanbu.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    /** Other title versions (v3). [title] is romaji. */
    val titleEnglish: String? = null,
    val titleNative: String? = null,
)

/** A show removed locally that MyAnimeList hasn't been told about yet. */
@Entity(tableName = "pending_deletes")
data class PendingDelete(@PrimaryKey val animeId: Int)

/**
 * Kanon feature: a note on one episode. Same shape as Kanon's UserEpisodeNotes table, plus sync fields:
 * [updatedAt] decides conflicts (newest wins), [deleted] keeps a deletion until every device has seen it,
 * [pending] means the change hasn't reached the sync server yet.
 */
@Entity(tableName = "notes", primaryKeys = ["animeId", "episode"])
data class EpisodeNote(
    val animeId: Int,
    val animeTitle: String,
    val episode: Int,
    val text: String,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = createdAt,
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
    @ColumnInfo(defaultValue = "1") val pending: Boolean = true,
)

/**
 * Kanon feature: a favourite character ("waifu"). Same shape as Kanon's UserWaifus table, plus sync fields.
 * [characterId] is the MAL character ID, or [ANILIST_CHARACTER_OFFSET] + the AniList ID for AniList characters.
 */
@Entity(tableName = "favorites")
data class FavoriteCharacter(
    @PrimaryKey val characterId: Int,
    val animeId: Int,
    val animeTitle: String,
    val name: String,
    val imageUrl: String?,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = createdAt,
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
    @ColumnInfo(defaultValue = "1") val pending: Boolean = true,
)

/** AniList character IDs are stored as this offset + the AniList ID, so they never collide with MAL character IDs. */
const val ANILIST_CHARACTER_OFFSET = 1_000_000_000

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
    @Query("SELECT * FROM notes WHERE animeId = :animeId AND deleted = 0 ORDER BY episode")
    fun forAnime(animeId: Int): Flow<List<EpisodeNote>>

    @Query("SELECT * FROM notes WHERE deleted = 0 ORDER BY updatedAt DESC")
    fun all(): Flow<List<EpisodeNote>>

    @Query("SELECT * FROM notes WHERE animeId = :animeId AND episode = :episode")
    suspend fun get(animeId: Int, episode: Int): EpisodeNote?

    @Query("SELECT * FROM notes WHERE pending = 1")
    suspend fun pending(): List<EpisodeNote>

    @Upsert
    suspend fun upsert(note: EpisodeNote)

    @Query("UPDATE notes SET deleted = 1, text = '', pending = 1, updatedAt = :now WHERE animeId = :animeId AND episode = :episode")
    suspend fun softDelete(animeId: Int, episode: Int, now: Long)

    /** Clears [EpisodeNote.pending] only if the row wasn't edited again while it was uploading. */
    @Query("UPDATE notes SET pending = 0 WHERE animeId = :animeId AND episode = :episode AND updatedAt = :updatedAt")
    suspend fun markSynced(animeId: Int, episode: Int, updatedAt: Long)

    @Query("UPDATE notes SET pending = 1")
    suspend fun markAllPending()

    @Query("DELETE FROM notes WHERE deleted = 1 AND pending = 0 AND updatedAt < :cutoff")
    suspend fun purgeDeleted(cutoff: Long)
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites WHERE deleted = 0 ORDER BY updatedAt DESC")
    fun all(): Flow<List<FavoriteCharacter>>

    @Query("SELECT characterId FROM favorites WHERE deleted = 0")
    fun ids(): Flow<List<Int>>

    @Query("SELECT * FROM favorites WHERE characterId = :id")
    suspend fun get(id: Int): FavoriteCharacter?

    @Query("SELECT * FROM favorites WHERE pending = 1")
    suspend fun pending(): List<FavoriteCharacter>

    @Upsert
    suspend fun upsert(favorite: FavoriteCharacter)

    @Query("UPDATE favorites SET deleted = 1, pending = 1, updatedAt = :now WHERE characterId = :id")
    suspend fun softDelete(id: Int, now: Long)

    @Query("UPDATE favorites SET pending = 0 WHERE characterId = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(id: Int, updatedAt: Long)

    @Query("UPDATE favorites SET pending = 1")
    suspend fun markAllPending()

    @Query("DELETE FROM favorites WHERE deleted = 1 AND pending = 0 AND updatedAt < :cutoff")
    suspend fun purgeDeleted(cutoff: Long)
}

/** v1 -> v2: sync fields on notes and favourites, and AniList character IDs moved from negative to the offset range. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        for (table in listOf("notes", "favorites")) {
            db.execSQL("ALTER TABLE $table ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $table ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $table ADD COLUMN pending INTEGER NOT NULL DEFAULT 1")
            db.execSQL("UPDATE $table SET updatedAt = createdAt")
        }
        db.execSQL("UPDATE favorites SET characterId = $ANILIST_CHARACTER_OFFSET - characterId WHERE characterId < 0")
    }
}

/** v2 -> v3: English and Japanese titles for shows on your list. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE library ADD COLUMN titleEnglish TEXT")
        db.execSQL("ALTER TABLE library ADD COLUMN titleNative TEXT")
    }
}

@Database(
    entities = [LibraryEntry::class, PendingDelete::class, EpisodeNote::class, FavoriteCharacter::class],
    version = 3,
    exportSchema = false,
)
abstract class KanbuDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun noteDao(): NoteDao
    abstract fun favoriteDao(): FavoriteDao
}
