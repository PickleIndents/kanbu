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

/** [dirty] means it still has to be pushed to MyAnimeList. */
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
    /** Added in DB v3; [title] is romaji. */
    val titleEnglish: String? = null,
    val titleNative: String? = null,
)

@Entity(tableName = "pending_deletes")
data class PendingDelete(@PrimaryKey val animeId: Int)

/** [updatedAt]: newest wins; [deleted]: kept until every device has seen it; [pending]: not on the sync server yet. */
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

/** [characterId] is the MAL ID, or [ANILIST_CHARACTER_OFFSET] + the AniList ID. */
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

/**
 * Kanbu's own per-show marks, synced through kanbu-sync (MAL and AniList don't have them):
 * [KIND_PINNED] (Move To Top), [KIND_HIDDEN] (Not Interested) and [KIND_DROPPED] (a record of when a show was dropped,
 * kept alongside MAL's Dropped status). [value] is when it was set (epoch ms). Same sync rules as notes.
 */
@Entity(tableName = "show_marks", primaryKeys = ["animeId", "kind"])
data class ShowMark(
    val animeId: Int,
    val kind: String,
    val value: Long,
    val animeTitle: String,
    val imageUrl: String?,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val pending: Boolean = true,
) {
    companion object {
        const val KIND_PINNED = "pinned"
        const val KIND_HIDDEN = "hidden"
        const val KIND_DROPPED = "dropped"
    }
}

@Dao
interface ShowMarkDao {
    @Query("SELECT * FROM show_marks WHERE kind = :kind AND deleted = 0 ORDER BY value DESC")
    fun observe(kind: String): Flow<List<ShowMark>>

    @Query("SELECT * FROM show_marks WHERE animeId = :animeId AND kind = :kind")
    suspend fun get(animeId: Int, kind: String): ShowMark?

    @Query("SELECT * FROM show_marks WHERE pending = 1")
    suspend fun pending(): List<ShowMark>

    @Upsert
    suspend fun upsert(mark: ShowMark)

    @Upsert
    suspend fun upsertAll(marks: List<ShowMark>)

    @Query("UPDATE show_marks SET deleted = 1, pending = 1, updatedAt = :now WHERE animeId = :animeId AND kind = :kind AND deleted = 0")
    suspend fun softDelete(animeId: Int, kind: String, now: Long)

    @Query("UPDATE show_marks SET pending = 0 WHERE animeId = :animeId AND kind = :kind AND updatedAt = :updatedAt")
    suspend fun markSynced(animeId: Int, kind: String, updatedAt: Long)

    @Query("UPDATE show_marks SET pending = 1")
    suspend fun markAllPending()

    @Query("DELETE FROM show_marks WHERE deleted = 1 AND pending = 0 AND updatedAt < :cutoff")
    suspend fun purgeDeleted(cutoff: Long)
}

/**
 * A downloaded (or downloading) episode. [magnet], [infoHash], [service] and [sourceFileName] find the file again on the
 * debrid service when [url] expires; [connections] is how many parallel parts to use (lowered if the service refuses).
 * [status] is one of [STATUS_QUEUED], [STATUS_RUNNING], [STATUS_PAUSED], [STATUS_FAILED], [STATUS_DONE].
 */
@Entity(tableName = "downloads")
data class DownloadTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val animeId: Int,
    val animeTitle: String,
    val episode: Int,
    val fileName: String,
    val filePath: String,
    val service: String,
    val magnet: String,
    val infoHash: String,
    val sourceFileName: String,
    val fileRef: String,
    val url: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val connections: Int,
    val status: String,
    val error: String?,
    val createdAt: Long,
    val finishedAt: Long?,
) {
    companion object {
        const val STATUS_QUEUED = "queued"
        const val STATUS_RUNNING = "running"
        const val STATUS_PAUSED = "paused"
        const val STATUS_FAILED = "failed"
        const val STATUS_DONE = "done"
    }
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadTask>>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun get(id: Long): DownloadTask?

    @Query("SELECT * FROM downloads WHERE status = 'queued' ORDER BY createdAt")
    suspend fun queued(): List<DownloadTask>

    @Query("SELECT * FROM downloads WHERE animeId = :animeId AND episode = :episode AND status = 'done' LIMIT 1")
    suspend fun doneFor(animeId: Int, episode: Int): DownloadTask?

    @androidx.room.Insert
    suspend fun insert(task: DownloadTask): Long

    @Query("UPDATE downloads SET status = :status, error = :error WHERE id = :id")
    suspend fun setStatus(id: Long, status: String, error: String?)

    @Query("UPDATE downloads SET downloadedBytes = :downloaded, totalBytes = :total WHERE id = :id")
    suspend fun setProgress(id: Long, downloaded: Long, total: Long)

    @Query("UPDATE downloads SET url = :url WHERE id = :id")
    suspend fun setUrl(id: Long, url: String)

    @Query("UPDATE downloads SET connections = :connections WHERE id = :id")
    suspend fun setConnections(id: Long, connections: Int)

    @Query("UPDATE downloads SET status = 'done', error = NULL, downloadedBytes = :total, totalBytes = :total, finishedAt = :at WHERE id = :id")
    suspend fun finish(id: Long, total: Long, at: Long)

    /** After the app was closed mid-download: nothing is running any more, so those wait for Resume. */
    @Query("UPDATE downloads SET status = 'paused' WHERE status IN ('running', 'queued')")
    suspend fun pauseInterrupted()

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long)
}

/** AniList character IDs are stored as this offset + the AniList ID, so they never collide with MAL character IDs. */
const val ANILIST_CHARACTER_OFFSET = 1_000_000_000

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

/** v3 -> v4: Kanbu's own show marks (Move To Top, Not Interested, Dropped), synced through kanbu-sync. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS show_marks (animeId INTEGER NOT NULL, kind TEXT NOT NULL, value INTEGER NOT NULL, " +
                "animeTitle TEXT NOT NULL, imageUrl TEXT, updatedAt INTEGER NOT NULL, deleted INTEGER NOT NULL, pending INTEGER NOT NULL, " +
                "PRIMARY KEY(animeId, kind))"
        )
    }
}

/** v4 -> v5: downloaded episodes. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS downloads (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, animeId INTEGER NOT NULL, " +
                "animeTitle TEXT NOT NULL, episode INTEGER NOT NULL, fileName TEXT NOT NULL, filePath TEXT NOT NULL, " +
                "service TEXT NOT NULL, magnet TEXT NOT NULL, infoHash TEXT NOT NULL, sourceFileName TEXT NOT NULL, " +
                "fileRef TEXT NOT NULL, url TEXT NOT NULL, totalBytes INTEGER NOT NULL, downloadedBytes INTEGER NOT NULL, " +
                "connections INTEGER NOT NULL, status TEXT NOT NULL, error TEXT, createdAt INTEGER NOT NULL, finishedAt INTEGER)"
        )
    }
}

@Database(
    entities = [LibraryEntry::class, PendingDelete::class, EpisodeNote::class, FavoriteCharacter::class, ShowMark::class, DownloadTask::class],
    version = 5,
    exportSchema = false,
)
abstract class KanbuDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun noteDao(): NoteDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun showMarkDao(): ShowMarkDao
    abstract fun downloadDao(): DownloadDao
}
