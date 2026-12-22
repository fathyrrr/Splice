package com.splice.app.engine.youtube

import android.content.Context
import com.splice.app.data.db.FailureReason
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.OutputQuality
import com.splice.app.engine.fallback.FallbackError
import com.splice.app.engine.ytdlp.YtDlpDownloadResult
import com.splice.app.engine.ytdlp.YtDlpOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request as OkRequest
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat as NpMediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

/**
 * OkHttp-backed Downloader adapter for NewPipeExtractor v0.27.1.
 */
private class OkHttpNewPipeDownloader(
    private val client: OkHttpClient
) : Downloader() {

    override fun execute(request: NpRequest): NpResponse {
        val builder = OkRequest.Builder()
            .url(request.url())
            .header("User-Agent", USER_AGENT)

        request.headers().forEach { (name, values) ->
            if (values.isNotEmpty()) {
                builder.removeHeader(name)
                values.forEach { v -> builder.addHeader(name, v) }
            }
        }

        val method = request.httpMethod().uppercase(Locale.US)
        val bodyBytes = request.dataToSend()
        when (method) {
            "POST" -> {
                val contentType = request.headers()["Content-Type"]?.firstOrNull()?.toMediaTypeOrNull()
                    ?: "application/json".toMediaTypeOrNull()
                builder.post((bodyBytes ?: ByteArray(0)).toRequestBody(contentType))
            }
            "HEAD" -> builder.head()
            else -> builder.get()
        }

        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", request.url())
            }
            val respBody = resp.body?.string().orEmpty()
            val headerMap = LinkedHashMap<String, List<String>>()
            resp.headers.names().forEach { name ->
                headerMap[name] = resp.headers.values(name)
            }
            return NpResponse(
                resp.code,
                resp.message,
                headerMap,
                respBody,
                resp.request.url.toString()
            )
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"
    }
}

/**
 * Pure-JVM YouTube extractor powered by NewPipeExtractor (built-in Rhino JS cipher decoder),
 * paired with youtubedl-boom-lite's self-contained `libffmpeg.so` for:
 * - Real MP3 encoding via libmp3lame (128 / 192 / 320 kbps)
 * - Fast MP4 ≤720p video+audio muxing (`-c copy -movflags +faststart`)
 * - Accurate trim/section slicing (`-ss` / `-to`)
 */
