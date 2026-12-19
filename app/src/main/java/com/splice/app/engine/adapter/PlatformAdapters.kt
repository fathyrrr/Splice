package com.splice.app.engine.adapter

import com.splice.app.data.db.FailureReason
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.OutputQuality
import com.splice.app.data.db.SourcePlatform
import com.splice.app.engine.fallback.FallbackError
import com.splice.app.engine.fallback.FallbackHandler
import com.splice.app.engine.router.UrlRouter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI

/**
 * Direct HTTP/HTTPS media adapter for open/public MP3, M4A, MP4, WebM, MOV URLs.
 * Performs real streaming download checks via HEAD/GET metadata extraction.
 */
class GenericHttpMediaAdapter(
    private val httpClient: OkHttpClient
) : SourceAdapter {
    override val platform: SourcePlatform = SourcePlatform.GENERIC
    override val info: AdapterStatusInfo = AdapterStatusInfo(
        platform = SourcePlatform.GENERIC,
        adapterName = "Generic Direct Media",
        version = "1.0.0",
        health = AdapterHealth.READY,
        note = "Mendukung tautan langsung MP3, M4A, WAV, MP4, WebM (CC/publik)."
    )

    private val directMediaExtensions = setOf("mp3", "m4a", "aac", "wav", "ogg", "mp4", "webm", "mov", "mkv")

    override fun supports(url: String): Boolean = url.startsWith("http://") || url.startsWith("https://")

    override suspend fun resolve(
        url: String,
        preferredFormat: MediaFormat,
        preferredQuality: OutputQuality
    ): ExtractionResult = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", UrlRouter.DEFAULT_USER_AGENT)
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ExtractionResult.Failure(
                        FallbackHandler.fromHttpStatus(resp.code, "Web Umum")
                    )
                }

                val contentType = resp.header("Content-Type")?.substringBefore(";")?.trim().orEmpty()
                val contentLength = resp.header("Content-Length")?.toLongOrNull() ?: 0L
                val pathName = runCatching {
                    URI(url).path?.substringAfterLast('/')?.substringBeforeLast('.')
                }.getOrNull().orEmpty().ifBlank { "media-${System.currentTimeMillis() / 1000}" }
                val ext = url.substringBefore("?").substringAfterLast('.', "").lowercase()

                val isMediaMime = contentType.startsWith("audio/") || contentType.startsWith("video/")
                if (!isMediaMime && ext !in directMediaExtensions) {
                    return@withContext ExtractionResult.Failure(
                        FallbackError(
                            reason = FailureReason.ENDPOINT_CHANGED,
                            userMessage = "Halaman web tidak menyediakan stream media langsung ($contentType).",
                            technicalDetail = "Content-Type=$contentType"
                        )
                    )
                }

                ExtractionResult.Success(
                    ResolvedStream(
                        title = pathName.replace('-', ' ').replace('_', ' '),
                        streamUrl = url,
                        mimeType = if (isMediaMime) contentType else preferredFormat.mimeType,
                        estimatedBytes = contentLength,
                        isDirectFile = true
                    )
                )
            }
        } catch (t: Throwable) {
            ExtractionResult.Failure(FallbackHandler.fromThrowable(t, "Web Umum"))
        }
    }
}

/**
 * Modular platform adapter using oEmbed metadata probe + safe fallback for login-wall/DRM streams.
 * Designed so a pluggable local extractor module (e.g. yt-dlp/custom resolver) can override stream resolution
 * without modifying any UI or WorkManager code.
 */
abstract class PlatformMetadataAdapter(
    protected val httpClient: OkHttpClient,
    private val oEmbedEndpoint: String?
) : SourceAdapter {

    protected suspend fun probePageAndOEmbed(url: String): ExtractionResult = withContext(Dispatchers.IO) {
        if (oEmbedEndpoint != null) {
            val encoded = java.net.URLEncoder.encode(url, "UTF-8")
            val probeUrl = "$oEmbedEndpoint$encoded"
            val result = runCatching {
                val req = Request.Builder()
                    .url(probeUrl)
                    .get()
                    .header("User-Agent", UrlRouter.DEFAULT_USER_AGENT)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    when {
                        resp.isSuccessful -> {
                            val body = resp.body?.string().orEmpty()
                            val title = extractJsonString(body, "title")
                                ?: "${platform.displayName} Media"
                            val author = extractJsonString(body, "author_name")
                            val thumb = extractJsonString(body, "thumbnail_url")
                            Triple(title, author, thumb) to null
                        }
                        else -> null to FallbackHandler.fromHttpStatus(resp.code, platform.displayName)
                    }
                }
            }.getOrElse { t ->
                null to FallbackHandler.fromThrowable(t, platform.displayName)
            }

            val err = result.second
            if (err != null) return@withContext ExtractionResult.Failure(err)

            val meta = result.first
            val title = meta?.first ?: "${platform.displayName} Media"
            // Note: Platform pages don't expose unauthenticated direct MP3/MP4 files via oEmbed.
            // We return a structured, honest fallback error with the resolved title so users never
            // hit a fake download or crash, and can plug in an authorized resolver backend later.
            return@withContext ExtractionResult.Failure(
                FallbackError(
                    reason = if (info.health == AdapterHealth.SESSION_MAY_BE_REQUIRED) {
                        FailureReason.LOGIN_REQUIRED
                    } else {
                        FailureReason.ENDPOINT_CHANGED
                    },
                    userMessage = "Metadata terdeteksi (\"$title\"), namun stream langsung memerlukan modul extractor tambahan atau sesi resmi ${platform.displayName}.",
                    technicalDetail = "oEmbed ok (${meta?.second.orEmpty()}) — direct stream resolver not bundled",
                    retryable = true
                )
            )
        }

        // For platforms without public oEmbed (e.g., Instagram/Facebook), classify safely.
        ExtractionResult.Failure(
            FallbackError(
                reason = FailureReason.LOGIN_REQUIRED,
                userMessage = "${platform.displayName} membatasi pengambilan stream langsung tanpa sesi login atau modul extractor lokal.",
                technicalDetail = "adapter=${info.adapterName}",
                retryable = true
            )
        )
    }

    private fun extractJsonString(json: String, field: String): String? {
        val pattern = Regex(""""$field"\s*:\s*"((?:\\.|[^"\\])*)"""")
        return pattern.find(json)?.groupValues?.getOrNull(1)
            ?.replace("\\\"", "\"")
            ?.replace("\\/", "/")
    }
}

