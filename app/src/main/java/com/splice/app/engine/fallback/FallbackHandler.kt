package com.splice.app.engine.fallback

import com.splice.app.data.db.FailureReason
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

data class FallbackError(
    val reason: FailureReason,
    val userMessage: String,
    val technicalDetail: String? = null,
    val retryable: Boolean = reason.retryable
)

/**
 * Centralized anti-crash error mapper.
 * Converts network, HTTP, extractor, storage, and processor failures into structured records
 * stored in Room so users always see a clear Indonesian reason + Salin / Ulangi actions.
 */
object FallbackHandler {

    fun fromHttpStatus(statusCode: Int, platformName: String, bodyHint: String? = null): FallbackError {
        val hint = bodyHint?.lowercase().orEmpty()
        return when {
            statusCode == 401 -> FallbackError(
                reason = FailureReason.LOGIN_REQUIRED,
                userMessage = "$platformName meminta login atau sesi autentikasi untuk media ini.",
                technicalDetail = "HTTP 401"
            )
            statusCode == 403 && ("private" in hint || "login" in hint) -> FallbackError(
                reason = if ("login" in hint) FailureReason.LOGIN_REQUIRED else FailureReason.PRIVATE_CONTENT,
                userMessage = if ("login" in hint) {
                    "$platformName membatasi akses tanpa sesi login."
                } else {
                    "Konten $platformName bersifat privat atau tidak dapat diakses."
                },
                technicalDetail = "HTTP 403"
            )
            statusCode == 403 -> FallbackError(
                reason = FailureReason.PRIVATE_CONTENT,
                userMessage = "Akses ke media ditolak oleh $platformName (403 Forbidden).",
                technicalDetail = "HTTP 403"
            )
            statusCode == 404 -> FallbackError(
                reason = FailureReason.PRIVATE_CONTENT,
                userMessage = "Media tidak ditemukan atau telah dihapus dari $platformName.",
                technicalDetail = "HTTP 404"
            )
            statusCode == 429 -> FallbackError(
                reason = FailureReason.RATE_LIMITED,
                userMessage = "$platformName membatasi permintaan sementara (rate limit). Coba ulangi beberapa saat lagi.",
                technicalDetail = "HTTP 429"
            )
            statusCode in 500..599 -> FallbackError(
                reason = FailureReason.NETWORK_ERROR,
                userMessage = "Server $platformName sedang mengalami gangguan (HTTP $statusCode).",
                technicalDetail = "HTTP $statusCode"
            )
            else -> FallbackError(
                reason = FailureReason.ENDPOINT_CHANGED,
                userMessage = "Adapter $platformName tidak dapat membaca respons server (HTTP $statusCode).",
                technicalDetail = "HTTP $statusCode"
            )
        }
    }

    fun fromThrowable(throwable: Throwable, contextLabel: String = "Media"): FallbackError {
        val msg = throwable.message.orEmpty()
        return when {
            throwable is UnknownHostException -> FallbackError(
                reason = FailureReason.OFFLINE,
                userMessage = "Tidak dapat terhubung ke host. Periksa koneksi internet.",
                technicalDetail = msg
            )
            throwable is SocketTimeoutException -> FallbackError(
                reason = FailureReason.NETWORK_ERROR,
                userMessage = "Koneksi ke $contextLabel melebihi batas waktu (timeout).",
                technicalDetail = msg
            )
            msg.contains("ENOSPC", ignoreCase = true) || msg.contains("No space left", ignoreCase = true) ->
                FallbackError(
                    reason = FailureReason.STORAGE_FULL,
                    userMessage = FailureReason.STORAGE_FULL.defaultMessage,
                    technicalDetail = msg
                )
            throwable is IOException -> FallbackError(
                reason = FailureReason.NETWORK_ERROR,
                userMessage = "Unduhan terputus saat mengambil $contextLabel.",
                technicalDetail = msg
            )
            throwable is SecurityException -> FallbackError(
                reason = FailureReason.STORAGE_FULL,
                userMessage = "Izin penyimpanan ditolak saat mengekspor file.",
                technicalDetail = msg
            )
            else -> FallbackError(
                reason = FailureReason.PROCESSING_ERROR,
                userMessage = msg.ifBlank { FailureReason.PROCESSING_ERROR.defaultMessage },
                technicalDetail = throwable::class.java.simpleName + if (msg.isNotBlank()) ": $msg" else ""
            )
        }
    }

    fun unsupported(url: String): FallbackError = FallbackError(
        reason = FailureReason.UNSUPPORTED_URL,
        userMessage = "Tautan tidak dikenali atau skema URL tidak didukung.",
        technicalDetail = url.take(120),
        retryable = false
    )

    fun storageFull(availableBytes: Long, requiredBytes: Long): FallbackError = FallbackError(
        reason = FailureReason.STORAGE_FULL,
        userMessage = "Ruang penyimpanan tidak cukup (${availableBytes / (1024 * 1024)} MB tersisa, butuh ~${requiredBytes / (1024 * 1024)} MB).",
        technicalDetail = "avail=$availableBytes, req=$requiredBytes",
        retryable = true
    )
}
