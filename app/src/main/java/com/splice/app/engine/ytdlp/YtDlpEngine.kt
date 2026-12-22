package com.splice.app.engine.ytdlp

import android.content.Context
import com.farimarwat.commons.UpdateChannel
import com.farimarwat.commons.UpdateStatus
import com.farimarwat.commons.YoutubeDLRequest
import com.farimarwat.library.YoutubeDL
import com.splice.app.data.db.FailureReason
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.OutputQuality
import com.splice.app.data.db.SourcePlatform
import com.splice.app.engine.fallback.FallbackError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class EngineInitState(val label: String) {
    IDLE("Belum aktif"),
    INITIALIZING("Menyiapkan…"),
    READY("Siap"),
    ERROR("Gagal memuat")
}

data class YtDlpMediaInfo(
    val title: String,
    val uploader: String?,
    val durationMs: Long,
    val thumbnailUrl: String?
)

data class YtDlpDownloadResult(
    val file: File,
    val title: String,
    val durationMs: Long
)

sealed interface YtDlpOutcome<out T> {
    data class Success<T>(val data: T) : YtDlpOutcome<T>
    data class Failure(
        val error: FallbackError,
        val resolvedTitle: String? = null
    ) : YtDlpOutcome<Nothing>
}

sealed interface EngineUpdateResult {
    data class Updated(val version: String) : EngineUpdateResult
    data class AlreadyLatest(val version: String) : EngineUpdateResult
    data class Failed(val message: String) : EngineUpdateResult
}

/**
 * Wraps youtubedl-boom-lite (yt-dlp + slim FFmpeg with libmp3lame & mp4 remux/merge).
 * Runs fully on-device inside the app's native lib folder (~6.6 MB ffmpeg per ABI).
 */
class YtDlpEngine(private val appContext: Context) {

    private val initMutex = Mutex()
    private val activeProcessIds = ConcurrentHashMap<Long, String>()

    private val _initState = MutableStateFlow(EngineInitState.IDLE)
    val initState: StateFlow<EngineInitState> = _initState.asStateFlow()

    private val _engineVersion = MutableStateFlow<String?>(null)
    val engineVersion: StateFlow<String?> = _engineVersion.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    suspend fun ensureInitialized(): Result<Unit> = initMutex.withLock {
        if (_initState.value == EngineInitState.READY) {
            return Result.success(Unit)
        }
        _initState.value = EngineInitState.INITIALIZING
        _lastError.value = null

        val deferred = CompletableDeferred<Result<Unit>>()
        YoutubeDL.init(
            appContext = appContext,
            withFfmpeg = true,
            withAria2c = false,
            onSuccess = {
                _engineVersion.value = runCatching { YoutubeDL.version(appContext) }.getOrNull()
                _initState.value = EngineInitState.READY
                deferred.complete(Result.success(Unit))
            },
            onError = { err ->
                val detail = "${err::class.java.simpleName}: ${err.message.orEmpty()}".trim().trimEnd(':')
                _lastError.value = detail
                _initState.value = EngineInitState.ERROR
                deferred.complete(Result.failure(RuntimeException(detail, err)))
            }
        )
        return deferred.await()
    }

    fun currentVersionLabel(): String {
        val ver = _engineVersion.value
            ?: runCatching { YoutubeDL.version(appContext) }.getOrNull()
        return if (!ver.isNullOrBlank()) "yt-dlp v$ver" else "yt-dlp (lite)"
    }

    fun cancelJob(jobId: Long) {
        val processId = activeProcessIds.remove(jobId) ?: return
        runCatching { YoutubeDL.destroyProcessById(processId) }
    }