class YouTubeAdapter(httpClient: OkHttpClient) : PlatformMetadataAdapter(
    httpClient = httpClient,
    oEmbedEndpoint = "https://www.youtube.com/oembed?format=json&url="
) {
    override val platform: SourcePlatform = SourcePlatform.YOUTUBE
    override val info: AdapterStatusInfo = AdapterStatusInfo(
        platform = SourcePlatform.YOUTUBE,
        adapterName = "YouTube Adapter",
        version = "2026.12",
        health = AdapterHealth.READY,
        note = "oEmbed aktif; stream resolver pluggable siap dihubungkan untuk konten berlisensi bebas."
    )

    override fun supports(url: String): Boolean {
        val lower = url.lowercase()
        return "youtube.com" in lower || "youtu.be" in lower
    }

    override suspend fun resolve(
        url: String,
        preferredFormat: MediaFormat,
        preferredQuality: OutputQuality
    ): ExtractionResult = probePageAndOEmbed(url)
}

class TikTokAdapter(httpClient: OkHttpClient) : PlatformMetadataAdapter(
    httpClient = httpClient,
    oEmbedEndpoint = "https://www.tiktok.com/oembed?url="
) {
    override val platform: SourcePlatform = SourcePlatform.TIKTOK
    override val info: AdapterStatusInfo = AdapterStatusInfo(
        platform = SourcePlatform.TIKTOK,
        adapterName = "TikTok Adapter",
        version = "2026.12",
        health = AdapterHealth.READY,
        note = "oEmbed aktif; mendukung normalisasi short link vt/vm.tiktok.com."
    )

    override fun supports(url: String): Boolean = "tiktok.com" in url.lowercase()

    override suspend fun resolve(
        url: String,
        preferredFormat: MediaFormat,
        preferredQuality: OutputQuality
    ): ExtractionResult = probePageAndOEmbed(url)
}

class InstagramAdapter(httpClient: OkHttpClient) : PlatformMetadataAdapter(
    httpClient = httpClient,
    oEmbedEndpoint = null
) {
    override val platform: SourcePlatform = SourcePlatform.INSTAGRAM
    override val info: AdapterStatusInfo = AdapterStatusInfo(
        platform = SourcePlatform.INSTAGRAM,
        adapterName = "Instagram Reels Adapter",
        version = "2026.12",
        health = AdapterHealth.SESSION_MAY_BE_REQUIRED,
        note = "Umumnya membutuhkan sesi login atau konten publik yang diizinkan."
    )

    override fun supports(url: String): Boolean {
        val lower = url.lowercase()
        return "instagram.com" in lower || "instagr.am" in lower
    }

    override suspend fun resolve(
        url: String,
        preferredFormat: MediaFormat,
        preferredQuality: OutputQuality
    ): ExtractionResult = probePageAndOEmbed(url)
}

class FacebookAdapter(httpClient: OkHttpClient) : PlatformMetadataAdapter(
    httpClient = httpClient,
    oEmbedEndpoint = null
) {
    override val platform: SourcePlatform = SourcePlatform.FACEBOOK
    override val info: AdapterStatusInfo = AdapterStatusInfo(
        platform = SourcePlatform.FACEBOOK,
        adapterName = "Facebook Adapter",
        version = "2026.12",
        health = AdapterHealth.SESSION_MAY_BE_REQUIRED,
        note = "Mendukung redirect fb.watch; konten privat otomatis diarahkan ke Fallback Handler."
    )

    override fun supports(url: String): Boolean {
        val lower = url.lowercase()
        return "facebook.com" in lower || "fb.watch" in lower || "fb.com" in lower
    }

    override suspend fun resolve(
        url: String,
        preferredFormat: MediaFormat,
        preferredQuality: OutputQuality
    ): ExtractionResult = probePageAndOEmbed(url)
}

class SourceAdapterRegistry(
    private val adapters: List<SourceAdapter>,
    private val fallbackGeneric: SourceAdapter
) {
    fun allStatuses(): List<AdapterStatusInfo> =
        (adapters + fallbackGeneric).map { it.info }

    fun adapterFor(platform: SourcePlatform, url: String): SourceAdapter {
        return adapters.firstOrNull { it.platform == platform && it.supports(url) }
            ?: adapters.firstOrNull { it.supports(url) }
            ?: fallbackGeneric
    }
}