class YouTubeNewPipeEngine(
    private val appContext: Context,
    private val httpClient: OkHttpClient
) {
    @Volatile
    private var initialized = false

    private val activeProcesses = ConcurrentHashMap<Long, Process>()

    @Synchronized
    private fun ensureInit() {
        if (!initialized) {
            NewPipe.init(OkHttpNewPipeDownloader(httpClient))
            initialized = true
        }
    }

    fun cancelJob(jobId: Long) {
        activeProcesses.remove(jobId)?.let { proc ->
            runCatching { proc.destroy() }
        }
    }

    suspend fun download(
        jobId: Long,
        url: String,
        format: MediaFormat,
        quality: OutputQuality,
        outputDir: File,
        trimStartMs: Long?,
        trimEndMs: Long?,
        onTitleResolved: suspend (String) -> Unit,
        onProgress: suspend (percent: Int, statusHint: String) -> Unit
    ): YtDlpOutcome<YtDlpDownloadResult> = withContext(Dispatchers.IO) {
        val jobDir = File(outputDir, "np_${jobId}_${System.currentTimeMillis()}").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        try {
            ensureInit()
            onProgress(8, "Mengambil stream YouTube…")

            val info = StreamInfo.getInfo(url)
            val title = info.name?.trim().orEmpty().ifBlank { "YouTube Media" }
            val durationMs = (info.duration * 1000L).coerceAtLeast(0L)
            onTitleResolved(title)

            val ffmpegBin = File(appContext.applicationInfo.nativeLibraryDir, "libffmpeg.so")
            val hasFfmpeg = ffmpegBin.exists() && ffmpegBin.canExecute()

            if (format == MediaFormat.MP3) {
                val audio = pickBestAudio(info.audioStreams)
                    ?: return@withContext YtDlpOutcome.Failure(
                        FallbackError(
                            reason = FailureReason.ENDPOINT_CHANGED,
                            userMessage = "Stream audio YouTube tidak ditemukan.",
                            retryable = true
                        ),
                        resolvedTitle = title
                    )

                val ext = audio.format?.suffix?.takeIf { it.isNotBlank() } ?: "m4a"
                val rawAudio = File(jobDir, "audio_raw.$ext")

                downloadHttpUrl(audio.content, rawAudio, jobId) { pct ->
                    onProgress(10 + (pct * 0.62).toInt(), "Mengunduh audio $pct%")
                }

                if (!hasFfmpeg) {
                    return@withContext YtDlpOutcome.Failure(
                        FallbackError(
                            reason = FailureReason.PROCESSING_ERROR,
                            userMessage = "Binary FFmpeg Lite tidak ditemukan untuk konversi MP3.",
                            retryable = false
                        ),
                        resolvedTitle = title
                    )
                }

                val outMp3 = File(jobDir, "output.mp3")
                onProgress(78, "Mengonversi ke MP3 ${quality.label}…")

                val cmd = buildList {
                    add(ffmpegBin.absolutePath)
                    add("-y")
                    if (trimStartMs != null && trimStartMs > 0L) {
                        add("-ss")
                        add(formatSec(trimStartMs))
                    }
                    add("-i")
                    add(rawAudio.absolutePath)
                    if (trimEndMs != null && trimEndMs > (trimStartMs ?: 0L)) {
                        add("-to")
                        add(formatSec(trimEndMs))
                    }
                    add("-vn")
                    add("-codec:a")
                    add("libmp3lame")
                    add("-b:a")
                    add("${quality.kbpsOrHeight}k")
                    add("-metadata")
                    add("title=$title")
                    info.uploaderName?.takeIf { it.isNotBlank() }?.let {
                        add("-metadata")
                        add("artist=$it")
                    }
                    add(outMp3.absolutePath)
                }

                val exit = runFfmpeg(jobId, cmd)
                runCatching { rawAudio.delete() }
                if (exit != 0 || !outMp3.exists() || outMp3.length() == 0L) {
                    return@withContext YtDlpOutcome.Failure(
                        FallbackError(
                            reason = FailureReason.PROCESSING_ERROR,
                            userMessage = "FFmpeg gagal mengonversi audio ke MP3 (kode $exit).",
                            retryable = true
                        ),
                        resolvedTitle = title
                    )
                }

                onProgress(95, "Siap diekspor…")
                return@withContext YtDlpOutcome.Success(
                    YtDlpDownloadResult(file = outMp3, title = title, durationMs = durationMs)
                )
            } else {
                // MP4 ≤720p: prefer crisp DASH MP4 video-only + M4A audio merged with FFmpeg `-c copy`
                val maxHeight = quality.kbpsOrHeight.coerceAtMost(720)
                val videoOnly = pickBestVideoOnly(info.videoOnlyStreams, maxHeight)
                val bestAudio = pickBestAudio(info.audioStreams, preferM4a = true)
                val progressive = pickBestProgressive(info.videoStreams, maxHeight)
                val hasTrim = trimStartMs != null || trimEndMs != null

                if (hasFfmpeg && videoOnly != null && bestAudio != null &&
                    (progressive == null || parseHeight(videoOnly) > parseHeight(progressive))
                ) {
                    val vExt = videoOnly.format?.suffix?.takeIf { it.isNotBlank() } ?: "mp4"
                    val aExt = bestAudio.format?.suffix?.takeIf { it.isNotBlank() } ?: "m4a"
                    val rawVideo = File(jobDir, "video_raw.$vExt")
                    val rawAudio = File(jobDir, "audio_raw.$aExt")

                    downloadHttpUrl(videoOnly.content, rawVideo, jobId) { pct ->
                        onProgress(10 + (pct * 0.48).toInt(), "Mengunduh video ${parseHeight(videoOnly)}p $pct%")
                    }
                    downloadHttpUrl(bestAudio.content, rawAudio, jobId) { pct ->
                        onProgress(58 + (pct * 0.18).toInt(), "Mengunduh audio $pct%")
                    }

                    val outMp4 = File(jobDir, "output.mp4")
                    onProgress(80, "Menggabungkan video + audio ke MP4…")

                    val needsAudioTranscode = bestAudio.format != NpMediaFormat.M4A
                    val cmd = buildList {
                        add(ffmpegBin.absolutePath)
                        add("-y")
                        if (trimStartMs != null && trimStartMs > 0L) {
                            add("-ss")
                            add(formatSec(trimStartMs))
                        }
                        add("-i")
                        add(rawVideo.absolutePath)
                        if (trimStartMs != null && trimStartMs > 0L) {
                            add("-ss")
                            add(formatSec(trimStartMs))
                        }
                        add("-i")
                        add(rawAudio.absolutePath)
                        if (trimEndMs != null && trimEndMs > (trimStartMs ?: 0L)) {
                            add("-t")
                            add(formatSec(trimEndMs - (trimStartMs ?: 0L)))
                        }
                        add("-c:v")
                        add("copy")
                        if (needsAudioTranscode) {
                            add("-c:a")
                            add("aac")
                            add("-b:a")
                            add("128k")
                        } else {
                            add("-c:a")
                            add("copy")
                        }
                        add("-shortest")
                        add("-movflags")
                        add("+faststart")
                        add("-metadata")
                        add("title=$title")
                        add(outMp4.absolutePath)
                    }

                    val exit = runFfmpeg(jobId, cmd)
                    runCatching { rawVideo.delete(); rawAudio.delete() }
                    if (exit == 0 && outMp4.exists() && outMp4.length() > 0L) {
                        onProgress(95, "Siap diekspor…")
                        return@withContext YtDlpOutcome.Success(
                            YtDlpDownloadResult(file = outMp4, title = title, durationMs = durationMs)
                        )
                    }
                }

                // Progressive fallback (already muxed MP4 with audio!)
                val prog = progressive
                    ?: return@withContext YtDlpOutcome.Failure(
                        FallbackError(
                            reason = FailureReason.ENDPOINT_CHANGED,
                            userMessage = "Stream MP4 YouTube tidak ditemukan.",
                            retryable = true
                        ),
                        resolvedTitle = title
                    )

                val rawProg = File(jobDir, "prog.mp4")
                downloadHttpUrl(prog.content, rawProg, jobId) { pct ->
                    onProgress(10 + (pct * 0.70).toInt(), "Mengunduh MP4 $pct%")
                }

                if (hasTrim && hasFfmpeg) {
                    val outMp4 = File(jobDir, "output.mp4")
                    onProgress(84, "Memotong segmen MP4…")
                    val cmd = buildList {
                        add(ffmpegBin.absolutePath)
                        add("-y")
                        if (trimStartMs != null && trimStartMs > 0L) {
                            add("-ss")
                            add(formatSec(trimStartMs))
                        }
                        add("-i")
                        add(rawProg.absolutePath)
                        if (trimEndMs != null && trimEndMs > (trimStartMs ?: 0L)) {
                            add("-t")
                            add(formatSec(trimEndMs - (trimStartMs ?: 0L)))
                        }
                        add("-c")
                        add("copy")
                        add("-movflags")
                        add("+faststart")
                        add(outMp4.absolutePath)
                    }
                    val exit = runFfmpeg(jobId, cmd)
                    runCatching { rawProg.delete() }
                    if (exit == 0 && outMp4.exists() && outMp4.length() > 0L) {
                        return@withContext YtDlpOutcome.Success(
                            YtDlpDownloadResult(file = outMp4, title = title, durationMs = durationMs)
                        )
                    }
                }

                return@withContext YtDlpOutcome.Success(
                    YtDlpDownloadResult(file = rawProg, title = title, durationMs = durationMs)
                )
            }
        } catch (t: Throwable) {
            runCatching { jobDir.deleteRecursively() }
            val msg = t.message.orEmpty()
            val reason = when {
                t is kotlinx.coroutines.CancellationException -> throw t
                "private" in msg.lowercase() -> FailureReason.PRIVATE_CONTENT
                "age" in msg.lowercase() || "sign in" in msg.lowercase() || "login" in msg.lowercase() ->
                    FailureReason.LOGIN_REQUIRED
                "recaptcha" in msg.lowercase() || "429" in msg.lowercase() -> FailureReason.RATE_LIMITED
                else -> FailureReason.ENDPOINT_CHANGED
            }
            YtDlpOutcome.Failure(
                FallbackError(
                    reason = reason,
                    userMessage = msg.ifBlank { "NewPipeExtractor gagal membaca video YouTube." },
                    technicalDetail = t::class.java.simpleName,
                    retryable = true
                )
            )
        } finally {
            activeProcesses.remove(jobId)
        }
    }

    private suspend fun downloadHttpUrl(
        url: String,
        target: File,
        jobId: Long,
        onPercent: suspend (Int) -> Unit
    ) {
        val totalKnown = runCatching {
            val headReq = OkRequest.Builder().url(url).head().build()
            httpClient.newCall(headReq).execute().use { it.header("Content-Length")?.toLongOrNull() ?: -1L }
        }.getOrDefault(-1L)

        // Chunked Range download avoids YouTube throttling on single long HTTP connections
        val chunkSize = 8L * 1024L * 1024L // 8 MB chunks
        var downloaded = 0L
        var lastReportMs = 0L

        FileOutputStream(target).use { out ->
            if (totalKnown > 0L) {
                while (downloaded < totalKnown) {
                    coroutineContext.ensureActive()
                    val end = (downloaded + chunkSize - 1L).coerceAtMost(totalKnown - 1L)
                    val req = OkRequest.Builder()
                        .url(url)
                        .header("Range", "bytes=$downloaded-$end")
                        .build()

                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful && resp.code != 206) {
                            error("HTTP ${resp.code} saat mengunduh stream YouTube.")
                        }
                        val body = resp.body ?: error("Body kosong saat mengunduh stream.")
                        val buf = ByteArray(16 * 1024)
                        body.byteStream().use { input ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buf)
                                if (n == -1) break
                                out.write(buf, 0, n)
                                downloaded += n
                                val now = System.currentTimeMillis()
                                if (now - lastReportMs >= 250L) {
                                    lastReportMs = now
                                    val pct = ((downloaded * 100L) / totalKnown).toInt().coerceIn(0, 100)
                                    onPercent(pct)
                                }
                            }
                        }
                    }
                }
            } else {
                val req = OkRequest.Builder().url(url).build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code} saat mengunduh stream YouTube.")
                    val body = resp.body ?: error("Body kosong saat mengunduh stream.")
                    val total = body.contentLength()
                    val buf = ByteArray(16 * 1024)
                    body.byteStream().use { input ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n == -1) break
                            out.write(buf, 0, n)
                            downloaded += n
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 250L) {
                                lastReportMs = now
                                val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 50
                                onPercent(pct)
                            }
                        }
                    }
                }
            }
            out.flush()
        }
        onPercent(100)
    }

    private fun runFfmpeg(jobId: Long, command: List<String>): Int {
        val pb = ProcessBuilder(command)
            .redirectErrorStream(true)
        pb.environment()["TMPDIR"] = appContext.cacheDir.absolutePath
        val proc = pb.start()
        activeProcesses[jobId] = proc
        // Drain stderr/stdout so the process buffer never deadlocks
        runCatching { proc.inputStream.bufferedReader().use { it.readText() } }
        val exit = proc.waitFor()
        activeProcesses.remove(jobId, proc)
        return exit
    }

    private fun pickBestAudio(streams: List<AudioStream>?, preferM4a: Boolean = false): AudioStream? {
        val usable = streams.orEmpty().filter { it.isUrl && it.content.isNotBlank() }
        if (usable.isEmpty()) return null
        return if (preferM4a) {
            usable.filter { it.format == NpMediaFormat.M4A }.maxByOrNull { it.averageBitrate }
                ?: usable.maxByOrNull { it.averageBitrate }
        } else {
            usable.maxByOrNull { it.averageBitrate }
        }
    }

    private fun pickBestVideoOnly(streams: List<VideoStream>?, maxHeight: Int): VideoStream? {
        val usable = streams.orEmpty()
            .filter { it.isUrl && it.content.isNotBlank() && it.format == NpMediaFormat.MPEG_4 }
        if (usable.isEmpty()) return null
        val withinLimit = usable.filter { parseHeight(it) in 1..maxHeight }
        return withinLimit.maxByOrNull { parseHeight(it) * 10_000 + it.bitrate }
            ?: usable.minByOrNull { parseHeight(it) }
    }

    private fun pickBestProgressive(streams: List<VideoStream>?, maxHeight: Int): VideoStream? {
        val usable = streams.orEmpty()
            .filter { it.isUrl && it.content.isNotBlank() && it.format == NpMediaFormat.MPEG_4 }
        if (usable.isEmpty()) return null
        val withinLimit = usable.filter { parseHeight(it) in 1..maxHeight }
        return withinLimit.maxByOrNull { parseHeight(it) }
            ?: usable.minByOrNull { parseHeight(it) }
    }

    private fun parseHeight(stream: VideoStream): Int {
        val res = stream.getResolution().orEmpty()
        return Regex("""(\d+)p""").find(res)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: stream.height.takeIf { it > 0 }
            ?: 0
    }

    private fun formatSec(ms: Long): String =
        String.format(Locale.US, "%.3f", (ms.coerceAtLeast(0L)) / 1000.0)
}
