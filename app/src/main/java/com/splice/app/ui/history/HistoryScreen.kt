package com.splice.app.ui.history

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.splice.app.data.db.HistoryItemEntity
import com.splice.app.data.db.MediaFormat
import com.splice.app.data.prefs.SpliceSettings
import com.splice.app.data.repository.EnqueueOutcome
import com.splice.app.di.AppContainer
import com.splice.app.ui.components.GlassIconButton
import com.splice.app.ui.components.GlassSectionCard
import com.splice.app.ui.components.GlassTopBar
import com.splice.app.ui.components.SegmentedPillSelector
import com.splice.app.ui.components.SmallPillActionButton
import com.splice.app.ui.theme.SpliceColors
import com.splice.app.ui.theme.SpliceSpacing
import com.splice.app.ui.theme.SpliceTypographyTokens
import com.splice.app.ui.theme.bounceClick
import com.splice.app.ui.theme.glassPanel
import kotlinx.coroutines.launch
import java.util.Locale

private enum class HistoryFilter(val label: String) {
    ALL("Semua"),
    MP3("MP3"),
    MP4("MP4"),
    FAILED("Gagal")
}

@Composable
fun HistoryScreen(
    container: AppContainer,
    historyItems: List<HistoryItemEntity>,
    bottomPaddingDp: Int,
    onShowMessage: (String) -> Unit,
    onOpenSlicer: (uri: String, title: String, durationMs: Long, format: String) -> Unit,
    onOpenPlayer: (uri: String, title: String, subtitle: String, path: String, isVideo: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val networkStatus by container.connectivityObserver.status.collectAsStateWithLifecycle()
    val settings by container.preferences.settings.collectAsStateWithLifecycle(initialValue = SpliceSettings())

    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(HistoryFilter.ALL) }

    val hasErrors = remember(historyItems) { historyItems.any { !it.succeeded } }

    val filtered = remember(historyItems, searchQuery, activeFilter) {
        historyItems.filter { item ->
            val matchFilter = when (activeFilter) {
                HistoryFilter.ALL -> true
                HistoryFilter.MP3 -> item.succeeded && item.format == MediaFormat.MP3
                HistoryFilter.MP4 -> item.succeeded && item.format == MediaFormat.MP4
                HistoryFilter.FAILED -> !item.succeeded
            }
            val matchSearch = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.platform.displayName.contains(searchQuery, ignoreCase = true)
            matchFilter && matchSearch
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(
            title = {
                Column {
                    Text(
                        text = "Riwayat",
                        style = MaterialTheme.typography.headlineLarge,
                        color = SpliceColors.Primary
                    )
                    Text(
                        text = "Status ekspor & log gagal (tanpa vault internal)",
                        style = MaterialTheme.typography.bodySmall,
                        color = SpliceColors.OnSurfaceVariant
                    )
                }
            },
            actions = {
                if (hasErrors) {
                    SmallPillActionButton(
                        text = "Hapus Log Gagal",
                        onClick = {
                            scope.launch {
                                container.queueRepository.clearErrorHistory()
                                onShowMessage("Riwayat error dibersihkan.")
                            }
                        }
                    )
                }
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
            // Search Bar
            item(key = "history_search") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .glassPanel(shape = CircleShape)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = SpliceColors.OnSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Cari judul atau platform…",
                                style = MaterialTheme.typography.bodySmall,
                                color = SpliceColors.TextTertiary
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = SpliceColors.OnSurface),
                            cursorBrush = SolidColor(SpliceColors.Secondary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Sliding Segmented Filter
            item(key = "history_filter") {
                SegmentedPillSelector(
                    options = HistoryFilter.entries.map { it to it.label },
                    selected = activeFilter,
                    onSelect = { activeFilter = it }
                )
            }

            if (filtered.isEmpty()) {
                item(key = "history_empty") {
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
                                    imageVector = Icons.Outlined.AudioFile,
                                    contentDescription = null,
                                    tint = SpliceColors.OnSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = "Belum Ada Catatan",
                                style = MaterialTheme.typography.headlineMedium,
                                color = SpliceColors.Primary
                            )
                            Text(
                                text = "File hasil konversi langsung tersimpan di perangkat; halaman ini hanya mencatat status proses.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SpliceColors.OnSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(items = filtered, key = { it.id }) { item ->
                    HistoryGlassRow(
                        item = item,
                        onOpenSlicer = {
                            val target = item.exportedUri ?: return@HistoryGlassRow
                            onOpenSlicer(target, item.title, item.durationMs, item.format.name)
                        },
                        onOpenPlayer = {
                            val target = item.exportedUri ?: return@HistoryGlassRow
                            onOpenPlayer(
                                target,
                                item.title,
                                "${item.platform.displayName} • ${item.format.name} ${item.qualityLabel}",
                                item.exportedDisplayPath ?: target,
                                item.format == MediaFormat.MP4
                            )
                        },
                        onShareFile = {
                            val uriStr = item.exportedUri ?: return@HistoryGlassRow
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = item.format.mimeType
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(uriStr))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "Bagikan hasil"))
                            }
                        },
                        onCopyUrl = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Splice URL", item.originalUrl))
                            onShowMessage("Tautan disalin")
                        },
                        onRetry = {
                            scope.launch {
                                when (
                                    val res = container.queueRepository.retryFromHistory(
                                        historyItem = item,
                                        outputFolderRelative = settings.outputFolder.relativePath,
                                        isOnline = networkStatus.isOnline
                                    )
                                ) {
                                    is EnqueueOutcome.Enqueued -> {
                                        if (networkStatus.isOnline) {
                                            container.queueScheduler.enqueueJob(res.item.id, settings.wifiOnlyQueue)
                                        }
                                        onShowMessage("Dimasukkan ulang ke antrean.")
                                    }
                                    is EnqueueOutcome.DuplicateSkipped -> {
                                        onShowMessage("URL sudah ada di antrean aktif.")
                                    }
                                }
                            }
                        },
                        onDelete = {
                            scope.launch {
                                container.queueRepository.deleteHistoryItem(item.id)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryGlassRow(
    item: HistoryItemEntity,
    onOpenSlicer: () -> Unit,
    onOpenPlayer: () -> Unit,
    onShareFile: () -> Unit,
    onCopyUrl: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassPanel(
                shape = RoundedCornerShape(20.dp),
                borderColor = if (item.succeeded) SpliceColors.GlassBorder else SpliceColors.Error.copy(alpha = 0.28f)
            )
            .bounceClick(enabled = item.succeeded, onClick = onOpenPlayer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (item.succeeded) SpliceColors.SecondaryContainer else SpliceColors.ErrorContainer
                    )
                    .border(
                        0.8.dp,
                        if (item.succeeded) SpliceColors.Secondary.copy(alpha = 0.35f) else SpliceColors.Error.copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (item.succeeded) item.format.name else "ERR",
                    style = SpliceTypographyTokens.MonoSm.copy(fontWeight = FontWeight.Bold),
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
                    color = SpliceColors.Primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = if (item.succeeded) {
                    buildString {
                        append(item.platform.displayName)
                        append(" · ")
                        append(item.qualityLabel)
                        if (item.fileSizeBytes > 0L) {
                            append(" · ")
                            append(formatMb(item.fileSizeBytes))
                        }
                    }
                } else {
                    "${item.failureReason.shortLabel} · ${item.platform.displayName}"
                }
                Text(
                    text = meta,
                    style = SpliceTypographyTokens.MonoSm,
                    color = if (item.succeeded) SpliceColors.OnSurfaceVariant else SpliceColors.Error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            GlassIconButton(
                icon = Icons.Outlined.DeleteOutline,
                contentDescription = "Hapus log",
                tint = SpliceColors.TextTertiary,
                sizeDp = 32,
                onClick = onDelete
            )
        }

        if (item.succeeded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.exportedDisplayPath.orEmpty(),
                    style = SpliceTypographyTokens.MonoSm,
                    color = SpliceColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassIconButton(
                        icon = Icons.Outlined.Share,
                        contentDescription = "Bagikan",
                        tint = SpliceColors.OnSurface,
                        containerColor = SpliceColors.GlassPillFill,
                        sizeDp = 34,
                        onClick = onShareFile
                    )
                    GlassIconButton(
                        icon = Icons.Outlined.ContentCut,
                        contentDescription = "Potong klip",
                        tint = SpliceColors.OnSurface,
                        containerColor = SpliceColors.GlassPillFill,
                        sizeDp = 34,
                        onClick = onOpenSlicer
                    )
                    GlassIconButton(
                        icon = Icons.Outlined.PlayArrow,
                        contentDescription = "Putar",
                        tint = SpliceColors.OnPrimary,
                        containerColor = SpliceColors.Primary,
                        sizeDp = 34,
                        onClick = onOpenPlayer
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.errorLog.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = SpliceColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallPillActionButton(text = "Salin", onClick = onCopyUrl)
                    SmallPillActionButton(text = "Ulangi", emphasized = true, onClick = onRetry)
                }
            }
        }
    }
}

private fun formatMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
