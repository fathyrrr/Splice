package com.splice.app.worker

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.splice.app.SpliceApplication
import com.splice.app.data.db.FailureReason
import com.splice.app.data.db.JobStatus
import kotlinx.coroutines.delay

/**
 * Milestone 2 MVP worker pipeline.
 * Runs inside a Foreground Service notification with live progress tracking.
 * Milestone 3 will plug SourceAdapterRegistry, MediaProcessor, and MediaStoreExporter right here.
 */
class MediaJobWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getLong(KEY_JOB_ID, -1L)
        if (jobId <= 0L) return Result.failure()

        val container = (applicationContext as SpliceApplication).container
        val repository = container.queueRepository
        val item = repository.getQueueItem(jobId) ?: return Result.success()

        if (!container.connectivityObserver.currentStatus().isOnline) {
            repository.markWaitingOffline(jobId)
            return Result.retry()
        }

        repository.incrementAttempt(jobId)
        setForegroundSafely(
            jobId.toInt(),
            item.resolvedTitle,
            "Menyiapkan antrean…",
            5,
            indeterminate = true
        )

        return try {
            repository.updateProgress(jobId, JobStatus.RESOLVING, 15)
            delay(350)

            repository.updateProgress(jobId, JobStatus.DOWNLOADING, 45)
            delay(450)

            repository.updateProgress(jobId, JobStatus.PROCESSING, 78)
            delay(450)

            repository.updateProgress(jobId, JobStatus.EXPORTING, 95)
            delay(250)

            val fakePath = "/${item.outputFolderRelative}/${item.resolvedTitle.take(24)}.${item.format.extension}"
            repository.completeSuccess(
                item = item,
                finalTitle = item.resolvedTitle,
                exportedUri = item.originalUrl,
                exportedDisplayPath = fakePath,
                fileSizeBytes = 0L,
                durationMs = 0L
            )
            NotificationHelper.postResultNotification(
                context = applicationContext,
                notificationId = jobId.toInt() + 10_000,
                title = "Siap diproses (MVP Queue)",
                message = "${item.resolvedTitle} → $fakePath"
            )
            Result.success()
        } catch (t: Throwable) {
            repository.completeFailure(
                item = item,
                reason = FailureReason.NETWORK_ERROR,
                errorLog = t.message ?: "Gagal menjalankan job antrean."
            )
            Result.failure()
        }
    }

    private suspend fun setForegroundSafely(
        notificationId: Int,
        title: String,
        status: String,
        progress: Int,
        indeterminate: Boolean
    ) {
        val notification = NotificationHelper.buildProgressNotification(
            context = applicationContext,
            title = title,
            statusText = status,
            progress = progress,
            indeterminate = indeterminate
        )
        val foregroundInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId + 1000,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId + 1000, notification)
        }
        runCatching { setForeground(foregroundInfo) }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
    }
}
