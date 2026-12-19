package com.splice.app.engine.adapter

import com.splice.app.data.db.ChapterMarker
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.OutputQuality
import com.splice.app.data.db.SourcePlatform
import com.splice.app.engine.fallback.FallbackError

enum class AdapterHealth(val label: String) {
    READY("Normal"),
    SESSION_MAY_BE_REQUIRED("Perlu Sesi Login"),
    DEGRADED("Terbatas")
}

data class AdapterStatusInfo(
    val platform: SourcePlatform,
    val adapterName: String,
    val version: String,
    val health: AdapterHealth,
    val note: String
)

data class ResolvedStream(
    val title: String,
    val author: String? = null,
    val durationMs: Long = 0L,
    val streamUrl: String,
    val mimeType: String,
    val estimatedBytes: Long = 0L,
    val thumbnailUrl: String? = null,
    val chapters: List<ChapterMarker> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val isDirectFile: Boolean = false
)

sealed interface ExtractionResult {
    data class Success(val stream: ResolvedStream) : ExtractionResult
    data class Failure(val error: FallbackError) : ExtractionResult
}

/**
 * Pluggable extractor contract. New resolvers (or updated extraction rules)
 * can be dropped in without touching any Compose UI code.
 */
interface SourceAdapter {
    val platform: SourcePlatform
    val info: AdapterStatusInfo

    fun supports(url: String): Boolean

    suspend fun resolve(
        url: String,
        preferredFormat: MediaFormat,
        preferredQuality: OutputQuality
    ): ExtractionResult
}
