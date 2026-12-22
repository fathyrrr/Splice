package com.splice.app.data.repository

import com.splice.app.data.db.FailureReason
import com.splice.app.data.db.HistoryDao
import com.splice.app.data.db.HistoryItemEntity
import com.splice.app.data.db.JobStatus
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.OutputQuality
import com.splice.app.data.db.QueueDao
import com.splice.app.data.db.QueueItemEntity
import com.splice.app.data.db.SourcePlatform
import kotlinx.coroutines.flow.Flow
import java.net.URI

sealed interface EnqueueOutcome {
    data class Enqueued(val item: QueueItemEntity) : EnqueueOutcome
    data class DuplicateSkipped(val existing: QueueItemEntity) : EnqueueOutcome
}

object UrlNormalizer {
    private val trackingParams = setOf(
        "si", "is", "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "igsh", "igshid", "fbclid", "feature", "pp", "s", "t"
    )

    fun extractYouTubeVideoId(rawUrl: String): String? {
        return runCatching {
            val uri = URI(rawUrl.trim())
            val host = (uri.host ?: "").lowercase().removePrefix("www.").removePrefix("m.").removePrefix("music.")
            val path = uri.rawPath.orEmpty().trim('/')
            when {
                host == "youtu.be" && path.isNotBlank() ->
                    path.substringBefore('/').takeIf { it.length in 8..15 }
                host == "youtube.com" || host == "youtube-nocookie.com" -> {
                    when {
                        path.startsWith("watch") -> uri.rawQuery
                            ?.split("&")
                            ?.firstOrNull { it.startsWith("v=") }
                            ?.substringAfter("v=")
                            ?.takeIf { it.length in 8..15 }
                        path.startsWith("shorts/") || path.startsWith("live/") || path.startsWith("embed/") ->
                            path.substringAfter('/').substringBefore('/').takeIf { it.length in 8..15 }
                        else -> null
                    }
                }
                else -> null
            }
        }.getOrNull()
    }

    fun extractFirstUrl(rawText: String): String? {
        val regex = Regex("""https?://[^\s"'<>]+""")
        return regex.find(rawText.trim())?.value?.trimEnd('.', ',', ')', ']', ';')
    }

    fun normalize(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        extractYouTubeVideoId(trimmed)?.let { videoId ->
            return "https://youtube.com/watch?v=$videoId"
        }
        return runCatching {
            val uri = URI(trimmed)
            val scheme = (uri.scheme ?: "https").lowercase()
            val host = (uri.host ?: "").lowercase().removePrefix("www.").removePrefix("m.")
            val path = (uri.rawPath ?: "").trimEnd('/')
            val filteredQuery = uri.rawQuery
                ?.split("&")
                ?.filter { pair ->
                    val key = pair.substringBefore("=").lowercase()
                    key.isNotBlank() && key !in trackingParams
                }
                ?.sorted()
                ?.joinToString("&")
                ?.takeIf { it.isNotBlank() }

            buildString {
                append(scheme)
                append("://")
                append(host)
                append(path)
                if (filteredQuery != null) {
                    append("?")
                    append(filteredQuery)
                }
            }
        }.getOrDefault(trimmed.lowercase().trimEnd('/'))
    }
}

