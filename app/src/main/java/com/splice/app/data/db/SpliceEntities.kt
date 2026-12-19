package com.splice.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Active & offline queue table.
 * Note: Splice strictly does NOT store a media library/vault, topic tags, or user notes.
 */
@Entity(
    tableName = "queue_items",
    indices = [
        Index(value = ["normalizedUrl"], unique = false),
        Index(value = ["status"])
    ]
)
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val originalUrl: String,
    val normalizedUrl: String,
    val resolvedTitle: String,
    val platform: SourcePlatform,
    val format: MediaFormat,
    val quality: OutputQuality,
    val trimStartMs: Long? = null,
    val trimEndMs: Long? = null,
    val status: JobStatus = JobStatus.QUEUED,
    val progressPercent: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val failureReason: FailureReason = FailureReason.NONE,
    val errorDetail: String? = null,
    val attemptCount: Int = 0,
    val outputFolderRelative: String = "Download/Splice",
    val queueWhenOffline: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Minimal process status history (success/failure + error log + exported MediaStore URI reference).
 * Output MP3/MP4 files live directly in device storage (Scoped Storage / MediaStore), never inside the app.
 */
@Entity(
    tableName = "history_items",
    indices = [
        Index(value = ["finishedAtMs"]),
        Index(value = ["succeeded"])
    ]
)
data class HistoryItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val originalUrl: String,
    val normalizedUrl: String,
    val title: String,
    val platform: SourcePlatform,
    val format: MediaFormat,
    val qualityLabel: String,
    val succeeded: Boolean,
    val exportedUri: String? = null,
    val exportedDisplayPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val failureReason: FailureReason = FailureReason.NONE,
    val errorLog: String? = null,
    val finishedAtMs: Long = System.currentTimeMillis()
)
