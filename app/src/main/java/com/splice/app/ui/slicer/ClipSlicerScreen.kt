package com.splice.app.ui.slicer

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.splice.app.data.db.ChapterMarker
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.OutputQuality
import com.splice.app.data.db.SourcePlatform
import com.splice.app.data.prefs.SpliceSettings
import com.splice.app.di.AppContainer
import com.splice.app.engine.processor.MediaMetadataTag
import com.splice.app.engine.processor.ProcessingRequest
import com.splice.app.engine.processor.ProcessingResult
import com.splice.app.engine.processor.TrimRange
import com.splice.app.ui.components.GlassIconButton
import com.splice.app.ui.components.GlassSectionCard
import com.splice.app.ui.components.GlassTopBar
import com.splice.app.ui.components.PrimaryPillButton
import com.splice.app.ui.components.SegmentedPillSelector
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.ambientObsidianBackground
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun ClipSlicerScreen(
    container: AppContainer,
    sourceUriString: String,
    initialTitle: String,
    initialDurationMs: Long,
    initialFormatName: String,
    onBack: () -> Unit,
    onExported: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val settings by container.preferences.settings.collectAsStateWithLifecycle(initialValue = SpliceSettings())

    val sourceUri = remember(sourceUriString) { Uri.parse(sourceUriString) }
    var selectedFormat by remember(initialFormatName) {
        mutableStateOf(
            runCatching { MediaFormat.valueOf(initialFormatName) }.getOrDefault(MediaFormat.MP3)
        )
    }
    var filename by remember(initialTitle, selectedFormat) {
        val slug = initialTitle.lowercase()
            .replace(Regex("""[^a-z0-9]+"""), "-")
            .trim('-')
            .take(36)
            .ifBlank { "splice-clip" }
        mutableStateOf("$slug-clip.${selectedFormat.extension}")
    }

    // Lightweight Media3 ExoPlayer for previewing the clip range
    val exoPlayer = remember(sourceUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(sourceUri))
            prepare()
        }
    }

    var totalDurationMs by remember {
        mutableLongStateOf(initialDurationMs.takeIf { it > 0L } ?: 180_000L)
    }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }

    var rangeStartFraction by remember { mutableStateOf(0f) }
    var rangeEndFraction by remember { mutableStateOf(1f) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableStateOf(0) }

    val startMs = (totalDurationMs * rangeStartFraction).toLong()
    val endMs = (totalDurationMs * rangeEndFraction).toLong().coerceAtLeast(startMs + 1000L)
    val clipDurationMs = (endMs - startMs).coerceAtLeast(0L)

    // Generate clean chapter markers dividing media into Intro / Inti / Penutup when none provided
    val chapters = remember(totalDurationMs) {
        val c1 = totalDurationMs / 3L
        val c2 = (totalDurationMs * 2L) / 3L
        listOf(
            ChapterMarker("Intro", 0L, c1),
            ChapterMarker("Bagian Inti", c1, c2),
            ChapterMarker("Penutup", c2, totalDurationMs)
        )
    }

    val estimatedMb = remember(clipDurationMs, selectedFormat) {
        val quality = OutputQuality.defaultFor(selectedFormat)
        val minutes = clipDurationMs / 60_000.0
        String.format(Locale.US, "%.1f MB", maxOf(0.1, minutes * quality.estimatedMbPerMinute))
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            val dur = exoPlayer.duration
            if (dur > 0L && dur != totalDurationMs) {
                totalDurationMs = dur
            }
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            isPlaying = exoPlayer.isPlaying
            if (isPlaying && currentPositionMs >= endMs) {
                exoPlayer.pause()
                exoPlayer.seekTo(startMs)
            }
            delay(150L)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier
            .fillMaxSize()
            .ambientObsidianBackground()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            GlassTopBar(
                leading = {
                    GlassIconButton(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Kembali",
                        tint = SpliceColors.OnSurface,
                        onClick = onBack
                    )
                },
                title = {
                    Text(
                        text = "Potong Klip",
                        style = MaterialTheme.typography.headlineMedium,
                        color = SpliceColors.OnSurface
                    )
                },
                actions = {
                    Text(
                        text = "MP3 / MP4",
                        style = SpliceTypographyTokens.MonoSm,
                        color = SpliceColors.OnSurfaceVariant
                    )
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(SpliceSpacing.PageMargin),
                verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterLg)
            ) {
                // Media3 Preview Frame
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, SpliceColors.GlassBorder, RoundedCornerShape(20.dp))
                        .background(SpliceColors.SurfaceContainerLowest)
                ) {
                    if (selectedFormat == MediaFormat.MP4) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    player = exoPlayer
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Headphones,
                                contentDescription = null,
                                tint = SpliceColors.Secondary.copy(alpha = 0.65f),
                                modifier = Modifier.size(52.dp)
                            )
                        }
                    }

                    // Floating Frosted Overlay Strip
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(10.dp)
                            .glassPanel(
                                shape = CircleShape,
                                containerColor = SpliceColors.GlassSurfaceStrong,
                                borderColor = SpliceColors.GlassBorderStrong
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        GlassIconButton(
                            icon = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = "Putar pratinjau",
                            tint = SpliceColors.OnPrimary,
                            containerColor = SpliceColors.Primary,
                            sizeDp = 32,
                            onClick = {
                                if (isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    if (currentPositionMs < startMs || currentPositionMs >= endMs) {
                                        exoPlayer.seekTo(startMs)
                                    }
                                    exoPlayer.play()
                                }
                            }
                        )
                        Text(
                            text = "${formatTimestamp(currentPositionMs)} / ${formatTimestamp(totalDurationMs)}",
                            style = SpliceTypographyTokens.MonoSm,
                            color = SpliceColors.OnSurface,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                }

                // Unified Glass Timeline & Trim Panel
                GlassSectionCard {
                    Column(
                        modifier = Modifier.padding(SpliceSpacing.GutterMd),
                        verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterMd)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${formatTimestamp(startMs)} — ${formatTimestamp(endMs)}",
                                style = SpliceTypographyTokens.MonoMd,
                                color = SpliceColors.OnSurface
                            )
                            Text(
                                text = "Durasi ${formatTimestamp(clipDurationMs)}",
                                style = SpliceTypographyTokens.MonoSm,
                                color = SpliceColors.Secondary
                            )
                        }

                        // Decorative waveform highlight matching active trim range
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SpliceColors.SurfaceContainerLowest.copy(alpha = 0.7f))
                                .border(1.dp, SpliceColors.GlassBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            val barHeights = remember {
                                listOf(14, 24, 12, 34, 42, 20, 38, 28, 44, 18, 36, 40, 22, 30, 16, 42, 26, 32, 18, 28, 14, 22, 16, 26)
                            }
                            barHeights.forEachIndexed { idx, h ->
                                val frac = idx.toFloat() / barHeights.lastIndex.toFloat()
                                val inRange = frac in rangeStartFraction..rangeEndFraction
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(h.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (inRange) SpliceColors.Secondary else SpliceColors.Outline
                                        )
                                )
                            }
                        }

                        RangeSlider(
                            value = rangeStartFraction..rangeEndFraction,
                            onValueChange = { range ->
                                rangeStartFraction = range.start
                                rangeEndFraction = range.endInclusive.coerceAtLeast(range.start + 0.02f)
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = SpliceColors.Primary,
                                activeTrackColor = SpliceColors.Secondary,
                                inactiveTrackColor = SpliceColors.OnSurface.copy(alpha = 0.14f)
                            )
                        )

                        // Chapter Marker Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            chapters.forEach { chapter ->
                                val selected = kotlin.math.abs(startMs - chapter.startMs) < 1500L &&
                                    kotlin.math.abs(endMs - chapter.endMs) < 1500L
                                Box(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) SpliceColors.GlassPillActive else SpliceColors.GlassSurface
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) SpliceColors.GlassBorderStrong else SpliceColors.GlassBorder,
                                            CircleShape
                                        )
                                        .clickable {
                                            rangeStartFraction = chapter.startMs.toFloat() / totalDurationMs.toFloat()
                                            rangeEndFraction = chapter.endMs.toFloat() / totalDurationMs.toFloat()
                                            exoPlayer.seekTo(chapter.startMs)
                                        }
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${formatTimestamp(chapter.startMs)} ${chapter.title}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) SpliceColors.OnSurface else SpliceColors.OnSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Segmented Format Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Format Ekspor",
                        style = MaterialTheme.typography.labelSmall,
                        color = SpliceColors.OnSurfaceVariant
                    )
                    SegmentedPillSelector(
                        options = listOf(
                            MediaFormat.MP3 to "Audio MP3",
                            MediaFormat.MP4 to "Video MP4"
                        ),
                        selected = selectedFormat,
                        onSelect = { format ->
                            selectedFormat = format
                            val base = filename.substringBeforeLast('.')
                            filename = "$base.${format.extension}"
                        },
                        iconForOption = { format ->
                            if (format == MediaFormat.MP3) Icons.Outlined.Headphones else Icons.Outlined.Movie
                        }
                    )
                }

                // Output Filename
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Nama Berkas",
                        style = MaterialTheme.typography.labelSmall,
                        color = SpliceColors.OnSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(shape = CircleShape)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        BasicTextField(
                            value = filename,
                            onValueChange = { filename = it },
                            singleLine = true,
                            textStyle = SpliceTypographyTokens.MonoSm.copy(color = SpliceColors.OnSurface),
                            cursorBrush = SolidColor(SpliceColors.Secondary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                PrimaryPillButton(
                    text = if (isExporting) "Memproses Klip ($exportProgress%)…" else "Ekspor Klip (~$estimatedMb)",
                    leadingIcon = Icons.Outlined.Download,
                    enabled = !isExporting,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        isExporting = true
                        exportProgress = 5
                        scope.launch {
                            val baseTitle = filename.substringBeforeLast('.').ifBlank { "$initialTitle-clip" }
                            val tempOut = File(
                                container.mediaStoreExporter.tempDir(),
                                "clip_${System.currentTimeMillis()}.${selectedFormat.extension}"
                            )
                            val procResult = container.mediaProcessor.process(
                                request = ProcessingRequest(
                                    inputUri = sourceUri,
                                    outputFile = tempOut,
                                    format = selectedFormat,
                                    quality = OutputQuality.defaultFor(selectedFormat),
                                    trim = TrimRange(startMs = startMs, endMs = endMs),
                                    metadata = MediaMetadataTag(title = baseTitle)
                                ),
                                onProgress = { pct -> exportProgress = pct }
                            )

                            when (procResult) {
                                is ProcessingResult.Success -> {
                                    val exported = container.mediaStoreExporter.exportFile(
                                        sourceFile = procResult.outputFile,
                                        desiredTitle = baseTitle,
                                        format = selectedFormat,
                                        relativeFolder = settings.outputFolder.relativePath
                                    )
                                    runCatching { procResult.outputFile.delete() }
                                    exported.onSuccess { info ->
                                        container.queueRepository.completeSuccess(
                                            item = com.splice.app.data.db.QueueItemEntity(
                                                originalUrl = sourceUriString,
                                                normalizedUrl = sourceUriString,
                                                resolvedTitle = baseTitle,
                                                platform = SourcePlatform.GENERIC,
                                                format = selectedFormat,
                                                quality = OutputQuality.defaultFor(selectedFormat),
                                                outputFolderRelative = settings.outputFolder.relativePath
                                            ),
                                            finalTitle = baseTitle,
                                            exportedUri = info.uri.toString(),
                                            exportedDisplayPath = info.displayPath,
                                            fileSizeBytes = info.fileSizeBytes,
                                            durationMs = clipDurationMs
                                        )
                                        onExported()
                                    }.onFailure { err ->
                                        isExporting = false
                                        snackbarHostState.showSnackbar(err.message ?: "Gagal mengekspor klip.")
                                    }
                                }
                                is ProcessingResult.Failure -> {
                                    isExporting = false
                                    snackbarHostState.showSnackbar(procResult.error.userMessage)
                                }
                            }
                        }
                    }
                )
            }
        }
    }
}

private fun formatTimestamp(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
