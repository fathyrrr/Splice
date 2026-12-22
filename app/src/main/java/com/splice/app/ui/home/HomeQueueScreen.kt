package com.splice.app.ui.home

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splice.app.data.db.HistoryItemEntity
import com.splice.app.data.db.JobStatus
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.db.QueueItemEntity
import com.splice.app.data.repository.EnqueueOutcome
import com.splice.app.data.repository.UrlNormalizer
import com.splice.app.di.AppContainer
import com.splice.app.ui.components.GlassIconButton
import com.splice.app.ui.components.GlassSectionCard
import com.splice.app.ui.components.GlassTopBar
import com.splice.app.ui.components.PrimaryPillButton
import com.splice.app.ui.components.SectionHeaderRow
import com.splice.app.ui.components.SmallPillActionButton
import com.splice.app.ui.components.StatusBadgePill
import com.splice.app.ui.components.StatusDot
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.ambientObsidianBackground
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.launch
import java.util.Locale

private enum class HistoryFilter(val label: String) {
    ALL("Semua"),
    MP3("MP3"),
    MP4("MP4")
}

@Composable
fun HomeQueueScreen(
    container: AppContainer,
    onOpenShareCapture: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSlicer: (uri: String, title: String, durationMs: Long, format: String) -> Unit,
    onOpenPlayer: (uri: String, title: String, subtitle: String, path: String, isVideo: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val networkStatus by container.connectivityObserver.status.collectAsStateWithLifecycle()
    val queueItems by container.queueRepository.activeQueue.collectAsStateWithLifecycle(initialValue = emptyList())
    val historyItems by container.queueRepository.recentHistory.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by container.preferences.settings.collectAsStateWithLifecycle(
        initialValue = com.splice.app.data.prefs.SpliceSettings()
    )
    val storageStatus = remember(historyItems.size) { container.storageGuard.check() }

    var pasteInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(HistoryFilter.ALL) }

    val filteredHistory = remember(historyItems, searchQuery, activeFilter) {
        historyItems.filter { item ->
            val matchFormat = when (activeFilter) {
                HistoryFilter.ALL -> true
                HistoryFilter.MP3 -> item.format == MediaFormat.MP3
                HistoryFilter.MP4 -> item.format == MediaFormat.MP4
            }
            val matchSearch = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.platform.displayName.contains(searchQuery, ignoreCase = true)
            matchFormat && matchSearch
        }
    }

    val latestCompleted = remember(historyItems) {
        historyItems.firstOrNull { it.succeeded && !it.exportedUri.isNullOrBlank() }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier
            .fillMaxSize()
            .ambientObsidianBackground()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // Stitch Ultra-Minimalist Frosted Top Bar
                GlassTopBar(
                    leading = {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(SpliceColors.OnSurface.copy(alpha = 0.1f))
                                .border(1.dp, SpliceColors.OnSurface.copy(alpha = 0.15f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCut,
                                contentDescription = null,
                                tint = SpliceColors.OnSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    title = {
                        Text(
                            text = "Splice",
                            style = MaterialTheme.typography.headlineMedium,
                            color = SpliceColors.OnSurface
                        )
                    },
                    actions = {
                        StatusBadgePill(
                            label = if (networkStatus.isOnline) networkStatus.transportLabel else "Offline",
                            dotColor = if (networkStatus.isOnline) SpliceColors.Success else SpliceColors.Warning
                        )
                        GlassIconButton(
                            icon = Icons.Outlined.Tune,
                            contentDescription = "Pengaturan Engine",
                            onClick = onOpenSettings
                        )
                    }
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = SpliceSpacing.PageMargin,
                        end = SpliceSpacing.PageMargin,
                        top = SpliceSpacing.GutterLg,
                        bottom = if (latestCompleted != null) 96.dp else 28.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterXl)
                ) {
                    // Offline Banner
                    item(key = "offline_banner") {
                        AnimatedVisibility(visible = !networkStatus.isOnline) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .glassPanel(shape = RoundedCornerShape(16.dp))
                                    .padding(SpliceSpacing.GutterMd),
                                horizontalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterSm),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WifiOff,
                                    contentDescription = null,
                                    tint = SpliceColors.Warning,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .padding(top = 2.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Tidak Ada Koneksi",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SpliceColors.OnSurface
                                    )
                                    Text(
                                        text = "Tautan baru ditahan di antrean dan akan diproses otomatis saat koneksi kembali tersedia.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SpliceColors.OnSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Unified Glass Quick-Paste & Convert Pill
                    item(key = "quick_paste") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .glassPanel(
                                    shape = CircleShape,
                                    borderColor = SpliceColors.GlassBorderStrong
                                )
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                tint = SpliceColors.OnSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                if (pasteInput.isEmpty()) {
                                    Text(
                                        text = "Tempel tautan YT, IG, TikTok, FB...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SpliceColors.OnSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = pasteInput,
                                    onValueChange = { pasteInput = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        color = SpliceColors.OnSurface
                                    ),
                                    cursorBrush = SolidColor(SpliceColors.Secondary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .background(SpliceColors.Primary)
                                    .clickable {
                                        val candidate = UrlNormalizer.extractFirstUrl(pasteInput)
                                            ?: pasteInput.trim()
                                        if (candidate.isBlank()) {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                            val fromClip = UrlNormalizer.extractFirstUrl(clip) ?: clip.trim()
                                            if (fromClip.isNotBlank()) {
                                                onOpenShareCapture(fromClip)
                                            } else {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Tempel tautan media terlebih dahulu.")
                                                }
                                            }
                                        } else {
                                            pasteInput = ""
                                            onOpenShareCapture(candidate)
                                        }
                                    }
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Bolt,
                                    contentDescription = null,
                                    tint = SpliceColors.OnPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Konversi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SpliceColors.OnPrimary
                                )
                            }
                        }
                    }

                    // SECTION 1: ANTREAN AKTIF & OFFLINE
                    item(key = "queue_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterSm)) {
                            SectionHeaderRow(
                                title = "Antrean Aktif (${queueItems.size})",
                                trailing = storageStatus.formattedAvailable
                            )

                            if (queueItems.isEmpty()) {
                                GlassSectionCard {
                                    Text(
                                        text = "Tidak ada antrean berjalan. Bagikan link dari aplikasi lain ke Splice untuk mulai.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SpliceColors.OnSurfaceVariant,
                                        modifier = Modifier.padding(SpliceSpacing.GutterMd)
                                    )
                                }
                            } else {
                                GlassSectionCard {
                                    queueItems.forEachIndexed { idx, job ->
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                color = SpliceColors.GlassBorder,
                                                thickness = 1.dp
                                            )
                                        }
                                        QueueItemRow(
                                            item = job,
                                            onPauseOrResume = {
                                                scope.launch {
                                                    if (job.status == JobStatus.PAUSED) {
                                                        container.queueRepository.markQueuedForRetry(
                                                            job.id,
                                                            networkStatus.isOnline
                                                        )
                                                        if (networkStatus.isOnline) {
                                                            container.queueScheduler.enqueueJob(
                                                                job.id,
                                                                settings.wifiOnlyQueue
                                                            )
                                                        }
                                                    } else {
                                                        container.youTubeEngine.cancelJob(job.id)
                                                        container.ytDlpEngine.cancelJob(job.id)
                                                        container.queueScheduler.cancelJob(job.id)
                                                        container.queueRepository.markPaused(job.id)
                                                    }
                                                }
                                            },
                                            onCopy = {
                                                copyToClipboard(context, job.originalUrl)
                                                scope.launch { snackbarHostState.showSnackbar("Tautan disalin") }
                                            },
                                            onRetry = {
                                                scope.launch {
                                                    container.queueRepository.markQueuedForRetry(
                                                        job.id,
                                                        networkStatus.isOnline
                                                    )
                                                    if (networkStatus.isOnline) {
                                                        container.queueScheduler.enqueueJob(
                                                            job.id,
                                                            settings.wifiOnlyQueue
                                                        )
                                                    } else {
                                                        snackbarHostState.showSnackbar("Disimpan di antrean offline.")
                                                    }
                                                }
                                            },
                                            onCancel = {
                                                scope.launch {
                                                    container.youTubeEngine.cancelJob(job.id)
                                                    container.ytDlpEngine.cancelJob(job.id)
                                                    container.queueScheduler.cancelJob(job.id)
                                                    container.queueRepository.markCancelled(job.id)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // SECTION 2: RIWAYAT STATUS / HASIL EKSPOR TERBARU
                    item(key = "history_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterSm)) {
                            SectionHeaderRow(
                                title = "Hasil & Riwayat Proses",
                                trailing = "${filteredHistory.size} berkas"
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Glass Search
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .glassPanel(shape = CircleShape)
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        tint = SpliceColors.OnSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Cari...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SpliceColors.OnSurfaceVariant
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                color = SpliceColors.OnSurface
                                            ),
                                            cursorBrush = SolidColor(SpliceColors.Secondary),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                // Segmented MP3/MP4 filter
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(SpliceColors.GlassSurface)
                                        .border(1.dp, SpliceColors.GlassBorder, CircleShape)
                                        .padding(2.dp)
                                ) {
                                    HistoryFilter.entries.forEach { filter ->
                                        val selected = filter == activeFilter
                                        Box(
                                            modifier = Modifier
                                                .height(32.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (selected) SpliceColors.GlassPillActive else Color.Transparent
                                                )
                                                .clickable { activeFilter = filter }
                                                .padding(horizontal = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = filter.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) SpliceColors.OnSurface else SpliceColors.OnSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filteredHistory.isEmpty()) {
                        item(key = "history_empty") {
                            GlassSectionCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(SpliceSpacing.GutterXl),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(SpliceColors.GlassPillFill)
                                            .border(1.dp, SpliceColors.GlassBorder, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AudioFile,
                                            contentDescription = null,
                                            tint = SpliceColors.OnSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Text(
                                        text = "Belum Ada Riwayat",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = SpliceColors.OnSurface
                                    )
                                    Text(
                                        text = "Tempel tautan di atas atau bagikan video dari aplikasi lain ke Splice untuk mulai memproses.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SpliceColors.OnSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    PrimaryPillButton(
                                        text = "Tambah Tautan",
                                        leadingIcon = Icons.Outlined.Bolt,
                                        onClick = { onOpenShareCapture("") }
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "history_list_card") {
                            GlassSectionCard {
                                filteredHistory.forEachIndexed { idx, history ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            color = SpliceColors.GlassBorder,
                                            thickness = 1.dp
                                        )
                                    }
                                    HistoryItemRow(
                                        item = history,
                                        onOpenSlicer = {
                                            val target = history.exportedUri ?: return@HistoryItemRow
                                            onOpenSlicer(
                                                target,
                                                history.title,
                                                history.durationMs,
                                                history.format.name
                                            )
                                        },
                                        onOpenPlayer = {
                                            val target = history.exportedUri ?: return@HistoryItemRow
                                            onOpenPlayer(
                                                target,
                                                history.title,
                                                "${history.platform.displayName} • ${history.format.name} ${history.qualityLabel}",
                                                history.exportedDisplayPath ?: target,
                                                history.format == MediaFormat.MP4
                                            )
                                        },
                                        onCopyUrl = {
                                            copyToClipboard(context, history.originalUrl)
                                            scope.launch { snackbarHostState.showSnackbar("Tautan disalin") }
                                        },
                                        onRetry = {
                                            scope.launch {
                                                when (
                                                    val res = container.queueRepository.retryFromHistory(
                                                        historyItem = history,
                                                        outputFolderRelative = settings.outputFolder.relativePath,
                                                        isOnline = networkStatus.isOnline
                                                    )
                                                ) {
                                                    is EnqueueOutcome.Enqueued -> {
                                                        if (networkStatus.isOnline) {
                                                            container.queueScheduler.enqueueJob(
                                                                res.item.id,
                                                                settings.wifiOnlyQueue
                                                            )
                                                        }
                                                        snackbarHostState.showSnackbar("Dimasukkan kembali ke antrean.")
                                                    }

                                                    is EnqueueOutcome.DuplicateSkipped -> {
                                                        snackbarHostState.showSnackbar("URL sudah ada di antrean aktif.")
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating Frosted Glass Mini Preview Strip when a file has been exported
            if (latestCompleted != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = SpliceSpacing.PageMargin, vertical = 12.dp)
                        .fillMaxWidth()
                        .glassPanel(
                            shape = RoundedCornerShape(24.dp),
                            containerColor = SpliceColors.GlassSurfaceStrong,
                            borderColor = SpliceColors.GlassBorderStrong
                        )
                        .clickable {
                            onOpenPlayer(
                                latestCompleted.exportedUri.orEmpty(),
                                latestCompleted.title,
                                "${latestCompleted.platform.displayName} • ${latestCompleted.format.name} ${latestCompleted.qualityLabel}",
                                latestCompleted.exportedDisplayPath.orEmpty(),
                                latestCompleted.format == MediaFormat.MP4
                            )
                        }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(SpliceColors.SecondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = latestCompleted.format.name,
                            style = SpliceTypographyTokens.MonoSm,
                            color = SpliceColors.Secondary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = latestCompleted.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = SpliceColors.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = latestCompleted.exportedDisplayPath ?: latestCompleted.format.label,
                            style = SpliceTypographyTokens.MonoSm,
                            color = SpliceColors.OnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    GlassIconButton(
                        icon = Icons.Outlined.PlayArrow,
                        contentDescription = "Pratinjau Media",
                        tint = SpliceColors.OnPrimary,
                        containerColor = SpliceColors.Primary,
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

@Composable
private fun QueueItemRow(
    item: QueueItemEntity,
    onPauseOrResume: () -> Unit,
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    val isFailed = item.status == JobStatus.FAILED
    val isOffline = item.status == JobStatus.WAITING_OFFLINE
    val dotColor = when {
        isFailed -> SpliceColors.Error
        isOffline -> SpliceColors.Warning
        item.status == JobStatus.PAUSED -> SpliceColors.Outline
        else -> SpliceColors.Secondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SpliceSpacing.GutterMd),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusDot(color = dotColor)
                    val meta = when {
                        isFailed -> "${item.failureReason.shortLabel} • ${item.platform.displayName}"
                        isOffline -> "Menunggu Koneksi • ${item.platform.displayName}"
                        else -> "${item.platform.displayName} • ${item.format.name} ${item.quality.label}"
                    }
                    Text(
                        text = meta,
                        style = SpliceTypographyTokens.MonoSm,
                        color = if (isFailed) SpliceColors.Error else SpliceColors.OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = item.resolvedTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = SpliceColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusText = when {
                    isFailed -> item.errorDetail ?: item.failureReason.defaultMessage
                    isOffline -> "Akan jalan otomatis saat online"
                    item.totalBytes > 0L ->
                        "${item.progressPercent}% • ${formatMb(item.downloadedBytes)} / ${formatMb(item.totalBytes)}"
                    else -> "${item.status.displayLabel} • ${item.progressPercent}%"
                }
                Text(
                    text = statusText,
                    style = SpliceTypographyTokens.MonoSm,
                    color = if (isFailed) SpliceColors.Error.copy(alpha = 0.85f) else SpliceColors.Secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isFailed) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmallPillActionButton(text = "Salin", onClick = onCopy)
                    SmallPillActionButton(text = "Ulangi", emphasized = true, onClick = onRetry)
                    GlassIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Hapus item gagal",
                        tint = SpliceColors.OnSurfaceVariant,
                        sizeDp = 30,
                        onClick = onCancel
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    GlassIconButton(
                        icon = if (item.status == JobStatus.PAUSED || isOffline) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                        contentDescription = if (item.status == JobStatus.PAUSED) "Lanjutkan" else "Jeda",
                        tint = SpliceColors.OnSurface,
                        containerColor = SpliceColors.GlassPillFill,
                        onClick = onPauseOrResume
                    )
                    GlassIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Batalkan",
                        tint = SpliceColors.OnSurfaceVariant,
                        onClick = onCancel
                    )
                }
            }
        }

        if (!isFailed && !isOffline) {
            LinearProgressIndicator(
                progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = SpliceColors.Secondary,
                trackColor = SpliceColors.OnSurface.copy(alpha = 0.1f)
            )
        }
    }
}

@Composable
private fun HistoryItemRow(
    item: HistoryItemEntity,
    onOpenSlicer: () -> Unit,
    onOpenPlayer: () -> Unit,
    onCopyUrl: () -> Unit,
    onRetry: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpliceSpacing.GutterMd, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpliceSpacing.GutterSm)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (item.succeeded) SpliceColors.SurfaceContainerHigh else SpliceColors.ErrorContainer
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (item.succeeded) item.format.name else "ERR",
                style = SpliceTypographyTokens.MonoSm,
                color = if (item.succeeded) SpliceColors.Secondary else SpliceColors.Error
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                color = SpliceColors.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = if (item.succeeded) {
                buildString {
                    append(item.format.name)
                    append(" • ")
                    append(item.qualityLabel)
                    if (item.fileSizeBytes > 0L) {
                        append(" • ")
                        append(formatMb(item.fileSizeBytes))
                    }
                }
            } else {
                "${item.failureReason.shortLabel} • ${item.platform.displayName}"
            }
            Text(
                text = subtitle,
                style = SpliceTypographyTokens.MonoSm,
                color = if (item.succeeded) SpliceColors.OnSurfaceVariant else SpliceColors.Error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (item.succeeded) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                GlassIconButton(
                    icon = Icons.Outlined.ContentCut,
                    contentDescription = "Potong klip",
                    onClick = onOpenSlicer
                )
                GlassIconButton(
                    icon = Icons.Outlined.PlayArrow,
                    contentDescription = "Putar pratinjau",
                    tint = SpliceColors.OnSurface,
                    containerColor = SpliceColors.GlassPillActive,
                    onClick = onOpenPlayer
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallPillActionButton(text = "Salin", onClick = onCopyUrl)
                SmallPillActionButton(text = "Ulangi", emphasized = true, onClick = onRetry)
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Splice URL", text))
}

private fun formatMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