    suspend fun updateEngine(): EngineUpdateResult = withContext(Dispatchers.IO) {
        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            return@withContext EngineUpdateResult.Failed(
                initRes.exceptionOrNull()?.message ?: "Gagal menyiapkan engine."
            )
        }
        val deferred = CompletableDeferred<EngineUpdateResult>()
        YoutubeDL.updateYoutubeDL(
            appContext = appContext,
            updateChannel = UpdateChannel.STABLE,
            onSuccess = { status ->
                val ver = runCatching { YoutubeDL.version(appContext) }.getOrNull().orEmpty()
                _engineVersion.value = ver.ifBlank { _engineVersion.value }
                val res = when (status) {
                    UpdateStatus.DONE -> EngineUpdateResult.Updated(ver)
                    UpdateStatus.ALREADY_UP_TO_DATE -> EngineUpdateResult.AlreadyLatest(ver)
                }
                deferred.complete(res)
            },
            onError = { err ->
                deferred.complete(
                    EngineUpdateResult.Failed(
                        err.message ?: "Tidak dapat terhubung untuk memperbarui engine."
                    )
                )
            }
        )
        deferred.await()
    }

    suspend fun fetchInfo(url: String, platform: SourcePlatform): YtDlpOutcome<YtDlpMediaInfo> =
        withContext(Dispatchers.IO) {
            val initRes = ensureInitialized()
            if (initRes.isFailure) {
                return@withContext YtDlpOutcome.Failure(
                    FallbackError(
                        reason = FailureReason.PROCESSING_ERROR,
                        userMessage = "Engine belum siap: ${initRes.exceptionOrNull()?.message ?: "coba ulangi"}",
                        retryable = true
                    )
                )
            }

            val req = YoutubeDLRequest(url)
                .addOption("--no-playlist")
                .addOption("--no-warnings")
                .addOption("--socket-timeout", "20")

            val deferred = CompletableDeferred<YtDlpOutcome<YtDlpMediaInfo>>()
            YoutubeDL.getInfo(
                request = req,
                onSuccess = { info ->
                    val title = info.title?.trim().orEmpty().ifBlank { "${platform.displayName} Media" }
                    val durMs = (info.duration * 1000L).coerceAtLeast(0L)
                    deferred.complete(
                        YtDlpOutcome.Success(
                            YtDlpMediaInfo(
                                title = title,
                                uploader = info.uploader,
                                durationMs = durMs,
                                thumbnailUrl = info.thumbnail
                            )
                        )
                    )
                },
                onError = { err ->
                    deferred.complete(
                        YtDlpOutcome.Failure(classifyError(err.message.orEmpty(), platform))
                    )
                }
            )
            deferred.await()
        }

    suspend fun download(
        jobId: Long,
        url: String,
        platform: SourcePlatform,
        format: MediaFormat,
        quality: OutputQuality,
        outputDir: File,
        knownTitle: String?,
        trimStartMs: Long?,
        trimEndMs: Long?,
        onProgress: (percent: Int, statusHint: String) -> Unit
    ): YtDlpOutcome<YtDlpDownloadResult> = withContext(Dispatchers.IO) {
        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            return@withContext YtDlpOutcome.Failure(
                FallbackError(
                    reason = FailureReason.PROCESSING_ERROR,
                    userMessage = "Engine belum siap: ${initRes.exceptionOrNull()?.message ?: "coba ulangi"}",
                    retryable = true
                ),
                resolvedTitle = knownTitle
            )
        }

        val firstResult = executeDownloadAttempt(
            jobId = jobId,
            url = url,
            platform = platform,
            format = format,
            quality = quality,
            outputDir = outputDir,
            knownTitle = knownTitle,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            extraPlayerClient = null,
            useRelaxedBestFormat = false,
            onProgress = onProgress
        )

        if (firstResult is YtDlpOutcome.Failure &&
            platform == SourcePlatform.YOUTUBE &&
            firstResult.error.technicalDetail?.contains("Requested format is not available", ignoreCase = true) == true
        ) {
            onProgress(10, "Mencoba jalur cadangan YouTube…")
            return@withContext executeDownloadAttempt(
                jobId = jobId,
                url = url,
                platform = platform,
                format = format,
                quality = quality,
                outputDir = outputDir,
                knownTitle = knownTitle,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                extraPlayerClient = "youtube:player_client=android_vr,ios,tv_embedded",
                useRelaxedBestFormat = true,
                onProgress = onProgress
            )
        }

        firstResult
    }

    private suspend fun executeDownloadAttempt(
        jobId: Long,
        url: String,
        platform: SourcePlatform,
        format: MediaFormat,
        quality: OutputQuality,
        outputDir: File,
        knownTitle: String?,
        trimStartMs: Long?,
        trimEndMs: Long?,
        extraPlayerClient: String?,
        useRelaxedBestFormat: Boolean,
        onProgress: (percent: Int, statusHint: String) -> Unit
    ): YtDlpOutcome<YtDlpDownloadResult> = withContext(Dispatchers.IO) {
        val jobDir = File(outputDir, "job_${jobId}_${System.currentTimeMillis()}").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        val outputTemplate = File(jobDir, "%(title).70B.%(ext)s").absolutePath
        val req = YoutubeDLRequest(url)
            .addOption("--no-playlist")
            .addOption("--no-mtime")
            .addOption("--newline")
            .addOption("--socket-timeout", "25")
            .addOption("--retries", "3")
            .addOption("-o", outputTemplate)

        if (!extraPlayerClient.isNullOrBlank()) {
            req.addOption("--extractor-args", extraPlayerClient)
        }

        // Format selection: real MP3 (libmp3lame) or MP4 up to 720p (merged/remuxed cleanly by lite FFmpeg)
        if (format == MediaFormat.MP3) {
            req.addOption("-f", if (useRelaxedBestFormat) "bestaudio/best/ba/b" else "ba/bestaudio/b/best")
            req.addOption("-x")
            req.addOption("--audio-format", "mp3")
            req.addOption("--audio-quality", "${quality.kbpsOrHeight}K")
        } else {
            val maxHeight = quality.kbpsOrHeight.coerceAtMost(720)
            req.addOption(
                "-f",
                if (useRelaxedBestFormat) {
                    "b[height<=$maxHeight]/bv*[height<=$maxHeight]+ba/b/best"
                } else {
                    "bv*[height<=$maxHeight][ext=mp4]+ba[ext=m4a]/" +
                        "bv*[height<=$maxHeight]+ba/" +
                        "b[height<=$maxHeight][ext=mp4]/" +
                        "b[height<=$maxHeight]/b/best"
                }
            )
            req.addOption("--merge-output-format", "mp4")
        }

        // Optional trim / clip section
        if (trimStartMs != null || trimEndMs != null) {
            val startSec = formatSectionTime((trimStartMs ?: 0L).coerceAtLeast(0L))
            val endSec = if (trimEndMs != null && trimEndMs > (trimStartMs ?: 0L)) {
                formatSectionTime(trimEndMs)
            } else {
                "inf"
            }
            req.addOption("--download-sections", "*$startSec-$endSec")
        }

        val processId = "splice_dl_$jobId"
        activeProcessIds[jobId] = processId
        val deferred = CompletableDeferred<YtDlpOutcome<YtDlpDownloadResult>>()
        val detectedDurationMs = 0L

        YoutubeDL.download(
            request = req,
            pId = processId,
            progressCallBack = { percent, etaSeconds, line ->
                val cleanLine = line.orEmpty()
                val stageHint = when {
                    "[ExtractAudio]" in cleanLine || "[Merger]" in cleanLine || "Converting" in cleanLine ->
                        "Mengonversi ke ${format.name}…"
                    "[Fixup" in cleanLine -> "Merapikan file ${format.name}…"
                    percent >= 0f -> {
                        val etaText = if (etaSeconds > 0L) " • ~${etaSeconds}d" else ""
                        "Mengunduh ${percent.toInt()}%$etaText"
                    }
                    else -> "Mengunduh…"
                }
                val mappedPct = if (percent >= 0f) percent.toInt().coerceIn(0, 100) else -1
                onProgress(mappedPct, stageHint)
            },
            onStartProcess = { pid ->
                activeProcessIds[jobId] = pid
            },
            onEndProcess = {
                activeProcessIds.remove(jobId)
                val targetFile = findOutputFile(jobDir, format)
                if (targetFile == null || !targetFile.exists() || targetFile.length() == 0L) {
                    deferred.complete(
                        YtDlpOutcome.Failure(
                            FallbackError(
                                reason = FailureReason.PROCESSING_ERROR,
                                userMessage = "File hasil ${format.name} tidak ditemukan setelah proses selesai.",
                                retryable = true
                            ),
                            resolvedTitle = knownTitle
                        )
                    )
                } else {
                    val fileTitle = knownTitle?.takeIf { it.isNotBlank() }
                        ?: targetFile.nameWithoutExtension
                    deferred.complete(
                        YtDlpOutcome.Success(
                            YtDlpDownloadResult(
                                file = targetFile,
                                title = fileTitle,
                                durationMs = detectedDurationMs
                            )
                        )
                    )
                }
            },
            onError = { err ->
                activeProcessIds.remove(jobId)
                val isCanceled = err is YoutubeDL.CanceledException
                val fallback = if (isCanceled) {
                    FallbackError(
                        reason = FailureReason.CANCELLED,
                        userMessage = "Proses dibatalkan oleh pengguna.",
                        retryable = true
                    )
                } else {
                    classifyError(err.message.orEmpty(), platform)
                }
                deferred.complete(
                    YtDlpOutcome.Failure(
                        error = fallback,
                        resolvedTitle = knownTitle
                    )
                )
            }
        )

        val result = deferred.await()
        if (result is YtDlpOutcome.Failure) {
            runCatching { jobDir.deleteRecursively() }
        }
        result
    }

    private fun findOutputFile(jobDir: File, preferredFormat: MediaFormat): File? {
        val candidates = jobDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") && !it.name.endsWith(".temp") }
            .orEmpty()
        return candidates.firstOrNull { it.extension.equals(preferredFormat.extension, ignoreCase = true) }
            ?: candidates.maxByOrNull { it.length() }
    }

    private fun formatSectionTime(ms: Long): String {
        val totalSeconds = ms / 1000L
        val h = totalSeconds / 3600L
        val m = (totalSeconds % 3600L) / 60L
        val s = totalSeconds % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    private fun classifyError(rawStderr: String, platform: SourcePlatform): FallbackError {
        val lower = rawStderr.lowercase()
        val shortDetail = rawStderr.lines()
            .lastOrNull { it.isNotBlank() && ("error" in it.lowercase() || "warning" !in it.lowercase()) }
            ?.take(180)
            ?.trim()

        return when {
            "private video" in lower || "is private" in lower ->
                FallbackError(
                    reason = FailureReason.PRIVATE_CONTENT,
                    userMessage = "Video ${platform.displayName} bersifat privat.",
                    technicalDetail = shortDetail,
                    retryable = false
                )
            "sign in" in lower || "login required" in lower || "cookies" in lower || "confirm you're not a bot" in lower ->
                FallbackError(
                    reason = FailureReason.LOGIN_REQUIRED,
                    userMessage = "${platform.displayName} meminta login/verifikasi untuk video ini.",
                    technicalDetail = shortDetail,
                    retryable = true
                )
            "video unavailable" in lower || "has been removed" in lower || "404" in lower || "not found" in lower ->
                FallbackError(
                    reason = FailureReason.PRIVATE_CONTENT,
                    userMessage = "Media tidak tersedia atau sudah dihapus di ${platform.displayName}.",
                    technicalDetail = shortDetail,
                    retryable = false
                )
            "429" in lower || "too many requests" in lower || "rate limit" in lower ->
                FallbackError(
                    reason = FailureReason.RATE_LIMITED,
                    userMessage = "${platform.displayName} sedang membatasi permintaan. Coba ulangi beberapa saat lagi.",
                    technicalDetail = shortDetail,
                    retryable = true
                )
            "unable to resolve host" in lower || "timed out" in lower || "network is unreachable" in lower || "connection" in lower ->
                FallbackError(
                    reason = FailureReason.NETWORK_ERROR,
                    userMessage = "Koneksi ke ${platform.displayName} terputus atau timeout.",
                    technicalDetail = shortDetail,
                    retryable = true
                )
            "no space left" in lower || "enospc" in lower ->
                FallbackError(
                    reason = FailureReason.STORAGE_FULL,
                    userMessage = FailureReason.STORAGE_FULL.defaultMessage,
                    technicalDetail = shortDetail,
                    retryable = true
                )
            "unsupported url" in lower ->
                FallbackError(
                    reason = FailureReason.UNSUPPORTED_URL,
                    userMessage = "Tautan ini belum didukung oleh engine.",
                    technicalDetail = shortDetail,
                    retryable = false
                )
            else ->
                FallbackError(
                    reason = FailureReason.ENDPOINT_CHANGED,
                    userMessage = shortDetail?.removePrefix("ERROR:")?.trim()
                        ?.ifBlank { "Gagal memproses dari ${platform.displayName}. Coba 'Update Engine' di Pengaturan." }
                        ?: "Gagal memproses dari ${platform.displayName}. Coba 'Update Engine' di Pengaturan.",
                    technicalDetail = shortDetail,
                    retryable = true
                )
        }
    }
}
