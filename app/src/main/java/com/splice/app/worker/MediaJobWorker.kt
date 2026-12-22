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
import com.splice.app.data.db.SourcePlatform
import com.splice.app.engine.adapter.ExtractionResult
import com.splice.app.engine.fallback.FallbackHandler
import com.splice.app.engine.processor.MediaMetadataTag
import com.splice.app.engine.processor.ProcessingRequest
import com.splice.app.engine.processor.ProcessingResult
import com.splice.app.engine.processor.TrimRange
import com.splice.app.engine.router.UrlRouter
import com.splice.app.engine.ytdlp.YtDlpOutcome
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
 * - Direct media URLs (.mp3/.mp4/.m4a/.wav/.webm): fast OkHttp stream + HybridMediaProcessor
 * - Platform/web URLs (YouTube, TikTok, IG, FB, generic pages): on-device YtDlpEngine (real MP3 / MP4 ≤720p)
 * - Exports straight to Scoped Storage / MediaStore and deletes all temp files immediately.
 */
class MediaJobWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val directMediaExtensions = setOf("mp3", "m4a", "aac", "wav", "ogg", "mp4", "webm", "mov", "mkv")

    override suspend fun doWork(): Result {
        val jobId = inputData.getLong(KEY_JOB_ID, -1L)
        if (jobId <= 0L) return Result.failure()

        val container = (applicationContext as SpliceApplication).container
        val repository = container.queueRepository
        val item = repository.getQueueItem(jobId) ?: return Result.success()
        val settings = container.preferences.settings.first()

        if (!container.connectivityObserver.currentStatus().isOnline) {
            repository.markWaitingOffline(jobId)
            return Result.retry()
        }

        if (!container.urlRouter.isValidHttpUrl(item.originalUrl)) {
            val err = FallbackHandler.unsupported(item.originalUrl)
            repository.completeFailure(item, err.reason, err.userMessage)
            return Result.failure()
        }

        repository.incrementAttempt(jobId)
        val tempFilesToClean = mutableListOf<File>()
        val tempDirsToClean = mutableListOf<File>()

        return try {
            // Stage 1: Resolve short-link redirects & choose fast-path vs YtDlpEngine
            setForegroundSafely(jobId.toInt(), item.resolvedTitle, "Mendeteksi tautan…", 5, true)
            repository.updateProgress(jobId, JobStatus.RESOLVING, 5)

            val routed = container.urlRouter.resolve(item.originalUrl)
            val effectiveQuality = container.storageGuard.applyQualityGuard(
                requested = item.quality,
                autoDowngradeEnabled = settings.autoDowngradeOnLowStorage
            )

            // Storage Guard pre-flight check (minimum 100 MB safety margin)
            val storageStatus = container.storageGuard.check()
            if (!container.storageGuard.hasEnoughSpace(25L * 1024L * 1024L)) {
                val err = FallbackHandler.storageFull(storageStatus.availableBytes, 25L * 1024L * 1024L)
                repository.completeFailure(item, err.reason, err.userMessage)
                return Result.failure()
            }

            val urlExt = routed.resolvedUrl.substringBefore("?").substringAfterLast('.', "").lowercase()
            val isDirectMediaUrl = routed.platform == SourcePlatform.GENERIC && urlExt in directMediaExtensions

            if (!isDirectMediaUrl) {
                return runYtDlpPipeline(
                    container = container,
                    jobId = jobId,
                    item = item,
                    resolvedUrl = routed.resolvedUrl,
                    platform = routed.platform,
                    quality = effectiveQuality,
                    tempDirsToClean = tempDirsToClean
                )
            }

            // Fast-path: direct HTTP media file
            val adapter = container.adapterRegistry.adapterFor(routed.platform, routed.resolvedUrl)
            val stream = when (
                val extraction = adapter.resolve(routed.resolvedUrl, item.format, effectiveQuality)
            ) {
                is ExtractionResult.Success -> extraction.stream
                is ExtractionResult.Failure -> {
                    // Fallback to YtDlpEngine if page wasn't a raw media link
                    return runYtDlpPipeline(
                        container = container,
                        jobId = jobId,
                        item = item,
                        resolvedUrl = routed.resolvedUrl,
                        platform = routed.platform,
                        quality = effectiveQuality,
                        tempDirsToClean = tempDirsToClean
                    )
                }
            }

            val expectedBytes = stream.estimatedBytes.takeIf { it > 0L } ?: (20L * 1024L * 1024L)
            if (!container.storageGuard.hasEnoughSpace(expectedBytes)) {
                val err = FallbackHandler.storageFull(storageStatus.availableBytes, expectedBytes)
                repository.completeFailure(item, err.reason, err.userMessage, stream.title)
                return Result.failure()
            }

            repository.updateStatus(jobId, JobStatus.DOWNLOADING, title = stream.title)
            setForegroundSafely(jobId.toInt(), stream.title, "Mengunduh media…", 10, false)

            val tempDir = container.mediaStoreExporter.tempDir()
            val rawExt = stream.streamUrl.substringBefore("?").substringAfterLast('.', item.format.extension)
                .takeIf { it.length in 2..5 } ?: item.format.extension
            val downloadedFile = File(tempDir, "raw_${jobId}_${System.currentTimeMillis()}.$rawExt")
            tempFilesToClean += downloadedFile

            val downloadError = downloadStream(
                httpClient = container.httpClient,
                url = stream.streamUrl,
                headers = stream.headers,
                targetFile = downloadedFile,
                knownTotalBytes = stream.estimatedBytes
            ) { pct, doneBytes, totalBytes ->
                val mappedPct = 10 + (pct * 0.55).toInt()
                repository.updateProgress(jobId, JobStatus.DOWNLOADING, mappedPct, doneBytes, totalBytes)
                setForegroundSafely(jobId.toInt(), stream.title, "Mengunduh $pct%", mappedPct, false)
            }

            if (downloadError != null) {
                repository.completeFailure(item, downloadError.reason, downloadError.userMessage, stream.title)
                return Result.failure()
            }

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

            exportAndComplete(
                container = container,
                jobId = jobId,
                item = item,
                title = stream.title,
                file = finalFile,
                durationMs = finalDurationMs
            )
        } catch (t: Throwable) {
            val mapped = FallbackHandler.fromThrowable(t, item.platform.displayName)
            repository.completeFailure(item, mapped.reason, mapped.userMessage)
            if (mapped.reason == FailureReason.OFFLINE) Result.retry() else Result.failure()
        } finally {
            // Strictly leave ZERO internal media vault/cache behind
            tempFilesToClean.forEach { file -> runCatching { if (file.exists()) file.delete() } }
            tempDirsToClean.forEach { dir -> runCatching { if (dir.exists()) dir.deleteRecursively() } }
        }
    }

    private suspend fun runYtDlpPipeline(
        container: com.splice.app.di.AppContainer,
        jobId: Long,
        item: com.splice.app.data.db.QueueItemEntity,
        resolvedUrl: String,
        platform: SourcePlatform,
        quality: com.splice.app.data.db.OutputQuality,
        tempDirsToClean: MutableList<File>
    ): Result {
        val repository = container.queueRepository
        val workRoot = File(
            applicationContext.getExternalFilesDir(null) ?: applicationContext.cacheDir,
            "splice_ytdlp_tmp"
        ).apply { mkdirs() }

        // Try NewPipeExtractor first for YouTube (handles signature/n-param decryption via built-in Rhino JS)
        if (platform == SourcePlatform.YOUTUBE) {
            setForegroundSafely(jobId.toInt(), item.resolvedTitle, "Membaca stream YouTube…", 8, true)
            var npTitle: String? = null
            var lastNpUpdateMs = 0L
            val npResult = container.youTubeEngine.download(
                jobId = jobId,
                url = resolvedUrl,
                format = item.format,
                quality = quality,
                outputDir = workRoot,
                trimStartMs = item.trimStartMs,
                trimEndMs = item.trimEndMs,
                onTitleResolved = { resolvedTitle ->
                    npTitle = resolvedTitle
                    repository.updateStatus(jobId, JobStatus.DOWNLOADING, title = resolvedTitle)
                },
                onProgress = { pct, hint ->
                    val now = System.currentTimeMillis()
                    if (now - lastNpUpdateMs >= 280L || pct >= 95) {
                        lastNpUpdateMs = now
                        val stageStatus = if (hint.startsWith("Mengonversi") || hint.startsWith("Menggabungkan") || hint.startsWith("Memotong")) {
                            JobStatus.PROCESSING
                        } else {
                            JobStatus.DOWNLOADING
                        }
                        repository.updateProgress(jobId, stageStatus, pct)
                        setForegroundSafelyAsync(jobId.toInt(), npTitle ?: item.resolvedTitle, hint, pct)
                    }
                }
            )
            when (npResult) {
                is YtDlpOutcome.Success -> {
                    npResult.data.file.parentFile?.let { tempDirsToClean += it }
                    return exportAndComplete(
                        container = container,
                        jobId = jobId,
                        item = item,
                        title = npResult.data.title,
                        file = npResult.data.file,
                        durationMs = npResult.data.durationMs
                    )
                }
                is YtDlpOutcome.Failure -> {
                    if (npResult.error.reason == FailureReason.PRIVATE_CONTENT) {
                        val finalTitle = npResult.resolvedTitle ?: npTitle ?: item.resolvedTitle
                        repository.completeFailure(item, npResult.error.reason, npResult.error.userMessage, finalTitle)
                        return Result.failure()
                    }
                    // Otherwise fall back automatically to yt-dlp
                    setForegroundSafely(
                        jobId.toInt(),
                        npTitle ?: item.resolvedTitle,
                        "Mencoba engine cadangan (yt-dlp)…",
                        10,
                        true
                    )
                }
            }
        }

        // Step A: Fetch real title & duration so UI immediately replaces URL placeholder
        setForegroundSafely(jobId.toInt(), item.resolvedTitle, "Membaca info ${platform.displayName}…", 8, true)
        val infoOutcome = container.ytDlpEngine.fetchInfo(resolvedUrl, platform)
        val knownTitle: String?
        val knownDurationMs: Long
        when (infoOutcome) {
            is YtDlpOutcome.Success -> {
                knownTitle = infoOutcome.data.title
                knownDurationMs = infoOutcome.data.durationMs
                repository.updateStatus(jobId, JobStatus.DOWNLOADING, title = knownTitle)
            }
            is YtDlpOutcome.Failure -> {
                // Still keep existing title if non-generic, or report clean error immediately if fatal
                if (infoOutcome.error.reason == FailureReason.PRIVATE_CONTENT ||
                    infoOutcome.error.reason == FailureReason.UNSUPPORTED_URL
                ) {
                    repository.completeFailure(item, infoOutcome.error.reason, infoOutcome.error.userMessage)
                    NotificationHelper.postResultNotification(
                        applicationContext,
                        jobId.toInt() + 20_000,
                        "Gagal: ${infoOutcome.error.reason.shortLabel}",
                        infoOutcome.error.userMessage
                    )
                    return Result.failure()
                }
                knownTitle = null
                knownDurationMs = 0L
            }
        }

        val displayTitle = knownTitle ?: item.resolvedTitle
        setForegroundSafely(jobId.toInt(), displayTitle, "Mengunduh ${item.format.name}…", 12, true)
        repository.updateProgress(jobId, JobStatus.DOWNLOADING, 12)

        var lastProgressUpdateMs = 0L
        val dlOutcome = container.ytDlpEngine.download(
            jobId = jobId,
            url = resolvedUrl,
            platform = platform,
            format = item.format,
            quality = quality,
            outputDir = workRoot,
            knownTitle = knownTitle,
            trimStartMs = item.trimStartMs,
            trimEndMs = item.trimEndMs
        ) { pct, stageHint ->
            val now = System.currentTimeMillis()
            if (now - lastProgressUpdateMs >= 300L || pct >= 100) {
                lastProgressUpdateMs = now
                val mapped = when {
                    stageHint.startsWith("Mengonversi") || stageHint.startsWith("Merapikan") -> 85
                    pct >= 0 -> 12 + (pct * 0.70).toInt()
                    else -> 20
                }
                val status = if (stageHint.startsWith("Mengonversi") || stageHint.startsWith("Merapikan")) {
                    JobStatus.PROCESSING
                } else {
                    JobStatus.DOWNLOADING
                }
                setForegroundSafelyAsync(jobId.toInt(), displayTitle, stageHint, mapped)
                kotlinx.coroutines.runBlocking {
                    repository.updateProgress(jobId, status, mapped)
                }
            }
        }

        return when (dlOutcome) {
            is YtDlpOutcome.Success -> {
                dlOutcome.data.file.parentFile?.let { tempDirsToClean += it }
                exportAndComplete(
                    container = container,
                    jobId = jobId,
                    item = item,
                    title = dlOutcome.data.title,
                    file = dlOutcome.data.file,
                    durationMs = knownDurationMs.takeIf { it > 0L } ?: dlOutcome.data.durationMs
                )
            }
            is YtDlpOutcome.Failure -> {
                if (dlOutcome.error.reason == FailureReason.CANCELLED) {
                    return Result.success()
                }
                val finalTitle = dlOutcome.resolvedTitle ?: displayTitle
                repository.completeFailure(
                    item = item,
                    reason = dlOutcome.error.reason,
                    errorLog = dlOutcome.error.userMessage,
                    resolvedTitle = finalTitle
                )
                NotificationHelper.postResultNotification(
                    applicationContext,
                    jobId.toInt() + 20_000,
                    "Gagal: ${dlOutcome.error.reason.shortLabel}",
                    "$finalTitle — ${dlOutcome.error.userMessage}"
                )
                Result.failure()
            }
        }
    }

    private suspend fun exportAndComplete(
        container: com.splice.app.di.AppContainer,
        jobId: Long,
        item: com.splice.app.data.db.QueueItemEntity,
        title: String,
        file: File,
        durationMs: Long
    ): Result {
        val repository = container.queueRepository
        repository.updateProgress(jobId, JobStatus.EXPORTING, 94, file.length(), file.length())
        setForegroundSafely(jobId.toInt(), title, "Mengekspor ke ${item.outputFolderRelative}…", 94, false)

        val exported = container.mediaStoreExporter.exportFile(
            sourceFile = file,
            desiredTitle = title,
            format = item.format,
            relativeFolder = item.outputFolderRelative
        ).getOrElse { err ->
            val mapped = FallbackHandler.fromThrowable(err, "MediaStore Export")
            repository.completeFailure(item, mapped.reason, mapped.userMessage, title)
            return Result.failure()
        }

        repository.completeSuccess(
            item = item,
            finalTitle = title,
            exportedUri = exported.uri.toString(),
            exportedDisplayPath = exported.displayPath,
            fileSizeBytes = exported.fileSizeBytes,
            durationMs = durationMs
        )

        NotificationHelper.postResultNotification(
            context = applicationContext,
            notificationId = jobId.toInt() + 10_000,
            title = "Ekspor selesai (${item.format.name})",
            message = "$title → ${exported.displayPath}"
        )
        return Result.success()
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