class QueueRepository(
    private val queueDao: QueueDao,
    private val historyDao: HistoryDao
) {
    val activeQueue: Flow<List<QueueItemEntity>> = queueDao.observeActiveQueue()
    val recentHistory: Flow<List<HistoryItemEntity>> = historyDao.observeRecent()
    val errorHistory: Flow<List<HistoryItemEntity>> = historyDao.observeErrors()

    suspend fun enqueueJob(
        originalUrl: String,
        title: String,
        platform: SourcePlatform,
        format: MediaFormat,
        quality: OutputQuality,
        outputFolderRelative: String,
        isOnline: Boolean,
        queueWhenOffline: Boolean,
        trimStartMs: Long? = null,
        trimEndMs: Long? = null
    ): EnqueueOutcome {
        val cleanUrl = UrlNormalizer.extractFirstUrl(originalUrl) ?: originalUrl.trim()
        val normalized = UrlNormalizer.normalize(cleanUrl)

        val duplicate = queueDao.findActiveDuplicate(normalized, format)
        if (duplicate != null) {
            if (duplicate.status == JobStatus.FAILED) {
                val reset = markQueuedForRetry(duplicate.id, isOnline)
                if (reset != null) {
                    return EnqueueOutcome.Enqueued(reset)
                }
            }
            return EnqueueOutcome.DuplicateSkipped(duplicate)
        }

        val initialStatus = if (isOnline) JobStatus.QUEUED else JobStatus.WAITING_OFFLINE
        val initialFailure = if (isOnline) FailureReason.NONE else FailureReason.OFFLINE

        val entity = QueueItemEntity(
            originalUrl = cleanUrl,
            normalizedUrl = normalized,
            resolvedTitle = title.ifBlank { platform.displayName + " Media" },
            platform = platform,
            format = format,
            quality = quality,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            status = initialStatus,
            failureReason = initialFailure,
            errorDetail = if (isOnline) null else FailureReason.OFFLINE.defaultMessage,
            outputFolderRelative = outputFolderRelative,
            queueWhenOffline = queueWhenOffline
        )
        val id = queueDao.insert(entity)
        return EnqueueOutcome.Enqueued(entity.copy(id = id))
    }

    suspend fun getQueueItem(id: Long): QueueItemEntity? = queueDao.getById(id)

    suspend fun getWaitingOfflineItems(): List<QueueItemEntity> = queueDao.getWaitingOfflineItems()

    suspend fun markQueuedForRetry(id: Long, isOnline: Boolean): QueueItemEntity? {
        val existing = queueDao.getById(id) ?: return null
        val targetStatus = if (isOnline) JobStatus.QUEUED else JobStatus.WAITING_OFFLINE
        val updated = existing.copy(
            status = targetStatus,
            progressPercent = 0,
            failureReason = if (isOnline) FailureReason.NONE else FailureReason.OFFLINE,
            errorDetail = if (isOnline) null else FailureReason.OFFLINE.defaultMessage,
            updatedAtMs = System.currentTimeMillis()
        )
        queueDao.update(updated)
        return updated
    }

    suspend fun markWaitingOffline(id: Long) {
        queueDao.updateStatus(
            id = id,
            status = JobStatus.WAITING_OFFLINE,
            reason = FailureReason.OFFLINE,
            errorDetail = FailureReason.OFFLINE.defaultMessage
        )
    }

    suspend fun markPaused(id: Long) {
        queueDao.updateStatus(id = id, status = JobStatus.PAUSED)
    }

    suspend fun markCancelled(id: Long) {
        queueDao.deleteById(id)
    }

    suspend fun updateProgress(
        id: Long,
        status: JobStatus,
        progressPercent: Int,
        downloadedBytes: Long = 0L,
        totalBytes: Long = 0L
    ) {
        queueDao.updateProgress(
            id = id,
            status = status,
            progressPercent = progressPercent.coerceIn(0, 100),
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes
        )
    }

    suspend fun updateStatus(
        id: Long,
        status: JobStatus,
        reason: FailureReason = FailureReason.NONE,
        errorDetail: String? = null,
        title: String? = null
    ) {
        queueDao.updateStatus(id, status, reason, errorDetail, title)
    }

    suspend fun incrementAttempt(id: Long) = queueDao.incrementAttempt(id)

    suspend fun completeSuccess(
        item: QueueItemEntity,
        finalTitle: String,
        exportedUri: String,
        exportedDisplayPath: String,
        fileSizeBytes: Long,
        durationMs: Long
    ) {
        // Clear old failed history rows for the same URL+format once it succeeds
        historyDao.deleteFailedForUrl(item.normalizedUrl, item.format)
        historyDao.insert(
            HistoryItemEntity(
                originalUrl = item.originalUrl,
                normalizedUrl = item.normalizedUrl,
                title = finalTitle,
                platform = item.platform,
                format = item.format,
                qualityLabel = item.quality.label,
                succeeded = true,
                exportedUri = exportedUri,
                exportedDisplayPath = exportedDisplayPath,
                fileSizeBytes = fileSizeBytes,
                durationMs = durationMs
            )
        )
        queueDao.deleteById(item.id)
    }

    suspend fun completeFailure(
        item: QueueItemEntity,
        reason: FailureReason,
        errorLog: String,
        resolvedTitle: String? = null
    ) {
        val titleToStore = resolvedTitle?.takeIf { it.isNotBlank() } ?: item.resolvedTitle
        queueDao.updateStatus(
            id = item.id,
            status = JobStatus.FAILED,
            reason = reason,
            errorDetail = errorLog,
            title = titleToStore
        )
        // Keep only the latest failed log for the same URL+format so history stays clean
        historyDao.deleteFailedForUrl(item.normalizedUrl, item.format)
        historyDao.insert(
            HistoryItemEntity(
                originalUrl = item.originalUrl,
                normalizedUrl = item.normalizedUrl,
                title = titleToStore,
                platform = item.platform,
                format = item.format,
                qualityLabel = item.quality.label,
                succeeded = false,
                failureReason = reason,
                errorLog = errorLog
            )
        )
    }

    suspend fun deleteHistoryItem(id: Long) = historyDao.deleteById(id)

    suspend fun clearErrorHistory() = historyDao.clearErrors()

    suspend fun retryFromHistory(
        historyItem: HistoryItemEntity,
        outputFolderRelative: String,
        isOnline: Boolean
    ): EnqueueOutcome = enqueueJob(
        originalUrl = historyItem.originalUrl,
        title = historyItem.title,
        platform = historyItem.platform,
        format = historyItem.format,
        quality = OutputQuality.defaultFor(historyItem.format),
        outputFolderRelative = outputFolderRelative,
        isOnline = isOnline,
        queueWhenOffline = true
    )
}
