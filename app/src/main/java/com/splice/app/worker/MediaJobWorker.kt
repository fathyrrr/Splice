package com.splice.app.worker

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.splice.app.SpliceApplication
import com.splice.app.data.db.FailureReason
import com.splice.app.data.db.JobStatus
import com.splice.app.engine.adapter.ExtractionResult
import com.splice.app.engine.fallback.FallbackHandler
import com.splice.app.engine.processor.MediaMetadataTag
import com.splice.app.engine.processor.ProcessingRequest
import com.splice.app.engine.processor.ProcessingResult
import com.splice.app.engine.processor.TrimRange
import com.splice.app.engine.router.UrlRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext

/**
 * Full modular processing pipeline running under WorkManager + Foreground Service:
 * 1. Connectivity & Storage Guard checks
 * 2. UrlRouter short-link redirect resolution & SourceAdapter delegation
 * 3. Streaming HTTP download (online-only stage)
 * 4. Local MediaProcessor conversion / trimming (offline-capable stage)
 * 5. Direct export to Scoped Storage / MediaStore + immediate temp file cleanup
 * 6. Structured FallbackHandler on any error (never crashes)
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
        val settings = container.preferences.settings.first()

        // Gate fetch/download strictly on connectivity
        if (!container.connectivityObserver.currentStatus().isOnline) {
            repository.markWaitingOffline(jobId)
            return Result.retry()
        }

        // Validate URL upfront
        if (!container.urlRouter.isValidHttpUrl(item.originalUrl)) {
            val err = FallbackHandler.unsupported(item.originalUrl)
            repository.completeFailure(item, err.reason, err.userMessage)
            return Result.failure()
        }

        repository.incrementAttempt(jobId)
        val tempFilesToClean = mutableListOf<File>()

        return try {
            // Stage 1: Resolve short-link redirects & route to Source Adapter
            setForegroundSafely(jobId.toInt(), item.resolvedTitle, "Mendeteksi tautan & adapter…", 5, true)
            repository.updateProgress(jobId, JobStatus.RESOLVING, 5)

            val routed = container.urlRouter.resolve(item.originalUrl)
            val adapter = container.adapterRegistry.adapterFor(routed.platform, routed.resolvedUrl)
            val effectiveQuality = container.storageGuard.applyQualityGuard(
                requested = item.quality,
                autoDowngradeEnabled = settings.autoDowngradeOnLowStorage
            )

            val stream = when (
                val extraction = adapter.resolve(routed.resolvedUrl, item.format, effectiveQuality)
            ) {
                is ExtractionResult.Success -> extraction.stream
                is ExtractionResult.Failure -> {
                    repository.completeFailure(
                        item = item,
                        reason = extraction.error.reason,
                        errorLog = extraction.error.userMessage
                    )
                    NotificationHelper.postResultNotification(
                        applicationContext,
                        jobId.toInt() + 20_000,
                        "Gagal: ${extraction.error.reason.shortLabel}",
                        extraction.error.userMessage
                    )
                    return Result.failure()
                }
            }

            // Stage 2: Storage Guard pre-flight check
            val storageStatus = container.storageGuard.check()
            val expectedBytes = stream.estimatedBytes.takeIf { it > 0L } ?: (20L * 1024L * 1024L)
            if (!container.storageGuard.hasEnoughSpace(expectedBytes)) {
                val err = FallbackHandler.storageFull(storageStatus.availableBytes, expectedBytes)
                repository.completeFailure(item, err.reason, err.userMessage, stream.title)
                NotificationHelper.postResultNotification(
                    applicationContext,
                    jobId.toInt() + 20_000,
                    "Penyimpanan Penuh",
                    err.userMessage
                )
                return Result.failure()
            }

            repository.updateStatus(jobId, JobStatus.DOWNLOADING, title = stream.title)
            setForegroundSafely(jobId.toInt(), stream.title, "Mengunduh media…", 10, false)

            // Stage 3: Stream download to temporary cache file (deleted immediately after export)
            val tempDir = container.mediaStoreExporter.tempDir()
            val rawExt = stream.streamUrl.substringBefore("?").substringAfterLast('.', item.format.extension)
                .takeIf { it.length in 2..5 } ?: item.format.extension
            val downloadedFile = File(tempDir, "raw_${jobId}_${System.currentTimeMillis()}.$rawExt")
            tempFilesToClean += downloadedFile

            val downloadResult = downloadStream(
                httpClient = container.httpClient,
                url = stream.streamUrl,
                headers = stream.headers,
                targetFile = downloadedFile,
                knownTotalBytes = stream.estimatedBytes
            ) { pct, doneBytes, totalBytes ->
                val mappedPct = 10 + (pct * 0.55).toInt()
                repository.updateProgress(jobId, JobStatus.DOWNLOADING, mappedPct, doneBytes, totalBytes)
                setForegroundSafely(
                    jobId.toInt(),
                    stream.title,
                    "Mengunduh $pct%",
                    mappedPct,
                    false
                )
            }

            if (downloadResult != null) {
                repository.completeFailure(item, downloadResult.reason, downloadResult.userMessage, stream.title)
                return Result.failure()
            }

            // Stage 4: Local conversion / trimming (runs offline once downloaded)
            repository.updateProgress(jobId, JobStatus.PROCESSING, 68, downloadedFile.length(), downloadedFile.length())
            setForegroundSafely(jobId.toInt(), stream.title, "Memproses ${item.format.name}…", 68, false)

            val processedFile = File(tempDir, "out_${jobId}_${System.currentTimeMillis()}.${item.format.extension}")
            tempFilesToClean += processedFile

            val trimRange = if (item.trimStartMs != null || item.trimEndMs != null) {
                TrimRange(startMs = item.trimStartMs ?: 0L, endMs = item.trimEndMs)
            } else {
                null
            }

            val procResult = container.mediaProcessor.process(
                request = ProcessingRequest(
                    inputUri = Uri.fromFile(downloadedFile),
                    outputFile = processedFile,
                    format = item.format,
                    quality = effectiveQuality,
                    trim = trimRange,
                    metadata = MediaMetadataTag(title = stream.title, artist = stream.author)
                ),
                onProgress = { pct ->
                    val mapped = 68 + (pct * 0.24).toInt()
                    setForegroundSafelyAsync(jobId.toInt(), stream.title, "Mengonversi $pct%", mapped)
                }
            )

            val finalFile: File
            val finalDurationMs: Long
            when (procResult) {
                is ProcessingResult.Success -> {
                    finalFile = procResult.outputFile
                    finalDurationMs = procResult.durationMs.takeIf { it > 0L } ?: stream.durationMs
                }
                is ProcessingResult.Failure -> {
                    repository.completeFailure(item, procResult.error.reason, procResult.error.userMessage, stream.title)
                    return Result.failure()
                }
            }

            // Stage 5: Export directly to Scoped Storage / MediaStore
            repository.updateProgress(jobId, JobStatus.EXPORTING, 94, finalFile.length(), finalFile.length())
            setForegroundSafely(jobId.toInt(), stream.title, "Mengekspor ke ${item.outputFolderRelative}…", 94, false)

            val exported = container.mediaStoreExporter.exportFile(
                sourceFile = finalFile,
                desiredTitle = stream.title,
                format = item.format,
                relativeFolder = item.outputFolderRelative
            ).getOrElse { err ->
                val mapped = FallbackHandler.fromThrowable(err, "MediaStore Export")
                repository.completeFailure(item, mapped.reason, mapped.userMessage, stream.title)
                return Result.failure()
            }

            repository.completeSuccess(
                item = item,
                finalTitle = stream.title,
                exportedUri = exported.uri.toString(),
                exportedDisplayPath = exported.displayPath,
                fileSizeBytes = exported.fileSizeBytes,
                durationMs = finalDurationMs
            )

            NotificationHelper.postResultNotification(
                context = applicationContext,
                notificationId = jobId.toInt() + 10_000,
                title = "Ekspor selesai (${item.format.name})",
                message = "${stream.title} → ${exported.displayPath}"
            )
            Result.success()
        } catch (t: Throwable) {
            val mapped = FallbackHandler.fromThrowable(t, item.platform.displayName)
            repository.completeFailure(item, mapped.reason, mapped.userMessage)
            if (mapped.reason == FailureReason.OFFLINE) Result.retry() else Result.failure()
        } finally {
            // Strictly leave ZERO internal media vault/cache behind
            tempFilesToClean.forEach { file -> runCatching { if (file.exists()) file.delete() } }
        }
    }

    private suspend fun downloadStream(
        httpClient: okhttp3.OkHttpClient,
        url: String,
        headers: Map<String, String>,
        targetFile: File,
        knownTotalBytes: Long,
        onProgress: suspend (percent: Int, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): com.splice.app.engine.fallback.FallbackError? = withContext(Dispatchers.IO) {
        try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", UrlRouter.DEFAULT_USER_AGENT)
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext FallbackHandler.fromHttpStatus(resp.code, "Media Stream")
                }
                val body = resp.body ?: return@withContext FallbackHandler.fromHttpStatus(500, "Media Stream")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: knownTotalBytes
                var downloaded = 0L
                var lastReportMs = 0L
                val buffer = ByteArray(16 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 250L) {
                                lastReportMs = now
                                val pct = if (totalBytes > 0L) {
                                    ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                } else {
                                    50
                                }
                                onProgress(pct, downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(100, downloaded, maxOf(totalBytes, downloaded))
            }
            null
        } catch (t: Throwable) {
            FallbackHandler.fromThrowable(t, "Download")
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

    private fun setForegroundSafelyAsync(
        notificationId: Int,
        title: String,
        status: String,
        progress: Int
    ) {
        val notification = NotificationHelper.buildProgressNotification(
            context = applicationContext,
            title = title,
            statusText = status,
            progress = progress,
            indeterminate = false
        )
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE)
            as android.app.NotificationManager
        runCatching { manager.notify(notificationId + 1000, notification) }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
    }
}
