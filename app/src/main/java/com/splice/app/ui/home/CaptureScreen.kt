package com.splice.app.ui.home

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splice.app.data.db.HistoryItemEntity
import com.splice.app.data.db.JobStatus
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.OutputQuality
import com.splice.app.data.db.QueueItemEntity
import com.splice.app.data.db.SourcePlatform
import com.splice.app.data.prefs.SpliceSettings
import com.splice.app.data.repository.EnqueueOutcome
import com.splice.app.data.repository.UrlNormalizer
import com.splice.app.di.AppContainer
import com.splice.app.engine.ytdlp.EngineInitState
import com.splice.app.ui.components.GlassIconButton
import com.splice.app.ui.components.GlassTopBar
import com.splice.app.ui.components.LiveWaveformPulse
import com.splice.app.ui.components.PrimaryPillButton
import com.splice.app.ui.components.SectionHeaderRow
import com.splice.app.ui.components.SegmentedPillSelector
import com.splice.app.ui.components.SpliceLogoMark
import com.splice.app.ui.components.StatusBadgePill
import com.splice.app.ui.components.StatusDot
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.bounceClick
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun CaptureScreen(
    container: AppContainer,
    queueItems: List<QueueItemEntity>,
    historyItems: List<HistoryItemEntity>,
    bottomPaddingDp: Int,
    onShowMessage: (String) -> Unit,
    onOpenShareCapture: (String) -> Unit,
    onSwitchToQueue: () -> Unit,
    onSwitchToSettings: () -> Unit,
    onOpenSlicer: (uri: String, title: String, durationMs: Long, format: String) -> Unit,
    onOpenPlayer: (uri: String, title: String, subtitle: String, path: String, isVideo: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val networkStatus by container.connectivityObserver.status.collectAsStateWithLifecycle()
    val settings by container.preferences.settings.collectAsStateWithLifecycle(initialValue = SpliceSettings())
    val engineState by container.ytDlpEngine.initState.collectAsStateWithLifecycle()
    val storageStatus = remember(historyItems.size) { container.storageGuard.check() }

    var urlInput by remember { mutableStateOf("") }
    var clipboardUrl by remember { mutableStateOf<String?>(null) }
    var selectedFormat by remember { mutableStateOf(MediaFormat.MP3) }
    var selectedQuality by remember { mutableStateOf(OutputQuality.AUDIO_192) }
    var isEnqueuing by remember { mutableStateOf(false) }

    // Peek clipboard once on entering Studio for instant frictionless capture
    LaunchedEffect(Unit) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val raw = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        clipboardUrl = UrlNormalizer.extractFirstUrl(raw)
    }

    val detectedPlatform = remember(urlInput) {
        val clean = UrlNormalizer.extractFirstUrl(urlInput) ?: urlInput
        if (clean.isBlank()) null else container.urlRouter.detectPlatform(clean)
    }

    val activeRunningCount = remember(queueItems) {
        queueItems.count {
            it.status in setOf(
                JobStatus.RESOLVING,
                JobStatus.DOWNLOADING,
                JobStatus.PROCESSING,
                JobStatus.EXPORTING,
                JobStatus.QUEUED
            )
        }
    }
    val offlineCount = remember(queueItems) { queueItems.count { it.status == JobStatus.WAITING_OFFLINE } }
    val failedCount = remember(queueItems) { queueItems.count { it.status == JobStatus.FAILED } }
    val latestCompleted = remember(historyItems) {
        historyItems.firstOrNull { it.succeeded && !it.exportedUri.isNullOrBlank() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Editorial Minimal Studio Header
        GlassTopBar(
            leading = {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .glassPanel(
                            shape = RoundedCornerShape(10.dp),
                            containerColor = SpliceColors.GlassSurfaceElevated,
                            borderColor = SpliceColors.GlassBorderStrong
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    SpliceLogoMark(size = 22.dp)
                }
            },
            title = {
                Text(
                    text = "Splice",
                    style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = (-0.5).sp),
                    color = SpliceColors.Primary
                )
            },
            actions = {
                StatusBadgePill(
                    label = if (networkStatus.isOnline) networkStatus.transportLabel else "Offline",
                    dotColor = if (networkStatus.isOnline) SpliceColors.Success else SpliceColors.Warning,
                    pulsing = networkStatus.isOnline && activeRunningCount > 0
                )
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = SpliceSpacing.PageMargin,
                end = SpliceSpacing.PageMargin,
                top = 6.dp,
                bottom = bottomPaddingDp.dp
            ),
            verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterLg)
        ) {
            // Hero Editorial Statement
            item(key = "hero_heading") {
                Column(
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "STUDIO KONVERSI",
                        style = SpliceTypographyTokens.MonoSm.copy(letterSpacing = 1.8.sp),
                        color = SpliceColors.Secondary
                    )
                    Text(
                        text = "Tarik, potong,\nlangsung simpan.",
                        style = MaterialTheme.typography.displayLarge,
                        color = SpliceColors.Primary
                    )
                }
            }

            // STANDOUT FROSTED GLASS HERO CAPTURE PANEL
            item(key = "hero_capture") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassPanel(
                            shape = RoundedCornerShape(28.dp),
                            containerColor = SpliceColors.GlassSurfaceElevated,
                            borderColor = SpliceColors.GlassBorderStrong
                        )
                ) {
                    // Subtle internal monochrome light sheen inside the hero glass
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.08f),
                                        Color.Transparent,
                                        SpliceColors.Secondary.copy(alpha = 0.05f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Platform support / detection pills row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PlatformMiniTag("YT", detectedPlatform == SourcePlatform.YOUTUBE)
                                PlatformMiniTag("TT", detectedPlatform == SourcePlatform.TIKTOK)
                                PlatformMiniTag("IG", detectedPlatform == SourcePlatform.INSTAGRAM)
                                PlatformMiniTag("FB", detectedPlatform == SourcePlatform.FACEBOOK)
                            }
                            Text(
                                text = detectedPlatform?.displayName ?: "Auto-Detect",
                                style = SpliceTypographyTokens.MonoSm,
                                color = if (detectedPlatform != null) SpliceColors.Secondary else SpliceColors.TextTertiary
                            )
                        }

                        // Glass URL Input Field
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassPanel(
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = Color(0x660B0B0F),
                                    borderColor = if (detectedPlatform != null) {
                                        SpliceColors.Secondary.copy(alpha = 0.55f)
                                    } else {
                                        SpliceColors.GlassBorder
                                    },
                                    showSpecularHighlight = false
                                )
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                tint = if (detectedPlatform != null) SpliceColors.Secondary else SpliceColors.OnSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                if (urlInput.isEmpty()) {
                                    Text(
                                        text = "Tempel tautan video atau audio…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SpliceColors.TextTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = urlInput,
                                    onValueChange = { urlInput = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = SpliceColors.OnSurface
                                    ),
                                    cursorBrush = SolidColor(SpliceColors.Secondary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (urlInput.isNotEmpty()) {
                                GlassIconButton(
                                    icon = Icons.Outlined.Close,
                                    contentDescription = "Hapus URL",
                                    tint = SpliceColors.OnSurfaceVariant,
                                    sizeDp = 34,
                                    onClick = { urlInput = "" }
                                )
                            } else {
                                GlassIconButton(
                                    icon = Icons.Outlined.ContentPaste,
                                    contentDescription = "Tempel dari clipboard",
                                    tint = SpliceColors.OnSurface,
                                    containerColor = SpliceColors.GlassPillFill,
                                    sizeDp = 36,
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val raw = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        val found = UrlNormalizer.extractFirstUrl(raw) ?: raw.trim()
                                        if (found.isNotBlank()) {
                                            urlInput = found
                                        } else {
                                            onShowMessage("Clipboard kosong.")
                                        }
                                    }
                                )
                            }
                        }

                        // Clipboard Smart Suggestion Chip
                        AnimatedVisibility(
                            visible = urlInput.isBlank() && !clipboardUrl.isNullOrBlank(),
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            val clip = clipboardUrl.orEmpty()
                            val clipPlat = container.urlRouter.detectPlatform(clip)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SpliceColors.Secondary.copy(alpha = 0.12f))
                                    .border(0.8.dp, SpliceColors.Secondary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .bounceClick {
                                        urlInput = clip
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    StatusDot(color = SpliceColors.Secondary, pulsing = true)
                                    Text(
                                        text = "Terdeteksi di clipboard · ${clipPlat.displayName}",
                                        style = SpliceTypographyTokens.MonoSm,
                                        color = SpliceColors.Secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "PAKAI",
                                    style = SpliceTypographyTokens.MonoSm.copy(fontWeight = FontWeight.Bold),
                                    color = SpliceColors.Primary
                                )
                            }
                        }

                        // Format Sliding Segmented Pill (MP3 / MP4)
                        SegmentedPillSelector(
                            options = listOf(
                                MediaFormat.MP3 to "Audio MP3",
                                MediaFormat.MP4 to "Video MP4"
                            ),
                            selected = selectedFormat,
                            onSelect = { fmt ->
                                selectedFormat = fmt
                                selectedQuality = OutputQuality.defaultFor(fmt)
                            },
                            iconForOption = { fmt ->
                                if (fmt == MediaFormat.MP3) Icons.Outlined.Headphones else Icons.Outlined.Movie
                            }
                        )

                        // Quality chips (MP4 capped cleanly at 720p as preferred)
                        val qualities = remember(selectedFormat) {
                            if (selectedFormat == MediaFormat.MP3) {
                                listOf(OutputQuality.AUDIO_128, OutputQuality.AUDIO_192, OutputQuality.AUDIO_320)
                            } else {
                                listOf(OutputQuality.VIDEO_480P, OutputQuality.VIDEO_720P)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            qualities.forEach { q ->
                                val active = q == selectedQuality
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .background(if (active) SpliceColors.GlassPillActive else Color.Transparent)
                                        .border(
                                            0.9.dp,
                                            if (active) SpliceColors.Secondary.copy(alpha = 0.7f) else SpliceColors.GlassBorder,
                                            CircleShape
                                        )
                                        .bounceClick(pressedScale = 0.94f) { selectedQuality = q },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = q.label,
                                        style = SpliceTypographyTokens.MonoSm.copy(
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (active) SpliceColors.Primary else SpliceColors.OnSurfaceVariant
                                    )
                                }
                            }
                            // Advanced / Quick Trim button opening ShareCaptureSheet
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(SpliceColors.GlassPillFill)
                                    .border(0.8.dp, SpliceColors.GlassBorder, CircleShape)
                                    .bounceClick(pressedScale = 0.9f) {
                                        onOpenShareCapture(urlInput.trim())
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = "Opsi lanjut & potong cepat",
                                    tint = SpliceColors.OnSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Primary Magnetic CTA
                        PrimaryPillButton(
                            text = when {
                                isEnqueuing -> "Menambahkan…"
                                !networkStatus.isOnline -> "Antrekan Saat Offline"
                                else -> "Konversi ke ${selectedFormat.name} ${selectedQuality.label}"
                            },
                            leadingIcon = Icons.Outlined.Bolt,
                            enabled = !isEnqueuing,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val candidate = UrlNormalizer.extractFirstUrl(urlInput)
                                    ?: urlInput.trim()
                                    .ifBlank { clipboardUrl.orEmpty() }
                                if (!candidate.startsWith("http://") && !candidate.startsWith("https://")) {
                                    onShowMessage("Tempel tautan valid (http/https) terlebih dahulu.")
                                    return@PrimaryPillButton
                                }
                                isEnqueuing = true
                                val platform = container.urlRouter.detectPlatform(candidate)
                                val cleanSeg = candidate.substringBefore('?').substringBefore('#')
                                    .trimEnd('/').substringAfterLast('/').take(28).ifBlank { "Media" }
                                val titleHint = "${platform.displayName} • $cleanSeg"

                                scope.launch {
                                    when (
                                        val res = container.queueRepository.enqueueJob(
                                            originalUrl = candidate,
                                            title = titleHint,
                                            platform = platform,
                                            format = selectedFormat,
                                            quality = selectedQuality,
                                            outputFolderRelative = settings.outputFolder.relativePath,
                                            isOnline = networkStatus.isOnline,
                                            queueWhenOffline = true
                                        )
                                    ) {
                                        is EnqueueOutcome.Enqueued -> {
                                            urlInput = ""
                                            if (networkStatus.isOnline) {
                                                container.queueScheduler.enqueueJob(
                                                    res.item.id,
                                                    settings.wifiOnlyQueue
                                                )
                                                onShowMessage("Ditambahkan ke antrean.")
                                            } else {
                                                onShowMessage("Tersimpan di antrean offline.")
                                            }
                                            isEnqueuing = false
                                            onSwitchToQueue()
                                        }
                                        is EnqueueOutcome.DuplicateSkipped -> {
                                            isEnqueuing = false
                                            onShowMessage("Tautan dengan format ini sudah ada di antrean.")
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // 2-COLUMN BENTO STATUS TILES
            item(key = "bento_status") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Queue Tile
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .glassPanel(shape = RoundedCornerShape(22.dp))
                            .bounceClick(pressedScale = 0.96f, onClick = onSwitchToQueue)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ANTREAN",
                                style = SpliceTypographyTokens.MonoSm,
                                color = SpliceColors.OnSurfaceVariant
                            )
                            if (activeRunningCount > 0) {
                                LiveWaveformPulse(maxHeight = 14.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.ArrowForward,
                                    contentDescription = null,
                                    tint = SpliceColors.TextTertiary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Text(
                            text = "${queueItems.size}",
                            style = MaterialTheme.typography.displayMedium,
                            color = SpliceColors.Primary
                        )
                        val subText = when {
                            activeRunningCount > 0 -> "$activeRunningCount sedang jalan"
                            failedCount > 0 -> "$failedCount perlu ulangi"
                            offlineCount > 0 -> "$offlineCount tunggu online"
                            else -> "Siap menerima link"
                        }
                        Text(
                            text = subText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (failedCount > 0) SpliceColors.Error else SpliceColors.OnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Storage & Engine Tile
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .glassPanel(shape = RoundedCornerShape(22.dp))
                            .bounceClick(pressedScale = 0.96f, onClick = onSwitchToSettings)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "STORAGE",
                                style = SpliceTypographyTokens.MonoSm,
                                color = SpliceColors.OnSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Outlined.Storage,
                                contentDescription = null,
                                tint = SpliceColors.TextTertiary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        val gbText = String.format(
                            Locale.US,
                            "%.1f GB",
                            storageStatus.availableBytes / (1024.0 * 1024.0 * 1024.0)
                        )
                        Text(
                            text = gbText,
                            style = MaterialTheme.typography.displayMedium,
                            color = SpliceColors.Primary,
                            maxLines = 1
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val engColor = when (engineState) {
                                EngineInitState.READY -> SpliceColors.Success
                                EngineInitState.INITIALIZING -> SpliceColors.Secondary
                                EngineInitState.ERROR -> SpliceColors.Error
                                EngineInitState.IDLE -> SpliceColors.Outline
                            }
                            StatusDot(color = engColor)
                            Text(
                                text = "Engine ${engineState.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SpliceColors.OnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // LATEST EXPORT PREVIEW CARD
            if (latestCompleted != null) {
                item(key = "latest_export") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeaderRow(title = "Ekspor Terakhir")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassPanel(shape = RoundedCornerShape(22.dp))
                                .bounceClick {
                                    onOpenPlayer(
                                        latestCompleted.exportedUri.orEmpty(),
                                        latestCompleted.title,
                                        "${latestCompleted.platform.displayName} • ${latestCompleted.format.name} ${latestCompleted.qualityLabel}",
                                        latestCompleted.exportedDisplayPath.orEmpty(),
                                        latestCompleted.format == MediaFormat.MP4
                                    )
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SpliceColors.SecondaryContainer)
                                    .border(0.8.dp, SpliceColors.Secondary.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = latestCompleted.format.name,
                                    style = SpliceTypographyTokens.MonoSm.copy(fontWeight = FontWeight.Bold),
                                    color = SpliceColors.Secondary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = latestCompleted.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SpliceColors.Primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${latestCompleted.qualityLabel} • ${latestCompleted.exportedDisplayPath.orEmpty()}",
                                    style = SpliceTypographyTokens.MonoSm,
                                    color = SpliceColors.OnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                GlassIconButton(
                                    icon = Icons.Outlined.ContentCut,
                                    contentDescription = "Potong klip",
                                    tint = SpliceColors.OnSurface,
                                    containerColor = SpliceColors.GlassPillFill,
                                    sizeDp = 36,
                                    onClick = {
                                        onOpenSlicer(
                                            latestCompleted.exportedUri.orEmpty(),
                                            latestCompleted.title,
                                            latestCompleted.durationMs,
                                            latestCompleted.format.name
                                        )
                                    }
                                )
                                GlassIconButton(
                                    icon = Icons.Outlined.PlayArrow,
                                    contentDescription = "Putar",
                                    tint = SpliceColors.OnPrimary,
                                    containerColor = SpliceColors.Primary,
                                    sizeDp = 36,
                                    onClick = {
                                        onOpenPlayer(
                                            latestCompleted.exportedUri.orEmpty(),
                                            latestCompleted.title,
                                            "${latestCompleted.platform.displayName} • ${latestCompleted.format.name} ${latestCompleted.qualityLabel}",
                                            latestCompleted.exportedDisplayPath.orEmpty(),
                                            latestCompleted.format == MediaFormat.MP4
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlatformMiniTag(label: String, highlighted: Boolean) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (highlighted) SpliceColors.Primary else SpliceColors.GlassPillFill)
            .border(
                0.7.dp,
                if (highlighted) Color.Transparent else SpliceColors.GlassBorder,
                CircleShape
            )
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = SpliceTypographyTokens.MonoSm.copy(
                fontSize = 10.sp,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (highlighted) SpliceColors.OnPrimary else SpliceColors.OnSurfaceVariant
        )
    }
}
