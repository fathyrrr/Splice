package com.splice.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface QueueDao {
    @Query(
        """
        SELECT * FROM queue_items
        WHERE status IN ('WAITING_OFFLINE', 'QUEUED', 'RESOLVING', 'DOWNLOADING', 'PROCESSING', 'EXPORTING', 'PAUSED', 'FAILED')
        ORDER BY
            CASE status
                WHEN 'PROCESSING' THEN 0
                WHEN 'DOWNLOADING' THEN 1
                WHEN 'EXPORTING' THEN 2
                WHEN 'RESOLVING' THEN 3
                WHEN 'QUEUED' THEN 4
                WHEN 'WAITING_OFFLINE' THEN 5
                WHEN 'PAUSED' THEN 6
                WHEN 'FAILED' THEN 7
                ELSE 8
            END,
            createdAtMs DESC
        """
    )
    fun observeActiveQueue(): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items WHERE status = 'WAITING_OFFLINE' ORDER BY createdAtMs ASC")
    suspend fun getWaitingOfflineItems(): List<QueueItemEntity>

    @Query("SELECT * FROM queue_items WHERE status = 'FAILED' ORDER BY updatedAtMs DESC")
    fun observeFailedQueueItems(): Flow<List<QueueItemEntity>>

    @Query("SELECT * FROM queue_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): QueueItemEntity?

    @Query(
        """
        SELECT * FROM queue_items
        WHERE normalizedUrl = :normalizedUrl
          AND format = :format
          AND status IN ('WAITING_OFFLINE', 'QUEUED', 'RESOLVING', 'DOWNLOADING', 'PROCESSING', 'EXPORTING', 'PAUSED', 'FAILED')
        LIMIT 1
        """
    )
    suspend fun findActiveDuplicate(normalizedUrl: String, format: MediaFormat): QueueItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: QueueItemEntity): Long

    @Update
    suspend fun update(item: QueueItemEntity)

    @Query(
        """
        UPDATE queue_items
        SET status = :status,
            progressPercent = :progressPercent,
            downloadedBytes = :downloadedBytes,
            totalBytes = :totalBytes,
            updatedAtMs = :updatedAtMs
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: Long,
        status: JobStatus,
        progressPercent: Int,
        downloadedBytes: Long,
        totalBytes: Long,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query(
        """
        UPDATE queue_items
        SET status = :status,
            resolvedTitle = COALESCE(:title, resolvedTitle),
            failureReason = :reason,
            errorDetail = :errorDetail,
            updatedAtMs = :updatedAtMs
        WHERE id = :id
        """
    )
    suspend fun updateStatus(
        id: Long,
        status: JobStatus,
        reason: FailureReason = FailureReason.NONE,
        errorDetail: String? = null,
        title: String? = null,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query("UPDATE queue_items SET attemptCount = attemptCount + 1, updatedAtMs = :now WHERE id = :id")
    suspend fun incrementAttempt(id: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM queue_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM queue_items WHERE status IN ('COMPLETED', 'CANCELLED')")
    suspend fun pruneFinished()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_items ORDER BY finishedAtMs DESC LIMIT 100")
    fun observeRecent(): Flow<List<HistoryItemEntity>>

    @Query("SELECT * FROM history_items WHERE succeeded = 0 ORDER BY finishedAtMs DESC LIMIT 50")
    fun observeErrors(): Flow<List<HistoryItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: HistoryItemEntity): Long

    @Query("DELETE FROM history_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM history_items WHERE normalizedUrl = :normalizedUrl AND format = :format AND succeeded = 0")
    suspend fun deleteFailedForUrl(normalizedUrl: String, format: MediaFormat)

    @Query("DELETE FROM history_items WHERE succeeded = 0")
    suspend fun clearErrors()

    @Query("DELETE FROM history_items")
    suspend fun clearAll()
}
