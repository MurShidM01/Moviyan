package com.aliedu.app.moviyan.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observe(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    suspend fun all(): List<FavoriteEntity>

    @Query("SELECT COUNT(*) FROM favorites")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM favorites WHERE `key` = :key")
    suspend fun contains(key: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE `key` = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM favorites")
    suspend fun clear()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY updatedAt DESC")
    fun observe(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY updatedAt DESC")
    suspend fun all(): List<HistoryEntity>

    @Query("SELECT COUNT(*) FROM history")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: HistoryEntity)

    @Query("DELETE FROM history WHERE `key` = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM history")
    suspend fun clear()

    /** Keeps the table tidy: newest 80 entries only. */
    @Query("DELETE FROM history WHERE `key` NOT IN (SELECT `key` FROM history ORDER BY updatedAt DESC LIMIT 80)")
    suspend fun trim()
}

@Dao
interface ResumeDao {
    @Query("SELECT * FROM resume")
    fun observe(): Flow<List<ResumeEntity>>

    @Query("SELECT * FROM resume WHERE `key` = :key LIMIT 1")
    suspend fun get(key: String): ResumeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ResumeEntity)

    @Query("DELETE FROM resume")
    suspend fun clear()
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observe(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    suspend fun all(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun get(id: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query("UPDATE downloads SET status = :status, error = :error, updatedAt = :now WHERE id = :id")
    suspend fun setStatus(id: String, status: String, error: String?, now: Long = System.currentTimeMillis())

    /**
     * Pause without racing a finish: a download that completed while the tap
     * was travelling must stay COMPLETED, or resuming it would fetch the file
     * a second time.
     */
    @Query("UPDATE downloads SET status = 'PAUSED', error = NULL, updatedAt = :now WHERE id = :id AND status != 'COMPLETED'")
    suspend fun pause(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET totalBytes = :total, updatedAt = :now WHERE id = :id")
    suspend fun setTotal(id: String, total: Long, now: Long = System.currentTimeMillis())

    /** Replaces a signed URL (and its headers) after the old one expired. */
    @Query("UPDATE downloads SET url = :url, headersJson = :headersJson, updatedAt = :now WHERE id = :id")
    suspend fun setSource(id: String, url: String, headersJson: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET downloadedBytes = :bytes, updatedAt = :now WHERE id = :id")
    suspend fun setProgress(id: String, bytes: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = 'COMPLETED', filePath = :path, downloadedBytes = :bytes, totalBytes = :bytes, error = NULL, updatedAt = :now WHERE id = :id")
    suspend fun complete(id: String, path: String, bytes: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT COALESCE(SUM(downloadedBytes), 0) FROM downloads WHERE status = 'COMPLETED'")
    fun observeUsedBytes(): Flow<Long>

    /** Anything left mid-flight when the process died is resumable, not failed. */
    @Query("UPDATE downloads SET status = 'PAUSED' WHERE status IN ('DOWNLOADING', 'QUEUED')")
    suspend fun markInterrupted()

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED'")
    suspend fun completed(): List<DownloadEntity>
}
