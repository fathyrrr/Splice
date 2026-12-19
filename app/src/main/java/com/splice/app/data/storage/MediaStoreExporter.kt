package com.splice.app.data.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.OutputQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class StorageStatus(
    val availableBytes: Long,
    val totalBytes: Long
) {
    val isLowStorage: Boolean get() = availableBytes < LOW_STORAGE_THRESHOLD_BYTES
    val isCriticalStorage: Boolean get() = availableBytes < CRITICAL_STORAGE_THRESHOLD_BYTES

    val formattedAvailable: String
        get() {
            val gb = availableBytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1.0) {
                String.format(Locale.US, "%.1f GB tersisa", gb)
            } else {
                val mb = availableBytes / (1024.0 * 1024.0)
                String.format(Locale.US, "%.0f MB tersisa", mb)
            }
        }

    companion object {
        const val LOW_STORAGE_THRESHOLD_BYTES = 2L * 1024L * 1024L * 1024L     // 2 GB
        const val CRITICAL_STORAGE_THRESHOLD_BYTES = 100L * 1024L * 1024L    // 100 MB
    }
}

class StorageGuard(private val context: Context) {

    fun check(): StorageStatus {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        return runCatching {
            val stat = StatFs(dir.path)
            StorageStatus(
                availableBytes = stat.availableBytes,
                totalBytes = stat.totalBytes
            )
        }.getOrDefault(StorageStatus(availableBytes = 0L, totalBytes = 0L))
    }

    fun hasEnoughSpace(estimatedBytes: Long): Boolean {
        val status = check()
        val safetyMargin = StorageStatus.CRITICAL_STORAGE_THRESHOLD_BYTES
        return status.availableBytes > (estimatedBytes + safetyMargin)
    }

    fun applyQualityGuard(
        requested: OutputQuality,
        autoDowngradeEnabled: Boolean
    ): OutputQuality {
        if (!autoDowngradeEnabled) return requested
        return if (check().isLowStorage) {
            OutputQuality.downgradeForLowStorage(requested)
        } else {
            requested
        }
    }
}

data class ExportedMediaInfo(
    val uri: Uri,
    val displayPath: String,
    val fileSizeBytes: Long
)

/**
 * Exports processed MP3/MP4 files directly into shared device storage via Scoped Storage / MediaStore.
 * Temporary processing files in cache are deleted right after export so Splice keeps zero internal archive.
 */
class MediaStoreExporter(private val context: Context) {

    suspend fun exportFile(
        sourceFile: File,
        desiredTitle: String,
        format: MediaFormat,
        relativeFolder: String = "Download/Splice"
    ): Result<ExportedMediaInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = sanitizeFilename(desiredTitle)
            val displayName = "$safeName.${format.extension}"
            val normalizedFolder = relativeFolder.trim('/').ifBlank { "Download/Splice" }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val collectionUri = when {
                    normalizedFolder.startsWith("Music", ignoreCase = true) ->
                        MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    normalizedFolder.startsWith("Movies", ignoreCase = true) ->
                        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    else ->
                        MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }

                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, format.mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$normalizedFolder/")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val itemUri = resolver.insert(collectionUri, values)
                    ?: error("MediaStore tidak mengizinkan pembuatan file di $normalizedFolder.")

                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        sourceFile.inputStream().use { input -> input.copyTo(out) }
                    } ?: error("Gagal membuka OutputStream MediaStore.")

                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                } catch (e: Throwable) {
                    resolver.delete(itemUri, null, null)
                    throw e
                }

                ExportedMediaInfo(
                    uri = itemUri,
                    displayPath = "/$normalizedFolder/$displayName",
                    fileSizeBytes = sourceFile.length()
                )
            } else {
                @Suppress("DEPRECATION")
                val baseDir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS
                )
                val targetDir = File(baseDir, "Splice").apply { mkdirs() }
                val dest = uniqueFile(targetDir, safeName, format.extension)
                sourceFile.copyTo(dest, overwrite = true)

                ExportedMediaInfo(
                    uri = Uri.fromFile(dest),
                    displayPath = dest.absolutePath,
                    fileSizeBytes = dest.length()
                )
            }
        }
    }

    fun tempDir(): File = File(context.cacheDir, "splice_tmp").apply { mkdirs() }

    fun cleanupTempFiles() {
        runCatching {
            tempDir().listFiles()?.forEach { it.delete() }
        }
    }

    private fun sanitizeFilename(raw: String): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimEnd('.')
        return cleaned.take(72).ifBlank { "splice-media-${System.currentTimeMillis() / 1000}" }
    }

    private fun uniqueFile(dir: File, base: String, ext: String): File {
        var candidate = File(dir, "$base.$ext")
        var idx = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$idx.$ext")
            idx++
        }
        return candidate
    }
}
