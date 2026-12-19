package com.splice.app.data.db

enum class SourcePlatform(val displayName: String) {
    YOUTUBE("YouTube"),
    TIKTOK("TikTok"),
    INSTAGRAM("Instagram Reels"),
    FACEBOOK("Facebook"),
    GENERIC("Web Umum")
}

enum class MediaFormat(val extension: String, val mimeType: String, val label: String) {
    MP3("mp3", "audio/mpeg", "Audio MP3"),
    MP4("mp4", "video/mp4", "Video MP4")
}

enum class OutputQuality(
    val format: MediaFormat,
    val label: String,
    val kbpsOrHeight: Int,
    val estimatedMbPerMinute: Double
) {
    AUDIO_128(MediaFormat.MP3, "128 kbps", 128, 0.96),
    AUDIO_192(MediaFormat.MP3, "192 kbps", 192, 1.44),
    AUDIO_320(MediaFormat.MP3, "320 kbps", 320, 2.40),
    VIDEO_480P(MediaFormat.MP4, "480p", 480, 4.8),
    VIDEO_720P(MediaFormat.MP4, "720p", 720, 9.5),
    VIDEO_1080P(MediaFormat.MP4, "1080p", 1080, 18.0);

    companion object {
        fun optionsFor(format: MediaFormat): List<OutputQuality> =
            entries.filter { it.format == format }

        fun defaultFor(format: MediaFormat): OutputQuality = when (format) {
            MediaFormat.MP3 -> AUDIO_192
            MediaFormat.MP4 -> VIDEO_720P
        }

        fun downgradeForLowStorage(requested: OutputQuality): OutputQuality = when (requested) {
            AUDIO_320, AUDIO_192 -> AUDIO_128
            VIDEO_1080P, VIDEO_720P -> VIDEO_480P
            else -> requested
        }

        fun fromNameOrDefault(name: String?, format: MediaFormat): OutputQuality =
            entries.firstOrNull { it.name == name && it.format == format } ?: defaultFor(format)
    }
}

enum class JobStatus(val displayLabel: String) {
    WAITING_OFFLINE("Menunggu koneksi"),
    QUEUED("Dalam antrean"),
    RESOLVING("Mendeteksi sumber"),
    DOWNLOADING("Mengunduh"),
    PROCESSING("Mengonversi"),
    EXPORTING("Mengekspor ke perangkat"),
    PAUSED("Dijeda"),
    COMPLETED("Selesai"),
    FAILED("Gagal"),
    CANCELLED("Dibatalkan")
}

enum class FailureReason(
    val shortLabel: String,
    val defaultMessage: String,
    val retryable: Boolean
) {
    NONE("", "", false),
    OFFLINE("Offline", "Tidak ada koneksi internet. Link ditahan di antrean otomatis.", true),
    PRIVATE_CONTENT("Privat", "Konten bersifat privat atau dibatasi oleh pemilik.", false),
    LOGIN_REQUIRED("Butuh Login", "Sumber meminta sesi login untuk mengakses media ini.", true),
    RATE_LIMITED("Rate Limit", "Server membatasi permintaan sementara. Coba ulangi beberapa saat lagi.", true),
    ENDPOINT_CHANGED("Adapter Perlu Update", "Struktur halaman sumber berubah sehingga ekstraktor gagal membaca stream.", true),
    UNSUPPORTED_URL("URL Tidak Didukung", "Format tautan tidak dikenali atau belum memiliki adapter.", false),
    STORAGE_FULL("Penyimpanan Penuh", "Ruang perangkat tidak mencukupi untuk menulis file hasil.", true),
    NETWORK_ERROR("Gangguan Jaringan", "Unduhan terputus atau server tidak merespons.", true),
    PROCESSING_ERROR("Gagal Konversi", "Engine gagal mengonversi atau memotong file media.", true),
    CANCELLED("Dibatalkan", "Proses dibatalkan oleh pengguna.", true)
}

data class ChapterMarker(
    val title: String,
    val startMs: Long,
    val endMs: Long
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}
