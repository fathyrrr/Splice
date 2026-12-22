package com.splice.app.engine.router

import com.splice.app.data.db.SourcePlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI

data class RoutedUrl(
    val originalUrl: String,
    val resolvedUrl: String,
    val platform: SourcePlatform,
    val wasRedirected: Boolean
)

/**
 * Detects target platform from URL domain/path patterns and resolves short links
 * (youtu.be, vt.tiktok.com, vm.tiktok.com, fb.watch, l.instagram.com, etc.) safely.
 */
class UrlRouter(
    private val httpClient: OkHttpClient
) {
    fun detectPlatform(rawUrl: String): SourcePlatform {
        val host = runCatching { URI(rawUrl.trim()).host?.lowercase() }.getOrNull().orEmpty()
        val lower = rawUrl.lowercase()
        return when {
            host.endsWith("youtube.com") || host.endsWith("youtu.be") ||
                host.endsWith("music.youtube.com") || host.endsWith("youtube-nocookie.com") ||
                "youtube.com/" in lower || "youtu.be/" in lower -> SourcePlatform.YOUTUBE

            host.endsWith("tiktok.com") || host.endsWith("vm.tiktok.com") ||
                host.endsWith("vt.tiktok.com") || "tiktok.com" in lower -> SourcePlatform.TIKTOK

            host.endsWith("instagram.com") || host.endsWith("instagr.am") ||
                "instagram.com" in lower -> SourcePlatform.INSTAGRAM

            host.endsWith("facebook.com") || host.endsWith("fb.watch") ||
                host.endsWith("fb.com") || host.endsWith("m.facebook.com") ||
                "fb.watch" in lower || "facebook.com" in lower -> SourcePlatform.FACEBOOK

            else -> SourcePlatform.GENERIC
        }
    }

    fun isShortLink(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.rawPath?.lowercase().orEmpty()
        if ((host.endsWith("facebook.com") || host.endsWith("fb.com")) &&
            (path.startsWith("/share/") || path.startsWith("/reel/"))
        ) {
            return true
        }
        return host in setOf(
            "youtu.be",
            "vt.tiktok.com",
            "vm.tiktok.com",
            "fb.watch",
            "fb.me",
            "instagr.am",
            "bit.ly",
            "t.co",
            "tinyurl.com",
            "l.instagram.com",
            "l.facebook.com"
        )
    }

    fun isValidHttpUrl(rawUrl: String): Boolean {
        return runCatching {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase()
            (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    /**
     * Follows up to 6 HTTP redirects safely using HEAD (falling back to lightweight GET if 405).
     */
    suspend fun resolve(rawUrl: String): RoutedUrl = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (!isValidHttpUrl(trimmed)) {
            return@withContext RoutedUrl(
                originalUrl = trimmed,
                resolvedUrl = trimmed,
                platform = SourcePlatform.GENERIC,
                wasRedirected = false
            )
        }

        if (!isShortLink(trimmed)) {
            return@withContext RoutedUrl(
                originalUrl = trimmed,
                resolvedUrl = trimmed,
                platform = detectPlatform(trimmed),
                wasRedirected = false
            )
        }

        var current = trimmed
        var redirected = false
        val redirectClient = httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        repeat(6) {
            val location = runCatching {
                val headReq = Request.Builder()
                    .url(current)
                    .head()
                    .header("User-Agent", DEFAULT_USER_AGENT)
                    .build()
                redirectClient.newCall(headReq).execute().use { resp ->
                    if (resp.code in 300..399) {
                        resp.header("Location")
                    } else if (resp.code == 405 || resp.code == 403) {
                        val getReq = Request.Builder()
                            .url(current)
                            .get()
                            .header("User-Agent", DEFAULT_USER_AGENT)
                            .header("Range", "bytes=0-0")
                            .build()
                        redirectClient.newCall(getReq).execute().use { gResp ->
                            if (gResp.code in 300..399) gResp.header("Location") else null
                        }
                    } else {
                        null
                    }
                }
            }.getOrNull()

            if (location.isNullOrBlank()) {
                return@withContext RoutedUrl(
                    originalUrl = trimmed,
                    resolvedUrl = current,
                    platform = detectPlatform(current),
                    wasRedirected = redirected
                )
            }

            val nextUrl = runCatching { URI(current).resolve(location).toString() }.getOrDefault(location)
            if (!isValidHttpUrl(nextUrl) || nextUrl == current) {
                return@withContext RoutedUrl(
                    originalUrl = trimmed,
                    resolvedUrl = current,
                    platform = detectPlatform(current),
                    wasRedirected = redirected
                )
            }
            current = nextUrl
            redirected = true
        }

        RoutedUrl(
            originalUrl = trimmed,
            resolvedUrl = current,
            platform = detectPlatform(current),
            wasRedirected = redirected
        )
    }

    companion object {
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; SpliceUtility) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
    }
}
