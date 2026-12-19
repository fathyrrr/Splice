package com.splice.app.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.splice.app.data.repository.QueueRepository
import java.util.concurrent.TimeUnit

class QueueScheduler(
    context: Context,
    private val repository: QueueRepository
) {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    fun enqueueJob(jobId: Long, wifiOnly: Boolean = false) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<MediaJobWorker>()
            .setInputData(
                Data.Builder()
                    .putLong(MediaJobWorker.KEY_JOB_ID, jobId)
                    .build()
            )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(workTag(jobId))
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(jobId),
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun cancelJob(jobId: Long) {
        workManager.cancelUniqueWork(uniqueWorkName(jobId))
    }

    suspend fun recoverOfflineQueue(wifiOnly: Boolean) {
        val pending = repository.getWaitingOfflineItems()
        pending.forEach { item ->
            repository.markQueuedForRetry(item.id, isOnline = true)
            enqueueJob(item.id, wifiOnly = wifiOnly)
        }
    }

    companion object {
        fun uniqueWorkName(jobId: Long): String = "splice_job_$jobId"
        fun workTag(jobId: Long): String = "splice_tag_$jobId"
    }
}
