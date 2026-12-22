package com.splice.app.ui.queue

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splice.app.data.db.JobStatus
import com.splice.app.data.db.QueueItemEntity
import com.splice.app.data.prefs.SpliceSettings
import com.splice.app.di.AppContainer
import com.splice.app.ui.components.GlassIconButton
import com.splice.app.ui.components.GlassSectionCard
import com.splice.app.ui.components.GlassTopBar
import com.splice.app.ui.components.LiveWaveformPulse
import com.splice.app.ui.components.PrimaryPillButton
import com.splice.app.ui.components.SmallPillActionButton
import com.splice.app.ui.components.StatusBadgePill
import com.splice.app.ui.components.StatusDot
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.bounceClick
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.launch
import java.util.Locale

private enum class QueueFilter(val label: String) {
    ALL("Semua"),
    ACTIVE("Aktif"),
    OFFLINE("Offline"),
    FAILED("Gagal")
}

@Composable
fun QueueScreen(
    container: AppContainer,
    queueItems: List<QueueItemEntity>,
    bottomPaddingDp: Int,
    onShowMessage: (String) -> Unit,
    onGoToCapture: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val networkStatus by container.connectivityObserver.status.collectAsStateWithLifecycle()
    val settings by container.preferences.settings.collectAsStateWithLifecycle(initialValue = SpliceSettings())

    var activeFilter by remember { mutableStateOf(QueueFilter.ALL) }

    val filteredItems = remember(queueItems, activeFilter) {
        queueItems.filter { item ->
            when (activeFilter) {
                QueueFilter.ALL -> true
                QueueFilter.ACTIVE -> item.status in setOf(
                    JobStatus.QUEUED,
                    JobStatus.RESOLVING,
                    JobStatus.DOWNLOADING,
                    JobStatus.PROCESSING,
                    JobStatus.EXPORTING,
                    JobStatus.PAUSED
                )
                QueueFilter.OFFLINE -> item.status == JobStatus.WAITING_OFFLINE
                QueueFilter.FAILED -> item.status == JobStatus.FAILED
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(
            title = {
                Column {
                    Text(
                        text = "Antrean",
                        style = MaterialTheme.typography.headlineLarge,
                        color = SpliceColors.Primary
                    )
                    Text(
                        text = "Proses aktif, tertunda & retry",
                        style = MaterialTheme.typography.bodySmall,
                        color = SpliceColors.OnSurfaceVariant
                    )
                }
            },
            actions = {
                StatusBadgePill(
                    label = "${queueItems.size} item",
                    dotColor = if (queueItems.any { it.status == JobStatus.FAILED }) SpliceColors.Error else SpliceColors.Secondary,
                    pulsing = queueItems.any {
                        it.status in setOf(JobStatus.DOWNLOADING, JobStatus.PROCESSING, JobStatus.EXPORTING)
                    }
                )
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = SpliceSpacing.PageMargin,
                end = SpliceSpacing.PageMargin,
                top = 4.dp,
                bottom = bottomPaddingDp.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Offline Auto-Resume Notice
            item(key = "offline_banner") {
                AnimatedVisibility(visible = !networkStatus.isOnline) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(
                                shape = RoundedCornerShape(20.dp),
                                borderColor = SpliceColors.Warning.copy(alpha = 0.4f)
                            )
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WifiOff,
                            contentDescription = null,
                            tint = SpliceColors.Warning,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Mode Offline Aktif",
                                style = MaterialTheme.typography.titleSmall,
                                color = SpliceColors.Primary
                            )
                            Text(
                                text = "Link yang tertahan otomatis dilanjutkan begitu internet kembali tersedia.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SpliceColors.OnSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Filter Pills
            item(key = "queue_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QueueFilter.entries.forEach { filter ->
                        val selected = filter == activeFilter
                        val count = when (filter) {
                            QueueFilter.ALL -> queueItems.size
                            QueueFilter.ACTIVE -> queueItems.count {
                                it.status in setOf(
                                    JobStatus.QUEUED, JobStatus.RESOLVING, JobStatus.DOWNLOADING,
                                    JobStatus.PROCESSING, JobStatus.EXPORTING, JobStatus.PAUSED
                                )
                            }
                            QueueFilter.OFFLINE -> queueItems.count { it.status == JobStatus.WAITING_OFFLINE }
                            QueueFilter.FAILED -> queueItems.count { it.status == JobStatus.FAILED }
                        }
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(if (selected) SpliceColors.Primary else SpliceColors.GlassSurface)
                                .border(
                                    0.8.dp,
                                    if (selected) Color.Transparent else SpliceColors.GlassBorder,
                                    CircleShape
                                )
                                .bounceClick(pressedScale = 0.94f) { activeFilter = filter }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${filter.label} · $count",
                                style = SpliceTypographyTokens.MonoSm.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) SpliceColors.OnPrimary else SpliceColors.OnSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                item(key = "queue_empty") {
                    GlassSectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .glassPanel(shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.HourglassEmpty,
                                    contentDescription = null,
                                    tint = SpliceColors.OnSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = "Antrean Bersih",
                                style = MaterialTheme.typography.headlineMedium,
                                color = SpliceColors.Primary
                            )
                            Text(
                                text = "Semua proses sudah selesai atau belum ada tautan pada filter ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SpliceColors.OnSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            PrimaryPillButton(
                                text = "Tambah Tautan",
                                leadingIcon = Icons.Outlined.Bolt,
                                heightDp = 44,
                                onClick = onGoToCapture
                            )
                        }
                    }
                }
            } else {
                items(items = filteredItems, key = { it.id }) { job ->
                    QueueCard(
                        item = job,
                        onPauseOrResume = {
                            scope.launch {
                                if (job.status == JobStatus.PAUSED || job.status == JobStatus.WAITING_OFFLINE) {
                                    container.queueRepository.markQueuedForRetry(job.id, networkStatus.isOnline)
                                    if (networkStatus.isOnline) {
                                        container.queueScheduler.enqueueJob(job.id, settings.wifiOnlyQueue)
                                    } else {
                                        onShowMessage("Masih offline — menunggu koneksi.")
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
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Splice URL", job.originalUrl))
                            onShowMessage("Tautan disalin")
                        },
                        onRetry = {
                            scope.launch {
                                container.queueRepository.markQueuedForRetry(job.id, networkStatus.isOnline)
                                if (networkStatus.isOnline) {
                                    container.queueScheduler.enqueueJob(job.id, settings.wifiOnlyQueue)
                                } else {
                                    onShowMessage("Disimpan di antrean offline.")
                                }
                            }
                        },
                        onDelete = {
                            scope.launch {
                                container.youTubeEngine.cancelJob(job.id)
                                container.ytDlpEngine.cancelJob(job.id)
                                container.queueScheduler.cancelJob(job.id)
                                container.queueRepository.markCancelled(job.id)
                                onShowMessage("Dihapus dari antrean.")
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueCard(
    item: QueueItemEntity,
    onPauseOrResume: () -> Unit,
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val isFailed = item.status == JobStatus.FAILED
    val isOffline = item.status == JobStatus.WAITING_OFFLINE
    val isRunning = item.status in setOf(
        JobStatus.RESOLVING, JobStatus.DOWNLOADING, JobStatus.PROCESSING, JobStatus.EXPORTING
    )

    val dotColor = when {
        isFailed -> SpliceColors.Error
        isOffline -> SpliceColors.Warning
        isRunning -> SpliceColors.Secondary
        else -> SpliceColors.Outline
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(
                shape = RoundedCornerShape(22.dp),
                borderColor = when {
                    isFailed -> SpliceColors.Error.copy(alpha = 0.35f)
                    isRunning -> SpliceColors.Secondary.copy(alpha = 0.38f)
                    else -> SpliceColors.GlassBorder
                }
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                StatusDot(color = dotColor, pulsing = isRunning)
                val badge = when {
                    isFailed -> "${item.failureReason.shortLabel} · ${item.platform.displayName}"
                    isOffline -> "OFFLINE · ${item.platform.displayName}"
                    else -> "${item.platform.displayName} · ${item.format.name} ${item.quality.label}"
                }
                Text(
                    text = badge,
                    style = SpliceTypographyTokens.MonoSm,
                    color = if (isFailed) SpliceColors.Error else SpliceColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isRunning) {
                LiveWaveformPulse(maxHeight = 14.dp)
            }
        }

        Text(
            text = item.resolvedTitle,
            style = MaterialTheme.typography.titleMedium,
            color = SpliceColors.Primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val statusDetail = when {
            isFailed -> item.errorDetail ?: item.failureReason.defaultMessage
            isOffline -> "Menunggu koneksi internet untuk mulai otomatis."
            item.totalBytes > 0L ->
                "${item.progressPercent}% · ${formatMb(item.downloadedBytes)} / ${formatMb(item.totalBytes)}"
            else -> "${item.status.displayLabel} · ${item.progressPercent}%"
        }
        Text(
            text = statusDetail,
            style = if (isFailed) MaterialTheme.typography.bodySmall else SpliceTypographyTokens.MonoSm,
            color = if (isFailed) SpliceColors.Error.copy(alpha = 0.9f) else SpliceColors.Secondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (isRunning || item.status == JobStatus.PAUSED || item.status == JobStatus.QUEUED) {
            LinearProgressIndicator(
                progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = SpliceColors.Secondary,
                trackColor = Color.White.copy(alpha = 0.12f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isFailed) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmallPillActionButton(text = "Salin", onClick = onCopy)
                    SmallPillActionButton(text = "Ulangi", emphasized = true, onClick = onRetry)
                    GlassIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Hapus",
                        tint = SpliceColors.OnSurfaceVariant,
                        containerColor = SpliceColors.GlassPillFill,
                        sizeDp = 32,
                        onClick = onDelete
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassIconButton(
                        icon = if (item.status == JobStatus.PAUSED || isOffline) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                        contentDescription = if (item.status == JobStatus.PAUSED) "Lanjutkan" else "Jeda",
                        tint = SpliceColors.OnSurface,
                        containerColor = SpliceColors.GlassPillFill,
                        sizeDp = 34,
                        onClick = onPauseOrResume
                    )
                    GlassIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Batalkan",
                        tint = SpliceColors.OnSurfaceVariant,
                        containerColor = SpliceColors.GlassPillFill,
                        sizeDp = 34,
                        onClick = onDelete
                    )
                }
            }
        }
    }
}

private fun formatMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
